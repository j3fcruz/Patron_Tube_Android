package com.patronhubdevs.tube.ui.screens

import androidx.compose.ui.Alignment
import com.patronhubdevs.tube.ui.theme.Dimens
import com.patronhubdevs.tube.ui.components.ControlLabel
import com.patronhubdevs.tube.ui.components.ActionRow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import com.patronhubdevs.tube.ui.components.TubeFilterChip
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaLibraryInfo
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.patronhubdevs.tube.BuildConfig
import com.patronhubdevs.tube.core.youtube.FailureMessages
import com.patronhubdevs.tube.data.net.HttpClientFactory
import com.patronhubdevs.tube.data.prefs.AppSettings
import com.patronhubdevs.tube.data.prefs.ThemeMode
import com.patronhubdevs.tube.data.youtube.SafeSearch
import com.patronhubdevs.tube.nativecore.NativeCoreEngine
import com.patronhubdevs.tube.ui.LocalAppContainer
import com.patronhubdevs.tube.ui.components.ConfirmDialog
import com.patronhubdevs.tube.ui.components.GOOGLE_PRIVACY_URL
import com.patronhubdevs.tube.ui.components.SectionHeader
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.components.YOUTUBE_TERMS_URL
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.theme.MetaTextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoilApi::class)
@Composable
fun SettingsScreen(nav: NavActions) {
    val c = LocalAppContainer.current
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val s by c.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    var confirmWipe by remember { mutableStateOf(false) }
    var region by remember(s.regionCode) { mutableStateOf(s.regionCode) }
    var info by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TubeTopBar("Settings", onBack = nav::back)

        SectionHeader("Appearance")
        ActionRow(Modifier.padding(horizontal = 16.dp)) {
            ThemeMode.entries.forEach { m ->
                TubeFilterChip(s.themeMode == m, { scope.launch { c.settings.setTheme(m) } }, label = m.name.lowercase().replaceFirstChar(Char::uppercase))
            }
        }

        SectionHeader("Search & discovery")
        SwitchRow("Keep search history on this device", s.searchHistoryEnabled) { scope.launch { c.settings.setSearchHistoryEnabled(it) } }
        TextButton(onClick = { scope.launch { c.library.clearSearchHistory(); info = "Search history cleared" } }, modifier = Modifier.padding(horizontal = Dimens.ButtonEdgeInset)) { Text("Clear search history") }
        ControlLabel("SafeSearch (YouTube search filter)")
        ActionRow(Modifier.padding(horizontal = 16.dp)) {
            SafeSearch.entries.forEach { v ->
                TubeFilterChip(s.safeSearch == v, { scope.launch { c.settings.setSafeSearch(v) } }, label = when (v) { SafeSearch.NONE -> "Off"; SafeSearch.MODERATE -> "Moderate"; SafeSearch.STRICT -> "Strict" })
            }
        }
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.ItemGap)) {
            OutlinedTextField(region, { region = it.take(2).uppercase() }, label = { Text("Region (ISO code)") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(
                enabled = region.length == 2 && region.all { it in 'A'..'Z' } && region != s.regionCode,
                onClick = { scope.launch { c.settings.setRegion(region); info = "Region set to $region" } },
                modifier = Modifier.semantics { contentDescription = "Save region" },
            ) { Text("Save") }
        }

        SectionHeader("Playback (your own media)")
        SwitchRow("Continue playing in the background", s.independentBackgroundPlayback) { scope.launch { c.settings.setIndependentBackground(it) } }
        SwitchRow("Resume where you left off", s.resumeIndependentPlayback) { scope.launch { c.settings.setResume(it) } }
        ControlLabel("Default speed")
        ActionRow(Modifier.padding(horizontal = 16.dp)) {
            listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { sp ->
                TubeFilterChip(s.defaultPlaybackSpeed == sp, { scope.launch { c.settings.setDefaultSpeed(sp) } }, label = "${sp}x")
            }
        }
        Text(
            "YouTube videos always play in YouTube's official player, in the foreground only.",
            style = MetaTextStyle, modifier = Modifier.padding(16.dp),
        )

        SectionHeader("Storage & privacy")
        TextButton(onClick = {
            scope.launch {
                withContext(Dispatchers.IO) { context.imageLoader.diskCache?.clear() }
                context.imageLoader.memoryCache?.clear()
                c.youTube.clearCache()
                info = "Caches cleared"
            }
        }, modifier = Modifier.padding(horizontal = Dimens.ButtonEdgeInset)) { Text("Clear image and API caches") }
        TextButton(onClick = { scope.launch { c.library.clearRecent(); info = "History cleared" } }, modifier = Modifier.padding(horizontal = Dimens.ButtonEdgeInset)) { Text("Clear app history") }
        TextButton(onClick = { confirmWipe = true }, modifier = Modifier.padding(horizontal = Dimens.ButtonEdgeInset)) {
            Text("Delete all data on this device", color = MaterialTheme.colorScheme.error)
        }
        info?.let { Text(it, style = MetaTextStyle, modifier = Modifier.padding(horizontal = 16.dp)) }

        SectionHeader("Information")
        NavRow("YouTube API key", "Use your own key") { nav.open(Routes.API_KEY) }
        NavRow("API diagnostics") { nav.open(Routes.DIAGNOSTICS) }
        NavRow("Privacy policy") { nav.open(Routes.PRIVACY) }
        NavRow("YouTube Terms of Service", external = true) { uri.openUri(YOUTUBE_TERMS_URL) }
        NavRow("Google Privacy Policy", external = true) { uri.openUri(GOOGLE_PRIVACY_URL) }
        NavRow("Open-source licenses") { nav.open(Routes.LICENSES) }
        NavRow("About") { nav.open(Routes.ABOUT) }
        androidx.compose.foundation.layout.Spacer(Modifier.navigationBarsPadding())
    }

    if (confirmWipe) {
        ConfirmDialog(
            "Delete all data on this device?",
            "Removes library entries, local playlists, bookmarks, history, caches and the stored account profile, and signs you out. Your media files themselves are not deleted.",
            "Delete everything",
            onConfirm = {
                scope.launch {
                    c.account.signOut()
                    c.library.deleteAllLocalData()
                    withContext(Dispatchers.IO) { context.imageLoader.diskCache?.clear() }
                    context.imageLoader.memoryCache?.clear()
                    c.settings.resetPreferences()
                    info = "All local data deleted"
                }
            },
            onDismiss = { confirmWipe = false },
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        trailingContent = { Switch(checked, null) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    )
}

/** Configuration and health checks. Never displays secrets or tokens. */
@Composable
fun DiagnosticsScreen(nav: NavActions) {
    val c = LocalAppContainer.current
    val context = LocalContext.current
    val online by c.network.isOnline.collectAsStateWithLifecycle()
    val last by c.youTubeRemote.lastFailure.collectAsStateWithLifecycle()
    val quota = remember { c.quota.snapshot() }
    val certSha1 = remember { HttpClientFactory.signingCertSha1(context) }
    val fmt = DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault())
    val native = c.engine as? NativeCoreEngine

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TubeTopBar("API diagnostics", onBack = nav::back)
        val userKey by c.apiKeys.userKey.collectAsStateWithLifecycle(initialValue = null)
        NavRow(
            "YouTube API key",
            when {
                userKey != null -> "CONFIGURED — your own key"
                c.apiKeys.hasBuiltInKey -> "CONFIGURED — built into this build"
                else -> "MISSING — tap to add your key"
            },
        ) { nav.open(Routes.API_KEY) }
        val oauthUser by c.oauthClient.userId.collectAsStateWithLifecycle(initialValue = null)
        val account by c.account.state.collectAsStateWithLifecycle(initialValue = com.patronhubdevs.tube.data.repo.AccountState(null))
        NavRow(
            "Google OAuth web client ID",
            when {
                oauthUser != null -> "CONFIGURED — entered in this app"
                c.oauthClient.builtInUsable -> "CONFIGURED — built into this build"
                c.oauthClient.builtInMalformed -> "INVALID — the value built into this build is malformed"
                else -> "MISSING — tap to set up Google sign-in"
            },
        ) { nav.open(Routes.OAUTH_CLIENT) }
        Diag("Google Play services", if (c.signInManager.isPlayServicesAvailable()) "AVAILABLE" else "UNAVAILABLE — Google sign-in disabled")
        val googleStage by c.accountSession.googleStage.collectAsStateWithLifecycle()
        val authStage by c.accountSession.authorizationStage.collectAsStateWithLifecycle()
        val authFailure by c.accountSession.lastAuthFailure.collectAsStateWithLifecycle()
        val acctData by c.accountSession.data.collectAsStateWithLifecycle()
        val effectiveWebId by c.oauthClient.effective.collectAsStateWithLifecycle(initialValue = "")
        Diag("Google authentication", googleStage.name)
        Diag("YouTube authorization", authStage.name + if (authStage == com.patronhubdevs.tube.core.auth.AuthorizationStage.AUTHORIZED) " (a token was issued; confirmed by a successful request below)" else "")
        Diag(
            "Android OAuth client",
            com.patronhubdevs.tube.core.auth.AuthStages.androidClient(
                webClientPresent = effectiveWebId.isNotBlank(),
                signedIn = account.profile != null,
                mismatchEvidence = authFailure?.category == com.patronhubdevs.tube.core.auth.AuthFailure.Category.CONFIGURATION_MISMATCH,
            ).name,
        )
        authFailure?.let { Diag("Last sign-in/authorization problem", it.message) }
        val attempt by c.account.signInAttempt.collectAsStateWithLifecycle()
        attempt?.let { a ->
            Diag("Last Google sign-in call", "${a.outcome} after ${a.elapsedMs} ms" + (a.exceptionClass?.let { e -> " · $e" } ?: "") + (a.message?.let { m -> " · $m" } ?: ""), mono = true)
        }
        Diag(
            "YouTube account",
            when (acctData.status) {
                com.patronhubdevs.tube.core.auth.YouTubeAccountStatus.ERROR -> "LOAD_FAILED"
                else -> acctData.status.name
            },
        )
        Diag("Native core (tube-core)", if (c.engine.isAvailable) "v${c.engine.version}" else "UNAVAILABLE (${native?.loadFailureReason}) — link parsing, media import and stream guard are disabled")
        Diag("Network", if (online) "ONLINE" else "OFFLINE")
        Diag(
            "Quota estimate (this device)",
            "${quota.unitsUsed} / ${c.quota.budget} units today (Pacific). Resets ${fmt.format(Instant.ofEpochMilli(c.quota.nextResetMillis()))}" +
                if (quota.serverExhausted) " · server reported quota exhausted" else "",
        )
        Diag("Last API problem", last?.let { "${it.operation}: ${FailureMessages.of(it.failure).title} (${fmt.format(Instant.ofEpochMilli(it.atMillis))})" + (it.cause?.let { k -> " · $k" } ?: "") } ?: "None")

        SectionHeader("Connection tests")
        Text(
            "Each test checks one thing. The API-key and authorized-request tests cost 1 quota unit; the others cost none. No test asks for new permissions.",
            style = MetaTextStyle, modifier = Modifier.padding(horizontal = 16.dp),
        )
        var results by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        var running by remember { mutableStateOf<String?>(null) }
        val testScope = rememberCoroutineScope()
        val hostActivity = remember(context) { context.hostActivity() }
        fun runTest(name: String, block: suspend () -> String) {
            if (running != null) return
            running = name
            testScope.launch {
                val outcome = try {
                    block()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    "UNEXPECTED ERROR (${e.javaClass.simpleName})"
                }
                results = listOf(name to outcome) + results.filterNot { it.first == name }
                running = null
            }
        }
        com.patronhubdevs.tube.ui.components.ActionRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            androidx.compose.material3.OutlinedButton(enabled = running == null, onClick = {
                runTest("Network") { com.patronhubdevs.tube.data.net.ConnectionProbe.run(c.okHttp).joinToString("\n") }
            }) { Text("Test network") }
            androidx.compose.material3.OutlinedButton(enabled = running == null, onClick = {
                runTest("YouTube API key") {
                    val key = c.apiKeys.effectiveKey()
                    if (key.isBlank()) "CONFIGURATION ERROR — no API key set (Settings › YouTube API key)"
                    else try {
                        c.youTube.checkApiKey(key)
                        "OK — Google accepted the key (1 quota unit)"
                    } catch (e: com.patronhubdevs.tube.core.youtube.YouTubeException) {
                        classifyFailure(e.failure)
                    }
                }
            }) { Text("Test API key") }
            androidx.compose.material3.OutlinedButton(enabled = running == null, onClick = {
                runTest("OAuth configuration") {
                    val id = c.oauthClient.effectiveId()
                    listOf(
                        if (id.isBlank()) "Web client ID: MISSING (or invalid) — tap “Google OAuth web client ID” above"
                        else "Web client ID: present, format valid",
                        "Package: ${context.packageName}",
                        "Signing SHA-1: " + (certSha1?.chunked(2)?.joinToString(":") ?: "unavailable"),
                        "Play services: " + if (c.signInManager.isPlayServicesAvailable()) "AVAILABLE" else "UNAVAILABLE",
                        "Not checked here: whether Google has an Android OAuth client for this package + SHA-1. Only “Test Google sign-in” can confirm that.",
                    ).joinToString("\n")
                }
            }) { Text("Check OAuth setup") }
            androidx.compose.material3.OutlinedButton(enabled = running == null, onClick = {
                runTest("Google sign-in") {
                    val activity = hostActivity ?: return@runTest "ERROR — no activity available"
                    when (val r = c.account.signIn(activity)) {
                        is com.patronhubdevs.tube.data.auth.SignInResult.Success -> "OK — Google sign-in worked. The account is now signed in on this device (same as Account › Sign in)."
                        com.patronhubdevs.tube.data.auth.SignInResult.Cancelled -> "CANCELLED — the account chooser was closed after a normal pause, so it is treated as you cancelling. Not an error."
                        is com.patronhubdevs.tube.data.auth.SignInResult.RejectedQuickly -> "REJECTED — " + com.patronhubdevs.tube.core.auth.SignInTiming.quickCancelMessage(r.elapsedMs)
                        com.patronhubdevs.tube.data.auth.SignInResult.NoGoogleAccount -> "NO ACCOUNT — add a Google account in Android Settings › Accounts."
                        com.patronhubdevs.tube.data.auth.SignInResult.PlayServicesUnavailable -> "UNAVAILABLE — Google Play services is required."
                        com.patronhubdevs.tube.data.auth.SignInResult.NotConfigured -> "CONFIGURATION ERROR — no valid Web client ID set."
                        is com.patronhubdevs.tube.data.auth.SignInResult.Failed ->
                            "AUTHENTICATION FAILED (${r.reason}${r.detail?.let { d -> ": $d" } ?: ""}) — usual causes: the Web client ID is from a different project than the Android OAuth client, no Android client exists for this package + SHA-1, or your account is not a Test user on the OAuth consent screen. " +
                                (com.patronhubdevs.tube.core.auth.GmsStatus.classifyMessage(r.detail)?.message ?: "")
                    }
                }
            }) { Text("Test Google sign-in") }
            androidx.compose.material3.OutlinedButton(enabled = running == null, onClick = {
                runTest("YouTube authorization") {
                    if (account.profile == null) "SKIPPED — sign in first (Account tab)."
                    else when (val r = c.account.authorizeRead()) {
                        com.patronhubdevs.tube.data.auth.AuthorizationOutcome.Granted -> {
                            c.accountSession.markReauthorized()
                            "OK — Google issued read-only YouTube access (no API call made, no quota used)"
                        }
                        com.patronhubdevs.tube.data.auth.AuthorizationOutcome.Denied -> "DECLINED — Google returned without the youtube.readonly permission"
                        com.patronhubdevs.tube.data.auth.AuthorizationOutcome.Cancelled -> "CANCELLED — the consent screen was closed. Not an error."
                        com.patronhubdevs.tube.data.auth.AuthorizationOutcome.NotSignedIn -> "SKIPPED — sign in first"
                        is com.patronhubdevs.tube.data.auth.AuthorizationOutcome.Failed -> "AUTHORIZATION FAILED — ${r.reason}"
                    }
                }
            }) { Text("Test YouTube authorization") }
            androidx.compose.material3.OutlinedButton(enabled = running == null, onClick = {
                runTest("My channel") {
                    authorizedCall(account) {
                        val ch = c.youTube.myChannel()
                        if (ch == null) "VERIFIED request OK — NO CHANNEL: this Google account has no YouTube channel (1 quota unit)"
                        else "VERIFIED — loaded channel “${ch.title}” (1 quota unit)"
                    }
                }
            }) { Text("Load my channel") }
            androidx.compose.material3.OutlinedButton(enabled = running == null, onClick = {
                runTest("My subscriptions") {
                    authorizedCall(account) {
                        val p = c.youTube.mySubscriptions(null)
                        "VERIFIED — ${p.items.size} loaded" + (p.totalResults?.let { " of $it" } ?: "") + " (1 quota unit)" + if (p.items.isEmpty()) " · EMPTY: no subscriptions" else ""
                    }
                }
            }) { Text("Load my subscriptions") }
            androidx.compose.material3.OutlinedButton(enabled = running == null, onClick = {
                runTest("My playlists") {
                    authorizedCall(account) {
                        val p = c.youTube.myPlaylists(null)
                        "VERIFIED — ${p.items.size} loaded" + (p.totalResults?.let { " of $it" } ?: "") + " (1 quota unit)" + if (p.items.isEmpty()) " · EMPTY: no playlists" else ""
                    }
                }
            }) { Text("Load my playlists") }
        }
        running?.let { Text("Running: $it…", style = MetaTextStyle, modifier = Modifier.padding(horizontal = 16.dp)) }
        results.forEach { (name, text) -> Diag(name, text, mono = true) }
        if (BuildConfig.DEBUG) {
            SectionHeader("Authorization trace (debug build only)")
            val trace by com.patronhubdevs.tube.data.auth.AuthTrace.events.collectAsStateWithLifecycle()
            Text(
                "Stages, scope names, status codes and yes/no flags only. Tokens and e-mail addresses are never recorded. Release builds keep no trace.",
                style = MetaTextStyle, modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (trace.isEmpty()) Text("No events yet.", style = MetaTextStyle, modifier = Modifier.padding(horizontal = 16.dp))
            trace.takeLast(40).forEach { line -> Diag("", line, mono = true) }
            TextButton(onClick = { com.patronhubdevs.tube.data.auth.AuthTrace.clear() }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Clear trace") }
        }
        SectionHeader("Values for Google Cloud console")
        Diag("Package name", context.packageName, mono = true)
        Diag("Signing certificate SHA-1", certSha1?.chunked(2)?.joinToString(":") ?: "Unavailable", mono = true)
        Text(
            "Restrict the API key to Android apps with exactly these values and to “YouTube Data API v3”. The OAuth Android client must use the same package and SHA-1.",
            style = MetaTextStyle, modifier = Modifier.padding(16.dp).navigationBarsPadding(),
        )
    }
}

@Composable
private fun Diag(label: String, value: String, mono: Boolean = false) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = { Text(value, fontFamily = if (mono) FontFamily.Monospace else null) },
    )
}

/** PatronHubDevs Official Android About Signature (standard v1.1). */
// MediaLibraryInfo.VERSION is @UnstableApi in Media3 (read-only version string).
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun AboutScreen(nav: NavActions) {
    val c = LocalAppContainer.current
    val uri = LocalUriHandler.current
    val year = LocalDate.now().year
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TubeTopBar("About", onBack = nav::back)
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(com.patronhubdevs.tube.R.drawable.ic_patrontube_logo),
                contentDescription = "PatronHubDevs Tube app icon",
                modifier = Modifier.size(96.dp),
            )
            Text("PatronHubDevs Tube", style = MaterialTheme.typography.headlineSmall)
            Text("Watch. Discover. Enjoy.", color = MaterialTheme.colorScheme.primary)
        }
        SectionHeader("Application")
        Diag("Version", "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
        Diag("Package ID", BuildConfig.APPLICATION_ID, mono = true)
        Diag("Build type", BuildConfig.BUILD_TYPE)
        Diag("Android", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        SectionHeader("Engines")
        Diag("Media3 (independent player)", MediaLibraryInfo.VERSION)
        Diag("PatronHubDevs tube-core (Rust)", c.engine.version ?: "unavailable")
        Diag("YouTube playback", "Official YouTube IFrame Player (system WebView)")

        SectionHeader("What's new in v${BuildConfig.VERSION_NAME}")
        Text(
            listOf(
                "First release.",
                "Bring your own YouTube API key in Settings (stored encrypted on this device).",
                "Search, Explore (trending by region and category), channels and playlists via YouTube Data API v3.",
                "Optional Sign in with Google, with separate, step-by-step YouTube permissions and one-tap revoke.",
                "Subscriptions and YouTube playlist management with confirmation for every change.",
                "Official YouTube player for YouTube videos; separate Library player for your own media with background play, picture-in-picture, resume and subtitles.",
                "Bookmarks, local playlists and history stored only on this device; 30-day refresh/removal of YouTube data.",
                "Google sign-in setup screen: add your own OAuth Web client ID in the app, with API diagnostics tests for network, API key, sign-in configuration and authorized requests.",
                "Account tab after sign-in: separate Connect YouTube step (read-only), then your channel, subscriptions and playlists; data are cleared on sign-out or when the Google account changes.",
                "No advertising or tracking SDKs; PatronHubDevs Tube shows no ads of its own.",
                "New app icon.",
            ).joinToString("\n") { "• $it" },
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp),
        )

        SectionHeader("YouTube API Services")
        Text(
            "This app uses YouTube API Services. It is an independent app and is not endorsed by or affiliated with YouTube or Google.",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp),
        )
        ActionRow(Modifier.padding(horizontal = Dimens.ButtonEdgeInset)) {
            TextButton(onClick = { uri.openUri(YOUTUBE_TERMS_URL) }) { Text("YouTube Terms") }
            TextButton(onClick = { uri.openUri(GOOGLE_PRIVACY_URL) }) { Text("Google Privacy") }
            TextButton(onClick = { nav.open(Routes.PRIVACY) }) { Text("Our privacy policy") }
        }

        SectionHeader("Publisher")
        Diag("Publisher", BuildConfig.PUBLISHER_NAME)
        if (BuildConfig.PRODUCT_WEBSITE.isNotBlank()) {
            ListItem(
                headlineContent = { Text("Official Product Website") },
                supportingContent = { Text(BuildConfig.PRODUCT_WEBSITE) },
                modifier = Modifier.clickable { uri.openUri(BuildConfig.PRODUCT_WEBSITE) },
            )
        }
        ListItem(
            headlineContent = { Text("Official Website") },
            supportingContent = { Text(BuildConfig.PUBLISHER_WEBSITE) },
            modifier = Modifier.clickable { uri.openUri(BuildConfig.PUBLISHER_WEBSITE) },
        )
        NavRow("Open-source licenses") { nav.open(Routes.LICENSES) }
        Text(
            "© $year PatronHubDevs IT Services. All rights reserved.",
            style = MetaTextStyle,
            modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(),
        )
    }
}

@Composable
fun LicensesScreen(nav: NavActions) {
    val context = LocalContext.current
    val text by produceState("") {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("third_party_licenses.txt").bufferedReader().use { it.readText() } }
                .getOrDefault("License list unavailable in this build.")
        }
    }
    Column(Modifier.fillMaxSize()) {
        TubeTopBar("Open-source licenses", onBack = nav::back)
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp).navigationBarsPadding(),
        )
    }
}


/** Runs a read-only authorized request; reports success only after Google actually answered. Never asks for permissions. */
private suspend fun authorizedCall(account: com.patronhubdevs.tube.data.repo.AccountState, block: suspend () -> String): String = when {
    account.profile == null -> "SKIPPED — sign in first (Account tab)."
    !account.canReadYouTube -> "SKIPPED — YouTube access isn't granted yet. Run “Test YouTube authorization” or use Account › Connect YouTube."
    else -> try {
        block()
    } catch (e: com.patronhubdevs.tube.core.youtube.YouTubeException) {
        classifyFailure(e.failure)
    }
}

private fun classifyFailure(f: com.patronhubdevs.tube.core.youtube.YouTubeFailure): String = when (f) {
    is com.patronhubdevs.tube.core.youtube.YouTubeFailure.NotConfigured ->
        "CONFIGURATION ERROR (${f.detail}) — key invalid, restricted for this app, or YouTube Data API v3 not enabled for its project"
    com.patronhubdevs.tube.core.youtube.YouTubeFailure.Offline,
    com.patronhubdevs.tube.core.youtube.YouTubeFailure.Timeout -> "NETWORK ERROR — couldn't reach Google (run “Test network”)"
    is com.patronhubdevs.tube.core.youtube.YouTubeFailure.QuotaExceeded -> "QUOTA EXCEEDED — the daily quota resets at midnight Pacific time"
    is com.patronhubdevs.tube.core.youtube.YouTubeFailure.RateLimited -> "RATE LIMITED — try again in a moment"
    com.patronhubdevs.tube.core.youtube.YouTubeFailure.AuthorizationRequired -> "AUTHENTICATION ERROR — sign in again / grant access (Account tab)"
    com.patronhubdevs.tube.core.youtube.YouTubeFailure.InsufficientScope -> "PERMISSION DENIED — this request needs a YouTube permission you haven't granted"
    is com.patronhubdevs.tube.core.youtube.YouTubeFailure.Forbidden -> "PERMISSION DENIED (${f.reason})"
    else -> "ERROR — ${FailureMessages.of(f).title}"
}

private tailrec fun android.content.Context.hostActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.hostActivity()
    else -> null
}
