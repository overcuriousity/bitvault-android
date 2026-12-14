package org.overcuriousity.bitvault.share

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressFilterTest {
    private val hosts = setOf("paste.example.org", "s.example.org")

    private fun send(text: String) = lookupText(text, hosts)

    @Test fun word_list_is_bip39_english() {
        assertEquals(2048, Bip39.words.size)
        assertEquals("abandon", Bip39.words.first())
        assertEquals("zoo", Bip39.words.last())
        assertTrue(Bip39.words.zipWithNext().all { (a, b) -> a < b })
    }

    @Test fun three_words_are_sent_trimmed() {
        assertEquals("apple banana cherry", send("apple banana cherry\n"))
        assertEquals("apple-banana-cherry", send("  apple-banana-cherry  "))
        assertEquals("Apple - BANANA  cherry", send("Apple - BANANA  cherry"))
    }

    @Test fun four_letter_prefixes_are_sent() {
        assertEquals("aban abil able", send("aban abil able"))
        assertEquals("appl bana cher", send("appl bana cher"))
    }

    @Test fun short_words_count_in_full_only() {
        assertEquals("act add age", send("act add age"))
        // "ab" is a prefix of many words and too short to be one.
        assertNull(send("ab add age"))
        // "abil" fits only "ability"; "abo" is too short and fits "about" and "above".
        assertNull(send("abil abo age"))
    }

    @Test fun non_words_are_not_sent() {
        // Letters only, three tokens, but no word begins "xyzq".
        assertNull(send("xyzq act add"))
    }

    @Test fun joined_words_are_sent() {
        assertEquals("applebananacherry", send("applebananacherry"))
        assertEquals("applebanana cherry", send("applebanana cherry"))
    }

    @Test fun other_text_is_not_sent() {
        assertNull(send("correct horse battery staple"))
        assertNull(send("hunter2!"))
        assertNull(send("Meet me at the station at five, bring the documents."))
        assertNull(send("apple banana"))
        assertNull(send("apple banana cherry!"))
        assertNull(send("äpple banana cherry"))
        assertNull(send(""))
        assertNull(send("   "))
        assertNull(send("a".repeat(600)))
        assertNull(send("apple banana cherry " + " ".repeat(10) + "x".repeat(60)))
    }

    @Test fun words_split_on_any_unicode_whitespace() {
        assertEquals("apple\u00A0banana\u3000cherry", send("apple\u00A0banana\u3000cherry"))
    }

    @Test fun links_to_own_hosts_are_sent() {
        assertEquals("https://paste.example.org/apple-banana-cherry", send(" https://paste.example.org/apple-banana-cherry\n"))
        assertEquals("http://s.example.org/apple-banana-cherry/", send("http://s.example.org/apple-banana-cherry/"))
        assertEquals("paste.example.org/appl-bana-cher?view#x", send("paste.example.org/appl-bana-cher?view#x"))
        assertEquals("HTTPS://PASTE.EXAMPLE.ORG/Apple-Banana-Cherry", send("HTTPS://PASTE.EXAMPLE.ORG/Apple-Banana-Cherry"))
    }

    @Test fun other_links_are_not_sent() {
        assertNull(send("https://evil.example.com/apple-banana-cherry"))
        assertNull(send("https://paste.example.org/hello-world"))
        assertNull(send("https://paste.example.org/"))
        // A path segment is read strictly, as the server does: no joined words.
        assertNull(send("https://paste.example.org/applebananacherry"))
        assertNull(send("https://paste.example.org/apple-banana-cherry and more"))
        assertNull(send("https://paste.example.org/" + "a".repeat(600)))
    }

    @Test fun host_keys_carry_a_non_default_port() {
        assertEquals("paste.example.org", hostKey("https://paste.example.org/".toHttpUrl()))
        assertEquals("192.168.1.2:8080", hostKey("http://192.168.1.2:8080".toHttpUrl()))
        assertEquals("[::1]:3000", hostKey("http://[::1]:3000".toHttpUrl()))
        assertEquals(
            "https://192.168.1.2:8080/apple-banana-cherry",
            lookupText("https://192.168.1.2:8080/apple-banana-cherry", setOf("192.168.1.2:8080")),
        )
        assertNull(lookupText("https://192.168.1.2/apple-banana-cherry", setOf("192.168.1.2:8080")))
    }
}
