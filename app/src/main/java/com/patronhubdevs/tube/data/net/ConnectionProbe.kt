package com.patronhubdevs.tube.data.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress

/**
 * User-triggered connectivity check for the diagnostics screen. Sends no API key and no credentials:
 * it reports DNS results and the HTTP status (or the exact exception chain) of two plain requests made
 * with the same OkHttp client the app uses for YouTube.
 */
object ConnectionProbe {
    suspend fun run(client: OkHttpClient): List<String> = withContext(Dispatchers.IO) {
        buildList {
            for (host in listOf("www.googleapis.com", "www.google.com")) {
                val result = try {
                    InetAddress.getAllByName(host).joinToString { it.hostAddress ?: "?" }
                } catch (e: Exception) {
                    "DNS FAILED (${describe(e)})"
                }
                add("DNS $host: $result")
            }
            val urls = listOf(
                "https://www.google.com/generate_204",
                // No key on purpose: a healthy path answers 403, which proves the app can talk to the YouTube API host.
                "https://www.googleapis.com/youtube/v3/videoCategories?part=snippet&regionCode=US",
            )
            for (url in urls) {
                val started = System.nanoTime()
                val outcome = try {
                    client.newCall(Request.Builder().url(url).get().build()).execute().use { r ->
                        "HTTP ${r.code} in ${(System.nanoTime() - started) / 1_000_000} ms (${r.protocol})"
                    }
                } catch (e: Exception) {
                    "FAILED after ${(System.nanoTime() - started) / 1_000_000} ms: ${describe(e)}"
                }
                add("GET ${url.substringBefore('?')}: $outcome")
            }
        }
    }

    private fun describe(e: Throwable): String =
        generateSequence(e) { it.cause }.take(4).joinToString(" ← ") { t ->
            t.javaClass.simpleName + (t.message?.take(90)?.let { ": $it" } ?: "")
        }
}
