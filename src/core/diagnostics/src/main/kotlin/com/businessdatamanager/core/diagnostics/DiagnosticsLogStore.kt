package com.businessdatamanager.core.diagnostics

import java.io.File
import java.io.FileOutputStream
import java.security.GeneralSecurityException
import java.time.Clock
import java.time.Duration

/**
 * Ring buffer of encoded entries: entries older than [maxAge] are dropped and the oldest entries are removed while they
 * exceed [maxBytes]. Writes are atomic (temp file, sync, rename; claude/main/robustness.md). Thread-safe; callers
 * choose the thread (blocking I/O).
 *
 * The entries are in one file, plain or encrypted as the [LogProtection] of each call says; a file of the other kind
 * is converted by the next call. While the log should be encrypted but cannot be, new entries wait in a small plain
 * file.
 */
class DiagnosticsLogStore(
    private val directory: File,
    private val clock: Clock,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
    private val maxAge: Duration = DEFAULT_MAX_AGE
) {
    private val plain get() = directory.resolve("diagnostics.log")
    private val encrypted get() = directory.resolve("diagnostics.enc")
    private val waiting get() = directory.resolve("waiting.log")

    @Synchronized
    fun append(entry: DiagnosticsEntry, protection: LogProtection) =
        store(DiagnosticsEntryCodec.encode(entry), protection)

    /** Brings the stored log in line with the [protection]. */
    @Synchronized
    fun convert(protection: LogProtection) {
        val stale = if (protection.encrypted == true) plain else encrypted
        if (waiting.exists() || stale.exists()) store(line = null, protection)
    }

    /** Oldest first; without the encrypted ones while the keys cannot be used. */
    @Synchronized
    fun entries(protection: LogProtection): List<DiagnosticsEntry> =
        trim(allLines(protection.cipher), maxBytes).mapNotNull(DiagnosticsEntryCodec::decode)

    @Synchronized
    fun clear() = listOf(plain, encrypted, waiting).forEach { it.delete() }

    private fun store(line: String?, protection: LogProtection) {
        val cipher = protection.cipher
        when {
            protection.encrypted == false -> {
                val isStored = write(plain, trim(allLines(cipher) + listOfNotNull(line), maxBytes).toBytes())
                if (isStored) {
                    waiting.delete()
                    if (cipher != null) encrypted.delete()
                }
            }

            protection.encrypted == true && cipher != null -> {
                val lines = trim(allLines(cipher) + listOfNotNull(line), maxBytes)
                if (write(encrypted, cipher.encrypt(lines.toBytes()))) {
                    waiting.delete()
                    plain.delete()
                }
            }

            line != null -> write(waiting, trim(waiting.lines() + line, minOf(maxBytes, MAX_WAITING_BYTES)).toBytes())
        }
    }

    /** An interrupted conversion can leave an entry in two files. */
    private fun allLines(cipher: LogCipher?): List<String> =
        (encryptedLines(cipher) + plain.lines() + waiting.lines()).distinct()

    /** A log that cannot be read is replaced by the next entry. */
    private fun encryptedLines(cipher: LogCipher?): List<String> {
        if (cipher == null || !encrypted.isFile) return emptyList()
        return try {
            cipher.decrypt(encrypted.readBytes()).decodeToString().lines()
        } catch (_: GeneralSecurityException) {
            emptyList()
        }
    }

    private fun File.lines(): List<String> = if (isFile) readLines(Charsets.UTF_8) else emptyList()

    private fun trim(lines: List<String>, limit: Long): List<String> {
        val oldest = clock.instant().minus(maxAge)
        val recent = lines.filter { line -> DiagnosticsEntryCodec.timestampOf(line)?.isAfter(oldest) == true }
        var size = recent.sumOf { it.toByteArray(Charsets.UTF_8).size + 1L }
        var start = 0
        while (size > limit && start < recent.size) {
            size -= recent[start].toByteArray(Charsets.UTF_8).size + 1L
            start++
        }
        return recent.subList(start, recent.size)
    }

    private fun List<String>.toBytes(): ByteArray = joinToString("") { "$it\n" }.toByteArray(Charsets.UTF_8)

    private fun write(target: File, content: ByteArray): Boolean {
        directory.mkdirs()
        val temp = directory.resolve("${target.name}.tmp")
        FileOutputStream(temp).use { out ->
            out.write(content)
            out.fd.sync()
        }
        return temp.renameTo(target).also { if (!it) temp.delete() }
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 512L * 1024
        val DEFAULT_MAX_AGE: Duration = Duration.ofDays(30)
        internal const val MAX_WAITING_BYTES = 64L * 1024
    }
}
