package net.thunderbird.core.android.account

import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Message.RecipientType
import net.thunderbird.core.common.mail.toEmailAddressOrNull

/**
 * A missing automatic match requires an explicit sender choice. Temporary identities are only
 * valid for the current reply and must never be written back to the account.
 */
class ReplyIdentitySelection private constructor(
    val automatic: Identity?,
    val choices: List<Identity> = emptyList(),
) {
    companion object {
        private val deliveryHeaders = mapOf(
            "X-Original-To" to RecipientType.X_ORIGINAL_TO,
            "Delivered-To" to RecipientType.DELIVERED_TO,
            "X-Envelope-To" to RecipientType.X_ENVELOPE_TO,
        )
        private val recipientHeaders = listOf("To", "Cc") + deliveryHeaders.keys

        @JvmStatic
        fun forReply(account: LegacyAccount, message: Message): ReplyIdentitySelection {
            val visible = message.getRecipients(RecipientType.TO) + message.getRecipients(RecipientType.CC)
            val exact = visible.firstNotNullOfOrNull(account::findIdentity)
            val aliases = visible.distinctBy { it.address }
                .filter { account.findIdentity(it) == null }
                .flatMap { address -> account.aliasesFor(address) }
                .distinct()

            // The MIME parser reads only the first occurrence of each recipient header.
            val automatic = when {
                recipientHeaders.any { message.getHeader(it).size > 1 } -> null
                aliases.isEmpty() -> exact
                exact != null -> null
                else -> aliases.singleOrNull()?.takeUnless { message.hasConflictingDelivery(it) }
            }

            return if (automatic != null) {
                ReplyIdentitySelection(automatic)
            } else {
                ReplyIdentitySelection(null, (listOfNotNull(exact) + aliases + account.identities).distinct())
            }
        }

        // Delivery headers can reveal a hidden mailbox. Only use them to rule out automatic selection.
        private fun Message.hasConflictingDelivery(alias: Identity): Boolean = deliveryHeaders.any { (header, type) ->
            getHeader(header).isNotEmpty() &&
                !getRecipients(type).singleOrNull()?.address.equals(alias.email, ignoreCase = true)
        }

        @JvmStatic
        fun forDraft(account: LegacyAccount, message: Message): ReplyIdentitySelection {
            // A missing From must not fall back to Sender or the first of several mailboxes.
            val sender = message.getHeader("From").singleOrNull()?.let { Address.parse(it).singleOrNull() }
            val exact = sender?.let(account::findIdentity)
            if (exact != null) return ReplyIdentitySelection(exact)

            val aliases = sender?.let { account.aliasesFor(it) }.orEmpty()
            return ReplyIdentitySelection(aliases.singleOrNull(), aliases + account.identities)
        }

        private fun LegacyAccount.aliasesFor(address: Address): List<Identity> {
            val mailbox = address.address.toEmailAddressOrNull()
                ?.takeIf { it.warnings.isEmpty() } ?: return emptyList()

            return identities.filter { it.isCatchAll && it.catchAllDomain == mailbox.domain.normalized }
                .map { it.copy(email = mailbox.normalizedAddress, description = it.description ?: it.name ?: it.email) }
        }
    }
}
