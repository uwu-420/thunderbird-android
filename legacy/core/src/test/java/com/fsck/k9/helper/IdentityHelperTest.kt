package com.fsck.k9.helper

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.prop
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Message.RecipientType
import com.fsck.k9.mail.internet.AddressHeaderBuilder
import com.fsck.k9.mail.internet.MimeMessage
import net.thunderbird.core.android.account.Identity
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.ReplyIdentitySelection
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.feature.account.AccountIdFactory
import org.junit.Test

class IdentityHelperTest : RobolectricTest() {
    private val account = createDummyAccount()

    @Test
    fun getRecipientIdentityFromMessage_prefersToOverCc() {
        val message = messageWithRecipients(
            RecipientType.TO to IDENTITY_1_ADDRESS,
            RecipientType.CC to IDENTITY_2_ADDRESS,
            RecipientType.X_ORIGINAL_TO to IDENTITY_3_ADDRESS,
            RecipientType.DELIVERED_TO to IDENTITY_4_ADDRESS,
            RecipientType.X_ENVELOPE_TO to IDENTITY_5_ADDRESS,
        )

        val identity = IdentityHelper.getRecipientIdentityFromMessage(account, message)

        assertThat(identity.email).isEqualTo(IDENTITY_1_ADDRESS)
    }

    @Test
    fun getRecipientIdentityFromMessage_prefersCcOverXOriginalTo() {
        val message = messageWithRecipients(
            RecipientType.TO to "unrelated1@example.org",
            RecipientType.CC to IDENTITY_2_ADDRESS,
            RecipientType.X_ORIGINAL_TO to IDENTITY_3_ADDRESS,
            RecipientType.DELIVERED_TO to IDENTITY_4_ADDRESS,
            RecipientType.X_ENVELOPE_TO to IDENTITY_5_ADDRESS,
        )

        val identity = IdentityHelper.getRecipientIdentityFromMessage(account, message)

        assertThat(identity.email).isEqualTo(IDENTITY_2_ADDRESS)
    }

    @Test
    fun getRecipientIdentityFromMessage_prefersXOriginalToOverDeliveredTo() {
        val message = messageWithRecipients(
            RecipientType.TO to "unrelated1@example.org",
            RecipientType.CC to "unrelated2@example.org",
            RecipientType.X_ORIGINAL_TO to IDENTITY_3_ADDRESS,
            RecipientType.DELIVERED_TO to IDENTITY_4_ADDRESS,
            RecipientType.X_ENVELOPE_TO to IDENTITY_5_ADDRESS,
        )

        val identity = IdentityHelper.getRecipientIdentityFromMessage(account, message)

        assertThat(identity.email).isEqualTo(IDENTITY_3_ADDRESS)
    }

    @Test
    fun getRecipientIdentityFromMessage_prefersDeliveredToOverXEnvelopeTo() {
        val message = messageWithRecipients(
            RecipientType.TO to "unrelated1@example.org",
            RecipientType.CC to "unrelated2@example.org",
            RecipientType.X_ORIGINAL_TO to "unrelated3@example.org",
            RecipientType.DELIVERED_TO to IDENTITY_4_ADDRESS,
            RecipientType.X_ENVELOPE_TO to IDENTITY_5_ADDRESS,
        )

        val identity = IdentityHelper.getRecipientIdentityFromMessage(account, message)

        assertThat(identity.email).isEqualTo(IDENTITY_4_ADDRESS)
    }

    @Test
    fun getRecipientIdentityFromMessage_usesXEnvelopeToWhenPresent() {
        val message = messageWithRecipients(
            RecipientType.TO to "unrelated1@example.org",
            RecipientType.CC to "unrelated2@example.org",
            RecipientType.X_ORIGINAL_TO to "unrelated3@example.org",
            RecipientType.DELIVERED_TO to "unrelated4@example.org",
            RecipientType.X_ENVELOPE_TO to IDENTITY_5_ADDRESS,
        )

        val identity = IdentityHelper.getRecipientIdentityFromMessage(account, message)

        assertThat(identity.email).isEqualTo(IDENTITY_5_ADDRESS)
    }

    @Test
    fun getRecipientIdentityFromMessage_withoutAnyIdentityAddresses_returnsFirstIdentity() {
        val message = messageWithRecipients(
            RecipientType.TO to "unrelated1@example.org",
            RecipientType.CC to "unrelated2@example.org",
            RecipientType.X_ORIGINAL_TO to "unrelated3@example.org",
            RecipientType.DELIVERED_TO to "unrelated4@example.org",
            RecipientType.X_ENVELOPE_TO to "unrelated5@example.org",
        )

        val identity = IdentityHelper.getRecipientIdentityFromMessage(account, message)

        assertThat(identity.email).isEqualTo(DEFAULT_ADDRESS)
    }

    @Test
    fun getRecipientIdentityFromMessage_withNoApplicableHeaders_returnsFirstIdentity() {
        val emptyMessage = MimeMessage()

        val identity = IdentityHelper.getRecipientIdentityFromMessage(account, emptyMessage)

        assertThat(identity.email).isEqualTo(DEFAULT_ADDRESS)
    }

    @Test
    fun getSenderIdentityFromMessage_withKnownSender_returnsMatchingIdentity() {
        val message = messageWithSender(IDENTITY_1_ADDRESS)

        val identity = IdentityHelper.getSenderIdentityFromMessage(account, message)

        assertThat(identity).isNotNull().prop(Identity::email).isEqualTo(IDENTITY_1_ADDRESS)
    }

    @Test
    fun getSenderIdentityFromMessage_withUnknownSender_returnsNull() {
        val message = messageWithSender("unrelated@example.org")

        val identity = IdentityHelper.getSenderIdentityFromMessage(account, message)

        assertThat(identity).isNull()
    }

    @Test
    fun getSenderIdentityFromMessage_withoutFromHeader_returnsNull() {
        val emptyMessage = MimeMessage()

        val identity = IdentityHelper.getSenderIdentityFromMessage(account, emptyMessage)

        assertThat(identity).isNull()
    }

    @Test
    fun `reply all uses the alias but never the incoming name or the alias as another recipient`() {
        // Arrange
        val source = Identity(
            description = "Personal",
            name = "Sam",
            email = "inbox@example.com",
            catchAllDomain = "example.com",
        )
        val account = account.copy(identities = listOf(source))
        val message = MimeMessage().apply {
            addHeader("From", "sender@example.org")
            addHeader("To", "Untrusted <shop@EXAMPLE.com>, other@example.org")
        }
        val testSubject = ReplyToParser(TestLogger())

        // Act
        val sender = ReplyIdentitySelection.forReply(account, message).automatic
        val recipients = testSubject.getRecipientsToReplyAllTo(message, account, sender)

        // Assert
        assertThat(sender).isEqualTo(source.copy(email = "shop@example.com"))
        assertThat(recipients.to.map { it.address }).containsExactly("sender@example.org", "other@example.org")
    }

    @Test
    fun `a saved inbox in delivery headers must not silently replace a visible alias`() {
        // Arrange
        val inbox = Identity(email = DEFAULT_ADDRESS, catchAllDomain = "example.org")
        val message = messageWithRecipients(
            RecipientType.TO to "shop@example.org",
            RecipientType.DELIVERED_TO to DEFAULT_ADDRESS,
        )

        // Act
        val result = ReplyIdentitySelection.forReply(account.copy(identities = listOf(inbox)), message)

        // Assert
        assertThat(result.automatic).isNull()
        assertThat(result.choices.map { it.email }).containsExactly("shop@example.org", DEFAULT_ADDRESS)
    }

    @Test
    fun `only the opted in domain can supply a temporary sender`() {
        // Arrange
        val inbox = Identity(email = DEFAULT_ADDRESS, catchAllDomain = "example.org")
        val message = messageWithRecipients(
            RecipientType.TO to "shop@example.org.invalid",
            RecipientType.CC to "shop@sub.example.org",
            RecipientType.X_ORIGINAL_TO to "hidden@example.org",
        )

        // Act
        val result = ReplyIdentitySelection.forReply(account.copy(identities = listOf(inbox)), message)

        // Assert
        assertThat(result.automatic).isNull()
        assertThat(result.choices).containsExactly(inbox)
    }

    private fun createDummyAccount(): LegacyAccount = FakeLegacyAccount.ACCOUNT.copy(
        id = AccountIdFactory.create(),
        identities = listOf(
            newIdentity("Default", DEFAULT_ADDRESS),
            newIdentity("Identity 1", IDENTITY_1_ADDRESS),
            newIdentity("Identity 2", IDENTITY_2_ADDRESS),
            newIdentity("Identity 3", IDENTITY_3_ADDRESS),
            newIdentity("Identity 4", IDENTITY_4_ADDRESS),
            newIdentity("Identity 5", IDENTITY_5_ADDRESS),
        ),
    )

    private fun newIdentity(name: String, email: String) = Identity(
        name = name,
        email = email,
    )

    private fun messageWithRecipients(vararg recipients: Pair<RecipientType, String>): Message {
        return MimeMessage().apply {
            for ((recipientType, email) in recipients) {
                val headerName = recipientType.toHeaderName()
                addHeader(headerName, AddressHeaderBuilder.createHeaderValue(arrayOf(Address(email))))
            }
        }
    }

    private fun messageWithSender(email: String): Message {
        return MimeMessage().apply {
            setFrom(Address(email))
        }
    }

    private fun RecipientType.toHeaderName() = when (this) {
        RecipientType.TO -> "To"
        RecipientType.CC -> "Cc"
        RecipientType.BCC -> "Bcc"
        RecipientType.X_ORIGINAL_TO -> "X-Original-To"
        RecipientType.DELIVERED_TO -> "Delivered-To"
        RecipientType.X_ENVELOPE_TO -> "X-Envelope-To"
    }

    companion object {
        const val DEFAULT_ADDRESS = "default@example.org"
        const val IDENTITY_1_ADDRESS = "identity1@example.org"
        const val IDENTITY_2_ADDRESS = "identity2@example.org"
        const val IDENTITY_3_ADDRESS = "identity3@example.org"
        const val IDENTITY_4_ADDRESS = "identity4@example.org"
        const val IDENTITY_5_ADDRESS = "identity5@example.org"
    }
}
