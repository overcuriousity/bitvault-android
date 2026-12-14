package org.overcuriousity.bitvault.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Answer of POST /api/v1/lookup. */
@Serializable
data class Found(val words: String, val url: String, @SerialName("short_url") val shortUrl: String? = null)

@Serializable
data class FileItem(val name: String, val size: Long)

/** Mirrors `PasteResponse` of bitvault's GET /api/v1/pastes/{words}; unknown keys are ignored. */
@Serializable
data class PasteRead(
    val words: String,
    val url: String,
    @SerialName("short_url") val shortUrl: String? = null,
    val privacy: String,
    val kind: String,
    @SerialName("expires_at") val expiresAt: Long? = null,
    @SerialName("burn_after_reads") val burnAfterReads: Int,
    val burned: Boolean,
    val encrypted: Boolean,
    val content: String,
    val files: List<FileItem>,
)
