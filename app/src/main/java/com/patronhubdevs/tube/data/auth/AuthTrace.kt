package com.patronhubdevs.tube.data.auth

import android.util.Log
import com.patronhubdevs.tube.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Sanitized trace of the sign-in / authorization / account-loading flow, DEBUG BUILDS ONLY (a no-op in
 * release). Lines carry a correlation id so the steps of one attempt can be followed. Callers pass only
 * stage names, scope names, status codes and booleans, never tokens, ID tokens, secrets or e-mail addresses.
 */
object AuthTrace {
    private val enabled = BuildConfig.DEBUG
    private val _events = MutableStateFlow<List<String>>(emptyList())
    val events: StateFlow<List<String>> = _events.asStateFlow()
    @Volatile private var current = "-"

    /** Starts a new attempt and returns its correlation id. */
    fun begin(label: String): String {
        if (!enabled) return "-"
        current = UUID.randomUUID().toString().take(6)
        log(label)
        return current
    }

    fun log(message: String) {
        if (!enabled) return
        val line = "[$current] $message"
        Log.d("TubeAuth", line)
        _events.update { (it + line).takeLast(80) }
    }

    fun clear() { _events.value = emptyList() }
}
