package org.overcuriousity.bitvault.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.overcuriousity.bitvault.api.FileItem
import org.overcuriousity.bitvault.api.PasteRead
import org.overcuriousity.bitvault.crypto.Bvc
import org.overcuriousity.bitvault.crypto.WrongPassword
import java.util.Base64

class OpenedTest {
    private fun read(
        content: String = "hi",
        kind: String = "text",
        files: List<FileItem> = emptyList(),
        short: String? = null,
        encrypted: Boolean = false,
    ) = PasteRead("a-b-c", "https://x/a-b-c", short, "unlisted", kind, 5L, 0, true, encrypted, content, files)

    @Test fun plain_text() {
        val o = opened(read())
        assertEquals(Opened("a-b-c", "https://x/a-b-c", "hi", false, emptyList(), true, 5L), o)
    }

    @Test fun url_kind_and_short_link() {
        val o = opened(read(content = "https://e.org", kind = "url", short = "https://x/s"))
        assertTrue(o.isLink)
        assertEquals("https://x/s", o.link)
    }

    @Test fun file_names() {
        assertEquals(listOf("a.txt", "b"), opened(read(files = listOf(FileItem("a.txt", 1), FileItem("b", 2)))).fileNames)
    }

    private fun sealed(json: String, pw: String) = Base64.getEncoder().encodeToString(Bvc.seal(pw.toCharArray(), json.toByteArray(Charsets.UTF_8)))

    @Test fun secret_round_trip() {
        val o = openedSecret(read(content = sealed("""{"text":"hi","files":["a.txt"]}""", "pw"), encrypted = true), "pw".toCharArray())
        assertEquals("hi", o.text)
        assertEquals(listOf("a.txt"), o.fileNames)
        assertFalse(o.isLink)
    }

    @Test fun secret_wrong_password() {
        val r = read(content = sealed("""{"text":"hi","files":[]}""", "pw"), encrypted = true)
        try {
            openedSecret(r, "nope".toCharArray())
            fail("expected WrongPassword")
        } catch (e: WrongPassword) {
            // expected
        }
    }

    @Test fun secret_envelope_escaping() {
        val text = "say \"hi\"\nline\\two äö ☃"
        val json = kotlinx.serialization.json.buildJsonObject {
            put("text", kotlinx.serialization.json.JsonPrimitive(text))
            put("files", kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive("ä \"x\".txt"))))
        }.toString()
        val o = openedSecret(read(content = sealed(json, "pw"), encrypted = true), "pw".toCharArray())
        assertEquals(text, o.text)
        assertEquals(listOf("ä \"x\".txt"), o.fileNames)
    }
}
