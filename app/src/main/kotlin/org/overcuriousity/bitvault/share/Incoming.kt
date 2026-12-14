package org.overcuriousity.bitvault.share

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import java.io.FileNotFoundException
import java.io.InputStream
import org.overcuriousity.bitvault.api.SharedFile

/** What the user shared: text, files, or both. */
data class Incoming(val text: String?, val files: List<SharedFile>)

/** Pure part of intake: a missing name becomes "file", a missing or negative size becomes null. */
fun sharedFile(displayName: String?, size: Long?, open: () -> InputStream): SharedFile =
    SharedFile(displayName?.takeIf { it.isNotBlank() } ?: "file", size?.takeIf { it >= 0 }, open)

/**
 * Reads an ACTION_SEND or ACTION_SEND_MULTIPLE intent. Thin Android glue over [sharedFile];
 * not unit-tested (needs a real Intent and ContentResolver).
 */
fun incomingFrom(intent: Intent, resolver: ContentResolver): Incoming {
    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.takeIf { it.isNotEmpty() }
    val uris: List<Uri> = when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(streamExtra(intent))
        Intent.ACTION_SEND_MULTIPLE -> streamListExtra(intent)
        else -> emptyList()
    }
    return Incoming(text, uris.map { fileFor(it, resolver) })
}

private fun streamExtra(intent: Intent): Uri? =
    if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    else @Suppress("DEPRECATION") intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)

private fun streamListExtra(intent: Intent): List<Uri> =
    (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
    else @Suppress("DEPRECATION") intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))
        .orEmpty()

private fun fileFor(uri: Uri, resolver: ContentResolver): SharedFile {
    var name: String? = null
    var size: Long? = null
    try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val s = c.getColumnIndex(OpenableColumns.SIZE)
                if (n >= 0 && !c.isNull(n)) name = c.getString(n)
                if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
            }
        }
    } catch (e: RuntimeException) {
        // Name and size are best effort; opening the file reports a real problem.
    }
    return sharedFile(name, size) {
        resolver.openInputStream(uri) ?: throw FileNotFoundException("no stream for share")
    }
}
