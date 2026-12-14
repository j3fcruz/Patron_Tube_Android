package com.patronhubdevs.tube.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.patronhubdevs.tube.core.playback.PlayerDisplayMode
import com.patronhubdevs.tube.core.playback.PlayerSizing
import com.patronhubdevs.tube.ui.theme.Dimens

/*
 * Shared player-size controls for the YouTube and Library players. Nothing here is drawn over a video:
 * the YouTube embed must stay unobstructed, so controls live in the top bar or in a strip below the player.
 * Changing the mode only changes the layout Modifier of the existing player view; the player is not
 * recreated, so position and playback state are kept.
 */

/** Modifier for the player view inside the screen's Column. */
fun ColumnScope.playerSizingModifier(sizing: PlayerSizing): Modifier = when (sizing) {
    is PlayerSizing.Ratio -> Modifier.fillMaxWidth().aspectRatio(sizing.aspect)
    PlayerSizing.Fill -> Modifier.fillMaxWidth().weight(1f)
}

/** Size menu (Compact / Standard / Expanded / Fullscreen); the current choice is marked with a check mark. */
@Composable
fun PlayerSizeMenu(mode: PlayerDisplayMode, onMode: (PlayerDisplayMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.AspectRatio, "Player size, currently ${mode.label}") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            PlayerDisplayMode.entries.forEach { m ->
                DropdownMenuItem(
                    text = { Text(m.label) },
                    leadingIcon = { if (m == mode) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp)) },
                    onClick = { open = false; onMode(m) },
                )
            }
        }
    }
}

/** Size menu plus fullscreen button, for use in a top bar's actions. */
@Composable
fun PlayerSizeActions(mode: PlayerDisplayMode, onMode: (PlayerDisplayMode) -> Unit) {
    PlayerSizeMenu(mode, onMode)
    IconButton(onClick = { onMode(PlayerDisplayMode.FULLSCREEN) }) { Icon(Icons.Filled.Fullscreen, "Fullscreen") }
}

/** Slim control strip shown below the player when the top bar is hidden (expanded, fullscreen, landscape). */
@Composable
fun PlayerModeBar(mode: PlayerDisplayMode, onMode: (PlayerDisplayMode) -> Unit, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .heightIn(min = 48.dp)
            .padding(horizontal = Dimens.ButtonEdgeInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mode != PlayerDisplayMode.FULLSCREEN) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        }
        if (mode == PlayerDisplayMode.EXPANDED || mode == PlayerDisplayMode.FULLSCREEN) {
            TextButton(onClick = { onMode(PlayerDisplayMode.NORMAL) }) {
                Icon(Icons.Filled.FullscreenExit, null)
                ButtonIconGap()
                Text(if (mode == PlayerDisplayMode.FULLSCREEN) "Exit fullscreen" else "Restore size")
            }
        }
        Spacer(Modifier.weight(1f))
        PlayerSizeMenu(mode, onMode)
        if (mode != PlayerDisplayMode.FULLSCREEN) {
            IconButton(onClick = { onMode(PlayerDisplayMode.FULLSCREEN) }) { Icon(Icons.Filled.Fullscreen, "Fullscreen") }
        }
    }
}

/**
 * Immersive mode while [hideSystemBars] is true (supported WindowInsetsController API; bars come back on a swipe)
 * and optional landscape lock. Everything is restored when the effect leaves composition or the flags change.
 */
@Composable
fun ImmersiveEffect(hideSystemBars: Boolean, lockLandscape: Boolean) {
    val context = LocalContext.current
    DisposableEffect(hideSystemBars, lockLandscape) {
        val activity = context.findHostActivity()
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (hideSystemBars && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        if (lockLandscape) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            if (hideSystemBars) controller?.show(WindowInsetsCompat.Type.systemBars())
            if (lockLandscape) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
