package com.businessdatamanager.feature.export

import java.security.SecureRandom

internal enum class PasswordStrength { WEAK, MEDIUM, STRONG }

/** The password of an encrypted export (`claude/features/export.md`, *Export and sharing encryption*). */
internal object ExportPassword {
    const val MIN_LENGTH = 8
    private const val GENERATED_LENGTH = 16
    private const val LONG = 12
    private const val VERY_LONG = 16

    /** Letters and digits without those that are easily confused when read aloud or typed (0 O o, 1 I l). */
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"

    fun generate(random: SecureRandom = SecureRandom()): String =
        String(CharArray(GENERATED_LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] })

    /** By length and kinds of characters; repeated characters do not count. */
    fun strength(password: String): PasswordStrength {
        val kinds = listOf<(Char) -> Boolean>(
            { it.isUpperCase() },
            { it.isLowerCase() },
            { it.isDigit() },
            { !it.isLetterOrDigit() }
        ).count(password::any)
        val length = minOf(password.length, password.toSet().size * 2)
        return when {
            length >= VERY_LONG || (length >= LONG && kinds > 2) -> PasswordStrength.STRONG
            length >= LONG || (length >= MIN_LENGTH && kinds > 2) -> PasswordStrength.MEDIUM
            else -> PasswordStrength.WEAK
        }
    }
}
