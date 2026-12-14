package org.overcuriousity.bitvault.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import okio.BufferedSink
import okio.ForwardingSink
import okio.buffer
import okio.source
import org.overcuriousity.bitvault.crypto.Bvc
import java.io.IOException
import java.io.InputStream
import java.security.SecureRandom
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class Options(
    val privacy: String,
    val expiry: String,
    val burnAfterReads: Int,
    val editable: Boolean?,
    val syntax: String?,
)

/** A file to share; `size` is null when unknown. `open` is called once per upload attempt. */
class SharedFile(val name: String, val size: Long?, val open: () -> InputStream)

sealed interface Progress {
    data class Deriving(val step: Int, val of: Int) : Progress
    data class Uploading(val sent: Long, val total: Long) : Progress
}

/**
 * Client for bitvault's /api/v1. Secret pastes are sealed here, so the server only ever receives
 * containers. `uploaderPassword` is read per request, so a change in Settings applies at once.
 */
class Api(
    private val baseUrl: HttpUrl,
    private val uploaderPassword: () -> String?,
    client: OkHttpClient,
) {
    // A redirect could carry the uploader password or a Private paste to another host.
    private val client = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    private val json = Json { ignoreUnknownKeys = true }
    private val octet = "application/octet-stream".toMediaType()
    private val random = SecureRandom()

    suspend fun config(): ServerConfig {
        val req = Request.Builder().url(url("config")).get().build()
        val (code, body) = call(req)
        if (code in 300..399) throw ApiError.Redirected
        if (code == 404) throw ApiError.TooOld
        if (code !in 200..299) throw errorFor(code, body)
        return decode(body)
    }

    /**
     * Looks for a paste whose words appear in `text`; null when none does. Text over 512 UTF-8
     * bytes is never sent: no three words fit in it that a shorter text would not hold.
     */
    suspend fun lookup(text: String): Found? {
        if (text.toByteArray(Charsets.UTF_8).size > LOOKUP_MAX_BYTES) return null
        val body = buildJsonObject { put("text", text) }.toString().toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url(url("lookup")).post(body).build()
        val (code, resp) = call(req)
        if (code in 300..399) throw ApiError.Redirected
        if (code == 404) return null
        if (code !in 200..299) throw errorFor(code, resp)
        return decode(resp)
    }

    /**
     * Reads a paste. `password` is for Private and Secret pastes; the caller wipes it. OkHttp takes
     * a header value only as a String, so one String copy of it exists until collected. It goes out
     * as raw UTF-8, which is how the server reads it.
     */
    suspend fun read(words: String, password: CharArray?): PasteRead {
        val builder = Request.Builder().url(url("pastes", words)).get()
        if (password != null) {
            // `addUnsafeNonAscii` does not check the value: a line break would end the header and
            // could start another. No paste password holds a control character (tab aside).
            if (password.any { (it < ' ' && it != '\t') || it == '\u007f' }) throw ApiError.WrongPassword
            builder.headers(Headers.Builder().addUnsafeNonAscii("X-Paste-Password", String(password)).build())
        }
        val (code, body) = call(builder.build())
        if (code in 300..399) throw ApiError.Redirected
        when (code) {
            401 -> throw ApiError.PasswordRequired
            403 -> throw ApiError.WrongPassword
            404 -> throw ApiError.NotFound
        }
        if (code !in 200..299) throw errorFor(code, body)
        return decode(body)
    }

    /** Public, Unlisted, Read-only and Private pastes. `password` is only for Private. */
    suspend fun create(text: String?, files: List<SharedFile>, options: Options, password: CharArray?): Created {
        val body = if (files.isEmpty()) jsonBody(text, options, password) else multipartBody(text, files, options, password)
        return post(body)
    }

    /** A Secret paste, sealed with `password` on this phone. Never sends text, syntax or password. */
    suspend fun createSecret(
        text: String?,
        files: List<SharedFile>,
        options: Options,
        password: CharArray,
        progress: (Progress) -> Unit,
    ): Created {
        // One key derivation for the content, one for the verifier, one per file.
        val steps = 2 + files.size
        val container = withContext(Dispatchers.IO) {
            progress(Progress.Deriving(1, steps))
            val envelope = buildJsonObject {
                put("text", text ?: "")
                put("files", buildJsonArray { files.forEach { add(kotlinx.serialization.json.JsonPrimitive(it.name)) } })
            }.toString()
            Bvc.seal(password, envelope.toByteArray(Charsets.UTF_8))
        }
        val salt = ByteArray(16).also(random::nextBytes)
        val verifier = withContext(Dispatchers.IO) {
            progress(Progress.Deriving(2, steps))
            Bvc.verifier(password, salt)
        }

        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("privacy", "secret")
            .addFormDataPart("expiry", options.expiry)
            .addFormDataPart("burn_after_reads", options.burnAfterReads.toString())
            .addFormDataPart("content_container", "content", container.toRequestBody(octet))
            .addFormDataPart("verifier_salt", hex(salt))
            .addFormDataPart("verifier", hex(verifier))
        files.forEachIndexed { i, f ->
            form.addFormDataPart("file", "", SealedBody(f, password) { progress(Progress.Deriving(i + 3, steps)) })
        }
        val body = form.build()
        return post(CountingBody(body) { sent -> progress(Progress.Uploading(sent, body.contentLength())) })
    }

    private fun jsonBody(text: String?, o: Options, password: CharArray?): RequestBody {
        val obj = buildJsonObject {
            put("content", text ?: "")
            put("privacy", o.privacy)
            put("expiry", o.expiry)
            put("burn_after_reads", o.burnAfterReads)
            o.syntax?.let { put("syntax", it) }
            o.editable?.let { put("editable", it) }
            // The one unavoidable String copy of a Private password.
            password?.let { put("password", String(it)) }
        }
        return obj.toString().toRequestBody("application/json".toMediaType())
    }

    private fun multipartBody(text: String?, files: List<SharedFile>, o: Options, password: CharArray?): RequestBody {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("privacy", o.privacy)
            .addFormDataPart("expiry", o.expiry)
            .addFormDataPart("burn_after_reads", o.burnAfterReads.toString())
        if (!text.isNullOrEmpty()) form.addFormDataPart("content", text)
        o.syntax?.let { form.addFormDataPart("syntax", it) }
        o.editable?.let { form.addFormDataPart("editable", it.toString()) }
        password?.let { form.addFormDataPart("password", String(it)) }
        files.forEach { form.addFormDataPart("file", it.name, PlainBody(it)) }
        return form.build()
    }

    private suspend fun post(body: RequestBody): Created {
        val req = Request.Builder().url(url("pastes")).post(body).build()
        val (code, text) = call(req, withUploaderPassword = true)
        if (code in 300..399) throw ApiError.Redirected
        if (code !in 200..299) throw errorFor(code, text)
        return decode(text)
    }

    private inline fun <reified T> decode(text: String): T = try {
        json.decodeFromString(text)
    } catch (e: Exception) {
        throw ApiError.Server
    }

    private fun url(vararg segments: String): HttpUrl = baseUrl.newBuilder().addPathSegments("api/v1/" + segments.joinToString("/")).build()

    private fun errorFor(code: Int, body: String): ApiError = when (code) {
        403 -> ApiError.UploaderPassword
        413 -> ApiError.TooLarge
        429 -> ApiError.RateLimited
        400, 415, 422 -> {
            val msg = try {
                json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
            } catch (e: Exception) {
                null
            }
            if (msg.isNullOrBlank()) ApiError.Server else ApiError.Invalid(msg)
        }
        else -> ApiError.Server
    }

    /**
     * Runs the call, cancelling it when the coroutine is cancelled; returns status and body text.
     * With `withUploaderPassword` (creating only: reads and lookups do not need it) the uploader
     * password is read off the caller's thread (the Keystore can be slow); one that cannot be a
     * header value (OkHttp allows printable ASCII only) is reported, never sent.
     */
    private suspend fun call(request: Request, withUploaderPassword: Boolean = false): Pair<Int, String> {
        val withPassword = if (!withUploaderPassword) {
            request
        } else {
            withContext(Dispatchers.IO) {
                val builder = request.newBuilder()
                try {
                    uploaderPassword()?.takeIf { it.isNotEmpty() }?.let { builder.header("X-Uploader-Password", it) }
                } catch (e: IllegalArgumentException) {
                    throw ApiError.UploaderPassword
                }
                builder.build()
            }
        }
        val call = client.newCall(withPassword)
        try {
            return suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val result = try {
                            response.use { it.code to it.body.string() }
                        } catch (e: IOException) {
                            cont.resumeWithException(e)
                            return
                        }
                        cont.resume(result)
                    }
                })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileUnreadableException) {
            throw ApiError.FileUnreadable
        } catch (e: SSLException) {
            throw if (isCertificateProblem(e)) ApiError.Certificate else ApiError.Unreachable
        } catch (e: IOException) {
            throw ApiError.Unreachable
        }
    }

    private fun isCertificateProblem(e: Throwable): Boolean {
        var t: Throwable? = e
        var depth = 0
        while (t != null && depth++ < 10) {
            if (t is SSLPeerUnverifiedException || t is CertificateException || t is CertPathValidatorException) return true
            t = t.cause
        }
        return false
    }

    private class FileUnreadableException(cause: Throwable) : IOException("file unreadable", cause)

    /** Turns every failure of the file's own stream into [FileUnreadableException]. */
    private class GuardedStream(private val inner: InputStream) : InputStream() {
        private inline fun <T> guard(block: () -> T): T = try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw FileUnreadableException(e)
        }

        override fun read(): Int = guard { inner.read() }
        override fun read(b: ByteArray, off: Int, len: Int): Int = guard { inner.read(b, off, len) }
        override fun close() = guard { inner.close() }
    }

    private companion object {
        const val LOOKUP_MAX_BYTES = 512

        fun openGuarded(file: SharedFile): InputStream = try {
            GuardedStream(file.open())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw FileUnreadableException(e)
        }
    }

    /** An unsealed file, streamed from its source. */
    internal class PlainBody(private val file: SharedFile) : RequestBody() {
        override fun contentType() = "application/octet-stream".toMediaType()
        override fun contentLength() = file.size ?: -1L
        override fun isOneShot() = true
        override fun writeTo(sink: BufferedSink) {
            openGuarded(file).use { sink.writeAll(it.source()) }
        }
    }

    /** A file sealed while it streams; `onStart` fires when sealing begins. */
    internal class SealedBody(
        private val file: SharedFile,
        private val password: CharArray,
        private val onStart: () -> Unit,
    ) : RequestBody() {
        override fun contentType() = "application/octet-stream".toMediaType()
        override fun contentLength() = file.size?.let { Bvc.sealedLength(it) } ?: -1L
        override fun isOneShot() = true
        override fun writeTo(sink: BufferedSink) {
            onStart()
            openGuarded(file).use { input ->
                try {
                    Bvc.seal(password, input, sink.outputStream())
                } catch (e: IOException) {
                    throw e
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RuntimeException) {
                    throw FileUnreadableException(e)
                }
            }
        }
    }

    /** Reports bytes handed to the connection. */
    internal class CountingBody(private val inner: RequestBody, private val onSent: (Long) -> Unit) : RequestBody() {
        override fun contentType() = inner.contentType()
        override fun contentLength() = inner.contentLength()
        override fun isOneShot() = inner.isOneShot()
        override fun writeTo(sink: BufferedSink) {
            var sent = 0L
            val counting = object : ForwardingSink(sink) {
                override fun write(source: Buffer, byteCount: Long) {
                    super.write(source, byteCount)
                    sent += byteCount
                    onSent(sent)
                }
            }.buffer()
            inner.writeTo(counting)
            counting.flush()
        }
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
}
