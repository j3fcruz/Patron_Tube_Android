package com.patronhubdevs.tube.ui.screens

import com.patronhubdevs.tube.ui.components.ActionRow
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.patronhubdevs.tube.ui.components.GOOGLE_PRIVACY_URL
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.components.YOUTUBE_TERMS_URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ConsentScreen(onAccept: () -> Unit, onReadPolicy: () -> Unit) {
    val uri = LocalUriHandler.current
    var agreed by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("PatronHubDevs Tube", style = MaterialTheme.typography.headlineMedium)
        Text("Watch. Discover. Enjoy.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Text("Before you start", style = MaterialTheme.typography.titleLarge)
        Bullet("This app uses YouTube API Services. By using its YouTube features you agree to be bound by the YouTube Terms of Service.")
        Bullet("Google's Privacy Policy applies to data Google processes when you use YouTube features.")
        Bullet("PatronHubDevs Tube shows no ads of its own and has no trackers or analytics. YouTube's official player may still show YouTube's own ads; this app does not block or hide them. There is no PatronHubDevs server: your library, bookmarks and history stay on this device and can be deleted any time in Settings.")
        Bullet("Signing in with Google is optional. YouTube account access is requested only when you use a feature that needs it, and can be revoked in Account.")
        Bullet("YouTube videos play only in YouTube's official player, in the foreground, online. Your own media plays in the separate Library player.")
        ActionRow {
            OutlinedButton(onClick = onReadPolicy) { Text("Privacy policy") }
            TextButton(onClick = { uri.openUri(YOUTUBE_TERMS_URL) }) { Text("YouTube Terms") }
            TextButton(onClick = { uri.openUri(GOOGLE_PRIVACY_URL) }) { Text("Google Privacy") }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = agreed, role = Role.Checkbox, onValueChange = { agreed = it }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = agreed, onCheckedChange = null)
            Text("I have read and accept the PatronHubDevs Tube privacy policy and the YouTube Terms of Service.", style = MaterialTheme.typography.bodyMedium)
        }
        Button(onClick = onAccept, enabled = agreed, modifier = Modifier.fillMaxWidth()) { Text("Accept and continue") }
    }
}

@Composable
private fun Bullet(text: String) {
    Row {
        Text("•  ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Shows the bundled PRIVACY.md (assets) so the policy is readable offline. */
@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val text by produceState(initialValue = "") {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("PRIVACY.md").bufferedReader().use { it.readText() } }
                .getOrDefault("Privacy policy unavailable in this build.")
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TubeTopBar("Privacy policy", onBack = onBack)
        Text(
            stripMarkdown(text),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .navigationBarsPadding(),
        )
    }
}

internal fun stripMarkdown(md: String): String =
    md.lines().joinToString("\n") { line ->
        line.replace(Regex("^#{1,6}\\s*"), "").replace("**", "").replace(Regex("\\[(.+?)]\\((.+?)\\)"), "$1 ($2)")
    }
