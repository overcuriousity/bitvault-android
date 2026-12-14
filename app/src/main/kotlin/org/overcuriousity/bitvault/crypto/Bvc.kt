package org.overcuriousity.bitvault.crypto

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Any failure to open a container. */
sealed class BvcException(message: String) : Exception(message)

/** A tag failed: a wrong password, or altered bytes. */
class WrongPassword : BvcException("That password does not open this paste.")

/** Not a BVC alg 2 container this app accepts. */
class UnsupportedFormat : BvcException("This paste was saved in a format this app cannot read.")

/**
 * bitvault's `BVC` container, alg 2, byte for byte as `assets/js/crypto.js` and
 * `src/domain/crypto.rs` in bitvault write it:
 *
 * `"BVC" | 0x01 | alg 2 | kdf 2 | iterations u32 BE | salt 16 | nonce prefix 7 | chunks`
 *
 * Each chunk holds 65 536 plaintext bytes (the last 0–65 536) and its 16-byte AES-GCM tag, sealed
 * with nonce `prefix ‖ counter u32 BE ‖ last-chunk flag` and the whole header as associated data.
 * Empty plaintext is one empty final chunk; an exact multiple of 65 536 ends with a full final chunk.
 *
 * Keys: PBKDF2-HMAC-SHA256 over the NFC-normalised UTF-8 password → 64 bytes, [0,32) the AES key,
 * [32,64) the verifier HMAC key. Passwords arrive as `CharArray`s the caller owns and wipes; every
 * byte copy made here is wiped before returning.
 */
object Bvc {
    const val ITERATIONS = 600_000
    /** bitvault's ceiling, so a crafted header cannot make this phone spin for minutes. */
    const val MAX_ITERATIONS = 6_000_000
    const val CHUNK_LEN = 65_536
    const val HEADER_LEN = 33
    const val TAG_LEN = 16

    private val MAGIC = byteArrayOf(0x42, 0x56, 0x43)
    private const val VERSION: Byte = 0x01
    private const val ALG_AES256_GCM: Byte = 2
    private const val KDF_PBKDF2_SHA256: Byte = 2
    private const val SALT_LEN = 16
    private const val PREFIX_LEN = 7
    private const val CT_CHUNK_LEN = CHUNK_LEN + TAG_LEN
    private val VERIFIER_CONTEXT = "bitvault-delete".encodeToByteArray()

    private val random = SecureRandom()

    class Keys(val aes: SecretKey, val hmac: SecretKey)

    /**
     * PBKDF2-HMAC-SHA256(NFC(password) as UTF-8, salt, iterations) → 64 bytes, split into keys.
     *
     * PBKDF2 is computed here over `Mac("HmacSHA256")` rather than through
     * `SecretKeyFactory("PBKDF2WithHmacSHA256")`, because that factory takes chars and how it
     * turns them into bytes is up to the provider (some Android ones have kept only the low
     * eight bits). Hashing the UTF-8 bytes ourselves gives the same key everywhere.
     */
    fun deriveKeys(password: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): Keys {
        val pass = passwordBytes(password)
        val bits = try {
            pbkdf2(pass, salt, iterations, 64)
        } finally {
            pass.fill(0)
        }
        try {
            // SecretKeySpec copies its bytes, so the derived material can be wiped at once.
            return Keys(
                aes = SecretKeySpec(bits, 0, 32, "AES"),
                hmac = SecretKeySpec(bits, 32, 32, "HmacSHA256"),
            )
        } finally {
            bits.fill(0)
        }
    }

    /** Seals `input` streaming to `output`; returns bytes written. Fresh salt and prefix. */
    fun seal(password: CharArray, input: InputStream, output: OutputStream): Long {
        val salt = ByteArray(SALT_LEN).also(random::nextBytes)
        return seal(deriveKeys(password, salt), salt, input, output)
    }

    fun seal(password: CharArray, plain: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(sealedLength(plain.size.toLong()).toInt())
        seal(password, ByteArrayInputStream(plain), out)
        return out.toByteArray()
    }

    /**
     * Seals with keys already derived from `salt`, so a caller that has derived them once
     * does not pay for PBKDF2 again. A fresh nonce prefix is drawn for every container.
     */
    internal fun seal(keys: Keys, salt: ByteArray, input: InputStream, output: OutputStream): Long {
        require(salt.size == SALT_LEN)
        val prefix = ByteArray(PREFIX_LEN).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_LEN)
            .put(MAGIC).put(VERSION).put(ALG_AES256_GCM).put(KDF_PBKDF2_SHA256)
            .putInt(ITERATIONS).put(salt).put(prefix)
            .array()
        output.write(header)
        var written = HEADER_LEN.toLong()

        // One chunk is read ahead, since only an empty next read says the current one is last.
        var current = ByteArray(CHUNK_LEN)
        var next = ByteArray(CHUNK_LEN)
        val sealed = ByteArray(CT_CHUNK_LEN)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        try {
            var currentLen = readFully(input, current)
            var counter = 0
            while (true) {
                val nextLen = if (currentLen < CHUNK_LEN) 0 else readFully(input, next)
                val last = nextLen == 0
                cipher.init(Cipher.ENCRYPT_MODE, keys.aes, GCMParameterSpec(128, nonce(prefix, counter, last)))
                cipher.updateAAD(header)
                val n = cipher.doFinal(current, 0, currentLen, sealed, 0)
                output.write(sealed, 0, n)
                written += n
                if (last) break
                counter++
                // u32 counter: 2^32 chunks is 256 TiB, far past anything this app uploads.
                check(counter != 0) { "container too large" }
                current = next.also { next = current }
                currentLen = nextLen
            }
        } finally {
            current.fill(0)
            next.fill(0)
            sealed.fill(0)
        }
        return written
    }

    /** `33 + n + max(1, ceil(n / 65 536)) * 16`. */
    fun sealedLength(plainLength: Long): Long {
        require(plainLength >= 0)
        val chunks = maxOf(1L, (plainLength + CHUNK_LEN - 1) / CHUNK_LEN)
        return HEADER_LEN + plainLength + chunks * TAG_LEN
    }

    /** Opens a container (the app only seals; this checks it). */
    fun open(password: CharArray, container: ByteArray): ByteArray {
        if (container.size < HEADER_LEN + TAG_LEN) throw UnsupportedFormat()
        for (i in MAGIC.indices) if (container[i] != MAGIC[i]) throw UnsupportedFormat()
        if (container[3] != VERSION || container[4] != ALG_AES256_GCM || container[5] != KDF_PBKDF2_SHA256) {
            throw UnsupportedFormat()
        }
        val header = container.copyOfRange(0, HEADER_LEN)
        val iterations = ByteBuffer.wrap(header, 6, 4).int.toLong() and 0xffffffffL
        if (iterations < ITERATIONS || iterations > MAX_ITERATIONS) throw UnsupportedFormat()
        val salt = header.copyOfRange(10, 10 + SALT_LEN)
        val prefix = header.copyOfRange(10 + SALT_LEN, HEADER_LEN)

        val bodyLen = container.size - HEADER_LEN
        // A final piece shorter than a tag cannot authenticate.
        val tail = bodyLen % CT_CHUNK_LEN
        if (tail in 1 until TAG_LEN) throw WrongPassword()
        val chunks = maxOf(1, (bodyLen + CT_CHUNK_LEN - 1) / CT_CHUNK_LEN)

        val keys = deriveKeys(password, salt, iterations.toInt())
        val out = ByteArray(bodyLen - chunks * TAG_LEN)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        var at = HEADER_LEN
        var outAt = 0
        for (i in 0 until chunks) {
            // Only the final chunk may be shorter than a full one, so length alone says which is last.
            val last = i == chunks - 1
            val len = if (last) container.size - at else CT_CHUNK_LEN
            cipher.init(Cipher.DECRYPT_MODE, keys.aes, GCMParameterSpec(128, nonce(prefix, i, last)))
            cipher.updateAAD(header)
            outAt += try {
                cipher.doFinal(container, at, len, out, outAt)
            } catch (_: AEADBadTagException) {
                out.fill(0)
                throw WrongPassword()
            }
            at += len
        }
        return out
    }

    /** The delete verifier: HMAC-SHA256(verifier key, "bitvault-delete"), 32 bytes. */
    fun verifier(password: CharArray, salt: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(deriveKeys(password, salt).hmac)
        return mac.doFinal(VERIFIER_CONTEXT)
    }

    private fun nonce(prefix: ByteArray, counter: Int, last: Boolean): ByteArray =
        ByteBuffer.allocate(12).put(prefix).putInt(counter).put(if (last) 1 else 0).array()

    /** Reads until `buf` is full or the stream ends; returns the bytes read. */
    private fun readFully(input: InputStream, buf: ByteArray): Int {
        var n = 0
        while (n < buf.size) {
            val r = input.read(buf, n, buf.size - n)
            if (r < 0) break
            n += r
        }
        return n
    }

    /** NFC, then UTF-8, without making a String when the password is already NFC. */
    private fun passwordBytes(password: CharArray): ByteArray {
        val chars = CharBuffer.wrap(password)
        val nfc: CharBuffer = if (Normalizer.isNormalized(chars, Normalizer.Form.NFC)) {
            chars
        } else {
            // The normalised String cannot be wiped; only a non-NFC password makes one.
            CharBuffer.wrap(Normalizer.normalize(chars, Normalizer.Form.NFC))
        }
        val encoded = Charsets.UTF_8.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .encode(nfc)
        val bytes = ByteArray(encoded.remaining())
        encoded.get(bytes)
        if (encoded.hasArray()) encoded.array().fill(0)
        return bytes
    }

    /** RFC 8018 PBKDF2 with HMAC-SHA256. */
    internal fun pbkdf2(password: ByteArray, salt: ByteArray, iterations: Int, length: Int): ByteArray {
        require(iterations >= 1 && length >= 1)
        val mac = Mac.getInstance("HmacSHA256")
        // An empty HMAC key is legal; SecretKeySpec refuses it, so it gets a zero byte, which
        // HMAC pads to the same block.
        mac.init(SecretKeySpec(if (password.isEmpty()) ByteArray(1) else password, "HmacSHA256"))
        val hLen = mac.macLength
        val out = ByteArray(length)
        val u = ByteArray(hLen)
        val t = ByteArray(hLen)
        var block = 1
        var at = 0
        try {
            while (at < length) {
                mac.update(salt)
                mac.update(ByteBuffer.allocate(4).putInt(block).array())
                mac.doFinal(u, 0)
                u.copyInto(t)
                for (j in 1 until iterations) {
                    mac.update(u)
                    mac.doFinal(u, 0)
                    for (k in 0 until hLen) t[k] = (t[k].toInt() xor u[k].toInt()).toByte()
                }
                val n = minOf(hLen, length - at)
                t.copyInto(out, at, 0, n)
                at += n
                block++
            }
        } finally {
            u.fill(0)
            t.fill(0)
        }
        return out
    }
}
