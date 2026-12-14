package org.overcuriousity.bitvault.share

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.overcuriousity.bitvault.api.PasteRead
import org.overcuriousity.bitvault.crypto.Bvc
import java.util.Base64

/** A paste ready to show. `link` is the short link when the server has one. */
data class Opened(
    val words: String,
    val link: String,
    val text: String,
    val isLink: Boolean,
    val fileNames: List<String>,
    val burned: Boolean,
    val expiresAt: Long?,
)

fun opened(read: PasteRead): Opened = Opened(
    words = read.words,
    link = read.shortUrl ?: read.url,
    text = read.content,
    isLink = read.kind == "url",
    fileNames = read.files.map { it.name },
    burned = read.burned,
    expiresAt = read.expiresAt,
)

/** Opens a Secret paste's container with `password`; throws [org.overcuriousity.bitvault.crypto.WrongPassword]. */
fun openedSecret(read: PasteRead, password: CharArray): Opened {
    val container = Base64.getDecoder().decode(read.content)
    val envelope = Json.parseToJsonElement(String(Bvc.open(password, container), Charsets.UTF_8)).jsonObject
    return opened(read).copy(
        text = envelope["text"]?.jsonPrimitive?.content ?: "",
        isLink = false,
        fileNames = (envelope["files"] as? JsonArray)?.map { it.jsonPrimitive.content } ?: emptyList(),
    )
}
