package org.overcuriousity.bitvault

import android.app.Application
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
import org.overcuriousity.bitvault.api.ServerConfig
import org.overcuriousity.bitvault.settings.Prefs
import org.overcuriousity.bitvault.settings.allowedBaseUrl
import org.overcuriousity.bitvault.settings.isPlainAscii
import org.overcuriousity.bitvault.ui.burnValue

sealed interface Check {
    data object Idle : Check
    data object Checking : Check

    /** `url` and `allowHttp` as checked; an edit of either makes the check stale. */
    data class Ok(val config: ServerConfig, val url: String, val allowHttp: Boolean) : Check

    /** A string resource for the address rule, or the API error's sentence. */
    data class Failed(val message: String?, val badAddress: Boolean = false) : Check
}

data class SettingsUi(
    val loaded: Boolean = false,
    val url: String = "",
    val allowHttp: Boolean = false,
    val check: Check = Check.Idle,
    val hasUploaderPassword: Boolean = false,
    val forgetUploaderPassword: Boolean = false,
    val privacy: String? = null,
    val expiry: String? = null,
    val burn: String = "",
    /** null: the server's own setting, which is on whenever the switch is shown. */
    val editable: Boolean? = null,
    val syntax: String? = null,
    val autoApply: Boolean = Prefs.DEFAULT_AUTO_APPLY,
    val saved: Boolean = false,
    /** The typed uploader password was refused: it is not plain ASCII. */
    val uploaderPasswordInvalid: Boolean = false,
) {
    val config: ServerConfig? get() = (check as? Check.Ok)?.takeIf { it.url == url.trim() && it.allowHttp == allowHttp }?.config
    val canSave: Boolean get() = config != null && burnValue(burn) != null
}

/** Settings screen state. The uploader password field's text stays in the screen, not here. */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val bv = app as App
    private val _ui = MutableStateFlow(SettingsUi())
    val ui: StateFlow<SettingsUi> = _ui
    private var checkJob: Job? = null

    init {
        viewModelScope.launch {
            val p = bv.settings.prefs.first()
            val hasPw = withContext(Dispatchers.IO) { bv.secrets.uploaderPassword() != null }
            _ui.value = SettingsUi(
                loaded = true,
                url = p.instanceUrl.orEmpty(),
                allowHttp = p.allowHttp,
                hasUploaderPassword = hasPw,
                privacy = p.privacy,
                expiry = p.expiry,
                burn = p.burnAfterReads?.toString() ?: "",
                editable = p.editable,
                syntax = p.syntax,
                autoApply = p.autoApply,
            )
            if (p.instanceUrl != null) check()
        }
    }

    fun setUrl(v: String) = _ui.update { it.copy(url = v, saved = false) }
    fun setAllowHttp(v: Boolean) = _ui.update { it.copy(allowHttp = v, saved = false) }
    fun setPrivacy(v: String) = _ui.update { it.copy(privacy = v, saved = false) }
    fun setExpiry(v: String) = _ui.update { it.copy(expiry = v, saved = false) }
    fun setBurn(v: String) = _ui.update { it.copy(burn = v, saved = false) }
    fun setEditable(v: Boolean) = _ui.update { it.copy(editable = v, saved = false) }
    fun setSyntax(v: String?) = _ui.update { it.copy(syntax = v, saved = false) }
    fun setAutoApply(v: Boolean) = _ui.update { it.copy(autoApply = v, saved = false) }
    fun forgetUploaderPassword() = _ui.update { it.copy(forgetUploaderPassword = true, hasUploaderPassword = false, saved = false) }

    /** Fetches /api/v1/config of the entered address, without the saved uploader password. */
    fun check() {
        val s = _ui.value
        val url = s.url.trim()
        val base = allowedBaseUrl(url, s.allowHttp)
        if (base == null) {
            _ui.update { it.copy(check = Check.Failed(null, badAddress = true)) }
            return
        }
        checkJob?.cancel()
        _ui.update { it.copy(check = Check.Checking) }
        checkJob = viewModelScope.launch {
            val result = try {
                val c = bv.apiWithoutUploaderPassword(base).config()
                Check.Ok(c, url, s.allowHttp)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                Check.Failed(e.message)
            } catch (e: Exception) {
                Check.Failed(ApiError.Server.message)
            }
            _ui.update { cur ->
                if (cur.url.trim() != url || cur.allowHttp != s.allowHttp) {
                    cur.copy(check = Check.Idle)
                } else {
                    withDefaults(cur.copy(check = result))
                }
            }
        }
    }

    /** Fills unset or no longer offered defaults from the checked config. */
    private fun withDefaults(s: SettingsUi): SettingsUi {
        val c = (s.check as? Check.Ok)?.config ?: return s
        return s.copy(
            privacy = s.privacy?.takeIf { it in c.privacyLevels } ?: c.defaultPrivacy,
            expiry = s.expiry?.takeIf { it in c.expiryChoices } ?: c.defaultExpiry,
            burn = s.burn.takeIf { burnValue(it) != null } ?: c.defaultBurnAfter.toString(),
            syntax = s.syntax?.takeIf { v -> c.syntaxChoices.any { it.value == v } },
        )
    }

    /**
     * Saves everything. `newUploaderPassword` is the field's text, or null to keep the saved one;
     * a saved password is dropped when the address changes, so it never goes to another server.
     * Returns false, saving nothing, when the password is refused: it must be a header value,
     * so printable ASCII only.
     */
    fun save(newUploaderPassword: String?, onSaved: () -> Unit): Boolean {
        val s = _ui.value
        if (newUploaderPassword != null && !isPlainAscii(newUploaderPassword)) {
            _ui.update { it.copy(uploaderPasswordInvalid = true, saved = false) }
            return false
        }
        val config = s.config ?: return false
        val burn = burnValue(s.burn) ?: return false
        val url = s.url.trim().trimEnd('/')
        viewModelScope.launch {
            val old = bv.settings.prefs.first().instanceUrl
            bv.settings.update {
                it.copy(
                    instanceUrl = url,
                    allowHttp = s.allowHttp,
                    autoApply = s.autoApply,
                    privacy = s.privacy,
                    expiry = s.expiry,
                    burnAfterReads = burn,
                    editable = if (config.editable) s.editable else null,
                    syntax = s.syntax,
                    cachedConfig = config,
                )
            }
            withContext(Dispatchers.IO) {
                when {
                    !newUploaderPassword.isNullOrEmpty() -> bv.secrets.setUploaderPassword(newUploaderPassword)
                    s.forgetUploaderPassword || (old != null && old != url) -> bv.secrets.setUploaderPassword(null)
                }
            }
            val hasPw = withContext(Dispatchers.IO) { bv.secrets.uploaderPassword() != null }
            _ui.update {
                it.copy(saved = true, forgetUploaderPassword = false, hasUploaderPassword = hasPw, uploaderPasswordInvalid = false)
            }
            onSaved()
        }
        return true
    }
}
