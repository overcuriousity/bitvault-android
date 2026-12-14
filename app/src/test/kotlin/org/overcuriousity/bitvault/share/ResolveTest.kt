package org.overcuriousity.bitvault.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.overcuriousity.bitvault.api.ServerConfig
import org.overcuriousity.bitvault.api.SyntaxChoice
import org.overcuriousity.bitvault.settings.Prefs

class ResolveTest {
    private fun config(uploaderPassword: Boolean = false, editable: Boolean = true) = ServerConfig(
        title = "t", version = "1",
        privacyLevels = listOf("public", "unlisted", "readonly", "private", "secret"),
        defaultPrivacy = "unlisted",
        expiryChoices = listOf("1h", "1d", "1w"),
        defaultExpiry = "1d",
        defaultBurnAfter = 0,
        editable = editable,
        syntaxChoices = listOf(SyntaxChoice("auto"), SyntaxChoice("rust")),
        uploaderPasswordRequired = uploaderPassword,
        maxFileMb = 10, maxSecretFileMb = 5, textLimitBytes = 1000, kdfIterations = 1000,
    )

    private fun prefs(
        autoApply: Boolean = true,
        privacy: String? = null,
        expiry: String? = null,
        burn: Int? = null,
        editable: Boolean? = null,
        syntax: String? = null,
    ) = Prefs(null, false, autoApply, privacy, expiry, burn, editable, syntax, null)

    @Test
    fun stale_defaults_fall_back_to_server_defaults() {
        val r = resolve(prefs(privacy = "gone", expiry = "9y", syntax = "cobol"), config(), false)
        assertEquals("unlisted", r.options.privacy)
        assertEquals("1d", r.options.expiry)
        assertEquals(0, r.options.burnAfterReads)
        assertNull(r.options.syntax)
        val ok = resolve(prefs(privacy = "public", expiry = "1w", burn = 3, syntax = "rust"), config(), false)
        assertEquals("public", ok.options.privacy)
        assertEquals("1w", ok.options.expiry)
        assertEquals(3, ok.options.burnAfterReads)
        assertEquals("rust", ok.options.syntax)
    }

    @Test
    fun auto_apply_skips_sheet_for_unlisted() {
        assertFalse(resolve(prefs(), config(), false).mustAsk)
        assertTrue(resolve(prefs(autoApply = false), config(), false).mustAsk)
    }

    @Test
    fun secret_or_private_always_asks() {
        assertTrue(resolve(prefs(privacy = "private"), config(), false).mustAsk)
        assertTrue(resolve(prefs(privacy = "secret"), config(), false).mustAsk)
    }

    @Test
    fun missing_uploader_password_asks() {
        assertTrue(resolve(prefs(), config(uploaderPassword = true), false).mustAsk)
        assertFalse(resolve(prefs(), config(uploaderPassword = true), false, hasUploaderPassword = true).mustAsk)
    }

    @Test
    fun secret_drops_syntax_and_editable() {
        val r = resolve(prefs(privacy = "secret", syntax = "rust", editable = true), config(), false)
        assertNull(r.options.syntax)
        assertNull(r.options.editable)
    }

    @Test
    fun editable_follows_server_and_privacy() {
        assertEquals(true, resolve(prefs(editable = true), config(), false).options.editable)
        assertNull(resolve(prefs(editable = true), config(editable = false), false).options.editable)
        assertNull(resolve(prefs(privacy = "readonly", editable = true), config(), false).options.editable)
        assertNull(resolve(prefs(), config(), false).options.editable)
    }

    @Test
    fun files_only_drop_syntax() {
        assertNull(resolve(prefs(syntax = "rust"), config(), hasFiles = true).options.syntax)
    }

    @Test
    fun a_restored_share_always_asks() {
        // Auto-apply on, Unlisted: would create at once, but not after the activity was recreated.
        assertFalse(resolve(prefs(), config(), false).mustAsk)
        assertTrue(resolve(prefs(), config(), false, restored = true).mustAsk)
    }

    @Test
    fun auto_apply_is_off_by_default() {
        assertFalse(Prefs.DEFAULT.autoApply)
        assertTrue(resolve(Prefs.DEFAULT, config(), false).mustAsk)
    }
}
