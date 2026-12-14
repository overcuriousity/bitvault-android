package org.overcuriousity.bitvault.crypto

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64

class BvcTest {
    private fun fixture(name: String): JsonObject {
        val text = javaClass.getResourceAsStream("/fixtures/$name")!!.use { it.readBytes().decodeToString() }
        return Json.parseToJsonElement(text).jsonObject
    }

    private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content
    private fun b64(text: String): ByteArray = Base64.getDecoder().decode(text)
    private fun hex(text: String): ByteArray = ByteArray(text.length / 2) { text.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    /** Every case of a fixture opens to its plaintext, and its verifier matches. */
    private fun checkFixture(f: JsonObject) {
        val password = f.str("password").toCharArray()
        if ("container_b64" in f) {
            assertArrayEquals(b64(f.str("plain_b64")), Bvc.open(password, b64(f.str("container_b64"))))
        }
        val cases = f.getValue("cases").jsonArray
        assertTrue(cases.isNotEmpty())
        for (c in cases) {
            val case = c.jsonObject
            assertArrayEquals(b64(case.str("plain_b64")), Bvc.open(password, b64(case.str("container_b64"))))
        }
        assertEquals(f.str("verifier_hex"), Bvc.verifier(password, hex(f.str("verifier_salt_hex"))).hex())
    }

    @Test
    fun opens_the_js_fixture() = checkFixture(fixture("alg2.json"))

    @Test
    fun opens_the_rust_fixture() = checkFixture(fixture("rust-alg2.json"))

    @Test
    fun nfd_password_opens_like_nfc() {
        val d = fixture("alg2.json").getValue("decomposed").jsonObject
        assertNotEquals(d.str("password_nfd"), d.str("password_nfc"))
        val container = b64(d.str("container_b64"))
        val plain = b64(d.str("plain_b64"))
        assertArrayEquals(plain, Bvc.open(d.str("password_nfd").toCharArray(), container))
        assertArrayEquals(plain, Bvc.open(d.str("password_nfc").toCharArray(), container))
    }

    @Test
    fun round_trips_chunk_boundaries() {
        val password = "round trip ✓".toCharArray()
        for (size in listOf(0, 1, 65_535, 65_536, 65_537, 131_072)) {
            val plain = ByteArray(size) { (it * 31 + 7).toByte() }
            val sealed = Bvc.seal(password, plain)
            assertEquals("size $size", Bvc.sealedLength(size.toLong()), sealed.size.toLong())
            assertArrayEquals("size $size", plain, Bvc.open(password, sealed))

            // The streaming form writes the same layout and reports its length.
            val out = ByteArrayOutputStream()
            val written = Bvc.seal(password, ByteArrayInputStream(plain), out)
            assertEquals(Bvc.sealedLength(size.toLong()), written)
            assertArrayEquals(plain, Bvc.open(password, out.toByteArray()))
        }
    }

    @Test
    fun sealed_length_matches_the_format() {
        assertEquals(33L + 16, Bvc.sealedLength(0))
        assertEquals(33L + 65_536 + 16, Bvc.sealedLength(65_536))
        assertEquals(33L + 65_537 + 32, Bvc.sealedLength(65_537))
    }

    @Test
    fun wrong_password_and_tampering_fail() {
        val password = "right".toCharArray()
        val sealed = Bvc.seal(password, "hello".encodeToByteArray())
        assertThrows(WrongPassword::class.java) { Bvc.open("wrong".toCharArray(), sealed) }

        val flipped = sealed.copyOf().also { it[33] = (it[33].toInt() xor 1).toByte() }
        assertThrows(WrongPassword::class.java) { Bvc.open(password, flipped) }

        // 1 000 iterations, below the floor: refused before any derivation.
        val cheap = sealed.copyOf().also {
            it[6] = 0
            it[7] = 0
            it[8] = 0x03
            it[9] = 0xe8.toByte()
        }
        assertThrows(UnsupportedFormat::class.java) { Bvc.open(password, cheap) }

        val badMagic = sealed.copyOf().also { it[0] = 'X'.code.toByte() }
        assertThrows(UnsupportedFormat::class.java) { Bvc.open(password, badMagic) }
        assertThrows(UnsupportedFormat::class.java) { Bvc.open(password, sealed.copyOf(40)) }
    }

    @Test
    fun writes_kotlin_fixture() {
        assumeTrue(System.getenv("BITVAULT_WRITE_FIXTURES") == "1")
        val password = "pässwörd 🔑"
        val salt = ByteArray(16) { 0xa5.toByte() }
        val enc = Base64.getEncoder()
        val fixture = buildJsonObject {
            put("password", password)
            put("verifier_salt_hex", salt.hex())
            put("verifier_hex", Bvc.verifier(password.toCharArray(), salt).hex())
            put(
                "cases",
                buildJsonArray {
                    for (size in listOf(0, 5, 65_536, 70_000)) {
                        val plain = ByteArray(size) { (it * 131 + size).toByte() }
                        add(
                            buildJsonObject {
                                put("container_b64", enc.encodeToString(Bvc.seal(password.toCharArray(), plain)))
                                put("plain_b64", enc.encodeToString(plain))
                            },
                        )
                    }
                },
            )
        }
        val out = File("build/kotlin-alg2.json")
        out.writeText(Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), fixture) + "\n")
        // What was written opens again, the same way bitvault's tests will read it.
        checkFixture(Json.parseToJsonElement(out.readText()).jsonObject)
    }
}
