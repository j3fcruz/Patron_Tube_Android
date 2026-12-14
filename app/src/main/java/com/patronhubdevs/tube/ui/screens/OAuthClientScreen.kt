package com.patronhubdevs.tube.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.tube.core.auth.OAuthClientIdFormat
import com.patronhubdevs.tube.data.net.HttpClientFactory
import com.patronhubdevs.tube.ui.LocalAppContainer
import com.patronhubdevs.tube.ui.components.ActionRow
import com.patronhubdevs.tube.ui.components.ConfirmDialog
import com.patronhubdevs.tube.ui.components.SectionHeader
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.theme.Dimens
import com.patronhubdevs.tube.ui.theme.MetaTextStyle
import kotlinx.coroutines.launch

private const val CLOUD_CREDENTIALS_URL = "https://console.cloud.google.com/apis/credentials"
private const val CLOUD_CONSENT_URL = "https://console.cloud.google.com/apis/credentials/consent"

/**
 * Lets the user supply the OAuth Web client ID needed for Sign in with Google without rebuilding the app.
 * A client ID is public; a client SECRET is refused by [OAuthClientIdFormat] and never stored.
 */
@Composable
fun OAuthClientScreen(nav: NavActions) {
    val c = LocalAppContainer.current
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val saved by c.oauthClient.userId.collectAsStateWithLifecycle(initialValue = null)
    var input by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    val certSha1 = remember { HttpClientFactory.signingCertSha1(context) }

    fun save() {
        when (val check = OAuthClientIdFormat.check(input)) {
            is OAuthClientIdFormat.Check.Invalid -> { error = check.reason; notice = null }
            is OAuthClientIdFormat.Check.Valid -> scope.launch {
                c.oauthClient.save(check.id)
                input = ""
                error = null
                notice = "Saved. The format is valid; Google confirms it only when you sign in (Account tab, or API diagnostics › Test Google sign-in)."
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TubeTopBar("Google sign-in setup", onBack = nav::back)

        val status = when {
            saved != null -> "CONFIGURED — entered in this app"
            c.oauthClient.builtInUsable -> "CONFIGURED — built into this build"
            c.oauthClient.builtInMalformed -> "INVALID — the value built into this build is malformed"
            else -> "MISSING — Google sign-in is off"
        }
        ListItem(headlineContent = { Text("OAuth Web client ID") }, supportingContent = { Text(status) })

        Text(
            "Sign-in is optional. It is only needed for your YouTube subscriptions and playlists. Searching, Explore, video pages and your Library never need it. " +
                "The Web client ID is a public identifier; never enter a client secret here.",
            style = MetaTextStyle, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        OutlinedTextField(
            value = input,
            onValueChange = { input = it.take(300); error = null; notice = null },
            label = { Text("Web client ID") },
            placeholder = { Text("123456789012-….apps.googleusercontent.com") },
            singleLine = true,
            isError = error != null,
            supportingText = { (error ?: notice)?.let { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        ActionRow(Modifier.padding(horizontal = 16.dp)) {
            Button(onClick = ::save, enabled = input.isNotBlank()) { Text("Save") }
            if (saved != null) OutlinedButton(onClick = { confirmRemove = true }) { Text("Remove my client ID") }
        }

        SectionHeader("How to get it")
        Text(
            listOf(
                "In Google Cloud Console, use the same project as your YouTube API key.",
                "OAuth consent screen: set it up and, while the app is in Testing, add your Google account under Test users.",
                "Credentials › Create credentials › OAuth client ID › Application type “Web application”. Copy its Client ID. Do not copy the client secret.",
                "Create a second OAuth client ID of type “Android” with the package name and SHA-1 below. Add one per signing certificate (debug and release).",
                "Paste the Web client ID above and tap Save, then sign in from the Account tab.",
            ).mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n"),
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        ActionRow(Modifier.padding(horizontal = Dimens.ButtonEdgeInset)) {
            TextButton(onClick = { uri.openUri(CLOUD_CONSENT_URL) }) { Text("OAuth consent screen") }
            TextButton(onClick = { uri.openUri(CLOUD_CREDENTIALS_URL) }) { Text("Credentials") }
        }

        SectionHeader("Values for the Android client")
        ListItem(headlineContent = { Text("Package name") }, supportingContent = { Text(context.packageName, fontFamily = FontFamily.Monospace) })
        ListItem(
            headlineContent = { Text("Signing certificate SHA-1") },
            supportingContent = { Text(certSha1?.chunked(2)?.joinToString(":") ?: "Unavailable", fontFamily = FontFamily.Monospace) },
        )
        Text(
            "A mismatch in package name or SHA-1 shows up as a sign-in failure, not here. Saving a valid-looking ID does not prove it works; only a successful sign-in does.",
            style = MetaTextStyle, modifier = Modifier.padding(16.dp),
        )
        TextButton(
            onClick = { nav.open(Routes.DIAGNOSTICS) },
            modifier = Modifier.padding(horizontal = Dimens.ButtonEdgeInset).navigationBarsPadding(),
        ) { Text("API diagnostics") }
    }

    if (confirmRemove) {
        ConfirmDialog(
            title = "Remove your client ID?",
            text = if (c.oauthClient.builtInUsable) "The app will use the client ID built into this build."
            else "Google sign-in will stop working until you add a client ID. Search and playback are not affected.",
            confirmLabel = "Remove",
            onConfirm = { scope.launch { c.oauthClient.clear(); notice = "Client ID removed." } },
            onDismiss = { confirmRemove = false },
        )
    }
}
