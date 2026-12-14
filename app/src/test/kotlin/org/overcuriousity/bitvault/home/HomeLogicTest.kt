package org.overcuriousity.bitvault.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.overcuriousity.bitvault.api.ApiError
import org.overcuriousity.bitvault.api.Found
import org.overcuriousity.bitvault.api.PasteRead
import org.overcuriousity.bitvault.share.opened

class HomeLogicTest {
    private val found = Found("a-b-c", "https://x/a-b-c", null)

    private fun read(encrypted: Boolean = false, burn: Int = 0, burned: Boolean = false) = PasteRead("a-b-c", "https://x/a-b-c", null, "unlisted", "text", null, burn, burned, encrypted, "hi", emptyList())

    @Test fun submit_needs_something_typed() {
        assertFalse(canSubmit(""))
        assertFalse(canSubmit("  \n\t"))
        assertTrue(canSubmit(" a "))
    }

    @Test fun found_paste_opens() {
        assertEquals(Next.Open("a-b-c"), afterLookup(found, lookupSupported = true))
    }

    @Test fun nothing_found_creates() {
        assertEquals(Next.Create, afterLookup(null, lookupSupported = true))
    }

    @Test fun old_server_always_creates() {
        // Without `lookup` in the config a found value can only be stale: never open from it.
        assertEquals(Next.Create, afterLookup(null, lookupSupported = false))
        assertEquals(Next.Create, afterLookup(found, lookupSupported = false))
    }

    @Test fun text_limit_in_utf8_bytes() {
        assertFalse(overLimit("abcd", 4))
        assertTrue(overLimit("abcde", 4))
        // Two bytes each in UTF-8.
        assertTrue(overLimit("ääa", 4))
        assertFalse(overLimit("ää", 4))
    }

    @Test fun plain_read_is_shown() {
        val r = read()
        assertEquals(Reading.Show(opened(r)), afterRead(r))
    }

    @Test fun encrypted_read_asks_for_the_password() {
        assertEquals(Reading.SecretPassword, afterRead(read(encrypted = true)))
    }

    @Test fun secret_note_tells_whether_the_read_counted() {
        assertEquals(SecretNote.None, secretNote(read(encrypted = true)))
        assertEquals(SecretNote.Counted, secretNote(read(encrypted = true, burn = 3)))
        assertEquals(SecretNote.Last, secretNote(read(encrypted = true, burn = 1, burned = true)))
    }

    @Test fun password_failures() {
        assertEquals(PasswordOutcome.Wrong, passwordFailure(ApiError.WrongPassword))
        assertEquals(PasswordOutcome.Wrong, passwordFailure(ApiError.PasswordRequired))
        assertEquals(PasswordOutcome.Leave, passwordFailure(ApiError.NotFound))
        assertEquals(PasswordOutcome.Leave, passwordFailure(ApiError.Damaged))
        assertEquals(PasswordOutcome.Leave, passwordFailure(ApiError.Redirected))
        // The user can try again from the password screen.
        assertEquals(PasswordOutcome.Stay, passwordFailure(ApiError.RateLimited))
        assertEquals(PasswordOutcome.Stay, passwordFailure(ApiError.Unreachable))
        assertEquals(PasswordOutcome.Stay, passwordFailure(ApiError.Server))
    }

    @Test fun only_web_links_open() {
        assertEquals("https://e.org/x?y=1", webLink("  https://e.org/x?y=1\n"))
        assertEquals("http://192.168.1.2:8080/", webLink("http://192.168.1.2:8080/"))
        assertEquals("HTTPS://E.ORG", webLink("HTTPS://E.ORG"))
        assertNull(webLink("intent://x#Intent;end"))
        assertNull(webLink("javascript:alert(1)"))
        assertNull(webLink("file:///data/data/x"))
        assertNull(webLink("content://x/y"))
        assertNull(webLink("https://"))
        assertNull(webLink("https://e.org/a b"))
        assertNull(webLink("https://e.org\nhttps://f.org"))
        assertNull(webLink(""))
    }
}
