package com.patronhubdevs.tube.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.patronhubdevs.tube.core.quota.QuotaSnapshot
import com.patronhubdevs.tube.core.quota.QuotaStore
import com.patronhubdevs.tube.data.youtube.SafeSearch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.Locale

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val privacyAcceptedVersion: Int = 0,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val searchHistoryEnabled: Boolean = true,
    val safeSearch: SafeSearch = SafeSearch.MODERATE,
    val regionCode: String = defaultRegion(),
    val resumeIndependentPlayback: Boolean = true,
    val independentBackgroundPlayback: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
) {
    companion object {
        fun defaultRegion(): String =
            Locale.getDefault().country.takeIf { it.length == 2 && it.all(Char::isLetter) }?.uppercase() ?: "US"
    }
}

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val privacy = intPreferencesKey("privacy_accepted_version")
        val theme = stringPreferencesKey("theme")
        val history = booleanPreferencesKey("search_history")
        val safe = stringPreferencesKey("safe_search")
        val region = stringPreferencesKey("region")
        val resume = booleanPreferencesKey("resume_independent")
        val background = booleanPreferencesKey("independent_background")
        val speed = floatPreferencesKey("default_speed")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map(::read)

    private fun read(p: Preferences) = AppSettings(
        privacyAcceptedVersion = p[K.privacy] ?: 0,
        themeMode = p[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        searchHistoryEnabled = p[K.history] ?: true,
        safeSearch = p[K.safe]?.let { runCatching { SafeSearch.valueOf(it) }.getOrNull() } ?: SafeSearch.MODERATE,
        regionCode = p[K.region]?.takeIf { it.length == 2 } ?: AppSettings.defaultRegion(),
        resumeIndependentPlayback = p[K.resume] ?: true,
        independentBackgroundPlayback = p[K.background] ?: true,
        defaultPlaybackSpeed = (p[K.speed] ?: 1.0f).coerceIn(0.25f, 3.0f),
    )

    suspend fun acceptPrivacy(version: Int) = context.settingsDataStore.edit { it[K.privacy] = version }
    suspend fun setTheme(mode: ThemeMode) = context.settingsDataStore.edit { it[K.theme] = mode.name }
    suspend fun setSearchHistoryEnabled(v: Boolean) = context.settingsDataStore.edit { it[K.history] = v }
    suspend fun setSafeSearch(v: SafeSearch) = context.settingsDataStore.edit { it[K.safe] = v.name }
    suspend fun setRegion(code: String) {
        val c = code.trim().uppercase()
        require(c.length == 2 && c.all { it in 'A'..'Z' }) { "ISO 3166-1 alpha-2 expected" }
        context.settingsDataStore.edit { it[K.region] = c }
    }
    suspend fun setResume(v: Boolean) = context.settingsDataStore.edit { it[K.resume] = v }
    suspend fun setIndependentBackground(v: Boolean) = context.settingsDataStore.edit { it[K.background] = v }
    suspend fun setDefaultSpeed(v: Float) = context.settingsDataStore.edit { it[K.speed] = v.coerceIn(0.25f, 3.0f) }

    /** Resets preferences but keeps privacy acceptance (the user just used the app's controls). */
    suspend fun resetPreferences() = context.settingsDataStore.edit { prefs ->
        val accepted = prefs[K.privacy]
        prefs.clear()
        if (accepted != null) prefs[K.privacy] = accepted
    }

    companion object {
        /** Bump when PRIVACY.md changes materially; users must re-accept. */
        const val PRIVACY_POLICY_VERSION = 1
    }
}

/** Synchronous, non-sensitive persistence for the quota estimate (SharedPreferences). */
class SharedPrefsQuotaStore(context: Context) : QuotaStore {
    private val prefs = context.getSharedPreferences("quota_estimate", Context.MODE_PRIVATE)

    override fun load(): QuotaSnapshot? {
        val day = prefs.getString("day", null) ?: return null
        return runCatching {
            QuotaSnapshot(LocalDate.parse(day), prefs.getInt("used", 0), prefs.getBoolean("exhausted", false))
        }.getOrNull()
    }

    override fun save(snapshot: QuotaSnapshot) {
        prefs.edit()
            .putString("day", snapshot.quotaDay.toString())
            .putInt("used", snapshot.unitsUsed)
            .putBoolean("exhausted", snapshot.serverExhausted)
            .apply()
    }
}
