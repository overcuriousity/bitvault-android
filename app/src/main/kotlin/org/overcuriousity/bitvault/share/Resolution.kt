package org.overcuriousity.bitvault.share

import org.overcuriousity.bitvault.api.Options
import org.overcuriousity.bitvault.api.ServerConfig
import org.overcuriousity.bitvault.settings.Prefs

/**
 * The options the sheet starts with, and whether it may be skipped. `notice` is a sentence for
 * the sheet when a chosen privacy or expiry is no longer offered and was replaced.
 */
data class Resolution(val options: Options, val mustAsk: Boolean, val notice: String? = null)

const val STALE_PRIVACY = "Your default privacy is no longer offered by this server. Choose again."
const val STALE_EXPIRY = "Your default expiry is no longer offered by this server. Choose again."

/** Pure. Limits are not checked here. */
fun resolve(
    prefs: Prefs,
    config: ServerConfig,
    hasFiles: Boolean,
    hasUploaderPassword: Boolean = false,
    /** The share activity was recreated (e.g. after process death): never create without a tap. */
    restored: Boolean = false,
): Resolution {
    val fit = fit(prefs.privacy, prefs.expiry, prefs.burnAfterReads, prefs.editable, prefs.syntax, config, hasFiles)
    val privacy = fit.options.privacy
    val mustAsk = restored ||
        !prefs.autoApply ||
        privacy == "private" ||
        privacy == "secret" ||
        fit.mustAsk ||
        (config.uploaderPasswordRequired && !hasUploaderPassword)
    return fit.copy(mustAsk = mustAsk)
}

/**
 * Pure. The sheet's `previous` choices checked against a fresh `config`, e.g. after the server
 * refused one: those still offered are kept; a privacy or expiry no longer offered falls back to
 * the server's default and forces the sheet.
 */
fun revalidate(previous: Options, config: ServerConfig, hasFiles: Boolean): Resolution = with(previous) { fit(privacy, expiry, burnAfterReads, editable, syntax, config, hasFiles) }

/** Fits wanted options to `config`; `mustAsk` and `notice` only report a replaced privacy or expiry. */
private fun fit(
    privacy: String?,
    expiry: String?,
    burn: Int?,
    editable: Boolean?,
    syntax: String?,
    config: ServerConfig,
    hasFiles: Boolean,
): Resolution {
    val privacyGone = privacy != null && privacy !in config.privacyLevels
    val expiryGone = expiry != null && expiry !in config.expiryChoices
    val p = if (privacy == null || privacyGone) config.defaultPrivacy else privacy
    val e = if (expiry == null || expiryGone) config.defaultExpiry else expiry
    val b = burn?.takeIf { it >= 0 } ?: config.defaultBurnAfter
    val secret = p == "secret"
    val ed = if (!config.editable || secret || p == "readonly") null else editable
    val s = if (hasFiles || secret) null else syntax?.takeIf { v -> config.syntaxChoices.any { it.value == v } }
    val notice = listOfNotNull(STALE_PRIVACY.takeIf { privacyGone }, STALE_EXPIRY.takeIf { expiryGone })
        .joinToString(" ")
        .ifEmpty { null }
    return Resolution(Options(p, e, b, ed, s), mustAsk = privacyGone || expiryGone, notice = notice)
}
