package com.patronhubdevs.tube

import com.patronhubdevs.tube.data.auth.OAuthClientStore
import android.content.Context
import com.patronhubdevs.tube.core.TimeSource
import com.patronhubdevs.tube.core.net.RateLimiter
import com.patronhubdevs.tube.core.playback.IndependentMediaGuard
import com.patronhubdevs.tube.core.quota.QuotaTracker
import com.patronhubdevs.tube.core.retention.RetentionPolicy
import com.patronhubdevs.tube.data.auth.AccountStore
import com.patronhubdevs.tube.data.auth.ApiKeyStore
import com.patronhubdevs.tube.data.auth.GoogleSignInManager
import com.patronhubdevs.tube.data.auth.YouTubeAuthorizer
import com.patronhubdevs.tube.data.db.TubeDatabase
import com.patronhubdevs.tube.data.local.LocalMediaImporter
import com.patronhubdevs.tube.data.net.HttpClientFactory
import com.patronhubdevs.tube.data.net.NetworkMonitor
import com.patronhubdevs.tube.data.prefs.SettingsRepository
import com.patronhubdevs.tube.data.prefs.SharedPrefsQuotaStore
import com.patronhubdevs.tube.data.repo.AccountRepository
import com.patronhubdevs.tube.data.repo.AccountSession
import com.patronhubdevs.tube.data.repo.LibraryRepository
import com.patronhubdevs.tube.data.repo.YouTubeRepository
import com.patronhubdevs.tube.data.youtube.YouTubeMapper
import com.patronhubdevs.tube.data.youtube.YouTubeRemote
import com.patronhubdevs.tube.nativecore.CoreEngine
import com.patronhubdevs.tube.nativecore.NativeCoreEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency graph (no DI framework: the graph is small and explicit, and avoids
 * annotation processing beyond Room).
 */
class AppContainer(context: Context) {
    private val app = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val time: TimeSource = TimeSource.System

    val engine: CoreEngine = NativeCoreEngine()
    val guard = IndependentMediaGuard(engine)
    val retention = RetentionPolicy(time)

    val settings = SettingsRepository(app)
    val network = NetworkMonitor(app, appScope)
    val database: TubeDatabase = TubeDatabase.build(app)

    val accountStore = AccountStore(app)
    val apiKeys = ApiKeyStore(app, builtInKey = BuildConfig.YOUTUBE_API_KEY)
    val oauthClient = OAuthClientStore(app, BuildConfig.GOOGLE_WEB_CLIENT_ID)
    val signInManager = GoogleSignInManager(app, oauthClient)
    val authorizer = YouTubeAuthorizer(app, accountStore, time)

    val quota = QuotaTracker(BuildConfig.YOUTUBE_DAILY_QUOTA_UNITS.coerceAtLeast(1), time, SharedPrefsQuotaStore(app))
    val okHttp by lazy { HttpClientFactory.okHttp(app) }
    val youTubeRemote by lazy { YouTubeRemote({ apiKeys.effectiveKey() }, quota, RateLimiter(), authorizer) }
    val youTube by lazy { YouTubeRepository(HttpClientFactory.youTubeApi(okHttp), youTubeRemote, YouTubeMapper(engine), engine) }

    val library = LibraryRepository(database, engine, guard, retention, time)
    val importer = LocalMediaImporter(app, library, engine, guard, time)
    val account by lazy { AccountRepository(signInManager, authorizer, accountStore, youTube) }
    val accountSession by lazy { AccountSession(account, youTube, appScope) }
}
