package com.businessdatamanager.core.data.storage

import android.database.SQLException
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.DiagnosticsLog
import com.businessdatamanager.core.model.progress.OperationProgress
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * @property encrypt encrypt the stored data, or decrypt it
 * @property disallowEncryption "Allow encryption" is turned off once the data is decrypted
 */
data class MigrationRequest(val encrypt: Boolean, val disallowEncryption: Boolean = false)

enum class MigrationPhase { ENCRYPTING, DECRYPTING, FINISHING }

sealed interface MigrationResult {
    data object Done : MigrationResult

    /** The stored data is unchanged. @property missingBytes space to free first; `null` = another reason */
    data class Failed(val missingBytes: Long? = null) : MigrationResult

    /** Replacing the files failed: nothing may open them until the next start has finished it. */
    data object Unfinished : MigrationResult
}

/** The keys, as the migration needs them; implemented with `KeyManager` and `PasswordVault`. */
internal interface MigrationKeys {
    suspend fun generate()

    /** A copy; the caller clears it. */
    suspend fun dataKey(): ByteArray

    /** Deletes the keys unless a saved export password still needs them. */
    suspend fun release()
}

/**
 * Encrypts or decrypts the stored databases and attachment files (`claude/features/storage-encryption.md`, *Enabling /
 * disabling encryption*). It runs only at app start, before anything opens a database.
 *
 * Complete new copies are written and checked beside the originals; until then nothing stored is touched, and a
 * cancelled, failed or interrupted run leaves only copies to delete. Then the copies replace the originals. That step
 * is recorded first and can be repeated: a copy that still exists has not replaced its original yet.
 */
@Suppress("TooManyFunctions") // One function per step of the app start, and what each step asks of the stored state.
class StorageEncryptionMigration internal constructor(
    private val copies: MigrationCopies,
    private val keys: MigrationKeys,
    private val state: StorageEncryptionState,
    private val store: MigrationStore,
    private val diagnostics: Diagnostics,
    private val log: DiagnosticsLog,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val mutableProgress = MutableStateFlow<OperationProgress<MigrationPhase>?>(null)
    val progress: StateFlow<OperationProgress<MigrationPhase>?> = mutableProgress.asStateFlow()

    /** Records what the next app start does. */
    suspend fun request(request: MigrationRequest) = store.save(PendingMigration(request))

    /**
     * Finishes an interrupted replacement of the files. Runs before the keys are checked, because it needs none, and
     * a half-replaced storage could not be judged.
     *
     * @return `false` when it failed again, so nothing may open the files
     */
    suspend fun finishInterrupted(): Boolean = withContext(ioDispatcher + NonCancellable) {
        try {
            store.pending()?.takeIf { it.step == MigrationStep.SWAPPING }?.let { swap(it) }
            true
        } catch (e: IOException) {
            diagnostics.report(e, ERROR_FAILED, CONTEXT)
            false
        }
    }

    /** Whether the next app start still has work to do; until then only that start may open the files. */
    suspend fun isPending(): Boolean = store.pending() != null

    /** The request [run] has to carry out; `null` = none. */
    suspend fun requested(): MigrationRequest? = store.pending()?.takeIf { it.step == MigrationStep.REQUESTED }?.request

    /** The finished migration whose settings are still to be changed; then [acknowledge] it. */
    suspend fun completed(): MigrationRequest? = store.pending()?.takeIf { it.step == MigrationStep.DONE }?.request

    suspend fun acknowledge() {
        // Before the keys go: they are needed to decrypt the log.
        log.convert()
        if (!state.isEncrypted()) keys.release()
        store.save(null)
    }

    /** Carries out the request. Cancelling it before the copies are complete leaves the stored data unchanged. */
    suspend fun run(): MigrationResult = withContext(ioDispatcher) {
        val pending = store.pending()?.takeIf { it.step == MigrationStep.REQUESTED }
            ?: return@withContext MigrationResult.Done
        try {
            if (pending.attempts >= MAX_ATTEMPTS) throw IOException("too many attempts")
            store.save(pending.copy(attempts = pending.attempts + 1))
            diagnostics.event(EVENT_START)
            migrate(pending)
        } catch (e: CancellationException) {
            giveUp()
            throw e
        } catch (e: IOException) {
            failed(e)
        } catch (e: SQLException) {
            failed(e)
        } catch (e: GeneralSecurityException) {
            failed(e)
        } catch (e: IllegalStateException) {
            failed(e)
        }
    }

    private suspend fun migrate(pending: PendingMigration): MigrationResult {
        copies.delete()
        val missing = copies.missingBytes()
        when {
            state.isEncrypted() == pending.request.encrypt -> store.save(pending.copy(step = MigrationStep.DONE))

            missing > 0 -> {
                giveUp()
                return MigrationResult.Failed(missing)
            }

            else -> copyAndSwap(pending)
        }
        return MigrationResult.Done
    }

    private suspend fun copyAndSwap(pending: PendingMigration) {
        val encrypt = pending.request.encrypt
        val phase = if (encrypt) MigrationPhase.ENCRYPTING else MigrationPhase.DECRYPTING
        if (encrypt) keys.generate()
        copies.create(encrypt) { percent ->
            // Copying is almost all of the work; the replacement gets the last percent.
            mutableProgress.value = OperationProgress(phase, percent.coerceAtMost(COPIED), FULL, canCancel = true)
        }
        currentCoroutineContext().ensureActive()
        withContext(NonCancellable) {
            mutableProgress.value = OperationProgress(MigrationPhase.FINISHING, COPIED, FULL, canCancel = false)
            // From here on the files belong to the new state, so a lost key is judged by it.
            val swapping = pending.copy(step = MigrationStep.SWAPPING)
            store.save(swapping, encrypted = true)
            swap(swapping)
        }
    }

    /** Can run again after an interruption at any point. */
    private suspend fun swap(pending: PendingMigration) {
        copies.replaceOriginals()
        store.save(pending.copy(step = MigrationStep.DONE), encrypted = pending.request.encrypt)
        copies.delete()
        diagnostics.event(EVENT_END)
    }

    private suspend fun failed(error: Exception): MigrationResult {
        diagnostics.report(error, ERROR_FAILED, CONTEXT)
        if (store.pending()?.step == MigrationStep.SWAPPING) return MigrationResult.Unfinished
        giveUp()
        return MigrationResult.Failed()
    }

    private suspend fun giveUp() = withContext(NonCancellable) {
        copies.delete()
        store.save(null)
        if (!state.isEncrypted()) keys.release()
    }

    internal companion object {
        const val EVENT_START = "crypto.migration.start"
        const val EVENT_END = "crypto.migration.end"
        const val ERROR_FAILED = "crypto.migration.failed"
        const val CONTEXT = "crypto.migration.run"
        const val MAX_ATTEMPTS = 3
        private const val FULL = 100L
        private const val COPIED = 99L
    }
}
