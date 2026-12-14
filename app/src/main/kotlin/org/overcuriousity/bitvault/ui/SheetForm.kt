package org.overcuriousity.bitvault.ui

import org.overcuriousity.bitvault.api.Options
import org.overcuriousity.bitvault.api.ServerConfig

/** The sheet's editable options. Pure; no password here. */
data class SheetForm(
    val privacy: String,
    val expiry: String,
    val burn: String,
    /** null: the server's own setting. */
    val editable: Boolean?,
    val syntax: String?,
) {
    val needsPassword: Boolean get() = privacy == "private" || privacy == "secret"

    /** Whether the editable switch applies: the server allows editing, and not Secret or Read-only. */
    fun showsEditable(config: ServerConfig) = config.editable && privacy != "secret" && privacy != "readonly"

    /** Syntax applies to text only, and Secret pastes send none. */
    fun showsSyntax(hasFiles: Boolean) = !hasFiles && privacy != "secret"

    /** The options to send, or null while the burn count is not a valid number. */
    fun options(config: ServerConfig, hasFiles: Boolean): Options? {
        val b = burnValue(burn) ?: return null
        return Options(
            privacy = privacy,
            expiry = expiry,
            burnAfterReads = b,
            editable = if (showsEditable(config)) editable else null,
            syntax = if (showsSyntax(hasFiles)) syntax else null,
        )
    }

    /** Create is allowed with valid options and, for Private and Secret, a password. */
    fun canCreate(config: ServerConfig, hasFiles: Boolean, passwordLength: Int) =
        options(config, hasFiles) != null && (!needsPassword || passwordLength > 0)

    companion object {
        fun of(o: Options) = SheetForm(o.privacy, o.expiry, o.burnAfterReads.toString(), o.editable, o.syntax)
    }
}
