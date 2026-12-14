package org.overcuriousity.bitvault.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.overcuriousity.bitvault.api.ApiError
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

    private fun damaged(r: PasteRead, pw: String = "pw") {
        try {
            openedSecret(r, pw.toCharArray())
            fail("expected Damaged")
        } catch (e: ApiError) {
            assertEquals(ApiError.Damaged, e)
        }
    }

    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    @Test fun damaged_bad_base64() = damaged(read(content = "!!not base64!!", encrypted = true))

    @Test fun damaged_non_json() = damaged(read(content = sealed("plain words", "pw"), encrypted = true))

    @Test fun damaged_without_text() = damaged(read(content = sealed("""{"files":[]}""", "pw"), encrypted = true))

    @Test fun damaged_non_string_file_name() = damaged(read(content = sealed("""{"text":"x","files":[null]}""", "pw"), encrypted = true))

    @Test fun damaged_unsupported_iterations() {
        val c = Base64.getDecoder().decode(sealed("""{"text":"x","files":[]}""", "pw"))
        c[6] = 0
        c[7] = 0
        c[8] = 0
        c[9] = 1
        damaged(read(content = b64(c), encrypted = true))
    }
}
