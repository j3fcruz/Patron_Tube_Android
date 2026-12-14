package com.patronhubdevs.tube.core

/** Injectable wall clock so time-dependent policy (quota day, retention, rate limits) is testable. */
fun interface TimeSource {
    fun nowMillis(): Long

    companion object {
        val System: TimeSource = TimeSource { java.lang.System.currentTimeMillis() }
    }
}
