package com.patronhubdevs.tube.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.patronhubdevs.tube.core.auth.OAuthClientIdFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private val Context.oauthClientDataStore by preferencesDataStore(name = "oauth_client")

/**
 * The OAuth *Web* client ID used as `serverClientId` for Sign in with Google.
 *
 * A client ID is a public identifier, not a secret, so it is stored as plain text. A client SECRET is never
 * accepted or stored anywhere (see [OAuthClientIdFormat]). A value the user entered overrides the one compiled
 * into the build ([builtInId], which may be blank). Values that fail format validation are treated as absent:
 * there is no placeholder or fallback ID.
 */
class OAuthClientStore(private val context: Context, builtInId: String) {
    private val entry = stringPreferencesKey("web_client_id_v1")
    private val builtInCheck = OAuthClientIdFormat.check(builtInId)
    private val builtIn: String = (builtInCheck as? OAuthClientIdFormat.Check.Valid)?.id ?: ""

    val builtInUsable: Boolean get() = builtIn.isNotEmpty()

    /** A value is baked into the build but is not a valid client ID. */
    val builtInMalformed: Boolean = builtInId.isNotBlank() && builtInCheck is OAuthClientIdFormat.Check.Invalid

    /** The client ID entered in the app, or null. */
    val userId: Flow<String?> = context.oauthClientDataStore.data
        .map { prefs -> prefs[entry]?.let { (OAuthClientIdFormat.check(it) as? OAuthClientIdFormat.Check.Valid)?.id } }
        .flowOn(Dispatchers.IO)
        .distinctUntilChanged()

    /** Active client ID: the user's, else the build's, else empty (sign-in not configured). */
    val effective: Flow<String> = userId.map { it ?: builtIn }.distinctUntilChanged()

    suspend fun effectiveId(): String = effective.first()

    /** Caller must have validated [id] with [OAuthClientIdFormat.check]. */
    suspend fun save(id: String) {
        require(OAuthClientIdFormat.check(id) is OAuthClientIdFormat.Check.Valid)
        context.oauthClientDataStore.edit { it[entry] = id }
    }

    suspend fun clear() {
        context.oauthClientDataStore.edit { it.remove(entry) }
    }
}
