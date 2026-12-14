package org.overcuriousity.bitvault.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingTest {
    private fun scheme(u: String): String? = u.substringBefore(':', "").ifEmpty { null }

    @Test
    fun only_content_uris_are_kept() {
        val uris = listOf(
            "content://media/external/images/1",
            "file:///data/data/org.overcuriousity.bitvault/files/datastore/settings.preferences_pb",
            "file:///data/data/org.overcuriousity.bitvault/shared_prefs/secrets.xml",
            "android.resource://org.overcuriousity.bitvault/raw/x",
            "http://example.org/x",
            "CONTENT://media/2",
            "no-scheme",
            "content://com.example.fileprovider/doc.pdf",
        )
        val (kept, dropped) = keepShareable(uris, ::scheme)
        assertEquals(listOf("content://media/external/images/1", "content://com.example.fileprovider/doc.pdf"), kept)
        assertEquals(6, dropped)
    }

    @Test
    fun null_scheme_is_not_shareable() {
        assertFalse(isShareableScheme(null))
        assertFalse(isShareableScheme("file"))
        assertTrue(isShareableScheme("content"))
    }

    @Test
    fun only_dropped_uris_make_the_share_unreadable() {
        assertTrue(unreadable(text = null, keptFiles = 0, dropped = 1))
        assertFalse(unreadable(text = "hello", keptFiles = 0, dropped = 1))
        assertFalse(unreadable(text = null, keptFiles = 1, dropped = 1))
        // Nothing came at all: that is the "nothing shared" case, not this one.
        assertFalse(unreadable(text = null, keptFiles = 0, dropped = 0))
    }
}
