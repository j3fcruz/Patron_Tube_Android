package com.patronhubdevs.tube.core.youtube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Typed failure for every YouTube / Google API call. UI renders a state per kind. */
sealed interface YouTubeFailure {
    /** API key / OAuth client missing, invalid, restricted or the API not enabled. */
    data class NotConfigured(val detail: String) : YouTubeFailure
    data object Offline : YouTubeFailure
    data object Timeout : YouTubeFailure
    data class QuotaExceeded(val resetAtMillis: Long?) : YouTubeFailure
    data class RateLimited(val retryAfterSeconds: Long?) : YouTubeFailure
    /** Needs (re)authorization: missing/expired token. */
    data object AuthorizationRequired : YouTubeFailure
    /** Token valid but lacks the scope for this operation. */
    data object InsufficientScope : YouTubeFailure
    data class Forbidden(val reason: String) : YouTubeFailure
    data class NotFound(val reason: String) : YouTubeFailure
    data class Conflict(val reason: String) : YouTubeFailure
    data class BadRequest(val reason: String) : YouTubeFailure
    data class Server(val httpStatus: Int) : YouTubeFailure
    data class Unexpected(val detail: String) : YouTubeFailure

    val isTransient: Boolean
        get() = this is Offline || this is Timeout || this is Server || this is RateLimited
}

class YouTubeException(val failure: YouTubeFailure, cause: Throwable? = null) :
    Exception(failure.toString(), cause)

/** Parsed Google JSON error envelope: `{"error":{"code":403,"message":..,"errors":[{"reason":..}], "status":..}}`. */
data class GoogleErrorInfo(val code: Int?, val message: String?, val reasons: List<String>, val status: String?)

object GoogleErrorParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String?): GoogleErrorInfo {
        if (body.isNullOrBlank() || body.length > 64_000) return GoogleErrorInfo(null, null, emptyList(), null)
        return try {
            val error = (json.parseToJsonElement(body) as? JsonObject)?.get("error") as? JsonObject
                ?: return GoogleErrorInfo(null, null, emptyList(), null)
            val reasons = buildList {
                (error["errors"] as? JsonArray)?.forEach { e ->
                    (e as? JsonObject)?.get("reason")?.jsonPrimitive?.contentOrNull?.let(::add)
                }
                (error["details"] as? JsonArray)?.forEach { d ->
                    (d as? JsonObject)?.get("reason")?.jsonPrimitive?.contentOrNull?.let(::add)
                }
            }
            GoogleErrorInfo(
                code = error["code"]?.jsonPrimitive?.intOrNull,
                message = error["message"]?.jsonPrimitive?.contentOrNull,
                reasons = reasons,
                status = error["status"]?.jsonPrimitive?.contentOrNull,
            )
        } catch (_: Exception) {
            GoogleErrorInfo(null, null, emptyList(), null)
        }
    }
}

object YouTubeErrorMapper {
    private val NOT_CONFIGURED = setOf(
        "keyInvalid", "API_KEY_INVALID", "accessNotConfigured", "SERVICE_DISABLED",
        "ipRefererBlocked", "API_KEY_ANDROID_APP_BLOCKED", "API_KEY_SERVICE_BLOCKED", "keyExpired",
    )
    private val QUOTA = setOf("quotaExceeded", "dailyLimitExceeded", "RATE_LIMIT_EXCEEDED_DAILY")
    private val RATE = setOf("rateLimitExceeded", "userRateLimitExceeded", "RATE_LIMIT_EXCEEDED")
    private val SCOPE = setOf("insufficientPermissions", "ACCESS_TOKEN_SCOPE_INSUFFICIENT")

    fun map(httpStatus: Int, error: GoogleErrorInfo, retryAfterHeader: String?, quotaResetAtMillis: Long?): YouTubeFailure {
        val reasons = error.reasons.toSet()
        val first = error.reasons.firstOrNull() ?: error.status ?: "http_$httpStatus"
        return when {
            reasons.any { it in NOT_CONFIGURED } -> YouTubeFailure.NotConfigured(first)
            reasons.any { it in QUOTA } -> YouTubeFailure.QuotaExceeded(quotaResetAtMillis)
            httpStatus == 429 || reasons.any { it in RATE } ->
                YouTubeFailure.RateLimited(retryAfterHeader?.trim()?.toLongOrNull()?.coerceIn(0, 3600))
            reasons.any { it in SCOPE } -> YouTubeFailure.InsufficientScope
            httpStatus == 401 -> YouTubeFailure.AuthorizationRequired
            httpStatus == 403 -> YouTubeFailure.Forbidden(first)
            httpStatus == 404 -> YouTubeFailure.NotFound(first)
            httpStatus == 409 -> YouTubeFailure.Conflict(first)
            httpStatus == 400 && "subscriptionDuplicate" in reasons -> YouTubeFailure.Conflict("subscriptionDuplicate")
            httpStatus in 400..499 -> YouTubeFailure.BadRequest(first)
            httpStatus >= 500 -> YouTubeFailure.Server(httpStatus)
            else -> YouTubeFailure.Unexpected(first)
        }
    }
}
