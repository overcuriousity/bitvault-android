package org.overcuriousity.bitvault

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.overcuriousity.bitvault.api.ApiError
import org.overcuriousity.bitvault.api.Created
import org.overcuriousity.bitvault.api.Options
import org.overcuriousity.bitvault.api.Progress
import org.overcuriousity.bitvault.api.ServerConfig
import org.overcuriousity.bitvault.settings.allowedBaseUrl
import org.overcuriousity.bitvault.share.CreatePaste
import org.overcuriousity.bitvault.share.Incoming
import org.overcuriousity.bitvault.share.LimitError
import org.overcuriousity.bitvault.share.UnreadableShare
import org.overcuriousity.bitvault.share.incomingFrom
import org.overcuriousity.bitvault.share.isEmpty
import org.overcuriousity.bitvault.share.resolve
import org.overcuriousity.bitvault.share.revalidate

sealed interface ShareState {
    /** Fetching the config; `cached` (the last fetched one) only helps render, never to create. */
    data class Loading(val cached: ServerConfig?) : ShareState

    /** No instance saved yet, or the user asked for settings: the share waits in this ViewModel. */
    data object NeedsSettings : ShareState

    /**
     * The options sheet. `notice` is a sentence to show above Create, e.g. the server's refusal.
     * `uploaderPasswordMissing`: the server needs one and none is saved; Create waits for Settings.
     */
    data class Sheet(
        val config: ServerConfig,
        val options: Options,
        val notice: String? = null,
        val uploaderPasswordMissing: Boolean = false,
    ) : ShareState

    /** Creating; `progress` is null until the first callback. */
    data class Working(val progress: Progress?) : ShareState
    data class Result(val created: Created) : ShareState

    /**
     * One sentence and a way forward. `back` returns to the sheet as it was; null means the
     * config fetch failed and "Try again" fetches it again. `badAddress` shows the address rule.
     */
    data class Failed(
        val message: String?,
        val back: Sheet? = null,
        val badAddress: Boolean = false,
        /** The share itself is unusable: only Close helps. */
        val unreadable: Boolean = false,
    ) : ShareState
}

/**
 * The share flow: Loading → Sheet | Working → Result | Failed. Holds the [Incoming] in memory
 * only; paste passwords pass straight to [CreatePaste], which wipes them, and are never kept here.
 */
class ShareViewModel(app: Application) : AndroidViewModel(app) {
    private val bv = app as App
    private val _state = MutableStateFlow<ShareState>(ShareState.Loading(null))
    val state: StateFlow<ShareState> = _state

    private var incoming: Incoming? = null
    private var started = false

    /** The activity was recreated (process death): never create without a tap. */
    private var restored = false
    private var job: Job? = null

    /** The sheet a running create came from, for Cancel and Back. */
    private var lastSheet: ShareState.Sheet? = null

    val shared: Incoming? get() = incoming

    /**
     * Takes the share once; a rotation keeps this ViewModel and the first share. Reads the intent
     * off the main thread (provider queries can be slow; a bad parcel must not crash). `restored`
     * is true when the activity comes back from saved state, e.g. after process death: the intent
     * is read again, but the sheet always opens, so no second paste is created without a tap.
     */
    fun start(intent: Intent, restored: Boolean) {
        if (started) return
        started = true
        this.restored = restored
        _state.value = ShareState.Loading(null)
        job = viewModelScope.launch {
            val read = withContext(Dispatchers.IO) {
                try {
                    incomingFrom(intent, bv.contentResolver)
                } catch (e: UnreadableShare) {
                    null
                } catch (e: RuntimeException) {
                    null
                }
            }
            if (read == null) {
                _state.value = ShareState.Failed(UnreadableShare().message, unreadable = true)
                return@launch
            }
            incoming = read
            load()
        }
    }

    fun openSettings() {
        job?.cancel()
        _state.value = ShareState.NeedsSettings
    }

    /**
     * Fetches the config, resolves the options, then creates at once or opens the sheet.
     * `previous`: the sheet's choices after a refusal, kept where the fresh config still offers them.
     */
    fun load(notice: String? = null, previous: Options? = null) {
        val incoming = incoming ?: return
        job?.cancel()
        job = viewModelScope.launch {
            try {
                loadIn(incoming, notice, previous)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Anything unforeseen (e.g. a broken Keystore) is a plain sentence, never a crash.
                _state.value = ShareState.Failed(ApiError.Server.message)
            }
        }
    }

    private suspend fun loadIn(incoming: Incoming, notice: String?, previous: Options?) {
        if (incoming.isEmpty) {
            _state.value = ShareState.Failed(bv.getString(R.string.nothing_shared), unreadable = true)
            return
        }
        val prefs = bv.settings.prefs.first()
        val url = prefs.instanceUrl
        if (url == null) {
            _state.value = ShareState.NeedsSettings
            return
        }
        val base = allowedBaseUrl(url, prefs.allowHttp)
        if (base == null) {
            _state.value = ShareState.Failed(null, badAddress = true)
            return
        }
        _state.value = ShareState.Loading(prefs.cachedConfig)
        val config = try {
            bv.api(base).config()
        } catch (e: ApiError) {
            _state.value = ShareState.Failed(e.message)
            return
        }
        bv.settings.update { it.copy(cachedConfig = config) }
        val hasUploaderPw = withContext(Dispatchers.IO) { bv.secrets.uploaderPassword() != null }
        val hasFiles = incoming.files.isNotEmpty()
        val r = if (previous != null) {
            revalidate(previous, config, hasFiles)
        } else {
            resolve(prefs, config, hasFiles, hasUploaderPw, restored)
        }
        val missing = config.uploaderPasswordRequired && !hasUploaderPw
        val sheet = ShareState.Sheet(
            config,
            r.options,
            notice ?: r.notice ?: if (missing) bv.getString(R.string.uploader_password_missing) else null,
            uploaderPasswordMissing = missing,
        )
        if (r.mustAsk || sheet.notice != null) _state.value = sheet else createFrom(sheet, null)
    }

    /** Create from the sheet. Takes ownership of `password`: it is wiped whatever happens. */
    fun create(options: Options, password: CharArray?) {
        val sheet = _state.value as? ShareState.Sheet
        if (sheet == null || sheet.uploaderPasswordMissing) {
            password?.fill('\u0000')
            return
        }
        createFrom(sheet.copy(options = options, notice = null), password)
    }

    private fun createFrom(sheet: ShareState.Sheet, password: CharArray?) {
        val incoming = incoming ?: return
        val prefs = bv.settings
        lastSheet = sheet
        _state.value = ShareState.Working(null)
        job?.cancel()
        val j = viewModelScope.launch {
            val p = prefs.prefs.first()
            val base = allowedBaseUrl(p.instanceUrl.orEmpty(), p.allowHttp)
            if (base == null) {
                _state.value = ShareState.Failed(null, back = sheet, badAddress = true)
                return@launch
            }
            try {
                val created = CreatePaste(bv.api(base))(incoming, sheet.config, sheet.options, password, ::onProgress)
                _state.value = ShareState.Result(created)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError.Invalid) {
                // The server refused an option: its config may have changed. Ask again, keeping
                // the choices it still offers.
                load(notice = e.serverMessage, previous = sheet.options)
            } catch (e: LimitError) {
                _state.value = sheet.copy(notice = e.message)
            } catch (e: ApiError) {
                _state.value = ShareState.Failed(e.message, back = sheet)
            } catch (e: Exception) {
                // Anything unforeseen, e.g. a password Bvc cannot encode: a sentence, never a crash.
                _state.value = ShareState.Failed(ApiError.Server.message, back = sheet)
            }
        }
        // Covers a job cancelled before its body ran; CreatePaste wipes it too.
        j.invokeOnCompletion { password?.fill('\u0000') }
        job = j
    }

    /**
     * Called on OkHttp's and the IO dispatcher's threads. StateFlow is thread-safe; the screen
     * collects it on the main thread. Only a Working state is updated, so a late callback cannot
     * overwrite a result, and upload steps of under one percent are dropped.
     */
    private fun onProgress(p: Progress) {
        _state.update { cur ->
            if (cur !is ShareState.Working) return@update cur
            val prev = cur.progress
            if (p is Progress.Uploading &&
                prev is Progress.Uploading &&
                p.total > 0 &&
                percent(prev) == percent(p)
            ) {
                cur
            } else {
                ShareState.Working(p)
            }
        }
    }

    /** Cancels a running create and returns to the sheet. */
    fun cancel() {
        stop()
        lastSheet?.let { _state.value = it }
    }

    /** Stops any running work without changing what is shown: the screen is about to close. */
    fun stop() {
        job?.cancel()
        job = null
    }

    /** From Failed: back to the sheet, or fetch the config again. */
    fun retry() {
        val f = _state.value as? ShareState.Failed ?: return
        if (f.back != null) _state.value = f.back else load()
    }

    companion object {
        fun percent(p: Progress.Uploading): Int = if (p.total <= 0) -1 else (p.sent * 100 / p.total).toInt().coerceIn(0, 100)
    }
}
