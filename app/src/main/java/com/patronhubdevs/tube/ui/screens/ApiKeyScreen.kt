package com.patronhubdevs.tube.ui.screens

import androidx.compose.foundation.layout.size
import com.patronhubdevs.tube.ui.theme.Dimens
import com.patronhubdevs.tube.ui.components.ActionRow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.tube.core.youtube.ApiKeyFormat
import com.patronhubdevs.tube.core.youtube.FailureMessages
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import com.patronhubdevs.tube.data.net.HttpClientFactory
import com.patronhubdevs.tube.ui.LocalAppContainer
import com.patronhubdevs.tube.ui.components.ConfirmDialog
import com.patronhubdevs.tube.ui.components.SectionHeader
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.theme.MetaTextStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val CLOUD_CREDENTIALS_URL = "https://console.cloud.google.com/apis/credentials"
private const val CLOUD_ENABLE_API_URL = "https://console.cloud.google.com/apis/library/youtube.googleapis.com"

/**
 * Lets any user bring their own YouTube Data API key. The key is validated locally, tested with
 * one cheap API call (1 quota unit on the user's own project), and stored encrypted on the device.
 */
@Composable
fun ApiKeyScreen(nav: NavActions) {
    val c = LocalAppContainer.current
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val saved by c.apiKeys.userKey.collectAsStateWithLifecycle(initialValue = null)
    var input by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var canSaveUntested by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    val certSha1 = remember { HttpClientFactory.signingCertSha1(context) }

    fun submit(skipTest: Boolean) {
        val key = when (val check = ApiKeyFormat.check(input)) {
            is ApiKeyFormat.Check.Invalid -> { error = check.reason; notice = null; canSaveUntested = false; return }
            is ApiKeyFormat.Check.Valid -> check.key
        }
        scope.launch {
            busy = true; error = null; notice = null; canSaveUntested = false
            try {
                val failure: YouTubeFailure? = if (skipTest) null else try {
                    c.youTube.checkApiKey(key)
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: YouTubeException) {
                    e.failure
                } catch (e: Exception) {
                    YouTubeFailure.Unexpected("key check failed")
                }
                if (failure == null) {
                    val stored = try {
                        c.apiKeys.save(key)
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        false
                    }
                    if (stored) {
                        c.youTube.clearCache()
                        input = ""
                        notice = if (skipTest) "Key saved (not tested)." else "Key accepted by Google and saved."
                    } else {
                        error = "Couldn't store the key securely on this device (secure storage unavailable)."
                    }
                } else when (failure) {
                    is YouTubeFailure.NotConfigured ->
                        error = "Google rejected this key. Check that “YouTube Data API v3” is enabled for its project and that its restrictions allow this app (package and SHA-1 are listed below)."
                    YouTubeFailure.Offline, YouTubeFailure.Timeout -> {
                        val why = c.youTubeRemote.lastFailure.value?.cause?.let { " (reason: $it)" } ?: ""
                        error = "Couldn't reach Google to test the key$why. Check your connection, VPN or Private DNS, or save it without testing."
                        canSaveUntested = true
                    }
                    else -> FailureMessages.of(failure).let { error = "${it.title}. ${it.body}" }
                }
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TubeTopBar("YouTube API key", onBack = nav::back)

        val statusText = when {
            saved != null -> "Using your key ${ApiKeyFormat.mask(saved!!)}"
            c.apiKeys.hasBuiltInKey -> "Using the key built into this app"
            else -> "No key set — YouTube search, Explore and channels are off"
        }
        ListItem(headlineContent = { Text("Status") }, supportingContent = { Text(statusText) })

        Text(
            "Bring your own free YouTube Data API key. It stays on this device, encrypted, and is only sent to Google's YouTube API. " +
                "Your usage counts against your own Google Cloud quota (10,000 units a day by default; a search costs 100).",
            style = MetaTextStyle, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        OutlinedTextField(
            value = input,
            onValueChange = { input = it; error = null; notice = null; canSaveUntested = false },
            label = { Text(if (saved != null) "Replace with a new key" else "Paste your API key") },
            singleLine = true,
            enabled = !busy,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (!busy) submit(skipTest = false) }),
            trailingIcon = {
                TextButton(
                    onClick = { visible = !visible },
                    modifier = Modifier.semantics { contentDescription = if (visible) "Hide API key" else "Show API key" },
                ) { Text(if (visible) "Hide" else "Show") }
            },
            isError = error != null,
            supportingText = {
                val msg = error ?: notice
                if (msg != null) Text(msg)
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )

        ActionRow(Modifier.padding(horizontal = 16.dp)) {
            Button(onClick = { submit(skipTest = false) }, enabled = !busy && input.isNotBlank()) { Text("Test & save") }
            if (canSaveUntested) OutlinedButton(onClick = { submit(skipTest = true) }, enabled = !busy) { Text("Save anyway") }
            if (saved != null) OutlinedButton(onClick = { confirmRemove = true }, enabled = !busy) { Text("Remove my key") }
            if (busy) CircularProgressIndicator(Modifier.size(Dimens.Screen + Dimens.ItemGap))
        }

        SectionHeader("How to get a key")
        Text(
            listOf(
                "Create or pick a project in Google Cloud Console.",
                "Enable “YouTube Data API v3” for that project.",
                "Credentials › Create credentials › API key.",
                "Recommended: restrict the key to “YouTube Data API v3” and to Android apps with the package and SHA-1 below.",
                "Paste the key above and tap Test & save.",
            ).mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n"),
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        ActionRow(Modifier.padding(horizontal = Dimens.ButtonEdgeInset)) {
            TextButton(onClick = { uri.openUri(CLOUD_ENABLE_API_URL) }) { Text("Enable the API") }
            TextButton(onClick = { uri.openUri(CLOUD_CREDENTIALS_URL) }) { Text("Create a key") }
        }

        SectionHeader("Values for key restrictions")
        ListItem(
            headlineContent = { Text("Package name") },
            supportingContent = { Text(context.packageName, fontFamily = FontFamily.Monospace) },
        )
        ListItem(
            headlineContent = { Text("Signing certificate SHA-1") },
            supportingContent = { Text(certSha1?.chunked(2)?.joinToString(":") ?: "Unavailable", fontFamily = FontFamily.Monospace) },
        )
        Text(
            "An unrestricted key also works, but anyone who obtains it could use your quota. Sign-in-dependent features (subscriptions, your playlists) additionally need a Google OAuth client; see API diagnostics.",
            style = MetaTextStyle, modifier = Modifier.padding(16.dp),
        )
        TextButton(
            onClick = { nav.open(Routes.DIAGNOSTICS) },
            modifier = Modifier.padding(horizontal = Dimens.ButtonEdgeInset).navigationBarsPadding(),
        ) { Text("API diagnostics") }
    }

    if (confirmRemove) {
        ConfirmDialog(
            title = "Remove your API key?",
            text = if (c.apiKeys.hasBuiltInKey) "The app will use the key built into this build."
            else "YouTube search, Explore and channels will stop working until you add a key.",
            confirmLabel = "Remove",
            onConfirm = { scope.launch { c.apiKeys.clear(); c.youTube.clearCache(); notice = "Key removed." } },
            onDismiss = { confirmRemove = false },
        )
    }
}
