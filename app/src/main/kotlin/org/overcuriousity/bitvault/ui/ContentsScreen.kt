package org.overcuriousity.bitvault.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import org.overcuriousity.bitvault.HomeState
import org.overcuriousity.bitvault.R
import org.overcuriousity.bitvault.home.SecretNote
import org.overcuriousity.bitvault.home.webLink
import org.overcuriousity.bitvault.share.Opened
import org.overcuriousity.bitvault.share.PageOffer
import org.overcuriousity.bitvault.share.pageOffer

/** An opened paste: words, its text or link, file names, burn and expiry; Back to the box. */
@Composable
fun ContentsScreen(opened: Opened, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val now = remember { System.currentTimeMillis() / 1000 }
    val link = if (opened.isLink) webLink(opened.text) else null

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SelectionContainer {
            Text(displayWords(opened.words), style = WordsStyle, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        if (opened.burned) {
            Text(stringResource(R.string.contents_burned), style = MaterialTheme.typography.bodyLarge, color = BvColors.warning())
        } else {
            Text(expiryText(opened.expiresAt, now), style = MaterialTheme.typography.bodyLarge, color = BvColors.muted())
        }
        if (opened.text.isNotEmpty()) {
            SelectionContainer { Text(opened.text, style = MonoStyle, modifier = Modifier.fillMaxWidth()) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (link != null) Button(onClick = { view(ctx, link) }) { Text(stringResource(R.string.contents_open_link)) }
            if (opened.text.isNotEmpty()) {
                OutlinedButton(onClick = { copyText(ctx, opened.text, opened.sensitive) }) { Text(stringResource(R.string.contents_copy)) }
                OutlinedButton(onClick = { shareText(ctx, opened.text) }) { Text(stringResource(R.string.contents_share)) }
            }
        }
        if (opened.fileNames.isNotEmpty()) {
            Text(stringResource(R.string.contents_files), style = MaterialTheme.typography.titleMedium)
            opened.fileNames.forEach { Text(it, style = MonoStyle) }
            val offer = pageOffer(opened)
            val page = if (offer == PageOffer.None) null else webLink(opened.link)
            if (page != null) {
                OutlinedButton(onClick = { view(ctx, page) }) { Text(stringResource(R.string.contents_open_in_browser)) }
                if (offer == PageOffer.Counted) Text(stringResource(R.string.contents_page_counts), color = BvColors.warning())
            }
        }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }
    }
}

/**
 * A paste that needs its password. The field's state is `remember`ed only, never saved; Open
 * copies it out as a CharArray (no String) and empties it.
 */
@Composable
fun PasswordScreen(state: HomeState.Password, onOpen: (CharArray) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val pw = remember { TextFieldState() }
    DisposableEffect(Unit) { onDispose { pw.clearText() } }
    // A wrong password leaves nothing behind in the field.
    LaunchedEffect(state.wrong) { if (state.wrong) pw.clearText() }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(displayWords(state.words), style = WordsStyle, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(
            stringResource(if (state.secret) R.string.contents_secret else R.string.contents_private),
            style = MaterialTheme.typography.bodyLarge,
        )
        when (state.note) {
            SecretNote.Counted -> Text(stringResource(R.string.contents_read_counted), color = BvColors.warning())
            SecretNote.Last -> Text(stringResource(R.string.contents_read_last), color = BvColors.warning())
            SecretNote.None -> {}
        }
        PasswordField(
            pw,
            stringResource(R.string.paste_password),
            when {
                state.wrong -> stringResource(R.string.contents_wrong_password)
                state.message != null -> state.message
                state.busy && state.secret -> stringResource(R.string.contents_opening_secret)
                state.busy -> stringResource(R.string.contents_opening)
                else -> null
            },
            enabled = !state.busy,
            isError = state.wrong || state.message != null,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.weight(1f))
            Button(onClick = { onOpen(pw.takeChars()) }, enabled = !state.busy && pw.text.isNotEmpty()) {
                Text(stringResource(R.string.contents_open))
            }
        }
    }
}

/** Opens an http(s) link from [webLink] in a browser. */
private fun view(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, R.string.contents_no_browser, Toast.LENGTH_SHORT).show()
    }
}

/** Copies the paste's text (marked sensitive for Private and Secret); text too large for the clipboard says so instead of crashing. */
private fun copyText(ctx: Context, text: String, sensitive: Boolean) {
    try {
        copy(ctx, text, sensitive)
    } catch (e: RuntimeException) {
        Toast.makeText(ctx, R.string.contents_copy_failed, Toast.LENGTH_SHORT).show()
    }
}

/** Shares the paste's text; text too large for an Intent says so instead of crashing. */
private fun shareText(ctx: Context, text: String) {
    try {
        shareLink(ctx, text)
    } catch (e: RuntimeException) {
        Toast.makeText(ctx, R.string.contents_share_failed, Toast.LENGTH_SHORT).show()
    }
}
