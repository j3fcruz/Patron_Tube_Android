package com.patronhubdevs.tube.ui

import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import kotlinx.coroutines.CancellationException

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
    data class Failed(val failure: YouTubeFailure) : Loadable<Nothing>
}

suspend fun <T> loadable(block: suspend () -> T): Loadable<T> = try {
    Loadable.Ready(block())
} catch (c: CancellationException) {
    throw c
} catch (e: YouTubeException) {
    Loadable.Failed(e.failure)
}

/** Result of a user action, surfaced as a snackbar message. */
fun actionMessage(e: YouTubeException, fallback: String): String =
    com.patronhubdevs.tube.core.youtube.FailureMessages.of(e.failure).title.ifBlank { fallback }
