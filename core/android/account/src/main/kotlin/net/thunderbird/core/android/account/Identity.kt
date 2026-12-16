package net.thunderbird.core.android.account

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import net.thunderbird.core.common.mail.toEmailAddressOrNull

@Parcelize
data class Identity(
    val description: String? = null,
    val name: String? = null,
    val email: String? = null,
    val signature: String? = null,
    val signatureUse: Boolean = false,
    val signatureIsHtml: Boolean = false,
    val replyTo: String? = null,
    val catchAllDomain: String? = null,
) : Parcelable {

    // An address change must never enable catch-all replies on the new domain.
    val isCatchAll: Boolean
        get() = catchAllDomain != null && catchAllDomain == email?.toEmailAddressOrNull()?.domain?.normalized

    val isHtmlSignaturePresent get() = signatureIsHtml && signatureUse && !signature.isNullOrEmpty()

    // TODO remove when callers are converted to Kotlin
    fun withName(name: String?) = copy(name = name)
    fun withSignature(signature: String?) = copy(signature = signature)
    fun withSignatureUse(signatureUse: Boolean) = copy(signatureUse = signatureUse)
    fun withSignatureIsHtml(signatureIsHtml: Boolean) = copy(signatureIsHtml = signatureIsHtml)
    fun withEmail(email: String?) = copy(email = email)
}
