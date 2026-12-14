package org.overcuriousity.bitvault.share

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import org.overcuriousity.bitvault.api.SharedFile
import java.io.FileNotFoundException
import java.io.InputStream

/** What the user shared: text, files, or both. */
data class Incoming(val text: String?, val files: List<SharedFile>)

/** Pure part of intake: a missing name becomes "file", a missing or negative size becomes null. */
fun sharedFile(displayName: String?, size: Long?, open: () -> InputStream): SharedFile = SharedFile(displayName?.takeIf { it.isNotBlank() } ?: "file", size?.takeIf { it >= 0 }, open)

/**
 * Only `content:` URIs may be opened. A `file:` URI would be read with this app's own permissions,
 * so any app could make BitVault upload BitVault's private files (a confused deputy); other
 * schemes are not files at all. Pure, on the scheme string.
 */
fun isShareableScheme(scheme: String?): Boolean = scheme == "content" // ContentResolver.SCHEME_CONTENT; exact, as openInputStream compares it

/** The items whose scheme passes [isShareableScheme], and how many were dropped. */
fun <T> keepShareable(items: List<T>, scheme: (T) -> String?): Pair<List<T>, Int> {
    val kept = items.filter { isShareableScheme(scheme(it)) }
    return kept to (items.size - kept.size)
}

/**
 * Whether a share is unreadable: something was dropped or failed to parse and nothing usable is
 * left. A share that never carried anything is not this case (see [Incoming.isEmpty]).
 */
fun unreadable(text: String?, keptFiles: Int, dropped: Int): Boolean = dropped > 0 && text.isNullOrEmpty() && keptFiles == 0

val Incoming.isEmpty: Boolean get() = text.isNullOrEmpty() && files.isEmpty()

/** A share that cannot be read: a bad parcel, or only URIs that may not be opened. */
class UnreadableShare : Exception("That share could not be read. Share it again from the app it came from.")

/**
 * Reads an ACTION_SEND or ACTION_SEND_MULTIPLE intent. Thin Android glue over [sharedFile] and
 * [keepShareable]; not unit-tested (needs a real Intent and ContentResolver). Queries the provider
 * for names and sizes, so call it off the main thread. Throws [UnreadableShare] for a malformed
 * intent or when only non-`content:` URIs came; those are dropped, never opened.
 */
fun incomingFrom(intent: Intent, resolver: ContentResolver): Incoming {
    val text: String?
    val uris: List<Uri>
    try {
        text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.takeIf { it.isNotEmpty() }
        uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(streamExtra(intent))
            Intent.ACTION_SEND_MULTIPLE -> streamListExtra(intent).filterNotNull()
            else -> emptyList()
        }
    } catch (e: RuntimeException) {
        // BadParcelableException and friends from a malformed extra of another app.
        throw UnreadableShare()
    }
    val (kept, dropped) = keepShareable(uris) { it.scheme }
    if (unreadable(text, kept.size, dropped)) throw UnreadableShare()
    return Incoming(text, kept.map { fileFor(it, resolver) })
}

private fun streamExtra(intent: Intent): Uri? = if (Build.VERSION.SDK_INT >= 33) {
    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
} else {
    @Suppress("DEPRECATION")
    intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
}

private fun streamListExtra(intent: Intent): List<Uri> = (
    if (Build.VERSION.SDK_INT >= 33) {
        intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
    } else {
        @Suppress("DEPRECATION")
        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
    }
    )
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
