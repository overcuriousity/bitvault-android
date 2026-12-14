package org.overcuriousity.bitvault.share

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.overcuriousity.bitvault.api.ApiError
import org.overcuriousity.bitvault.api.PasteRead
import org.overcuriousity.bitvault.crypto.Bvc
import org.overcuriousity.bitvault.crypto.BvcException
import org.overcuriousity.bitvault.crypto.WrongPassword
import java.util.Base64

/** A paste ready to show. `link` is the short link when the server has one. */
data class Opened(
    val words: String,
    val link: String,
    val text: String,
    val isLink: Boolean,
    val fileNames: List<String>,
    val burned: Boolean,
    val burnAfterReads: Int,
    val expiresAt: Long?,
    /** Private or Secret: its text is not for the clipboard history. */
    val sensitive: Boolean,
)

/** Whether and how the paste's page may be offered in a browser. */
enum class PageOffer { None, Plain, Counted }

/**
 * A burned paste's page and files are gone (the server serves them only with a grant this app does
 * not keep). With a read limit left, opening the page counts another read and may burn the paste.
 */
fun pageOffer(o: Opened): PageOffer = when {
    o.fileNames.isEmpty() || o.burned -> PageOffer.None
    o.burnAfterReads > 0 -> PageOffer.Counted
    else -> PageOffer.Plain
}

fun opened(read: PasteRead): Opened = Opened(
    words = read.words,
    link = read.shortUrl ?: read.url,
    text = read.content,
    isLink = read.kind == "url",
    fileNames = read.files.map { it.name },
    burned = read.burned,
    burnAfterReads = read.burnAfterReads,
    expiresAt = read.expiresAt,
    sensitive = read.privacy == "private" || read.privacy == "secret",
)

/**
 * Opens a Secret paste's container with `password`. A wrong password throws
 * [org.overcuriousity.bitvault.crypto.WrongPassword]; anything else amiss is [ApiError.Damaged].
 */
fun openedSecret(read: PasteRead, password: CharArray): Opened {
    try {
        val container = Base64.getDecoder().decode(read.content)
        val envelope = Json.parseToJsonElement(String(Bvc.open(password, container), Charsets.UTF_8)).jsonObject
        val text = envelope["text"]?.jsonPrimitive?.takeIf { it.isString }?.content ?: throw ApiError.Damaged
        val files = envelope["files"]?.jsonArray?.map {
            it.jsonPrimitive.takeIf { p -> p.isString }?.content ?: throw ApiError.Damaged
        } ?: emptyList()
        return opened(read).copy(text = text, isLink = false, fileNames = files)
    } catch (e: WrongPassword) {
        throw e
    } catch (e: ApiError) {
        throw e
    } catch (e: BvcException) {
        throw ApiError.Damaged
    } catch (e: IllegalArgumentException) {
        // Bad base64, or JSON of the wrong shape; SerializationException is one too.
        throw ApiError.Damaged
    }
}
