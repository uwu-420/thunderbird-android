package com.fsck.k9.activity.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.fsck.k9.ui.R
import java.util.function.Consumer
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextBodySmall
import net.thunderbird.components.ui.bolt.organism.BasicDialog
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.core.android.account.Identity
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider

internal class ReplySenderDialog(private val themeProvider: FeatureThemeProvider) {
    fun show(
        view: ComposeView,
        account: LegacyAccount,
        choices: List<Identity>,
        onSelect: Consumer<Identity>,
        onCancel: Runnable,
    ) {
        view.setContent {
            var visible by remember { mutableStateOf(true) }
            if (!visible) return@setContent

            themeProvider.WithTheme {
                BasicDialog(
                    headlineText = stringResource(R.string.choose_reply_sender),
                    supportingText = stringResource(R.string.choose_reply_sender_summary),
                    content = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            for (choice in choices) {
                                val label = if (choice in account.identities) {
                                    R.string.reply_sender_saved
                                } else {
                                    R.string.reply_sender_alias
                                }
                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable(role = Role.Button) {
                                            visible = false
                                            onSelect.accept(choice)
                                        }
                                        .padding(
                                            horizontal = BoltTheme.spacings.triple,
                                            vertical = BoltTheme.spacings.default,
                                        ),
                                ) {
                                    TextBodyLarge(text = choice.email.orEmpty())
                                    val description = choice.description ?: choice.name ?: choice.email.orEmpty()
                                    TextBodySmall(
                                        text = stringResource(label, description),
                                        color = BoltTheme.colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    },
                    buttons = {
                        ButtonText(
                            text = stringResource(com.fsck.k9.ui.base.R.string.cancel_action),
                            onClick = onCancel::run,
                        )
                    },
                    onDismissRequest = onCancel::run,
                )
            }
        }
    }
}
