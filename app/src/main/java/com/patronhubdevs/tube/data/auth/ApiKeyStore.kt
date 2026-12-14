package com.patronhubdevs.tube.data.auth

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private val Context.apiKeyDataStore by preferencesDataStore(name = "api_key")

/**
 * Holds the optional, user-supplied YouTube Data API key.
 *
 * - Stored encrypted (AES-256-GCM, non-exportable Android Keystore key, separate alias from the
 *   account profile). Never logged, never shown in full, never leaves the device except as the
 *   `key` parameter of requests to googleapis.com.
 * - A user key takes precedence over the key compiled into the build ([builtInKey], which may be blank).
 * - A corrupt or undecryptable value (e.g. after a device restore) is treated as "no user key".
 */
class ApiKeyStore(
    private val context: Context,
    private val builtInKey: String,
    private val cipher: KeystoreCipher = KeystoreCipher(ALIAS),
) {
    private val entry = stringPreferencesKey("user_key_v1")

    /** The user's own key, or null when none is stored. */
    val userKey: Flow<String?> = context.apiKeyDataStore.data
        .map { prefs -> prefs[entry]?.let(::decode) }
        .flowOn(Dispatchers.IO)
        .distinctUntilChanged()

    val hasBuiltInKey: Boolean get() = builtInKey.isNotBlank()

    /** Key used for API calls: the user's key if present, otherwise the build's key (possibly blank). */
    suspend fun effectiveKey(): String = userKey.first() ?: builtInKey

    suspend fun save(key: String) {
        val blob = cipher.encrypt(key.toByteArray(Charsets.UTF_8))
        context.apiKeyDataStore.edit { it[entry] = Base64.encodeToString(blob, Base64.NO_WRAP) }
    }

    suspend fun clear() {
        context.apiKeyDataStore.edit { it.remove(entry) }
    }

    private fun decode(b64: String): String? = try {
        cipher.decrypt(Base64.decode(b64, Base64.NO_WRAP))?.toString(Charsets.UTF_8)?.takeIf { it.isNotBlank() }
    } catch (_: IllegalArgumentException) {
        null
    }

    companion object {
        const val ALIAS = "phd_tube_apikey_v1"
    }
}
