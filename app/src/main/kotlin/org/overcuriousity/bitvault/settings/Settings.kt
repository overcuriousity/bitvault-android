package org.overcuriousity.bitvault.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import org.overcuriousity.bitvault.api.ServerConfig

data class Prefs(
    val instanceUrl: String?,
    val allowHttp: Boolean,
    val autoApply: Boolean,
    val privacy: String?,
    val expiry: String?,
    val burnAfterReads: Int?,
    val editable: Boolean?,
    val syntax: String?,
    val cachedConfig: ServerConfig?,
) {
    companion object {
        /** Auto-apply is off until the user turns it on (spec: "Auto-apply off (the default)"). */
        const val DEFAULT_AUTO_APPLY = false
        val DEFAULT = Prefs(null, false, DEFAULT_AUTO_APPLY, null, null, null, null, null, null)
    }
}

// A corrupt file resets the settings rather than crashing every launch.
private val Context.store: DataStore<Preferences> by preferencesDataStore(
    "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

private val json = Json { ignoreUnknownKeys = true }

private object K {
    val instanceUrl = stringPreferencesKey("instance_url")
    val allowHttp = booleanPreferencesKey("allow_http")
    val autoApply = booleanPreferencesKey("auto_apply")
    val privacy = stringPreferencesKey("privacy")
    val expiry = stringPreferencesKey("expiry")
    val burn = intPreferencesKey("burn_after_reads")
    val editable = booleanPreferencesKey("editable")
    val syntax = stringPreferencesKey("syntax")
    val config = stringPreferencesKey("cached_config")
}

class Settings(context: Context) {
    private val store = context.applicationContext.store

    val prefs: Flow<Prefs> = store.data.map { p ->
        Prefs(
            instanceUrl = p[K.instanceUrl],
            allowHttp = p[K.allowHttp] ?: false,
            autoApply = p[K.autoApply] ?: Prefs.DEFAULT_AUTO_APPLY,
            privacy = p[K.privacy],
            expiry = p[K.expiry],
            burnAfterReads = p[K.burn],
            editable = p[K.editable],
            syntax = p[K.syntax],
            cachedConfig = p[K.config]?.let {
                runCatching { json.decodeFromString<ServerConfig>(it) }.getOrNull()
            },
        )
    }

    suspend fun update(f: (Prefs) -> Prefs) {
        store.edit { p ->
            val old = Prefs(
                p[K.instanceUrl], p[K.allowHttp] ?: false, p[K.autoApply] ?: Prefs.DEFAULT_AUTO_APPLY, p[K.privacy],
                p[K.expiry], p[K.burn], p[K.editable], p[K.syntax],
                p[K.config]?.let { runCatching { json.decodeFromString<ServerConfig>(it) }.getOrNull() },
            )
            val n = f(old)
            p.put(K.instanceUrl, n.instanceUrl)
            p[K.allowHttp] = n.allowHttp
            p[K.autoApply] = n.autoApply
            p.put(K.privacy, n.privacy)
            p.put(K.expiry, n.expiry)
            p.put(K.burn, n.burnAfterReads)
            p.put(K.editable, n.editable)
            p.put(K.syntax, n.syntax)
            p.put(K.config, n.cachedConfig?.let { json.encodeToString(ServerConfig.serializer(), it) })
        }
    }
}

private fun <T> androidx.datastore.preferences.core.MutablePreferences.put(
    key: Preferences.Key<T>,
    value: T?,
) {
    if (value == null) remove(key) else this[key] = value
}
