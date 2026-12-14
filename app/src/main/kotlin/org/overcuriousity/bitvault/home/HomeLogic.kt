package org.overcuriousity.bitvault.home

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.overcuriousity.bitvault.api.ApiError
import org.overcuriousity.bitvault.api.Found
import org.overcuriousity.bitvault.api.PasteRead
import org.overcuriousity.bitvault.share.Opened
import org.overcuriousity.bitvault.share.opened

/** The home box's pure decisions; [org.overcuriousity.bitvault.HomeViewModel] does the calls. */

fun canSubmit(text: CharSequence): Boolean = text.isNotBlank()

/** What a submitted text becomes. */
sealed interface Next {
    data class Open(val words: String) : Next
    data object Create : Next
}

/**
 * A found paste opens only when the server offers `lookup`; otherwise, or when nothing was found,
 * the text goes to the share flow unchanged.
 */
fun afterLookup(found: Found?, lookupSupported: Boolean): Next = if (lookupSupported && found != null) Next.Open(found.words) else Next.Create

/** The server's text limit counts UTF-8 bytes. */
fun overLimit(text: String, limitBytes: Long): Boolean = text.toByteArray(Charsets.UTF_8).size > limitBytes

sealed interface Reading {
    data class Show(val opened: Opened) : Reading

    /** A Secret paste: its container is opened on the phone with the password. */
    data object SecretPassword : Reading
}

fun afterRead(read: PasteRead): Reading = if (read.encrypted) Reading.SecretPassword else Reading.Show(opened(read))

/** What the Secret password screen says about the read that fetched the container. */
enum class SecretNote { None, Counted, Last }

fun secretNote(read: PasteRead): SecretNote = when {
    read.burned -> SecretNote.Last
    read.burnAfterReads > 0 -> SecretNote.Counted
    else -> SecretNote.None
}

/** After an [ApiError] while opening with a password. */
enum class PasswordOutcome {
    /** Say so, empty the field, let the user try again. */
    Wrong,

    /** Show the sentence on the password screen; trying again may help. */
    Stay,

    /** The paste cannot be opened from here: the error screen. */
    Leave,
}

fun passwordFailure(e: ApiError): PasswordOutcome = when (e) {
    ApiError.WrongPassword, ApiError.PasswordRequired -> PasswordOutcome.Wrong
    ApiError.NotFound, ApiError.Damaged, ApiError.Redirected, ApiError.TooOld -> PasswordOutcome.Leave
    else -> PasswordOutcome.Stay
}

/**
 * A link paste's text, if a browser may open it: one http or https URL with a host and no
 * whitespace. Other schemes (intent:, javascript:, file:, content:) are never handed to Android.
 */
fun webLink(text: String): String? {
    val t = text.trim()
    if (t.isEmpty() || t.any { it.isWhitespace() }) return null
    val url = t.toHttpUrlOrNull() ?: return null
    return if (url.host.isNotEmpty()) t else null
}
