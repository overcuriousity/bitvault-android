package org.overcuriousity.bitvault.api

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.overcuriousity.bitvault.crypto.Bvc
import java.io.ByteArrayInputStream
import java.io.IOException
import javax.net.ssl.SSLHandshakeException

class ApiTest {
    private lateinit var server: MockWebServer
    private var uploader: String? = null
    private lateinit var api: Api

    private val latin1 = Charsets.ISO_8859_1
    private val configJson = """{"title":"T","version":"2026.12.1","privacy_levels":["public","secret"],
        "default_privacy":"unlisted","expiry_choices":["1hour","never"],"default_expiry":"1hour",
        "default_burn_after":0,"editable":true,"syntax_choices":[{"value":"plain","label":"Plain"}],
        "uploader_password_required":false,"short_url":null,"max_file_mb":10,"max_secret_file_mb":5,
        "text_limit_bytes":1048576,"kdf_iterations":600000,"future_key":1}"""
    private val createdJson =
        """{"id":1,"words":"a-b-c","url":"https://x/a-b-c","short_url":null,"expires_at":null,"privacy":"unlisted"}"""

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        api = Api(server.url("/"), { uploader }, OkHttpClient())
    }

    @After fun tearDown() = server.close()

    private fun opts(privacy: String = "unlisted") = Options(privacy, "1hour", 0, null, null)

    private class Part(val name: String, val filename: String?, val contentType: String?, val body: ByteArray) {
        val text get() = String(body, Charsets.UTF_8)
    }

    private fun parts(r: RecordedRequest): List<Part> {
        val ct = r.headers["Content-Type"]!!
        val boundary = "--" + ct.substringAfter("boundary=")
        val raw = r.body!!.toByteArray().toString(latin1)
        return raw.split(boundary).drop(1).filter { !it.startsWith("--") }.map { chunk ->
            val body = chunk.removePrefix("\r\n")
            val head = body.substringBefore("\r\n\r\n")
            val content = body.substringAfter("\r\n\r\n").removeSuffix("\r\n")
            val disp = head.lines().first { it.startsWith("Content-Disposition", true) }
            Part(
                Regex("""name="([^"]*)"""").find(disp)!!.groupValues[1],
                Regex("""filename="([^"]*)"""").find(disp)?.groupValues?.get(1),
                head.lines().firstOrNull { it.startsWith("Content-Type", true) }?.substringAfter(": "),
                content.toByteArray(latin1),
            )
        }
    }

    private fun error(status: Int, code: String, message: String) = MockResponse.Builder().code(status).body("""{"error":{"code":"$code","message":"$message"}}""").build()

    private fun failure(block: suspend () -> Unit): ApiError {
        try {
            runBlocking { block() }
        } catch (e: ApiError) {
            return e
        }
        fail("expected ApiError")
        throw IllegalStateException()
    }

    @Test fun config_parses_and_404_is_too_old() {
        server.enqueue(MockResponse.Builder().body(configJson).build())
        val c = runBlocking { api.config() }
        assertEquals("T", c.title)
        assertEquals(listOf("public", "secret"), c.privacyLevels)
        assertEquals(600000, c.kdfIterations)
        assertNull(c.shortUrl)
        assertEquals("/api/v1/config", server.takeRequest().url.encodedPath)

        server.enqueue(MockResponse.Builder().code(404).build())
        assertEquals(ApiError.TooOld, failure { api.config() })
    }

    @Test fun plain_text_create_sends_json() {
        server.enqueue(MockResponse.Builder().body(createdJson).build())
        uploader = "up"
        val c = runBlocking { api.create("hello", emptyList(), opts(), null) }
        assertEquals("a-b-c", c.words)
        val r = server.takeRequest()
        assertEquals("POST", r.method)
        assertEquals("/api/v1/pastes", r.url.encodedPath)
        assertEquals("up", r.headers["X-Uploader-Password"])
        assertTrue(r.headers["Content-Type"]!!.startsWith("application/json"))
        val body = r.body!!.utf8()
        assertEquals(
            """{"content":"hello","privacy":"unlisted","expiry":"1hour","burn_after_reads":0}""",
            body,
        )

        server.enqueue(MockResponse.Builder().body(createdJson).build())
        uploader = null
        runBlocking { api.create("hello", emptyList(), opts(), null) }
        assertNull(server.takeRequest().headers["X-Uploader-Password"])
    }

    @Test fun private_text_json_carries_password() {
        server.enqueue(MockResponse.Builder().body(createdJson).build())
        runBlocking { api.create("t", emptyList(), opts("private"), "pw".toCharArray()) }
        assertTrue(server.takeRequest().body!!.utf8().contains(""""password":"pw""""))
    }

    @Test fun files_create_sends_multipart_privacy_first() {
        server.enqueue(MockResponse.Builder().body(createdJson).build())
        val f = SharedFile("a.txt", 3) { ByteArrayInputStream("abc".toByteArray()) }
        runBlocking { api.create("hi", listOf(f), opts("private"), "pw".toCharArray()) }
        val p = parts(server.takeRequest())
        assertEquals(listOf("privacy", "expiry", "burn_after_reads", "content", "password", "file"), p.map { it.name })
        assertEquals("private", p[0].text)
        assertEquals("a.txt", p.last().filename)
        assertEquals("abc", p.last().text)
    }

    @Test fun files_create_without_text_omits_content() {
        server.enqueue(MockResponse.Builder().body(createdJson).build())
        val f = SharedFile("a.txt", null) { ByteArrayInputStream("abc".toByteArray()) }
        runBlocking { api.create(null, listOf(f), opts(), null) }
        assertEquals(listOf("privacy", "expiry", "burn_after_reads", "file"), parts(server.takeRequest()).map { it.name })
    }

    @Test fun secret_create_part_order_and_no_plaintext() {
        server.enqueue(MockResponse.Builder().body(createdJson).build())
        uploader = "up"
        val pw = "correct horse".toCharArray()
        val fileBytes = ByteArray(70_000) { (it % 251).toByte() }
        val f = SharedFile("a.txt", fileBytes.size.toLong()) { ByteArrayInputStream(fileBytes) }
        val seen = mutableListOf<Progress>()
        runBlocking { api.createSecret("hi", listOf(f), opts("secret"), pw) { seen += it } }
        val r = server.takeRequest()
        assertEquals("up", r.headers["X-Uploader-Password"])
        val raw = r.body!!.toByteArray().toString(latin1)
        val p = parts(r)
        assertEquals(
            listOf("privacy", "expiry", "burn_after_reads", "content_container", "verifier_salt", "verifier", "file"),
            p.map { it.name },
        )
        assertEquals("secret", p[0].text)
        val cc = p[3]
        assertEquals("content", cc.filename)
        assertEquals("application/octet-stream", cc.contentType)
        assertEquals("""{"text":"hi","files":["a.txt"]}""", String(Bvc.open(pw, cc.body)))
        val salt = p[4].text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertEquals(16, salt.size)
        assertEquals(p[4].text, p[4].text.lowercase())
        assertEquals(p[5].text, Bvc.verifier(pw, salt).joinToString("") { "%02x".format(it) })
        assertEquals("", p[6].filename)
        assertArrayEquals(fileBytes, Bvc.open(pw, p[6].body))
        val all = raw
        for (secret in listOf("hi\"", "a.txt", "correct horse", "content\"; filename=\"a")) {
            assertFalse(secret, all.contains(secret))
        }
        // Content, verifier, then the one file: three key derivations.
        assertEquals(
            listOf(Progress.Deriving(1, 3), Progress.Deriving(2, 3), Progress.Deriving(3, 3)),
            seen.filterIsInstance<Progress.Deriving>(),
        )
        assertTrue(seen.last() is Progress.Uploading)
    }

    @Test fun secret_without_text_uses_empty_text() {
        server.enqueue(MockResponse.Builder().body(createdJson).build())
        val pw = "pw".toCharArray()
        runBlocking { api.createSecret(null, emptyList(), opts("secret"), pw) {} }
        val p = parts(server.takeRequest())
        assertEquals("""{"text":"","files":[]}""", String(Bvc.open(pw, p[3].body)))
    }

    @Test fun errors_map() {
        val cases = listOf(
            error(403, "FORBIDDEN", "no") to ApiError.UploaderPassword,
            error(413, "TOO_LARGE", "big") to ApiError.TooLarge,
            error(429, "TOO_MANY_ATTEMPTS", "slow") to ApiError.RateLimited,
            error(500, "INTERNAL", "boom") to ApiError.Server,
        )
        for ((resp, expected) in cases) {
            server.enqueue(resp)
            assertEquals(expected, failure { api.create("x", emptyList(), opts(), null) })
        }
        assertEquals("That is too large for this server. Share less, or fewer files at once.", ApiError.TooLarge.message)
        server.enqueue(error(422, "INVALID", "That expiry is not offered."))
        val e = failure { api.create("x", emptyList(), opts(), null) }
        assertEquals("That expiry is not offered.", (e as ApiError.Invalid).serverMessage)
        assertEquals("That expiry is not offered.", e.message)
    }

    @Test fun non_ascii_uploader_password_is_uploader_password_error_without_a_request() {
        uploader = "Passwört"
        assertEquals(ApiError.UploaderPassword, failure { api.create("x", emptyList(), opts(), null) })
        assertEquals(0, server.requestCount)
    }

    @Test fun uploader_password_goes_only_with_create() {
        uploader = "up"
        server.enqueue(MockResponse.Builder().body(configJson).build())
        runBlocking { api.config() }
        assertNull(server.takeRequest().headers["X-Uploader-Password"])
        server.enqueue(MockResponse.Builder().code(404).build())
        runBlocking { api.lookup("a b c") }
        assertNull(server.takeRequest().headers["X-Uploader-Password"])
        server.enqueue(MockResponse.Builder().body(readJson).build())
        runBlocking { api.read("a-b-c", null) }
        assertNull(server.takeRequest().headers["X-Uploader-Password"])
        server.enqueue(MockResponse.Builder().body(createdJson).build())
        runBlocking { api.create("t", emptyList(), opts(), null) }
        assertEquals("up", server.takeRequest().headers["X-Uploader-Password"])
    }

    @Test fun transport_errors_map() {
        val tls = Api(server.url("/"), { null }, OkHttpClient.Builder().addInterceptor { throw SSLHandshakeException("x") }.build())
        assertEquals(ApiError.Unreachable, failure { tls.config() }) // a bare handshake failure is not a certificate problem
        val down = Api(server.url("/"), { null }, OkHttpClient.Builder().addInterceptor { throw IOException("down") }.build())
        assertEquals(ApiError.Unreachable, failure { down.config() })
    }

    @Test fun file_open_runtime_exception_is_file_unreadable() {
        val f = SharedFile("a.txt", 3) { throw SecurityException("revoked") }
        assertEquals(ApiError.FileUnreadable, failure { api.create(null, listOf(f), opts(), null) })
        val g = SharedFile("a.txt", 3) { throw SecurityException("revoked") }
        assertEquals(
            ApiError.FileUnreadable,
            failure { api.createSecret(null, listOf(g), opts("secret"), "pw".toCharArray()) {} },
        )
    }

    private fun brokenStream() = object : java.io.InputStream() {
        override fun read(): Int = throw IOException("provider died")
        override fun read(b: ByteArray, off: Int, len: Int): Int = throw IOException("provider died")
    }

    @Test fun file_read_io_failure_is_file_unreadable() {
        val f = SharedFile("a.txt", 3) { brokenStream() }
        assertEquals(ApiError.FileUnreadable, failure { api.create(null, listOf(f), opts(), null) })
        val g = SharedFile("a.txt", 3) { brokenStream() }
        assertEquals(
            ApiError.FileUnreadable,
            failure { api.createSecret(null, listOf(g), opts("secret"), "pw".toCharArray()) {} },
        )
    }

    @Test fun ssl_transport_failure_is_unreachable_and_cert_failure_is_certificate() {
        fun apiThrowing(e: IOException) = Api(server.url("/"), { null }, OkHttpClient.Builder().addInterceptor { throw e }.build())
        assertEquals(ApiError.Unreachable, failure { apiThrowing(javax.net.ssl.SSLException("Connection reset")).config() })
        val cert = SSLHandshakeException("x").also {
            it.initCause(java.security.cert.CertPathValidatorException("untrusted"))
        }
        assertEquals(ApiError.Certificate, failure { apiThrowing(cert).config() })
        assertEquals(
            ApiError.Certificate,
            failure { apiThrowing(javax.net.ssl.SSLPeerUnverifiedException("host")).config() },
        )
    }

    @Test fun redirects_are_not_followed() {
        val other = MockWebServer().also { it.start() }
        try {
            other.enqueue(MockResponse.Builder().body(createdJson).build())
            uploader = "up"
            server.enqueue(
                MockResponse.Builder().code(307).addHeader("Location", other.url("/api/v1/pastes").toString()).build(),
            )
            assertEquals(ApiError.Redirected, failure { api.create("t", emptyList(), opts("private"), "pw".toCharArray()) })
            assertEquals(0, other.requestCount)
            server.enqueue(MockResponse.Builder().code(301).addHeader("Location", "https://elsewhere/").build())
            assertEquals(ApiError.Redirected, failure { api.config() })
        } finally {
            other.close()
        }
    }

    @Test fun file_bodies_are_one_shot() {
        val f = SharedFile("a", 1) { ByteArrayInputStream(ByteArray(1)) }
        assertTrue(Api.PlainBody(f).isOneShot())
        assertTrue(Api.SealedBody(f, "pw".toCharArray()) {}.isOneShot())
        assertTrue(Api.CountingBody(Api.PlainBody(f)) {}.isOneShot())
    }

    private val readJson = """{"id":1,"words":"a-b-c","url":"https://x/a-b-c","short_url":null,"privacy":"unlisted","kind":"text",
        "syntax":null,"editable":false,"created_at":1,"expires_at":null,"burn_after_reads":0,"burned":false,
        "encrypted":false,"content":"hi","files":[{"name":"a.txt","size":3,"url":"u"}],"future":1}"""

    @Test fun lookup_posts_json_and_maps_404_to_null() {
        server.enqueue(MockResponse.Builder().body("""{"words":"a-b-c","url":"https://x/a-b-c","short_url":null}""").build())
        val found = runBlocking { api.lookup("a b c \"q\"") }
        assertEquals(Found("a-b-c", "https://x/a-b-c", null), found)
        val r = server.takeRequest()
        assertEquals("POST", r.method)
        assertEquals("/api/v1/lookup", r.url.encodedPath)
        assertEquals("""{"text":"a b c \"q\""}""", r.body!!.utf8())
        server.enqueue(MockResponse.Builder().code(404).body("""{"error":{"code":"NOT_FOUND","message":"x"}}""").build())
        assertNull(runBlocking { api.lookup("zzz") })
        server.enqueue(MockResponse.Builder().code(429).build())
        assertEquals(ApiError.RateLimited, failure { api.lookup("zzz") })
    }

    @Test fun lookup_skips_long_text() {
        assertNull(runBlocking { api.lookup("a".repeat(513)) })
        assertNull(runBlocking { api.lookup("\u00e4".repeat(257)) })
        assertEquals(0, server.requestCount)
    }

    @Test fun read_sends_utf8_password_header() {
        server.enqueue(MockResponse.Builder().body(readJson).build())
        val read = runBlocking { api.read("a-b-c", "p\u00e4sswort".toCharArray()) }
        assertEquals("hi", read.content)
        assertEquals(listOf(FileItem("a.txt", 3)), read.files)
        val r = server.takeRequest()
        assertEquals("GET", r.method)
        assertEquals("/api/v1/pastes/a-b-c", r.url.encodedPath)
        val raw = r.headers.values("X-Paste-Password").single()
        assertEquals("p\u00e4sswort", raw) // MockWebServer decodes header bytes as UTF-8; Latin-1 would show two characters for ä
        server.enqueue(MockResponse.Builder().body(readJson).build())
        runBlocking { api.read("a-b-c", null) }
        assertNull(server.takeRequest().headers["X-Paste-Password"])
    }

    @Test fun read_maps_401_403_404() {
        server.enqueue(MockResponse.Builder().code(401).body("""{"error":{"code":"PASSWORD_REQUIRED","message":"x"}}""").build())
        assertEquals(ApiError.PasswordRequired, failure { api.read("a-b-c", null) })
        server.enqueue(MockResponse.Builder().code(403).body("""{"error":{"code":"WRONG_PASSWORD","message":"x"}}""").build())
        assertEquals(ApiError.WrongPassword, failure { api.read("a-b-c", "x".toCharArray()) })
        server.enqueue(MockResponse.Builder().code(404).body("""{"error":{"code":"NOT_FOUND","message":"x"}}""").build())
        assertEquals(ApiError.NotFound, failure { api.read("a-b-c", null) })
    }

    @Test fun read_refuses_control_characters_in_the_password() {
        // A line break would end the header and could start another; no paste password has one.
        assertEquals(ApiError.WrongPassword, failure { api.read("a-b-c", "a\r\nX-Evil: 1".toCharArray()) })
        assertEquals(ApiError.WrongPassword, failure { api.read("a-b-c", "a\u0000b".toCharArray()) })
        assertEquals(ApiError.WrongPassword, failure { api.read("a-b-c", "a\u007fb".toCharArray()) })
        assertEquals(0, server.requestCount)
        // A tab may stand in a header value.
        server.enqueue(MockResponse.Builder().body(readJson).build())
        runBlocking { api.read("a-b-c", "a\tb".toCharArray()) }
        assertEquals("a\tb", server.takeRequest().headers["X-Paste-Password"])
    }
}
