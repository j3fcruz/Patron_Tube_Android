package com.patronhubdevs.tube.data.net

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.patronhubdevs.tube.BuildConfig
import com.patronhubdevs.tube.data.youtube.YouTubeApi
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * One OkHttp client for Google APIs.
 * - HTTPS only (network_security_config + googleapis base URL); platform TLS validation unchanged.
 * - Bounded timeouts; no HTTP logging interceptor in any build (tokens travel in headers).
 * - X-Android-Package / X-Android-Cert so an Android-restricted API key is accepted.
 * - retryOnConnectionFailure stays at its default (true): OkHttp 4 needs it to fall back to the next IP address of a
 *   host (googleapis.com is dual-stack IPv4/IPv6). With it off, one unreachable address (broken IPv6, VPN) fails the
 *   whole call as "offline". Request-level retry policy (quota, backoff) is still owned by YouTubeRemote.
 */
object HttpClientFactory {

    fun okHttp(context: Context): OkHttpClient {
        val certSha1 = signingCertSha1(context)
        val identity = Interceptor { chain ->
            val req = chain.request().newBuilder()
                .header("X-Android-Package", context.packageName)
                .apply { if (certSha1 != null) header("X-Android-Cert", certSha1) }
                .header("User-Agent", "PatronHubDevsTube/${BuildConfig.VERSION_NAME} (Android ${Build.VERSION.RELEASE})")
                .build()
            chain.proceed(req)
        }
        val httpsOnly = Interceptor { chain ->
            require(chain.request().url.isHttps) { "cleartext request blocked" }
            chain.proceed(chain.request())
        }
        return OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(httpsOnly)
            .addInterceptor(identity)
            .build()
    }

    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    fun youTubeApi(client: OkHttpClient, baseUrl: String = YouTubeApi.BASE_URL): YouTubeApi =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(YouTubeApi::class.java)

    /** SHA-1 of the APK signing certificate, uppercase hex without separators (Google API key format). */
    fun signingCertSha1(context: Context): String? = runCatching {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val si = info.signingInfo ?: return null
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val cert = signatures?.lastOrNull()?.toByteArray() ?: return null
        MessageDigest.getInstance("SHA-1").digest(cert).joinToString("") { "%02X".format(it) }
    }.getOrNull()
}
