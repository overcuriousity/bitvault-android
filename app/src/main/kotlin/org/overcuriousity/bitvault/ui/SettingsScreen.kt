package org.overcuriousity.bitvault.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.overcuriousity.bitvault.Check
import org.overcuriousity.bitvault.R
import org.overcuriousity.bitvault.SettingsViewModel

/**
 * Instance address, uploader password, defaults. `intro` replaces the usual first line, e.g. when
 * a share is waiting; `onSaved` runs after the values are stored.
 */
@Composable
fun SettingsScreen(
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    intro: String? = null,
    vm: SettingsViewModel = viewModel(),
) {
    val s by vm.ui.collectAsStateWithLifecycle()
    // Not saveable: the uploader password is never written to saved state.
    val uploaderPw = remember { TextFieldState() }
    DisposableEffect(Unit) { onDispose { uploaderPw.clearText() } }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            intro ?: stringResource(R.string.settings_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!s.loaded) return@Column

        OutlinedTextField(
            value = s.url,
            onValueChange = vm::setUrl,
            singleLine = true,
            label = { Text(stringResource(R.string.instance_url)) },
            placeholder = { Text(stringResource(R.string.instance_url_hint)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        SwitchRow(stringResource(R.string.allow_http), s.allowHttp, vm::setAllowHttp, stringResource(R.string.allow_http_note))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = vm::check, enabled = s.check != Check.Checking && s.url.isNotBlank()) {
                Text(stringResource(R.string.check))
            }
            CheckStatus(s.check, stale = s.check is Check.Ok && s.config == null, Modifier.weight(1f))
        }

        val config = s.config ?: return@Column
        if (config.uploaderPasswordRequired || s.hasUploaderPassword) {
            PasswordField(
                uploaderPw,
                stringResource(R.string.uploader_password),
                stringResource(
                    when {
                        s.uploaderPasswordInvalid -> R.string.uploader_password_ascii
                        s.hasUploaderPassword -> R.string.uploader_password_saved
                        else -> R.string.uploader_password_note
                    },
                ),
                isError = s.uploaderPasswordInvalid,
            )
            if (s.hasUploaderPassword) {
                TextButton(onClick = vm::forgetUploaderPassword) { Text(stringResource(R.string.uploader_password_forget)) }
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Text(stringResource(R.string.defaults), style = MaterialTheme.typography.titleLarge)
        PrivacyField(config, s.privacy ?: config.defaultPrivacy, vm::setPrivacy)
        ExpiryField(config, s.expiry ?: config.defaultExpiry, vm::setExpiry)
        BurnField(s.burn, vm::setBurn)
        if (config.editable) SwitchRow(stringResource(R.string.editable), s.editable ?: true, vm::setEditable)
        SyntaxField(config, s.syntax, vm::setSyntax)
        SwitchRow(
            stringResource(R.string.auto_apply),
            s.autoApply,
            vm::setAutoApply,
            stringResource(R.string.auto_apply_note),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    val pw = uploaderPw.text.toString().takeIf { it.isNotEmpty() }
                    // A refused password stays in the field, so it can be corrected.
                    if (vm.save(pw, onSaved)) uploaderPw.clearText()
                },
                enabled = s.canSave,
            ) { Text(stringResource(R.string.save)) }
            if (s.saved) Text(stringResource(R.string.saved), color = MaterialTheme.colorScheme.tertiary)
        }
    }
}

@Composable
private fun CheckStatus(check: Check, stale: Boolean, modifier: Modifier) {
    val small = MaterialTheme.typography.bodyMedium
    when {
        stale -> Text(stringResource(R.string.check_first), style = small, modifier = modifier, color = BvColors.muted())
        check is Check.Checking -> Text(stringResource(R.string.checking), style = small, modifier = modifier)
        check is Check.Ok -> Text(
            stringResource(R.string.check_ok, check.config.title, check.config.version),
            style = small,
            modifier = modifier,
            color = MaterialTheme.colorScheme.tertiary,
        )
        check is Check.Failed -> Text(
            if (check.badAddress) stringResource(R.string.bad_address) else check.message.orEmpty(),
            style = small,
            modifier = modifier,
            color = MaterialTheme.colorScheme.error,
        )
        else -> {}
    }
}
