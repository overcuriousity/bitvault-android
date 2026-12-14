package org.overcuriousity.bitvault.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.overcuriousity.bitvault.api.Options
import org.overcuriousity.bitvault.api.ServerConfig
import org.overcuriousity.bitvault.api.SyntaxChoice
import org.overcuriousity.bitvault.settings.Prefs

class ResolveTest {
    private val allLevels = listOf("public", "unlisted", "readonly", "private", "secret")

    private fun config(
        uploaderPassword: Boolean = false,
        editable: Boolean = true,
        privacyLevels: List<String> = allLevels,
    ) = ServerConfig(
        title = "t", version = "1",
        privacyLevels = privacyLevels,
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

    @Test
    fun stale_secret_default_with_auto_apply_asks_with_the_fallback() {
        val noSecret = config(privacyLevels = listOf("public", "unlisted", "private"))
        val r = resolve(prefs(privacy = "secret"), noSecret, false)
        assertTrue(r.mustAsk)
        assertEquals("unlisted", r.options.privacy)
        assertEquals(STALE_PRIVACY, r.notice)
    }

    @Test
    fun stale_expiry_default_with_auto_apply_asks() {
        val r = resolve(prefs(privacy = "unlisted", expiry = "9y"), config(), false)
        assertTrue(r.mustAsk)
        assertEquals("1d", r.options.expiry)
        assertEquals(STALE_EXPIRY, r.notice)
    }

    @Test
    fun offered_defaults_carry_no_notice() {
        val r = resolve(prefs(privacy = "unlisted", expiry = "1w"), config(), false)
        assertFalse(r.mustAsk)
        assertNull(r.notice)
        assertNull(resolve(prefs(), config(), false).notice)
    }

    private fun previous(privacy: String, expiry: String = "1w") = Options(privacy, expiry, 2, null, null)

    @Test
    fun revalidate_keeps_a_secret_still_offered() {
        val r = revalidate(previous("secret"), config(), false)
        assertEquals(previous("secret"), r.options)
        assertFalse(r.mustAsk)
        assertNull(r.notice)
    }

    @Test
    fun revalidate_falls_back_and_asks_when_secret_is_gone() {
        val noSecret = config(privacyLevels = listOf("public", "unlisted"))
        val r = revalidate(previous("secret"), noSecret, false)
        assertEquals("unlisted", r.options.privacy)
        assertEquals("1w", r.options.expiry)
        assertEquals(2, r.options.burnAfterReads)
        assertTrue(r.mustAsk)
        assertEquals(STALE_PRIVACY, r.notice)
    }

    @Test
    fun revalidate_drops_choices_the_server_no_longer_takes() {
        val prev = Options("public", "9y", 1, true, "cobol")
        val r = revalidate(prev, config(editable = false), false)
        assertEquals(Options("public", "1d", 1, null, null), r.options)
        assertTrue(r.mustAsk)
        assertEquals(STALE_EXPIRY, r.notice)
        assertEquals("rust", revalidate(prev.copy(syntax = "rust"), config(), false).options.syntax)
        assertNull(revalidate(prev.copy(syntax = "rust"), config(), hasFiles = true).options.syntax)
    }

    @Test
    fun stale_notice_copy() {
        assertEquals("Your default privacy is no longer offered by this server. Choose again.", STALE_PRIVACY)
        assertEquals("Your default expiry is no longer offered by this server. Choose again.", STALE_EXPIRY)
    }
}
