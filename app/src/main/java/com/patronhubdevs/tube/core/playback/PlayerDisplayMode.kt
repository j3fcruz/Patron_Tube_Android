package com.patronhubdevs.tube.core.playback

/**
 * How large the in-app player is. Pure logic (no Android types) so the layout rules are unit-tested.
 * There is intentionally no MINIPLAYER mode: see docs (needs an app-level player host; not implemented).
 */
enum class PlayerDisplayMode(val label: String) {
    COMPACT("Compact"),
    NORMAL("Standard"),
    EXPANDED("Expanded"),
    FULLSCREEN("Fullscreen"),
}

sealed interface PlayerSizing {
    /** Full width; height follows [aspect] (width / height). */
    data class Ratio(val aspect: Float) : PlayerSizing

    /** All the space the screen can give the player. */
    data object Fill : PlayerSizing
}

data class PlayerLayoutSpec(
    val sizing: PlayerSizing,
    val showTopBar: Boolean,
    /** Title / description panel below the player. */
    val showInfo: Boolean,
    /** Slim control strip below the player (back, restore/exit, size menu, fullscreen). Never drawn over the video. */
    val showModeBar: Boolean,
    val hideSystemBars: Boolean,
    val lockLandscape: Boolean,
)

object PlayerLayoutPolicy {
    const val STANDARD_ASPECT = 16f / 9f
    const val COMPACT_ASPECT = 21f / 9f

    fun spec(mode: PlayerDisplayMode, landscape: Boolean): PlayerLayoutSpec = when {
        mode == PlayerDisplayMode.FULLSCREEN ->
            PlayerLayoutSpec(PlayerSizing.Fill, showTopBar = false, showInfo = false, showModeBar = true, hideSystemBars = true, lockLandscape = true)
        // In landscape the player already uses the whole window, so Standard/Compact/Expanded share one layout.
        mode == PlayerDisplayMode.EXPANDED || landscape ->
            PlayerLayoutSpec(PlayerSizing.Fill, showTopBar = false, showInfo = false, showModeBar = true, hideSystemBars = false, lockLandscape = false)
        mode == PlayerDisplayMode.COMPACT ->
            PlayerLayoutSpec(PlayerSizing.Ratio(COMPACT_ASPECT), showTopBar = true, showInfo = true, showModeBar = false, hideSystemBars = false, lockLandscape = false)
        else ->
            PlayerLayoutSpec(PlayerSizing.Ratio(STANDARD_ASPECT), showTopBar = true, showInfo = true, showModeBar = false, hideSystemBars = false, lockLandscape = false)
    }

    /** Where the system Back gesture goes first; null means Back leaves the screen. Prevents accidentally leaving playback. */
    fun backTarget(mode: PlayerDisplayMode): PlayerDisplayMode? =
        if (mode == PlayerDisplayMode.EXPANDED || mode == PlayerDisplayMode.FULLSCREEN) PlayerDisplayMode.NORMAL else null
}
