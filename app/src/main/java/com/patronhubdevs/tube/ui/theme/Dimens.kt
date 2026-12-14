package com.patronhubdevs.tube.ui.theme

import androidx.compose.ui.unit.dp

/** Shared layout tokens. Use these instead of per-screen literals so rows, labels and buttons stay aligned. */
object Dimens {
    /** Left/right margin of screen content; text starts here. */
    val Screen = 16.dp
    /** Gap between sibling chips/buttons (both axes when they wrap). */
    val ItemGap = 8.dp
    /** Gap between a leading visual (thumbnail, avatar, icon) and its text. */
    val ContentGap = 12.dp
    /** Gap between an icon and its label inside a button or tag. */
    val IconGap = 4.dp
    /** Thumbnail width used by every video/playlist list row so row text starts at the same x position. */
    val RowThumbnailWidth = 160.dp
    /**
     * Outer padding for a trailing/leading TextButton or IconButton so its label or icon lines up with the 16dp
     * content margin: Material buttons add 12dp of their own horizontal padding (16 = 4 + 12).
     */
    val ButtonEdgeInset = 4.dp
}
