package org.overcuriousity.bitvault

import android.app.Application
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.overcuriousity.bitvault.api.Api
import org.overcuriousity.bitvault.settings.SecretStore
import org.overcuriousity.bitvault.settings.Settings
import java.util.concurrent.TimeUnit

/** Holds the app's single settings store, secret store and HTTP client. */
class App : Application() {
    val settings by lazy { Settings(this) }
    val secrets by lazy { SecretStore(this) }

    // Long write and read timeouts: a large upload or a slow server must not be cut off.
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    /** An Api for `base`, which comes from `allowedBaseUrl`, sending the saved uploader password. */
    fun api(base: HttpUrl): Api = Api(base, { secrets.uploaderPassword() }, http)

    /** An Api that never sends the uploader password: for checking an address not yet saved. */
    fun apiWithoutUploaderPassword(base: HttpUrl): Api = Api(base, { null }, http)
}
