package org.overcuriousity.bitvault.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.overcuriousity.bitvault.R
import org.overcuriousity.bitvault.ShareState
import org.overcuriousity.bitvault.ShareViewModel
import org.overcuriousity.bitvault.api.Options
import org.overcuriousity.bitvault.api.Progress
import org.overcuriousity.bitvault.share.Incoming

/** What is being shared: the first lines of text, and the file names with their total size. */
@Composable
fun SharedPreview(incoming: Incoming) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            incoming.text?.let { Text(previewLines(it), style = MonoStyle, maxLines = 4, overflow = TextOverflow.Ellipsis) }
            if (incoming.files.isNotEmpty()) {
                val ctx = LocalContext.current
                val sizes = incoming.files.map { it.size }
                val total = if (sizes.any { it == null }) {
                    stringResource(R.string.size_unknown)
                } else {
                    Formatter.formatShortFileSize(ctx, sizes.sumOf { it ?: 0L })
                }
                Text(
                    pluralStringResource(R.plurals.shared_files, incoming.files.size, incoming.files.size, total),
                    style = MaterialTheme.typography.labelMedium,
                )
                incoming.files.take(5).forEach {
                    Text(it.name, style = MonoStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (incoming.files.size > 5) Text("…", style = MonoStyle)
            }
        }
    }
}

/** The options sheet. The password lives only in this composition and is wiped when it leaves. */
@Composable
fun OptionsSheet(
    state: ShareState.Sheet,
    incoming: Incoming,
    onCreate: (Options, CharArray?) -> Unit,
    onSettings: () -> Unit,
    onCancel: () -> Unit,
) {
    val config = state.config
    val hasFiles = incoming.files.isNotEmpty()
    var form by remember(state) { mutableStateOf(SheetForm.of(state.options)) }
    // `remember`, not `rememberSaveable`: the password is never written to saved state.
    val password = remember { TextFieldState() }
    DisposableEffect(Unit) { onDispose { password.clearText() } }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.sheet_title, config.title), style = MaterialTheme.typography.titleLarge)
        SharedPreview(incoming)
        state.notice?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

        PrivacyField(config, form.privacy, { form = form.copy(privacy = it) })
        if (form.needsPassword) {
            PasswordField(
                password,
                stringResource(R.string.paste_password),
                stringResource(
                    if (form.privacy == "secret") R.string.paste_password_note_secret else R.string.paste_password_note_private,
                ),
            )
        }
        ExpiryField(config, form.expiry, { form = form.copy(expiry = it) })
        BurnField(form.burn, { form = form.copy(burn = it) })
        if (form.showsEditable(config)) {
            SwitchRow(stringResource(R.string.editable), form.editable ?: true, { form = form.copy(editable = it) })
        }
        if (form.showsSyntax(hasFiles)) SyntaxField(config, form.syntax, { form = form.copy(syntax = it) })

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp, androidx.compose.ui.Alignment.End), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            if (state.uploaderPasswordMissing) {
                // Settings continue the share after Save, as on first run.
                OutlinedButton(onClick = onSettings) { Text(stringResource(R.string.open_settings)) }
            }
            Button(
                onClick = {
                    val options = form.options(config, hasFiles) ?: return@Button
                    // Only Private and Secret send a password; otherwise drop what was typed.
                    val chars = password.takeChars()
                    if (form.needsPassword) {
                        onCreate(options, chars)
                    } else {
                        chars.fill('\u0000')
                        onCreate(options, null)
                    }
                },
                enabled = !state.uploaderPasswordMissing && form.canCreate(config, hasFiles, password.text.length),
            ) { Text(stringResource(R.string.create)) }
        }
    }
}

/** Fetching the config: the preview, a bar, and Cancel. */
@Composable
fun LoadingSheet(state: ShareState.Loading, incoming: Incoming?, onCancel: () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            state.cached?.let { stringResource(R.string.sheet_title, it.title) } ?: stringResource(R.string.sheet_title_plain),
            style = MaterialTheme.typography.titleLarge,
        )
        incoming?.let { SharedPreview(it) }
        Text(stringResource(R.string.loading), style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
    }
}

/** Creating: key derivation steps, then the upload percent; Cancel stops the job. */
@Composable
fun WorkingSheet(state: ShareState.Working, onCancel: () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val p = state.progress
        val label = when (p) {
            null -> stringResource(R.string.creating)
            is Progress.Deriving -> stringResource(R.string.deriving, p.step, p.of)
            is Progress.Uploading -> ShareViewModel.percent(p).let {
                if (it < 0) stringResource(R.string.uploading_unknown) else stringResource(R.string.uploading, it)
            }
        }
        Text(label, style = MaterialTheme.typography.bodyLarge)
        val pct = (p as? Progress.Uploading)?.let { ShareViewModel.percent(it) } ?: -1
        if (pct >= 0) {
            LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
    }
}

/** One sentence and the ways forward. */
@Composable
fun FailedSheet(state: ShareState.Failed, onRetry: () -> Unit, onSettings: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            if (state.badAddress) stringResource(R.string.bad_address) else state.message.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onClose) { Text(stringResource(R.string.close)) }
            if (state.unreadable) return@Row
            OutlinedButton(onClick = onSettings) { Text(stringResource(R.string.open_settings)) }
            if (!state.badAddress) {
                Button(onClick = onRetry) {
                    Text(stringResource(if (state.back != null) R.string.back else R.string.try_again))
                }
            }
        }
    }
}
