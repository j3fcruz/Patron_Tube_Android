package com.patronhubdevs.tube.ui.screens

import com.patronhubdevs.tube.ui.components.playerSizingModifier
import com.patronhubdevs.tube.ui.components.PlayerSizeActions
import com.patronhubdevs.tube.ui.components.PlayerModeBar
import com.patronhubdevs.tube.ui.components.ImmersiveEffect
import com.patronhubdevs.tube.core.playback.PlayerSizing
import com.patronhubdevs.tube.core.playback.PlayerLayoutPolicy
import com.patronhubdevs.tube.core.playback.PlayerDisplayMode
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.patronhubdevs.tube.core.playback.GuardResult
import com.patronhubdevs.tube.core.playback.IndependentMedia
import com.patronhubdevs.tube.core.playback.PlaybackRoute
import com.patronhubdevs.tube.core.playback.PlaybackRouter
import com.patronhubdevs.tube.playback.independent.IndependentPlayerConnection
import com.patronhubdevs.tube.ui.LocalAppContainer
import com.patronhubdevs.tube.ui.LocalPip
import com.patronhubdevs.tube.ui.components.MessageView
import com.patronhubdevs.tube.ui.components.SourceTag
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.theme.MetaTextStyle
import kotlinx.coroutines.flow.first

/**
 * Independent (non-YouTube) Media3 player: local files and user-authorized streams. Supports
 * background playback (configurable), picture-in-picture, resume, speed (player settings menu)
 * and attached subtitles.
 */
@OptIn(UnstableApi::class)
@Composable
fun IndependentPlayerScreen(mediaId: Long, playlistId: Long, startIndex: Int, nav: NavActions) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val pip = LocalPip.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var connection by remember { mutableStateOf<IndependentPlayerConnection?>(null) }
    var items by remember { mutableStateOf<List<IndependentMedia>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val inPip = pip.inPip.value
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var mode by rememberSaveable { mutableStateOf(PlayerDisplayMode.NORMAL) }
    val spec = PlayerLayoutPolicy.spec(mode, landscape)

    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    var hasVideo by remember { mutableStateOf(true) }

    LaunchedEffect(mediaId, playlistId, startIndex) {
        // (guard verdict, isVideo) for each requested item.
        val resolved: List<Pair<GuardResult, Boolean>> = if (mediaId >= 0) {
            listOfNotNull(container.library.localMediaById(mediaId)?.let { container.library.toPlayable(it) to it.isVideo })
        } else {
            container.library.localPlaylistItems(playlistId).first().map { container.library.toPlayable(it) to it.isVideo }
        }
        val accepted = resolved.mapNotNull { (g, video) -> (g as? GuardResult.Accepted)?.media?.let { it to video } }
            // Defence in depth: every item must route to the Media3 provider.
            .filter { PlaybackRouter.route(it.first) is PlaybackRoute.Media3 }
        if (accepted.size < resolved.size) problem = "Some items were skipped because they can't be played by the independent player."
        if (accepted.isEmpty()) {
            problem = problem ?: "Nothing playable found."
            items = emptyList()
            return@LaunchedEffect
        }
        items = accepted.map { it.first }
        hasVideo = accepted.any { it.second }
        val conn = IndependentPlayerConnection.connect(context)
        connection = conn
        conn.play(accepted.map { it.first }, startIndex)
    }

    DisposableEffect(lifecycleOwner, connection, hasVideo, settings?.independentBackgroundPlayback) {
        // PiP only for independent VIDEO; YouTube screens never set this.
        pip.eligible = connection != null && hasVideo
        val backgroundAllowed = settings?.independentBackgroundPlayback ?: true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !pip.inPip.value && !backgroundAllowed) {
                connection?.controller?.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            pip.eligible = false
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    // Releasing the controller does not stop the service; playback continues if allowed.
    DisposableEffect(connection) { onDispose { connection?.release() } }

    ImmersiveEffect(!inPip && spec.hideSystemBars, !inPip && spec.lockLandscape)
    BackHandler(enabled = !inPip && PlayerLayoutPolicy.backTarget(mode) != null) { mode = PlayerDisplayMode.NORMAL }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(if (inPip || spec.hideSystemBars) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()),
    ) {
        if (!inPip && (spec.showTopBar || connection == null)) {
            TubeTopBar("Library player", onBack = nav::back) {
                if (connection != null) PlayerSizeActions(mode) { mode = it }
                IconButton(onClick = { pip.enterNow?.invoke() }, enabled = connection != null) {
                    Icon(Icons.Filled.PictureInPictureAlt, "Picture-in-picture")
                }
            }
        }
        val conn = connection
        if (conn == null) {
            problem?.let { MessageView(Icons.Filled.PictureInPictureAlt, "Can't play", it) }
            return@Column
        }
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = conn.controller
                    setShowSubtitleButton(true)
                    controllerAutoShow = true
                }
            },
            update = { view -> view.useController = !inPip },
            // Same PlayerView in every mode: only its layout changes, the Media3 session is untouched.
            modifier = if (inPip) Modifier.fillMaxSize() else playerSizingModifier(spec.sizing),
        )
        if (!inPip && spec.showModeBar) PlayerModeBar(mode, { mode = it }, onBack = nav::back)
        if (!inPip && spec.showInfo) {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row { SourceTag("Library · independent player", youtube = false) }
                Text(items?.getOrNull(startIndex)?.title ?: "", style = MaterialTheme.typography.titleMedium)
                problem?.let { Text(it, style = MetaTextStyle) }
                Text("Use the player's settings (gear) for speed and subtitles.", style = MetaTextStyle)
            }
            if (spec.sizing is PlayerSizing.Ratio) Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surface))
        }
    }
}
