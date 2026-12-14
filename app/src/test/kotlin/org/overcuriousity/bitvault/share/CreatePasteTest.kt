package org.overcuriousity.bitvault.share

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.overcuriousity.bitvault.api.Api
import org.overcuriousity.bitvault.api.ApiError
import org.overcuriousity.bitvault.api.Options
import org.overcuriousity.bitvault.api.ServerConfig
import org.overcuriousity.bitvault.api.SharedFile
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

class CreatePasteTest {
    private lateinit var server: MockWebServer
    private lateinit var create: CreatePaste

    private val createdJson =
        """{"id":1,"words":"a-b-c","url":"https://x/a-b-c","short_url":null,"expires_at":null,"privacy":"unlisted"}"""

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        create = CreatePaste(Api(server.url("/"), { null }, OkHttpClient()))
    }

    @After fun tearDown() = server.close()

    private fun config(text: Long = 1024, file: Long = 10, secret: Long = 2) = ServerConfig(
        "T", "2026.12.1", listOf("unlisted", "secret"), "unlisted", listOf("1hour"), "1hour", 0, true,
        emptyList(), false, null, file, secret, text, 600000,
    )

    private fun opts(privacy: String = "unlisted") = Options(privacy, "1hour", 0, null, null)
    private fun file(size: Long?, open: () -> InputStream = { ByteArrayInputStream(ByteArray(0)) }) = SharedFile("f.bin", size, open)

    private fun limitError(block: suspend () -> Unit): LimitError = try {
        runBlocking { block() }
        fail("expected LimitError")
        throw AssertionError()
    } catch (e: LimitError) {
        e
    }

    @Test fun limits_are_checked_before_upload() {
        val mb = 1L shl 20
        val e1 = limitError { create(Incoming("x".repeat(2048), emptyList()), config(), opts(), null) {} }
        assertEquals("The text can be at most 1 KB.", e1.message)
        val e2 = limitError { create(Incoming(null, listOf(file(3 * mb))), config(), opts("secret"), "pw".toCharArray()) {} }
        assertEquals("Secret files can be at most 2 MB.", e2.message)
        val e3 = limitError { create(Incoming(null, listOf(file(6 * mb), file(6 * mb))), config(), opts(), null) {} }
        assertEquals("Files can be at most 10 MB together.", e3.message)
        assertEquals(0, server.requestCount)
    }

    @Test fun multibyte_text_is_measured_in_utf8_bytes() {
        limitError { create(Incoming("ä".repeat(600), emptyList()), config(), opts(), null) {} }
        assertEquals(0, server.requestCount)
    }

    @Test fun unknown_size_skips_the_check_and_does_not_crash() {
        server.enqueue(MockResponse.Builder().code(201).body(createdJson).build())
        val c = runBlocking { create(Incoming(null, listOf(file(null))), config(), opts(), null) {} }
        assertEquals("a-b-c", c.words)
    }

    @Test fun unreadable_uri_fails_cleanly() {
        server.enqueue(MockResponse.Builder().code(201).body(createdJson).build())
        val bad = file(100) {
            object : InputStream() {
                override fun read(): Int = throw IOException("gone")
            }
        }
        try {
            runBlocking { create(Incoming(null, listOf(bad)), config(), opts(), null) {} }
            fail("expected error")
        } catch (e: ApiError) {
            assertEquals(ApiError.FileUnreadable, e)
        }
    }

    @Test fun password_is_wiped_after_create() {
        server.enqueue(MockResponse.Builder().code(201).body(createdJson).build())
        val pw = "hunter2".toCharArray()
        runBlocking { create(Incoming("hi", emptyList()), config(), opts("secret"), pw) {} }
        assertTrue(pw.all { it == '\u0000' })
    }

    @Test fun password_is_wiped_on_limit_error() {
        val pw = "hunter2".toCharArray()
        limitError { create(Incoming("x".repeat(5000), emptyList()), config(), opts("private"), pw) {} }
        assertTrue(pw.all { it == '\u0000' })
    }

    @Test fun shared_file_defaults_name_and_drops_bad_size() {
        val f = sharedFile(null, -1L) { ByteArrayInputStream(ByteArray(0)) }
        assertEquals("file", f.name)
        assertEquals(null, f.size)
        val g = sharedFile("a.txt", 5L) { ByteArrayInputStream(ByteArray(0)) }
        assertEquals("a.txt", g.name)
        assertEquals(5L, g.size)
    }
}
