package org.overcuriousity.bitvault.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.overcuriousity.bitvault.R
import org.overcuriousity.bitvault.ShareActivity
import org.overcuriousity.bitvault.api.Created

/** Words, QR of the link, expiry and privacy, copy and share. `onDone` closes the flow. */
@Composable
fun ResultScreen(created: Created, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val link = created.shortUrl ?: created.url
    val qrSize = 220.dp
    val px = with(LocalDensity.current) { qrSize.roundToPx() }
    val qr = remember(link, px) { qrBitmap(link, px) }
    val now = remember { System.currentTimeMillis() / 1000 }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.result_title), style = MaterialTheme.typography.titleMedium, color = BvColors.muted())
        Text(displayWords(created.words), style = WordsStyle, textAlign = TextAlign.Center)
        Image(qr, contentDescription = stringResource(R.string.qr_description), modifier = Modifier.size(qrSize))
        Text(
            expiryText(created.expiresAt, now) + " · " + privacyLabel(created.privacy),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (created.privacy == "private" || created.privacy == "secret") {
            Text(stringResource(R.string.needs_password), style = MaterialTheme.typography.bodyLarge, color = BvColors.warning())
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedButton(onClick = { copy(ctx, created.words) }) { Text(stringResource(R.string.copy_words)) }
            OutlinedButton(onClick = { copy(ctx, link) }) { Text(stringResource(R.string.copy_link)) }
            OutlinedButton(onClick = { shareLink(ctx, link) }) { Text(stringResource(R.string.share_link)) }
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) }
    }
}

@Composable
internal fun expiryText(expiresAt: Long?, now: Long): String = when (val e = expiresIn(expiresAt, now)) {
    ExpiresIn.Never -> stringResource(R.string.never_expires)
    is ExpiresIn.In -> {
        val res = when (e.unit) {
            TimeUnit.MINUTES -> R.plurals.expires_minutes
            TimeUnit.HOURS -> R.plurals.expires_hours
            TimeUnit.DAYS -> R.plurals.expires_days
            TimeUnit.MONTHS -> R.plurals.expires_months
            TimeUnit.YEARS -> R.plurals.expires_years
        }
        val n = e.count.toInt()
        pluralStringResource(res, n, n)
    }
}

/** `sensitive` keeps the clip out of keyboard suggestions and clipboard previews. */
internal fun copy(ctx: Context, text: String, sensitive: Boolean = false) {
    val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText("BitVault", text)
    if (sensitive) {
        // The same key as ClipDescription.EXTRA_IS_SENSITIVE (API 33); older systems ignore it.
        clip.description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    }
    cm.setPrimaryClip(clip)
    // Android 13+ shows its own confirmation.
    if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show()
}

internal fun shareLink(ctx: Context, link: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
    // Not back into this app's own share target.
    val chooser = Intent.createChooser(send, null)
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(ctx, ShareActivity::class.java)))
    ctx.startActivity(chooser)
}
