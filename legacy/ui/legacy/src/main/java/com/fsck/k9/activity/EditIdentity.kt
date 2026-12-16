package com.fsck.k9.activity

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.core.content.IntentCompat
import androidx.core.os.BundleCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.fsck.k9.EmailAddressValidator
import com.fsck.k9.activity.account.identity.LegacyIdentitySignatureWebViewConfigurator
import com.fsck.k9.ui.R
import com.fsck.k9.ui.base.BaseActivity
import com.google.android.material.checkbox.MaterialCheckBox
import net.thunderbird.components.ui.bolt.atom.text.TextBodySmall
import net.thunderbird.components.ui.bolt.molecule.input.CheckboxInput
import net.thunderbird.core.android.account.Identity
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.common.mail.toEmailAddressOrNull
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider
import net.thunderbird.feature.account.AccountIdFactory
import org.koin.android.ext.android.inject

class EditIdentity : BaseActivity() {
    private val emailAddressValidator: EmailAddressValidator by inject()
    private val legacyIdentitySignatureWebViewConfigurator: LegacyIdentitySignatureWebViewConfigurator by inject()

    private val accountManager: LegacyAccountManager by inject()
    private val themeProvider: FeatureThemeProvider by inject()
    private var domain by mutableStateOf<String?>(null)
    private var catchAllDomain by mutableStateOf<String?>(null)
    private var replyToAddress by mutableStateOf<String?>(null)

    private lateinit var account: LegacyAccount
    private lateinit var identity: Identity

    private lateinit var description: EditText
    private lateinit var name: EditText
    private lateinit var email: EditText
    private lateinit var replyTo: EditText
    private lateinit var signatureUse: MaterialCheckBox
    private lateinit var signature: EditText
    private lateinit var signatureIsHtml: MaterialCheckBox
    private lateinit var signatureLayout: View

    private var identityIndex: Int = 0
    private var isSaveActionEnabled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setLayout(R.layout.edit_identity)
        setTitle(R.string.edit_identity_title)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)

        identityIndex = intent.getIntExtra(EXTRA_IDENTITY_INDEX, -1)
        val accountUuid = intent.getStringExtra(EXTRA_ACCOUNT) ?: error("Missing account UUID")
        account = accountManager.findById(AccountIdFactory.of(accountUuid))
            ?: error("Couldn't find account")

        identity = when {
            savedInstanceState != null -> {
                BundleCompat.getParcelable(savedInstanceState, EXTRA_IDENTITY, Identity::class.java)
                    ?: error("Missing state")
            }

            identityIndex != -1 -> {
                IntentCompat.getParcelableExtra(intent, EXTRA_IDENTITY, Identity::class.java)
                    ?: error("Missing argument")
            }

            else -> Identity()
        }

        description = findViewById(R.id.description)
        name = findViewById(R.id.name)
        email = findViewById(R.id.email)
        replyTo = findViewById(R.id.reply_to)
        signatureUse = findViewById(R.id.signature_use)
        signature = findViewById(R.id.signature)
        signatureIsHtml = findViewById(R.id.signature_is_html)
        signatureLayout = findViewById(R.id.signature_layout)
        legacyIdentitySignatureWebViewConfigurator.configureWebView(
            scope = lifecycleScope,
            lifecycle = lifecycle,
            webview = findViewById(R.id.signature_html_preview),
            signatureEditText = signature,
        )

        description.setText(identity.description)
        name.setText(identity.name)
        email.setText(identity.email)
        replyTo.setText(identity.replyTo)

        signatureUse.isChecked = identity.signatureUse
        signatureUse.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                signatureLayout.isVisible = true
                signature.setText(identity.signature)
            } else {
                signatureLayout.isVisible = false
            }
        }

        if (signatureUse.isChecked) {
            signature.setText(identity.signature)
        } else {
            signatureLayout.isVisible = false
        }

        signatureIsHtml.isChecked = identity.signatureIsHtml

        catchAllDomain = identity.catchAllDomain
        replyToAddress = identity.replyTo
        setupCatchAllReplies()
        setTextChangedListeners()
        validateFields()
    }

    private fun setupCatchAllReplies() {
        findViewById<ComposeView>(R.id.catch_all_replies).setContent {
            themeProvider.WithTheme {
                val currentDomain = domain ?: return@WithTheme
                Column {
                    CheckboxInput(
                        text = stringResource(R.string.edit_identity_catch_all),
                        checked = catchAllDomain == currentDomain,
                        onCheckedChange = { enabled -> catchAllDomain = currentDomain.takeIf { enabled } },
                        contentPadding = PaddingValues(),
                    )
                    TextBodySmall(text = stringResource(R.string.edit_identity_catch_all_summary, currentDomain))
                    replyToAddress?.let { address ->
                        TextBodySmall(text = stringResource(R.string.edit_identity_catch_all_reply_to, address))
                    }
                }
            }
        }
    }

    private fun setTextChangedListeners() {
        email.doAfterTextChanged { validateFields() }
        replyTo.doAfterTextChanged { validateFields() }
    }

    private fun validateFields() {
        val valid = isValidEmailAddress(email) && isValidEmailAddressOrEmpty(replyTo)
        domain = email.text.toString().trim().toEmailAddressOrNull()?.domain?.normalized
        val newReplyTo = replyTo.text.toString().trim().takeUnless { it.isBlank() }
        if (domain != catchAllDomain || newReplyTo != replyToAddress) {
            catchAllDomain = null
        }
        replyToAddress = newReplyTo

        isSaveActionEnabled = valid
        invalidateOptionsMenu()
    }

    private fun isValidEmailAddress(textView: EditText): Boolean {
        return emailAddressValidator.isValidAddressOnly(textView.text.trim())
    }

    private fun isValidEmailAddressOrEmpty(textView: EditText): Boolean {
        return textView.text.isBlank() || isValidEmailAddress(textView)
    }

    private fun saveIdentity() {
        identity = identity.copy(
            description = description.text.toString().takeUnless { it.isBlank() },
            email = email.text.toString().trim(),
            name = name.text.toString().takeUnless { it.isBlank() },
            signatureUse = signatureUse.isChecked,
            signature = signature.text.toString(),
            signatureIsHtml = signatureIsHtml.isChecked,
            replyTo = replyToAddress,
            catchAllDomain = catchAllDomain,
        )

        val editedIdentity = identity
        accountManager.updateSync(account.id) { latestAccount ->
            val identities = latestAccount.identities.toMutableList()
            if (identityIndex == -1) {
                identities.add(editedIdentity)
            } else {
                identities[identityIndex] = editedIdentity
            }
            latestAccount.copy(identities = identities)
        }

        finish()
    }

    public override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putParcelable(
            EXTRA_IDENTITY,
            identity.copy(email = email.text.toString(), replyTo = replyToAddress, catchAllDomain = catchAllDomain),
        )
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.edit_identity_menu, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.edit_identity_save).isEnabled = isSaveActionEnabled
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        } else if (item.itemId == R.id.edit_identity_save) {
            saveIdentity()
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    companion object {
        const val EXTRA_IDENTITY = "com.fsck.k9.EditIdentity_identity"
        const val EXTRA_IDENTITY_INDEX = "com.fsck.k9.EditIdentity_identity_index"
        const val EXTRA_ACCOUNT = "com.fsck.k9.EditIdentity_account"
    }
}
