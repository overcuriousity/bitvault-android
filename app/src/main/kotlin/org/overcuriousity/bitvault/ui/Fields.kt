package org.overcuriousity.bitvault.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.overcuriousity.bitvault.R
import org.overcuriousity.bitvault.api.ServerConfig

@StringRes
private fun privacyRes(v: String): Int? = when (v) {
    "public" -> R.string.privacy_public
    "unlisted" -> R.string.privacy_unlisted
    "readonly" -> R.string.privacy_readonly
    "private" -> R.string.privacy_private
    "secret" -> R.string.privacy_secret
    else -> null
}

@StringRes
private fun expiryRes(v: String): Int? = when (v) {
    "1min" -> R.string.expiry_1min
    "10min" -> R.string.expiry_10min
    "1hour" -> R.string.expiry_1hour
    "24hour" -> R.string.expiry_24hour
    "3days" -> R.string.expiry_3days
    "1week" -> R.string.expiry_1week
    "1month" -> R.string.expiry_1month
    "6months" -> R.string.expiry_6months
    "1year" -> R.string.expiry_1year
    "2years" -> R.string.expiry_2years
    "4years" -> R.string.expiry_4years
    "8years" -> R.string.expiry_8years
    "16years" -> R.string.expiry_16years
    "never" -> R.string.expiry_never
    else -> null
}

/** A label for a privacy value; an unknown value from a newer server is shown as it is. */
@Composable
fun privacyLabel(v: String): String = privacyRes(v)?.let { stringResource(it) } ?: v

@Composable
fun expiryLabel(v: String): String = expiryRes(v)?.let { stringResource(it) } ?: v

/** A read-only dropdown of `choices` (value to label). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoiceField(
    label: String,
    value: String,
    choices: List<Pair<String, String>>,
    onChange: (String) -> Unit,
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { if (enabled) open = it }) {
        OutlinedTextField(
            value = choices.firstOrNull { it.first == value }?.second ?: value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { (v, l) ->
                DropdownMenuItem(text = { Text(l) }, onClick = {
                    onChange(v)
                    open = false
                })
            }
        }
    }
}

@Composable
fun PrivacyField(config: ServerConfig, value: String, onChange: (String) -> Unit, enabled: Boolean = true) {
    ChoiceField(
        stringResource(R.string.privacy),
        value,
        config.privacyLevels.map { it to privacyLabel(it) },
        onChange,
        enabled,
    )
}

@Composable
fun ExpiryField(config: ServerConfig, value: String, onChange: (String) -> Unit, enabled: Boolean = true) {
    ChoiceField(
        stringResource(R.string.expiry),
        value,
        config.expiryChoices.map { it to expiryLabel(it) },
        onChange,
        enabled,
    )
}

/** Syntax choice; the empty value means automatic detection (no `syntax` field sent). */
@Composable
fun SyntaxField(config: ServerConfig, value: String?, onChange: (String?) -> Unit, enabled: Boolean = true) {
    val auto = stringResource(R.string.syntax_auto)
    ChoiceField(
        stringResource(R.string.syntax),
        value ?: "",
        listOf("" to auto) + config.syntaxChoices.map { it.value to it.label },
        { onChange(it.ifEmpty { null }) },
        enabled,
    )
}

/** Burn after reads as digits; `burnValue` tells whether the text is a valid count. */
@Composable
fun BurnField(text: String, onChange: (String) -> Unit, enabled: Boolean = true) {
    val bad = burnValue(text) == null
    OutlinedTextField(
        value = text,
        onValueChange = { v -> onChange(v.filter(Char::isDigit).take(6)) },
        enabled = enabled,
        singleLine = true,
        isError = bad,
        label = { Text(stringResource(R.string.burn_after)) },
        supportingText = { Text(stringResource(if (bad) R.string.burn_after_invalid else R.string.burn_after_note)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

fun burnValue(text: String): Int? = text.toIntOrNull()?.takeIf { it >= 0 }

/**
 * A password field over a [TextFieldState] the caller creates with `remember`, never
 * `rememberSaveable`, so the value is not written to saved state. Masked; password keyboard.
 */
@Composable
fun PasswordField(state: TextFieldState, label: String, note: String?, enabled: Boolean = true, isError: Boolean = false) {
    OutlinedSecureTextField(
        state = state,
        enabled = enabled,
        isError = isError,
        label = { Text(label) },
        supportingText = note?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Copies the field's characters out without a String, then empties the field. */
fun TextFieldState.takeChars(): CharArray {
    val t = text
    val out = CharArray(t.length) { t[it] }
    clearText()
    return out
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, note: String? = null, enabled: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
