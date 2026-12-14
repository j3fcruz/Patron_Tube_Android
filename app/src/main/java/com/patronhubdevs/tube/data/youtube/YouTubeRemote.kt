package com.patronhubdevs.tube.data.youtube

import com.patronhubdevs.tube.core.net.RateLimiter
import com.patronhubdevs.tube.core.net.RequestDeduplicator
import com.patronhubdevs.tube.core.net.RetryPolicy
import com.patronhubdevs.tube.core.net.execute
import com.patronhubdevs.tube.data.auth.AuthTrace
import com.patronhubdevs.tube.core.quota.AuthRequirement
import com.patronhubdevs.tube.core.quota.QuotaDecision
import com.patronhubdevs.tube.core.quota.QuotaTracker
import com.patronhubdevs.tube.core.quota.YouTubeOperation
import com.patronhubdevs.tube.core.youtube.GoogleErrorParser
import com.patronhubdevs.tube.core.youtube.YouTubeErrorMapper
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.UnknownHostException

/** Supplies OAuth access tokens. Implemented by YouTubeAuthorizer; faked in tests. */
interface AccessTokenProvider {
    /** Returns a token carrying [scope], or throws YouTubeException(AuthorizationRequired). */
    suspend fun accessToken(scope: String): String

    /** Called after a 401 so the provider drops/clears the stale token. */
    suspend fun invalidate(token: String)
}

/** Diagnostic record: failure kind + operation only (never tokens, URLs or user content). */
/** [cause] is the exception class name only (never a message, which could contain a URL or key). */
data class ApiDiagnostic(val operation: YouTubeOperation, val failure: YouTubeFailure, val atMillis: Long, val cause: String? = null)

/**
 * The single gateway for every YouTube Data API call:
 * configuration check -> quota reservation -> rate limiting -> (dedup) -> request with bounded
 * retry -> error mapping. Write operations are never deduplicated and never retried on
 * ambiguous failures (a 5xx on insert could have succeeded); they use [RetryPolicy.NONE].
 */
class YouTubeRemote(
    /** Resolves the API key per call so a key the user enters at runtime takes effect immediately. */
    private val apiKeyProvider: suspend () -> String,
    private val quota: QuotaTracker,
    private val limiter: RateLimiter,
    private val tokens: AccessTokenProvider,
    private val readRetry: RetryPolicy = RetryPolicy(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dedup = RequestDeduplicator<String, Any>()

    private val _lastFailure = MutableStateFlow<ApiDiagnostic?>(null)
    val lastFailure: StateFlow<ApiDiagnostic?> = _lastFailure.asStateFlow()

    suspend fun isApiKeyConfigured(): Boolean = apiKeyProvider().isNotBlank()

    /** Public read authenticated with the active API key (the user's own key, else the build's). */
    suspend fun <T : Any> publicRead(op: YouTubeOperation, dedupKey: String, block: suspend (key: String) -> Response<T>): T =
        publicReadWithKey(apiKeyProvider(), op, dedupKey, block)

    /**
     * Public read with an explicit key, used to test a candidate key before it is saved. Goes
     * through the same quota/rate-limit/error-mapping path as every other call.
     */
    suspend fun <T : Any> publicReadWithKey(
        key: String,
        op: YouTubeOperation,
        dedupKey: String,
        block: suspend (key: String) -> Response<T>,
    ): T {
        require(op.auth == AuthRequirement.API_KEY)
        if (key.isBlank()) fail(op, YouTubeFailure.NotConfigured("no API key set"))
        @Suppress("UNCHECKED_CAST")
        return dedup.run("$op|$dedupKey") { guarded(op, readRetry) { block(key) } } as T
    }

    /** Authorized read of the user's own data (OAuth, youtube.readonly). */
    suspend fun <T : Any> authorizedRead(op: YouTubeOperation, dedupKey: String, block: suspend (auth: String) -> Response<T>): T {
        require(op.auth == AuthRequirement.OAUTH_READ)
        @Suppress("UNCHECKED_CAST")
        return dedup.run("$op|$dedupKey") { withToken(op, readRetry, block) } as T
    }

    /** Account-modifying call (OAuth, youtube). Caller must have obtained explicit user confirmation. */
    suspend fun <T : Any> authorizedWrite(op: YouTubeOperation, block: suspend (auth: String) -> Response<T>): T {
        require(op.auth == AuthRequirement.OAUTH_WRITE)
        return withToken(op, RetryPolicy.NONE, block)
    }

    private suspend fun <T : Any> withToken(op: YouTubeOperation, retry: RetryPolicy, block: suspend (auth: String) -> Response<T>): T {
        val scope = requireNotNull(op.requiredScope)
        val token = tokens.accessToken(scope)
        return try {
            guarded(op, retry) { block("Bearer $token") }
        } catch (e: YouTubeException) {
            if (e.failure != YouTubeFailure.AuthorizationRequired) throw e
            // Token expired/revoked: clear it and try exactly once more with a fresh token.
            tokens.invalidate(token)
            val fresh = tokens.accessToken(scope)
            guarded(op, retry) { block("Bearer $fresh") }
        }
    }

    private suspend fun <T : Any> guarded(op: YouTubeOperation, retry: RetryPolicy, call: suspend () -> Response<T>): T {
        when (val decision = quota.tryReserve(op)) {
            is QuotaDecision.Denied -> fail(op, YouTubeFailure.QuotaExceeded(decision.resetAtMillis))
            QuotaDecision.Allowed -> Unit
        }
        return retry.execute { attempt ->
            if (attempt > 1 && quota.tryReserve(op) is QuotaDecision.Denied) {
                fail(op, YouTubeFailure.QuotaExceeded(quota.nextResetMillis()))
            }
            limiter.acquire()
            AuthTrace.log("API request started: $op")
            val response = try {
                call()
            } catch (c: CancellationException) {
                throw c
            } catch (e: InterruptedIOException) {
                fail(op, YouTubeFailure.Timeout, e)
            } catch (e: UnknownHostException) {
                fail(op, YouTubeFailure.Offline, e)
            } catch (e: IOException) {
                fail(op, YouTubeFailure.Offline, e)
            } catch (e: kotlinx.serialization.SerializationException) {
                fail(op, YouTubeFailure.Unexpected("malformed response"), e)
            }
            AuthTrace.log("API response: $op http=${response.code()}")
            if (response.isSuccessful) {
                val body = response.body()
                @Suppress("UNCHECKED_CAST")
                body ?: (if (response.code() == 204) Unit as T else fail(op, YouTubeFailure.Unexpected("empty body")))
            } else {
                val errorText = try { response.errorBody()?.string()?.take(64_000) } catch (_: IOException) { null }
                val failure = YouTubeErrorMapper.map(
                    httpStatus = response.code(),
                    error = GoogleErrorParser.parse(errorText),
                    retryAfterHeader = response.headers()["Retry-After"],
                    quotaResetAtMillis = quota.nextResetMillis(),
                )
                if (failure is YouTubeFailure.QuotaExceeded) quota.markExhausted()
                fail(op, failure)
            }
        }
    }

    private fun fail(op: YouTubeOperation, failure: YouTubeFailure, cause: Throwable? = null): Nothing {
        AuthTrace.log("API failure: $op category=${failure.javaClass.simpleName}")
        _lastFailure.value = ApiDiagnostic(op, failure, now(), cause?.javaClass?.simpleName)
        throw YouTubeException(failure, cause)
    }
}
