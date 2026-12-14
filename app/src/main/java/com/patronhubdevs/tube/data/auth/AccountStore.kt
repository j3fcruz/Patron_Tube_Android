package com.patronhubdevs.tube.data.auth

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Signed-in Google account as displayed in the app. Contains no tokens or passwords. */
@Serializable
data class AccountProfile(
    val email: String,
    val displayName: String? = null,
    val photoUrl: String? = null,
    /** YouTube OAuth scopes the user has granted to this app (as last reported by Google). */
    val grantedScopes: Set<String> = emptySet(),
)

private val Context.accountDataStore by preferencesDataStore(name = "account")

/** Persists [AccountProfile] encrypted with a Keystore-backed AES-GCM key. */
class AccountStore(private val context: Context, private val cipher: KeystoreCipher = KeystoreCipher()) {
    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("profile_v1")

    val profile: Flow<AccountProfile?> = context.accountDataStore.data.map { prefs ->
        prefs[key]?.let(::decode)
    }

    suspend fun save(profile: AccountProfile) {
        val blob = cipher.encrypt(json.encodeToString(AccountProfile.serializer(), profile).toByteArray())
        context.accountDataStore.edit { it[key] = Base64.encodeToString(blob, Base64.NO_WRAP) }
    }

    suspend fun clear() {
        context.accountDataStore.edit { it.clear() }
    }

    private fun decode(b64: String): AccountProfile? = try {
        cipher.decrypt(Base64.decode(b64, Base64.NO_WRAP))
            ?.let { json.decodeFromString(AccountProfile.serializer(), it.decodeToString()) }
    } catch (_: Exception) {
        null
    }
}
