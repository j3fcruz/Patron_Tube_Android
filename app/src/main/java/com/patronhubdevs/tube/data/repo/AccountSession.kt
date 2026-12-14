package com.patronhubdevs.tube.data.repo

import com.patronhubdevs.tube.core.auth.AccountPhases
import com.patronhubdevs.tube.data.auth.AuthTrace
import com.patronhubdevs.tube.core.auth.GoogleAuthStage
import com.patronhubdevs.tube.core.auth.AuthorizationStage
import com.patronhubdevs.tube.core.auth.AuthStages
import com.patronhubdevs.tube.core.auth.AuthFailure
import com.patronhubdevs.tube.core.auth.AuthPhase
import com.patronhubdevs.tube.core.auth.OAuthStatus
import com.patronhubdevs.tube.core.auth.YouTubeAccountStatus
import com.patronhubdevs.tube.core.youtube.FailureMessages
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import com.patronhubdevs.tube.data.youtube.ChannelDetails
import com.patronhubdevs.tube.data.youtube.PlaylistSummary
import com.patronhubdevs.tube.data.youtube.SubscriptionInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One list of the account (subscriptions or playlists): the first page only; the full lists have their own paged screens. */
data class AccountSection<T>(
    val items: List<T> = emptyList(),
    val total: Int? = null,
    val hasMore: Boolean = false,
    /** User-facing message when this section failed to load. */
    val error: String? = null,
    val loaded: Boolean = false,
)

/** Everything loaded from the YouTube account of the signed-in Google user. Memory only; cleared on sign-out or account change. */
data class AccountData(
    val status: YouTubeAccountStatus = YouTubeAccountStatus.NOT_LOADED,
    val channel: ChannelDetails? = null,
    val channelError: String? = null,
    val subscriptions: AccountSection<SubscriptionInfo> = AccountSection(),
    val playlists: AccountSection<PlaylistSummary> = AccountSection(),
    /** The Google grant could not be refreshed silently (expired or revoked): authorization must be requested again. */
    val reauthorizationNeeded: Boolean = false,
    /** Which Google account these data belong to. */
    val forEmail: String? = null,
)

/**
 * Single source of truth for the Google account experience: combines sign-in state, YouTube
 * authorization and the loaded account data into one [AuthPhase]. Data are keyed to the signed-in
 * email and wiped when the account changes or signs out, so one account never sees another's data.
 */
class AccountSession(
    private val account: AccountRepository,
    private val youTube: YouTubeRepository,
    scope: CoroutineScope,
) {
    private val _data = MutableStateFlow(AccountData())
    val data: StateFlow<AccountData> = _data.asStateFlow()
    private val mutex = Mutex()

    val phase: StateFlow<AuthPhase> = combine(account.state, _data, account.signingIn) { acct, d, busy ->
        AccountPhases.derive(acct.isSignedIn, busy, acct.canReadYouTube, d.reauthorizationNeeded, d.status)
    }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, AuthPhase.SIGNED_OUT)

    val oauthStatus: StateFlow<OAuthStatus> = combine(account.state, _data) { acct, d ->
        AccountPhases.oauthStatus(acct.canReadYouTube, d.reauthorizationNeeded)
    }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, OAuthStatus.NOT_AUTHORIZED)

    /** Precise stage of each part of the flow, for the UI and diagnostics. */
    val googleStage: StateFlow<GoogleAuthStage> =
        combine(account.state, account.signingIn, account.signInFailure) { acct, busy, failure ->
            AuthStages.googleAuth(acct.isSignedIn, busy, failure != null)
        }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, GoogleAuthStage.SIGNED_OUT)

    val authorizationStage: StateFlow<AuthorizationStage> = account.authorizationStage

    /** Newest sign-in or authorization failure, whichever applies. */
    val lastAuthFailure: StateFlow<AuthFailure?> =
        combine(account.signInFailure, account.authorizationFailure) { a, b -> b ?: a }
            .stateIn(scope, SharingStarted.Eagerly, null)

    init {
        scope.launch { phase.collect { AuthTrace.log("account phase -> $it") } }
        // Wipe account data whenever the signed-in account changes (including sign-out).
        scope.launch {
            account.state.map { it.profile?.email }.distinctUntilChanged().collect { email ->
                if (_data.value.forEmail != email) {
                    AuthTrace.log("signed-in account changed; account data cleared")
                    _data.value = AccountData(forEmail = email)
                    youTube.clearCache()
                }
            }
        }
    }

    fun clear() {
        _data.value = AccountData(forEmail = null)
        youTube.clearCache()
    }

    /** Called after an interactive authorization attempt or at app use: the grant is considered fresh. */
    fun markReauthorized() = _data.update { it.copy(reauthorizationNeeded = false) }

    /** Loads channel, subscriptions and playlists (3 quota units). Safe to call repeatedly; concurrent calls are ignored. */
    suspend fun load() {
        if (!mutex.tryLock()) return
        try {
            AuthTrace.begin("loading YouTube account data")
            val acct = account.state.first()
            val email = acct.profile?.email
            if (email == null || !acct.canReadYouTube) return
            _data.value = AccountData(status = YouTubeAccountStatus.LOADING, forEmail = email)

            var needsAuth = false
            fun failure(e: Exception): String? {
                if (e is YouTubeException && e.failure == YouTubeFailure.AuthorizationRequired) needsAuth = true
                val f = (e as? YouTubeException)?.failure ?: return "Something went wrong (${e.javaClass.simpleName})."
                val copy = FailureMessages.of(f)
                return "${copy.title}. ${copy.body}"
            }

            var channel: ChannelDetails? = null
            var channelError: String? = null
            AuthTrace.log("API request started: channels.list mine=true")
            try { channel = youTube.myChannel() } catch (e: CancellationException) { throw e } catch (e: Exception) { channelError = failure(e) }

            val subs = try {
                val p = youTube.mySubscriptions(null)
                AccountSection(p.items, p.totalResults, p.nextPageToken != null, loaded = true)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { AccountSection<SubscriptionInfo>(error = failure(e)) }

            val lists = try {
                val p = youTube.myPlaylists(null)
                AccountSection(p.items, p.totalResults, p.nextPageToken != null, loaded = true)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { AccountSection<PlaylistSummary>(error = failure(e)) }

            val status = when {
                channelError != null && subs.error != null && lists.error != null -> YouTubeAccountStatus.ERROR
                channel == null && channelError == null -> YouTubeAccountStatus.NO_CHANNEL
                channelError != null && !subs.loaded && !lists.loaded -> YouTubeAccountStatus.ERROR
                else -> YouTubeAccountStatus.AVAILABLE
            }
            // Only publish if the same account is still signed in (it may have changed while loading).
            AuthTrace.log("load finished: status=$status channel=${channel != null} subs=${subs.items.size} playlists=${lists.items.size} needsAuth=$needsAuth")
            if (_data.value.forEmail == email) {
                _data.value = AccountData(status, channel, channelError, subs, lists, needsAuth, email)
            }
        } finally {
            mutex.unlock()
        }
    }
}
