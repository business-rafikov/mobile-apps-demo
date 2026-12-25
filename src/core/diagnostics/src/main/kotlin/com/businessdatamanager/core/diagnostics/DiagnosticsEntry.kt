package com.businessdatamanager.core.diagnostics

import java.time.Instant

enum class EntryKind {
    CRASH,
    ERROR,
    EVENT
}

/**
 * One log entry. Every field is on the allow-list in claude/main/robustness.md; there is deliberately no message field.
 */
data class DiagnosticsEntry(
    val timestamp: Instant,
    val kind: EntryKind,
    val code: String,
    val contextTag: String,
    val environment: DiagnosticsEnvironment,
    /** Exception class names (outermost first, then causes) followed by their stack frames. */
    val exceptionClasses: List<String>,
    val stackFrames: List<String>
) {
    companion object {
        private val IDENTIFIER = Regex("[a-z0-9_]+(\\.[a-z0-9_]+)*")
        private const val MAX_IDENTIFIER_LENGTH = 64
        private const val MAX_CAUSES = 5
        private const val MAX_FRAMES_PER_THROWABLE = 40
        const val INVALID_IDENTIFIER = "invalid"
        const val NONE = "-"

        fun create(
            timestamp: Instant,
            kind: EntryKind,
            code: String,
            contextTag: String,
            environment: DiagnosticsEnvironment,
            error: Throwable?
        ): DiagnosticsEntry {
            val chain = generateSequence(error) { it.cause }.take(MAX_CAUSES).toList()
            return DiagnosticsEntry(
                timestamp = timestamp,
                kind = kind,
                code = sanitizeIdentifier(code),
                contextTag = if (contextTag == NONE) NONE else sanitizeIdentifier(contextTag),
                environment = environment,
                exceptionClasses = chain.map { it.javaClass.name },
                // Only class, method, file and line: never Throwable.toString(), which includes the message.
                stackFrames = chain.flatMapIndexed { index, throwable ->
                    throwable.stackTrace.take(MAX_FRAMES_PER_THROWABLE).map { frame ->
                        "$index ${frame.className}.${frame.methodName}(${frame.fileName ?: "?"}:${frame.lineNumber})"
                    }
                }
            )
        }

        internal fun sanitizeIdentifier(value: String): String =
            if (value.length <= MAX_IDENTIFIER_LENGTH && IDENTIFIER.matches(value)) value else INVALID_IDENTIFIER
    }
}
