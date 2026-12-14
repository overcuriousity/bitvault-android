package org.overcuriousity.bitvault.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.overcuriousity.bitvault.api.Options
import org.overcuriousity.bitvault.api.ServerConfig
import org.overcuriousity.bitvault.api.SyntaxChoice

class SheetFormTest {
    private val config = ServerConfig(
        title = "t", version = "2026.12.1",
        privacyLevels = listOf("public", "unlisted", "readonly", "private", "secret"),
        defaultPrivacy = "unlisted", expiryChoices = listOf("24hour", "never"), defaultExpiry = "24hour",
        defaultBurnAfter = 0, editable = true, syntaxChoices = listOf(SyntaxChoice("rust", "Rust")),
        uploaderPasswordRequired = false, maxFileMb = 10, maxSecretFileMb = 5, textLimitBytes = 1000,
        kdfIterations = 600_000,
    )
    private val form = SheetForm.of(Options("unlisted", "24hour", 2, true, "rust"))

    @Test
    fun private_and_secret_need_a_password_to_create() {
        assertTrue(form.canCreate(config, false, 0))
        assertFalse(form.copy(privacy = "private").canCreate(config, false, 0))
        assertFalse(form.copy(privacy = "secret").canCreate(config, false, 0))
        assertTrue(form.copy(privacy = "secret").canCreate(config, false, 1))
    }

    @Test
    fun secret_sends_no_syntax_and_no_editable() {
        val o = form.copy(privacy = "secret").options(config, false)!!
        assertNull(o.syntax)
        assertNull(o.editable)
    }

    @Test
    fun files_send_no_syntax() {
        assertNull(form.options(config, true)!!.syntax)
        assertEquals("rust", form.options(config, false)!!.syntax)
    }

    @Test
    fun readonly_and_a_server_without_editing_send_no_editable() {
        assertNull(form.copy(privacy = "readonly").options(config, false)!!.editable)
        assertNull(form.options(config.copy(editable = false), false)!!.editable)
        assertEquals(true, form.options(config, false)!!.editable)
    }

    @Test
    fun an_invalid_burn_count_blocks_create() {
        assertNull(form.copy(burn = "").options(config, false))
        assertFalse(form.copy(burn = "").canCreate(config, false, 0))
        assertEquals(2, form.options(config, false)!!.burnAfterReads)
    }
}
