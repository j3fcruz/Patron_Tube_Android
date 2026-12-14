package com.patronhubdevs.tube.ui.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.patronhubdevs.tube.ui.theme.Dimens
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.patronhubdevs.tube.core.format.Formatters
import com.patronhubdevs.tube.core.youtube.FailureMessages
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import com.patronhubdevs.tube.data.youtube.ChannelSummary
import com.patronhubdevs.tube.data.youtube.PlaylistSummary
import com.patronhubdevs.tube.data.youtube.VideoSummary
import com.patronhubdevs.tube.ui.paging.PagedState
import com.patronhubdevs.tube.ui.theme.MetaTextStyle

const val YOUTUBE_TERMS_URL = "https://www.youtube.com/t/terms"
const val GOOGLE_PRIVACY_URL = "https://policies.google.com/privacy"

@Composable
fun Thumbnail(url: String?, modifier: Modifier = Modifier, badge: String? = null, contentDescription: String? = null) {
    Box(
        modifier
            .aspectRatio(16f / 9f)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = contentDescription, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (badge != null) {
            Text(
                badge,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color(0xCC000000), MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
fun VideoRow(
    video: VideoSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String? = null,
    badge: String? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.Screen, vertical = Dimens.ItemGap),
        horizontalArrangement = Arrangement.spacedBy(Dimens.ContentGap),
    ) {
        Thumbnail(video.thumbnailUrl, Modifier.width(Dimens.RowThumbnailWidth), badge = if (video.isLive) "LIVE" else badge, contentDescription = null)
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            video.channelTitle?.let { Text(it, style = MetaTextStyle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            val line = meta ?: Formatters.publishedDate(video.publishedAt)
            line?.let { Text(it, style = MetaTextStyle, maxLines = 1) }
            footer?.let { Spacer(Modifier.height(Dimens.IconGap)); it() }
        }
    }
}

@Composable
fun ChannelRow(channel: ChannelSummary, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.Screen, vertical = Dimens.ItemGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.ContentGap),
    ) {
        Avatar(channel.thumbnailUrl, 56)
        Column(Modifier.weight(1f)) {
            Text(channel.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            channel.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MetaTextStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun PlaylistRow(playlist: PlaylistSummary, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.Screen, vertical = Dimens.ItemGap),
        horizontalArrangement = Arrangement.spacedBy(Dimens.ContentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(Dimens.RowThumbnailWidth)) {
            Thumbnail(playlist.thumbnailUrl, Modifier.fillMaxWidth(), badge = playlist.itemCount?.let { "$it videos" })
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(4.dp))
                Text(playlist.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            playlist.channelTitle?.let { Text(it, style = MetaTextStyle, maxLines = 1) }
            playlist.privacyStatus?.let { Text(it.replaceFirstChar(Char::uppercase), style = MetaTextStyle) }
        }
        trailing?.invoke()
    }
}

@Composable
fun Avatar(url: String?, sizeDp: Int) {
    Box(
        Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Filled.Person, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = Dimens.Screen, end = Dimens.ButtonEdgeInset, top = Dimens.Screen, bottom = Dimens.IconGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
        action?.invoke()
    }
}

@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun MessageView(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun FailureView(
    failure: YouTubeFailure,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onAuthorize: (() -> Unit)? = null,
    onDiagnostics: (() -> Unit)? = null,
) {
    val copy = FailureMessages.of(failure)
    val (label, action) = when (copy.action) {
        FailureMessages.Action.RETRY -> "Try again" to onRetry
        FailureMessages.Action.AUTHORIZE -> "Connect YouTube" to onAuthorize
        FailureMessages.Action.OPEN_DIAGNOSTICS -> "API key settings" to onDiagnostics
        null -> null to null
    }
    MessageView(
        icon = if (failure == YouTubeFailure.Offline) Icons.Filled.CloudOff else Icons.Filled.ErrorOutline,
        title = copy.title,
        body = copy.body,
        modifier = modifier,
        actionLabel = label,
        onAction = action,
    )
}

@Composable
fun OfflineBanner(visible: Boolean) {
    if (!visible) return
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.CloudOff, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(8.dp))
            Text(
                "Offline — your library and local media are available.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/** Required disclosure wherever YouTube API data is displayed. */
@Composable
fun YouTubeAttribution(modifier: Modifier = Modifier) {
    val uri = LocalUriHandler.current
    Row(
        modifier.fillMaxWidth().padding(start = Dimens.Screen, end = Dimens.ButtonEdgeInset, top = Dimens.ItemGap, bottom = Dimens.ItemGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Content from YouTube via YouTube API Services", style = MetaTextStyle, modifier = Modifier.weight(1f))
        TextButton(onClick = { uri.openUri(YOUTUBE_TERMS_URL) }) {
            Text("YouTube Terms", style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Source tag to distinguish YouTube items from independent media. */
@Composable
fun SourceTag(text: String, youtube: Boolean) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = if (youtube) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.tertiary,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { Button(onClick = { onDismiss(); onConfirm() }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Appends footer (load-more trigger / spinner / failure / end) to a paged LazyColumn. */
fun <T> LazyListScope.pagedFooter(
    state: PagedState<T>,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onAuthorize: (() -> Unit)? = null,
    onDiagnostics: (() -> Unit)? = null,
    emptyTitle: String = "Nothing here yet",
    emptyBody: String = "",
) {
    when {
        state.isLoadingInitial -> item("loading") { LoadingView() }
        state.failure != null -> item("failure") { FailureView(state.failure, onRetry, onAuthorize = onAuthorize, onDiagnostics = onDiagnostics) }
        state.isEmpty -> item("empty") { MessageView(Icons.Filled.ErrorOutline, emptyTitle, emptyBody) }
        state.isLoadingMore -> item("more") { LoadingView() }
        state.canLoadMore -> item("trigger") {
            LaunchedEffect(state.items.size) { onLoadMore() }
            LoadingView()
        }
        else -> Unit
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TubeTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    androidx.compose.material3.TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) },
        navigationIcon = {
            if (onBack != null) {
                androidx.compose.material3.IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        },
        actions = actions,
        windowInsets = WindowInsets(0),
    )
}


/** FilterChip that shows a check mark when selected, so the selected state is not conveyed by color alone. */
@Composable
fun TubeFilterChip(selected: Boolean, onClick: () -> Unit, label: String, modifier: Modifier = Modifier) {
    androidx.compose.material3.FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(androidx.compose.material3.FilterChipDefaults.IconSize)) }
        } else null,
    )
}

/** Standard gap between a button's icon and its label (replaces ad-hoc spacers and leading spaces). */
@Composable
fun ButtonIconGap() {
    androidx.compose.foundation.layout.Spacer(Modifier.width(androidx.compose.material3.ButtonDefaults.IconSpacing))
}


/**
 * Row of buttons/chips that wraps onto further lines instead of clipping on narrow screens or at large font sizes.
 * Children are centered vertically within their line and spaced evenly on both axes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActionRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.ItemGap),
        verticalArrangement = Arrangement.spacedBy(Dimens.ItemGap),
    ) { content() }
}

/** Label that introduces a control (chip group, field) directly below it, with consistent spacing and 16dp start. */
@Composable
fun ControlLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier.padding(start = Dimens.Screen, end = Dimens.Screen, top = Dimens.ItemGap, bottom = Dimens.ItemGap),
    )
}
