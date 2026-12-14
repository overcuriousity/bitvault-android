package org.overcuriousity.bitvault.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SyntaxChoice(val value: String, val label: String = value)

/** Mirrors `ConfigResponse` of bitvault's /api/v1/config; unknown keys are ignored. */
@Serializable
data class ServerConfig(
    val title: String,
    val version: String,
    @SerialName("privacy_levels") val privacyLevels: List<String>,
    @SerialName("default_privacy") val defaultPrivacy: String,
    @SerialName("expiry_choices") val expiryChoices: List<String>,
    @SerialName("default_expiry") val defaultExpiry: String,
    @SerialName("default_burn_after") val defaultBurnAfter: Int,
    val editable: Boolean,
    @SerialName("syntax_choices") val syntaxChoices: List<SyntaxChoice>,
    @SerialName("uploader_password_required") val uploaderPasswordRequired: Boolean,
    @SerialName("short_url") val shortUrl: String? = null,
    @SerialName("max_file_mb") val maxFileMb: Long,
    @SerialName("max_secret_file_mb") val maxSecretFileMb: Long,
    @SerialName("text_limit_bytes") val textLimitBytes: Long,
    @SerialName("kdf_iterations") val kdfIterations: Int,
    val lookup: Boolean = false,
)

@Serializable
data class Created(
    val words: String,
    val url: String,
    @SerialName("short_url") val shortUrl: String? = null,
    @SerialName("expires_at") val expiresAt: Long? = null,
    val privacy: String,
)
