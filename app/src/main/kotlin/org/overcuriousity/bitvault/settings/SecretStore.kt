package org.overcuriousity.bitvault.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals and opens a value; the key never leaves its implementation. */
interface Sealer {
    fun seal(plain: ByteArray): ByteArray
    fun open(sealed: ByteArray): ByteArray?
}

/** AES-256-GCM with a non-exportable AndroidKeyStore key; output is IV (12) + ciphertext. */
class KeystoreSealer(private val alias: String = "uploader-password") : Sealer {
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    override fun seal(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return c.iv + c.doFinal(plain)
    }

    override fun open(sealed: ByteArray): ByteArray? = runCatching {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed.copyOfRange(0, 12)))
        c.doFinal(sealed, 12, sealed.size - 12)
    }.getOrNull()
}

/** Keeps the uploader password encrypted in private SharedPreferences. Never logs the value. */
class SecretStore internal constructor(
    private val prefs: android.content.SharedPreferences,
    private val sealer: Sealer,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences("secrets", Context.MODE_PRIVATE),
        KeystoreSealer(),
    )

    fun uploaderPassword(): String? {
        val b64 = prefs.getString(KEY, null) ?: return null
        val sealed = runCatching { Base64.decode(b64, Base64.NO_WRAP) }.getOrNull() ?: return null
        return sealer.open(sealed)?.toString(Charsets.UTF_8)
    }

    fun setUploaderPassword(v: String?) {
        val e = prefs.edit()
        if (v.isNullOrEmpty()) {
            e.remove(KEY)
        } else {
            e.putString(KEY, Base64.encodeToString(sealer.seal(v.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP))
        }
        e.apply()
    }

    private companion object {
        const val KEY = "uploader_password"
    }
}

/** True when every character is printable ASCII (0x20–0x7E), all an HTTP header value may carry. */
fun isPlainAscii(s: CharSequence): Boolean = s.all { it in '\u0020'..'\u007e' }
