package com.patronhubdevs.tube.ui.screens

import com.patronhubdevs.tube.ui.components.ActionRow
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import com.patronhubdevs.tube.data.repo.AccountSection
import com.patronhubdevs.tube.data.repo.AccountData
import com.patronhubdevs.tube.core.auth.AuthPhase
import com.patronhubdevs.tube.AppContainer
import com.patronhubdevs.tube.data.auth.AuthTrace
import com.patronhubdevs.tube.data.auth.AuthorizationOutcome
import com.patronhubdevs.tube.data.auth.SignInResult
import com.patronhubdevs.tube.data.repo.AccountState
import com.patronhubdevs.tube.ui.components.Avatar
import com.patronhubdevs.tube.ui.components.ConfirmDialog
import com.patronhubdevs.tube.ui.components.SectionHeader
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.theme.MetaTextStyle
import com.patronhubdevs.tube.ui.tubeViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AccountViewModel(private val c: AppContainer) : ViewModel() {
    val state: StateFlow<AccountState> = c.account.state.stateIn(viewModelScope, SharingStarted.Eagerly, AccountState(null))
    val busy = MutableStateFlow(false)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val signInConfigured: StateFlow<Boolean> = c.account.isSignInConfigured.stateIn(viewModelScope, SharingStarted.Eagerly, c.oauthClient.builtInUsable)
    val playServices = c.account.isPlayServicesAvailable()
    val phase: StateFlow<AuthPhase> = c.accountSession.phase
    val data: StateFlow<AccountData> = c.accountSession.data

    fun reportNoActivity() { messages.tryEmit("Sign-in couldn't start: no screen is available to show Google's account chooser.") }

    fun loadAccount() = launchBusy { c.accountSession.load() }

    fun signIn(activity: Activity) = launchBusy {
        when (val r = c.account.signIn(activity)) {
            is SignInResult.Success -> {
                messages.tryEmit("Signed in as ${r.profile.email}")
                // A previously granted YouTube permission is reused silently; otherwise the screen offers "Connect YouTube".
                c.accountSession.clear()
                if (c.account.state.first().canReadYouTube) c.accountSession.load()
            }
            SignInResult.Cancelled -> Unit
            is SignInResult.RejectedQuickly -> messages.tryEmit("Google closed the account chooser right away (${r.elapsedMs} ms), so sign-in did not happen. See Account > API diagnostics for what to check.")
            SignInResult.NoGoogleAccount -> messages.tryEmit("No Google account on this device. Add one in system Settings › Accounts.")
            SignInResult.PlayServicesUnavailable -> messages.tryEmit("Google Play services is required for Google sign-in.")
            SignInResult.NotConfigured -> messages.tryEmit("Google sign-in isn't set up. Add the OAuth Web client ID under Account › API diagnostics › Google OAuth web client ID.")
            is SignInResult.Failed -> messages.tryEmit("Sign-in failed (${r.reason}).")
        }
    }

    fun authorize(manage: Boolean) = launchBusy {
        val outcome = if (manage) c.account.authorizeManage() else c.account.authorizeRead()
        when (outcome) {
            AuthorizationOutcome.Granted -> {
                messages.tryEmit("YouTube access granted")
                c.accountSession.markReauthorized()
                if (!manage) c.accountSession.load()
            }
            AuthorizationOutcome.Denied -> messages.tryEmit("YouTube access was not granted")
            AuthorizationOutcome.Cancelled -> messages.tryEmit("YouTube authorization cancelled")
            AuthorizationOutcome.NotSignedIn -> messages.tryEmit("Sign in first")
            is AuthorizationOutcome.Failed -> messages.tryEmit(outcome.reason)
        }
    }

    fun signOut() = launchBusy { c.account.signOut(); c.accountSession.clear(); messages.tryEmit("Signed out") }

    fun disconnect() = launchBusy {
        val revoked = c.account.disconnect()
        c.accountSession.clear()
        messages.tryEmit(if (revoked) "YouTube access revoked and signed out" else "Signed out. Google could not confirm revocation — remove access at myaccount.google.com › Security › Third-party access.")
    }

    private fun launchBusy(block: suspend () -> Unit) = viewModelScope.launch {
        busy.value = true
        try { block() } finally { busy.value = false }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun AccountScreen(nav: NavActions) {
    val vm = tubeViewModel { AccountViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val phase by vm.phase.collectAsStateWithLifecycle()
    val accountData by vm.data.collectAsStateWithLifecycle()
    LaunchedEffect(phase) { if (phase == AuthPhase.AUTHENTICATED) vm.loadAccount() }
    val signInConfigured by vm.signInConfigured.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDisconnect by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            TubeTopBar("Account")
            val profile = state.profile
            ElevatedCard(Modifier.fillMaxWidth().padding(16.dp)) {
                if (profile == null) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Not signed in", style = MaterialTheme.typography.titleMedium)
                        Text("Sign-in is optional. Search, Explore, video pages, your Library and local media all work without an account.", style = MetaTextStyle)
                        when {
                            !signInConfigured -> {
                                Text("Google sign-in isn't set up yet. It needs an OAuth Web client ID from your Google Cloud project.", color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = { nav.open(Routes.OAUTH_CLIENT) }) { Text("Set up Google sign-in") }
                            }
                            !vm.playServices -> Text("Google Play services is unavailable on this device, so Google sign-in can't be used.", color = MaterialTheme.colorScheme.error)
                            else -> Button(enabled = !busy, onClick = {
                                AuthTrace.log("sign-in button clicked")
                                val activity = context.findActivity()
                                if (activity == null) vm.reportNoActivity() else vm.signIn(activity)
                            }) { Text("Sign in with Google") }
                        }
                    }
                } else {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(profile.photoUrl, 56)
                        Column {
                            Text(profile.displayName ?: "Google account", style = MaterialTheme.typography.titleMedium)
                            Text(profile.email, style = MetaTextStyle)
                            Text(
                                when (phase) {
                                    AuthPhase.AUTHENTICATING -> "Signing in…"
                                    AuthPhase.AUTHORIZATION_REQUIRED -> "Signed in · YouTube not connected"
                                    AuthPhase.AUTHENTICATED, AuthPhase.LOADING_ACCOUNT -> "Signed in · loading YouTube account…"
                                    AuthPhase.ACCOUNT_READY -> "Signed in · YouTube connected"
                                    AuthPhase.ERROR -> "Signed in · YouTube couldn't be loaded"
                                    AuthPhase.SIGNED_OUT -> ""
                                },
                                style = MetaTextStyle, color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            if (profile != null) {
                AccountSections(phase, accountData, state.canReadYouTube, busy, vm, nav)
                SectionHeader("YouTube access")
                Text(
                    "Signing in only identifies you. YouTube access is a separate permission you can grant step by step and revoke any time.",
                    style = MetaTextStyle,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                ScopeRow("Read subscriptions and playlists", state.canReadYouTube) { vm.authorize(manage = false) }
                ScopeRow("Manage subscriptions and playlists", state.canManageYouTube) { vm.authorize(manage = true) }
                ActionRow(Modifier.padding(16.dp)) {
                    OutlinedButton(enabled = !busy, onClick = vm::signOut) { Text("Sign out") }
                    TextButton(enabled = !busy, onClick = { confirmDisconnect = true }) { Text("Disconnect & revoke") }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            NavRow("Settings") { nav.open(Routes.SETTINGS) }
            NavRow("API diagnostics") { nav.open(Routes.DIAGNOSTICS) }
            NavRow("Privacy policy") { nav.open(Routes.PRIVACY) }
            NavRow("About") { nav.open(Routes.ABOUT) }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (confirmDisconnect) {
        ConfirmDialog(
            "Disconnect YouTube?",
            "Revokes this app's access to your YouTube account at Google and signs you out. Your on-device library is kept (delete it in Settings).",
            "Disconnect",
            onConfirm = vm::disconnect,
            onDismiss = { confirmDisconnect = false },
        )
    }
}

@Composable
private fun ScopeRow(label: String, granted: Boolean, onGrant: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = { Text(if (granted) "Granted" else "Not granted") },
        leadingContent = {
            Icon(
                if (granted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = { if (!granted) TextButton(onClick = onGrant, modifier = Modifier.semantics { contentDescription = "Allow: $label" }) { Text("Allow") } },
    )
}

@Composable
fun NavRow(label: String, supporting: String? = null, external: Boolean = false, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = if (supporting != null) { { Text(supporting) } } else null,
        trailingContent = {
            Icon(if (external) Icons.AutoMirrored.Filled.OpenInNew else Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        },
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = if (external) "Open in browser" else null, onClick = onClick),
    )
}


@Composable
private fun AccountSections(
    phase: AuthPhase,
    data: AccountData,
    canRead: Boolean,
    busy: Boolean,
    vm: AccountViewModel,
    nav: NavActions,
) {
    when (phase) {
        AuthPhase.AUTHORIZATION_REQUIRED -> ElevatedCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (data.reauthorizationNeeded) "YouTube access expired or was revoked" else "Connect your YouTube account",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Signing in with Google only identifies you. To show your channel, subscriptions and playlists, PatronHubDevs Tube asks Google for read-only YouTube access. It cannot change anything in your account, and you can revoke it any time.",
                    style = MetaTextStyle,
                )
                Button(enabled = !busy, onClick = { vm.authorize(manage = false) }) {
                    Text(if (data.reauthorizationNeeded) "Authorize again" else "Connect YouTube")
                }
            }
        }
        AuthPhase.AUTHENTICATED, AuthPhase.LOADING_ACCOUNT -> Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            Text("Loading your YouTube account…")
        }
        AuthPhase.ERROR -> ElevatedCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Your YouTube account couldn't be loaded", style = MaterialTheme.typography.titleMedium)
                Text(data.channelError ?: data.subscriptions.error ?: data.playlists.error ?: "Unknown problem.", style = MetaTextStyle)
                OutlinedButton(enabled = !busy, onClick = vm::loadAccount) { Text("Retry") }
            }
        }
        AuthPhase.ACCOUNT_READY -> {
            SectionHeader("My channel")
            val ch = data.channel
            when {
                ch != null -> ListItem(
                    leadingContent = { Avatar(ch.thumbnailUrl, 56) },
                    headlineContent = { Text(ch.title) },
                    supportingContent = {
                        Column {
                            if (ch.description.isNotBlank()) Text(ch.description, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(
                                    ch.subscriberCount?.let { "$it subscribers" },
                                    ch.videoCount?.let { "$it videos" },
                                ).joinToString(" · ").ifEmpty { "Statistics not public" },
                                style = MetaTextStyle,
                            )
                            Text("Channel ID: ${ch.id}", style = MetaTextStyle)
                        }
                    },
                )
                data.channelError != null -> Text(data.channelError, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
                else -> Text(
                    "No YouTube channel is linked to this Google account. You can still use subscriptions and playlists if you have any; create a channel in YouTube to get one.",
                    style = MetaTextStyle, modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            SectionHeader("My subscriptions" + (data.subscriptions.total?.let { " ($it)" } ?: ""))
            PreviewSection(
                data.subscriptions, "You aren't subscribed to any channels.",
                title = { it.title }, thumb = { it.thumbnailUrl },
            )
            if (data.subscriptions.items.isNotEmpty()) TextButton(onClick = { nav.open(Routes.SUBSCRIPTIONS) }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("View all subscriptions") }
            SectionHeader("My playlists" + (data.playlists.total?.let { " ($it)" } ?: ""))
            PreviewSection(
                data.playlists, "You don't have any YouTube playlists.",
                title = { it.title }, thumb = { it.thumbnailUrl }, sub = { p -> p.itemCount?.let { "$it videos" } },
            )
            if (data.playlists.items.isNotEmpty()) TextButton(onClick = { nav.tab(Routes.PLAYLISTS) }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("View all playlists") }
            OutlinedButton(enabled = !busy, onClick = vm::loadAccount, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Refresh") }
        }
        else -> Unit
    }
}

@Composable
private fun <T> PreviewSection(
    section: AccountSection<T>,
    empty: String,
    title: (T) -> String,
    thumb: (T) -> String?,
    sub: (T) -> String? = { null },
) {
    when {
        section.error != null -> Text(section.error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
        section.items.isEmpty() -> Text(empty, style = MetaTextStyle, modifier = Modifier.padding(horizontal = 16.dp))
        else -> section.items.take(5).forEach { item ->
            ListItem(
                leadingContent = { Avatar(thumb(item), 40) },
                headlineContent = { Text(title(item), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                supportingContent = sub(item)?.let { text -> { Text(text) } },
            )
        }
    }
}
