package org.overcuriousity.bitvault

import android.app.Application
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.overcuriousity.bitvault.api.Api
import org.overcuriousity.bitvault.api.ApiError
import org.overcuriousity.bitvault.api.PasteRead
import org.overcuriousity.bitvault.api.ServerConfig
import org.overcuriousity.bitvault.crypto.WrongPassword
import org.overcuriousity.bitvault.home.Next
import org.overcuriousity.bitvault.home.PasswordOutcome
import org.overcuriousity.bitvault.home.Reading
import org.overcuriousity.bitvault.home.SecretNote
import org.overcuriousity.bitvault.home.afterLookup
import org.overcuriousity.bitvault.home.afterRead
import org.overcuriousity.bitvault.home.canSubmit
import org.overcuriousity.bitvault.home.overLimit
import org.overcuriousity.bitvault.home.passwordFailure
import org.overcuriousity.bitvault.home.secretNote
import org.overcuriousity.bitvault.settings.allowedBaseUrl
import org.overcuriousity.bitvault.share.Opened
import org.overcuriousity.bitvault.share.hostKey
import org.overcuriousity.bitvault.share.lookupText
import org.overcuriousity.bitvault.share.openedSecret

sealed interface HomeState {
    /** The text box. */
    data object Home : HomeState

    /** Settings; `waiting`: a submitted text waits in the ViewModel and continues after Save. */
    data class Settings(val waiting: Boolean) : HomeState

    /** Asking the server: config, lookup, read. */
    data object Working : HomeState

    /** Hand `text` to the share flow. Not a data class, so the text never shows in a toString. */
    class Create(val text: String) : HomeState

    /**
     * A paste that needs its password. Private: read again with it. Secret: the fetched container
     * is opened on the phone. `wrong`: the last password did not open it; `message`: another
     * sentence, e.g. to wait.
     */
    data class Password(
        val words: String,
        val secret: Boolean,
        val note: SecretNote = SecretNote.None,
        val busy: Boolean = false,
        val wrong: Boolean = false,
        val message: String? = null,
    ) : HomeState

    class Contents(val opened: Opened) : HomeState

    /** One sentence and Back; `badAddress` shows the address rule and offers Settings. */
    data class Failed(val message: String?, val badAddress: Boolean = false) : HomeState
}

/**
 * The home box: Home → Working → Create | Password → Contents, or Failed. The box's text, contents,
 * the text waiting for Settings and a Secret paste's container live in this ViewModel's memory
 * only (no SavedStateHandle): they survive a rotation, and after process death the home screen
 * starts empty. (ShareActivity is another task: if Android kills the app while it is open, its
 * intent, with the shared text, is delivered again.) Read passwords come in as CharArrays and are wiped after use.
 */
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val bv = app as App
    private val _state = MutableStateFlow<HomeState>(HomeState.Home)
    val state: StateFlow<HomeState> = _state

    /**
     * The home box's text. Here rather than in `remember`, so a rotation or theme change keeps it;
     * never in saved state, as typed text may be sensitive.
     */
    val box = TextFieldState()

    private var job: Job? = null

    /** Text submitted before an instance was saved. */
    private var pending: String? = null

    /** The Api of the submission whose paste is open: a Private retry goes to the same server. */
    private var api: Api? = null

    /** A Secret paste's read: retries decrypt this again, never fetch it (the read was counted). */
    private var secretRead: PasteRead? = null

    fun submit(text: String) {
        if (!canSubmit(text) || _state.value !is HomeState.Home && _state.value !is HomeState.Settings) return
        job?.cancel()
        job = viewModelScope.launch {
            try {
                submitIn(text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _state.value = HomeState.Failed(sentence(e))
            } catch (e: Exception) {
                // Anything unforeseen (e.g. a broken Keystore) is a plain sentence, never a crash.
                _state.value = HomeState.Failed(ApiError.Server.message)
            }
        }
    }

    private suspend fun submitIn(text: String) {
        val prefs = bv.settings.prefs.first()
        val url = prefs.instanceUrl
        if (url == null) {
            pending = text
            _state.value = HomeState.Settings(waiting = true)
            return
        }
        val base = allowedBaseUrl(url, prefs.allowHttp)
        if (base == null) {
            _state.value = HomeState.Failed(null, badAddress = true)
            return
        }
        _state.value = HomeState.Working
        val api = bv.api(base)
        // Fresh each time: `lookup` and the text limit may have changed on the server.
        val config = api.config()
        // Only text that could be an address is sent: never plain text meant for a Secret paste.
        val ask = if (config.lookup) withContext(Dispatchers.Default) { lookupText(text, ownHosts(base, config)) } else null
        val found = ask?.let { api.lookup(it) }
        when (val next = afterLookup(found, config.lookup)) {
            Next.Create -> create(text, config)
            is Next.Open -> open(api, next.words)
        }
    }

    /** This server's hosts as links to its pastes name them: the instance and the short host. */
    private fun ownHosts(base: HttpUrl, config: ServerConfig): Set<String> = setOfNotNull(hostKey(base), config.shortUrl?.toHttpUrlOrNull()?.let(::hostKey))

    private fun create(text: String, config: ServerConfig) {
        _state.value = if (overLimit(text, config.textLimitBytes)) {
            HomeState.Failed(bv.getString(R.string.home_text_limit, config.textLimitBytes / 1024))
        } else {
            HomeState.Create(text)
        }
    }

    private suspend fun open(api: Api, words: String) {
        this.api = api
        val read = try {
            api.read(words, null)
        } catch (e: ApiError.PasswordRequired) {
            _state.value = HomeState.Password(words, secret = false)
            return
        }
        show(read)
    }

    private fun show(read: PasteRead) {
        when (val r = afterRead(read)) {
            is Reading.Show -> {
                secretRead = null
                showContents(r.opened)
            }
            Reading.SecretPassword -> {
                secretRead = read
                _state.value = HomeState.Password(read.words, secret = true, note = secretNote(read))
            }
        }
    }

    /** Opens the waiting paste. Takes ownership of `password`: it is wiped whatever happens. */
    fun unlock(password: CharArray) {
        val s = _state.value as? HomeState.Password
        if (s == null || s.busy || password.isEmpty()) {
            password.fill('\u0000')
            return
        }
        _state.value = s.copy(busy = true, wrong = false, message = null)
        val idle = s.copy(busy = false, wrong = false, message = null)
        job?.cancel()
        val j = viewModelScope.launch {
            try {
                if (s.secret) unlockSecret(password) else unlockPrivate(s.words, password)
            } catch (e: CancellationException) {
                throw e
            } catch (e: WrongPassword) {
                _state.value = idle.copy(wrong = true)
            } catch (e: ApiError) {
                _state.value = when (passwordFailure(e)) {
                    PasswordOutcome.Wrong -> idle.copy(wrong = true)
                    PasswordOutcome.Stay -> idle.copy(message = sentence(e))
                    PasswordOutcome.Leave -> HomeState.Failed(sentence(e))
                }
            } catch (e: Exception) {
                // E.g. a password with characters no header can carry: a sentence, never a crash.
                _state.value = idle.copy(message = ApiError.Server.message)
            } finally {
                password.fill('\u0000')
            }
        }
        // Covers a job cancelled before its body ran.
        j.invokeOnCompletion { password.fill('\u0000') }
        job = j
    }

    private suspend fun unlockPrivate(words: String, password: CharArray) {
        val api = api ?: throw ApiError.Server
        // Failed password reads are not counted by the server, so each try reads again.
        val read = try {
            api.read(words, password)
        } finally {
            password.fill('\u0000')
        }
        show(read)
    }

    private suspend fun unlockSecret(password: CharArray) {
        val read = secretRead ?: throw ApiError.Server
        // Key derivation takes a while: never on the main thread.
        val opened = withContext(Dispatchers.Default) {
            try {
                openedSecret(read, password)
            } finally {
                password.fill('\u0000')
            }
        }
        secretRead = null
        showContents(opened)
    }

    /** The address was used: the box empties, so a second Submit cannot read again or, once burned, create a paste of the words. */
    private fun showContents(opened: Opened) {
        box.clearText()
        _state.value = HomeState.Contents(opened)
    }

    fun openSettings() {
        job?.cancel()
        _state.value = HomeState.Settings(waiting = false)
    }

    /** After Save: a waiting text continues. */
    fun settingsSaved() {
        val text = pending ?: return
        pending = null
        submit(text)
    }

    /** The screen started the share flow with the text: the box empties. */
    fun handedOff() {
        if (_state.value is HomeState.Create) {
            box.clearText()
            _state.value = HomeState.Home
        }
    }

    /** The share flow could not be started, e.g. the text is too large for an Intent. */
    fun handOffFailed() {
        if (_state.value is HomeState.Create) _state.value = HomeState.Failed(bv.getString(R.string.home_hand_off_failed))
    }

    /** Back to the empty home: stops any work and forgets the open paste. */
    fun back() {
        job?.cancel()
        job = null
        pending = null
        api = null
        secretRead = null
        _state.value = HomeState.Home
    }

    private fun sentence(e: ApiError): String = if (e is ApiError.RateLimited) bv.getString(R.string.home_rate_limited) else e.message
}
