package com.businessdatamanager.core.diagnostics

import java.io.IOException
import java.security.GeneralSecurityException
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Writes entries to the [store] off the calling thread; crashes are written synchronously before the process dies. */
class LocalDiagnostics(
    private val store: DiagnosticsLogStore,
    private val environment: DiagnosticsEnvironmentProvider,
    private val protection: LogProtectionProvider,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher
) : Diagnostics,
    DiagnosticsLog {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    /** Keeps the order: an entry never overtakes a conversion that knows a newer protection. */
    private val mutex = Mutex()

    /** What a crash can still use, because it cannot wait for the current one. */
    @Volatile
    private var lastProtection = LogProtection.UNKNOWN

    override fun report(error: Throwable, code: String, contextTag: String) =
        append(EntryKind.ERROR, code, contextTag, error)

    override fun event(code: String) = append(EntryKind.EVENT, code, DiagnosticsEntry.NONE, error = null)

    /** Records uncaught exceptions, then hands them to the previous handler (which ends the process as usual). */
    fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // The log must never hide the original crash.
            runCatching {
                val known = lastProtection
                store.append(
                    entry(EntryKind.CRASH, CRASH_CODE, DiagnosticsEntry.NONE, error, clock.instant(), known),
                    known
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    override suspend fun entries(): List<DiagnosticsEntry> = stored { store.entries(it) }

    override suspend fun clear() = stored { store.clear() }

    override suspend fun convert() = stored {
        try {
            store.convert(it)
        } catch (_: IOException) {
            // The next entry tries again.
        } catch (_: GeneralSecurityException) {
            // The same.
        }
    }

    private fun append(kind: EntryKind, code: String, contextTag: String, error: Throwable?) {
        val now = clock.instant()
        scope.launch {
            try {
                stored { append(entry(kind, code, contextTag, error, now, it), it) }
            } catch (_: IOException) {
                // Mostly a full storage: the entry is lost, but reporting an error must never end the app.
            }
        }
    }

    private fun append(entry: DiagnosticsEntry, protection: LogProtection) = try {
        store.append(entry, protection)
    } catch (_: GeneralSecurityException) {
        // The keys fail although they were loaded: the entry waits for better ones.
        store.append(entry, protection.copy(cipher = null))
    }

    private suspend fun <T> stored(block: (LogProtection) -> T): T = withContext(ioDispatcher) {
        mutex.withLock {
            val current = protection.current()
            lastProtection = current
            block(current)
        }
    }

    @Suppress("LongParameterList") // The fields of one entry.
    private fun entry(
        kind: EntryKind,
        code: String,
        contextTag: String,
        error: Throwable?,
        at: Instant,
        protection: LogProtection
    ) = DiagnosticsEntry.create(
        timestamp = at,
        kind = kind,
        code = code,
        contextTag = contextTag,
        environment = environment.current().copy(storageEncrypted = protection.encrypted == true),
        error = error
    )

    private companion object {
        const val CRASH_CODE = "app.crash"
    }
}
