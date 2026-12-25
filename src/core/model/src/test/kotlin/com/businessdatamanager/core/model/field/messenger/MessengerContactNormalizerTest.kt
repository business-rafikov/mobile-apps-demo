package com.businessdatamanager.core.model.field.messenger

import com.businessdatamanager.core.model.field.FakePhoneNumbers
import org.junit.Assert.assertEquals
import org.junit.Test

class MessengerContactNormalizerTest {
    private val normalizer = MessengerContactNormalizer(FakePhoneNumbers())

    private fun normalize(
        service: MessengerService,
        input: String,
        kindHint: ContactKind? = null,
        workspace: String? = null,
        messengerName: String? = null
    ) = normalizer.normalize(service, input, kindHint, "DE", workspace, messengerName)

    private fun valid(kind: ContactKind, identifier: String, workspace: String? = null, name: String? = null) =
        MessengerInput.Valid(MessengerContact(kind, identifier, workspace, name))

    private fun invalid(error: MessengerInputError) = MessengerInput.Invalid(error)

    private fun assertUsernames(service: MessengerService, accepted: List<String>, rejected: List<String>) {
        accepted.forEach { assertEquals(it, valid(ContactKind.USERNAME, it), normalize(service, it)) }
        rejected.forEach {
            assertEquals(
                it,
                invalid(MessengerInputError.INVALID_USERNAME),
                normalize(service, it, ContactKind.USERNAME)
            )
        }
    }

    @Test
    fun leadingPlusIsDetectedAsPhoneAndNormalized() {
        assertEquals(valid(ContactKind.PHONE, "+4930123456"), normalize(MessengerService.WHATSAPP, " +49 30 123456 "))
    }

    @Test
    fun kindHintOverridesDetection() {
        assertEquals(
            valid(ContactKind.PHONE, "+4930123456"),
            normalize(MessengerService.TELEGRAM, "030123456", ContactKind.PHONE)
        )
        assertEquals(valid(ContactKind.USERNAME, "123456"), normalize(MessengerService.LINE, "123456"))
    }

    @Test
    fun invalidPhoneIsRejected() {
        assertEquals(invalid(MessengerInputError.INVALID_PHONE), normalize(MessengerService.VIBER, "+12"))
    }

    @Test
    fun servicesWithoutPhoneRejectPhoneNumbers() {
        listOf(MessengerService.FACEBOOK, MessengerService.SNAPCHAT, MessengerService.DISCORD).forEach {
            assertEquals(invalid(MessengerInputError.PHONE_NOT_SUPPORTED), normalize(it, "+4930123456"))
        }
    }

    @Test
    fun emptyInputIsRejected() {
        assertEquals(invalid(MessengerInputError.EMPTY), normalize(MessengerService.TELEGRAM, "   "))
    }

    @Test
    fun atSignIsRemovedAndCaseInsensitiveUsernamesAreLowercased() {
        assertEquals(valid(ContactKind.USERNAME, "john_doe"), normalize(MessengerService.TELEGRAM, "@John_Doe"))
        assertEquals(valid(ContactKind.USERNAME, "John_Doe1"), normalize(MessengerService.WECHAT, "@John_Doe1"))
    }

    @Test
    fun whatsappUsernames() = assertUsernames(
        MessengerService.WHATSAPP,
        accepted = listOf("abc", "a".repeat(35), "john.doe_1"),
        rejected = listOf("ab", "a".repeat(36), "1abc", "john..doe", "john.", "www.john", "shop.com", "shop.in")
    )

    @Test
    fun telegramUsernames() = assertUsernames(
        MessengerService.TELEGRAM,
        accepted = listOf("abcd", "a".repeat(32), "a_12"),
        rejected = listOf("abc", "a".repeat(33), "1abcd", "ab.cd")
    )

    @Test
    fun wechatIds() = assertUsernames(
        MessengerService.WECHAT,
        accepted = listOf("abcdef", "_abcde", "A".repeat(20), "ab-c_d1"),
        rejected = listOf("abcde", "a".repeat(21), "1abcde", "-abcde", "ab.cdef")
    )

    @Test
    fun facebookUsernamesAndProfileIds() = assertUsernames(
        MessengerService.FACEBOOK,
        accepted = listOf("abcde", "john.doe", "a".repeat(50), "100012345678901"),
        rejected = listOf("abcd", ".johnd", "johnd.", "a".repeat(51), "12.34", "john_doe")
    )

    @Test
    fun snapchatUsernames() = assertUsernames(
        MessengerService.SNAPCHAT,
        accepted = listOf("abc", "a".repeat(15), "john.d-o_e"),
        rejected = listOf("ab", "a".repeat(16), "1abc", "abc_", "abc-")
    )

    @Test
    fun zaloUsernames() = assertUsernames(
        MessengerService.ZALO,
        accepted = listOf("abcdef", "a".repeat(20), "john.doe_1"),
        rejected = listOf("abcde", "a".repeat(21), "john doe", "jöhndoe")
    )

    @Test
    fun lineIds() = assertUsernames(
        MessengerService.LINE,
        accepted = listOf("a", "a".repeat(64), "john.doe-1_x"),
        rejected = listOf("a".repeat(65), "john doe", "john@doe")
    )

    @Test
    fun kakaoTalkIds() = assertUsernames(
        MessengerService.KAKAOTALK,
        accepted = listOf("abcd", "a".repeat(20), "kim.lee-1_x"),
        rejected = listOf("abc", "a".repeat(21), "kim lee")
    )

    @Test
    fun viberUsernames() = assertUsernames(
        MessengerService.VIBER,
        accepted = listOf("a", "a".repeat(64), "John.Doe!"),
        rejected = listOf("a".repeat(65), "john doe")
    )

    @Test
    fun discordUsernames() = assertUsernames(
        MessengerService.DISCORD,
        accepted = listOf("ab", "a".repeat(32), "john.doe_1"),
        rejected = listOf("a", "a".repeat(33), "john..doe", "mydiscordname", "everyone", "here", "john#1")
    )

    @Test
    fun profileLinksAreExtracted() {
        assertEquals(
            valid(ContactKind.PHONE, "+4930123456"),
            normalize(MessengerService.WHATSAPP, "https://wa.me/4930123456")
        )
        assertEquals(valid(ContactKind.USERNAME, "john_doe"), normalize(MessengerService.TELEGRAM, "t.me/John_Doe"))
        assertEquals(
            valid(ContactKind.USERNAME, "john.doe"),
            normalize(MessengerService.FACEBOOK, "https://m.me/john.doe")
        )
        assertEquals(
            valid(ContactKind.USERNAME, "johndoe"),
            normalize(MessengerService.SNAPCHAT, "https://www.snapchat.com/add/johndoe")
        )
        assertEquals(
            valid(ContactKind.USERNAME, "john.doe"),
            normalize(MessengerService.LINE, "line.me/ti/p/~john.doe")
        )
    }

    @Test
    fun linksOfOtherServicesOrUnknownFormsAreRejected() {
        assertEquals(invalid(MessengerInputError.INVALID_LINK), normalize(MessengerService.WHATSAPP, "t.me/johndoe"))
        assertEquals(invalid(MessengerInputError.INVALID_LINK), normalize(MessengerService.DISCORD, "https://x.com/a"))
    }

    @Test
    fun slackNeedsWorkspaceAndMemberId() {
        assertEquals(
            valid(ContactKind.USERNAME, "U012AB345CD", workspace = "acme"),
            normalize(MessengerService.SLACK, "U012AB345CD", workspace = " Acme ")
        )
        assertEquals(
            valid(ContactKind.USERNAME, "W1H63D8SZ", workspace = "acme-co"),
            normalize(MessengerService.SLACK, "https://acme-co.slack.com/team/W1H63D8SZ")
        )
        assertEquals(
            invalid(MessengerInputError.INVALID_WORKSPACE),
            normalize(MessengerService.SLACK, "U012AB345CD", workspace = "")
        )
        assertEquals(
            invalid(MessengerInputError.INVALID_USERNAME),
            normalize(MessengerService.SLACK, "johndoe", workspace = "acme")
        )
    }

    @Test
    fun generalNeedsMessengerName() {
        assertEquals(
            valid(ContactKind.USERNAME, "john#42", name = "Signal"),
            normalize(MessengerService.GENERAL, "john#42", messengerName = " Signal ")
        )
        assertEquals(
            valid(ContactKind.PHONE, "+4930123456", name = "Signal"),
            normalize(MessengerService.GENERAL, "+4930123456", messengerName = "Signal")
        )
        assertEquals(
            invalid(MessengerInputError.INVALID_MESSENGER_NAME),
            normalize(MessengerService.GENERAL, "john", messengerName = "x".repeat(51))
        )
        assertEquals(
            invalid(MessengerInputError.INVALID_USERNAME),
            normalize(MessengerService.GENERAL, "line1\nline2", ContactKind.USERNAME, messengerName = "Signal")
        )
    }
}
