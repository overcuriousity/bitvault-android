package org.overcuriousity.bitvault.share

import org.overcuriousity.bitvault.api.Options
import org.overcuriousity.bitvault.api.ServerConfig
import org.overcuriousity.bitvault.settings.Prefs

/** The options the sheet starts with, and whether it may be skipped. */
data class Resolution(val options: Options, val mustAsk: Boolean)

/** Pure. Limits are not checked here. */
fun resolve(
    prefs: Prefs,
    config: ServerConfig,
    hasFiles: Boolean,
    hasUploaderPassword: Boolean = false,
    /** The share activity was recreated (e.g. after process death): never create without a tap. */
    restored: Boolean = false,
): Resolution {
    val privacy = prefs.privacy?.takeIf { it in config.privacyLevels } ?: config.defaultPrivacy
    val expiry = prefs.expiry?.takeIf { it in config.expiryChoices } ?: config.defaultExpiry
    val burn = prefs.burnAfterReads?.takeIf { it >= 0 } ?: config.defaultBurnAfter
    val secret = privacy == "secret"
    val editable = if (!config.editable || secret || privacy == "readonly") null else prefs.editable
    val syntax = if (hasFiles || secret) {
        null
    } else {
        prefs.syntax?.takeIf { s -> config.syntaxChoices.any { it.value == s } }
    }
    val mustAsk = restored ||
        !prefs.autoApply ||
        privacy == "private" ||
        secret ||
        (config.uploaderPasswordRequired && !hasUploaderPassword)
    return Resolution(Options(privacy, expiry, burn, editable, syntax), mustAsk)
}
