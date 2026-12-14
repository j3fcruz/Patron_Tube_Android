package com.patronhubdevs.tube.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patronhubdevs.tube.data.prefs.ThemeMode

// PatronHubDevs Tube palette: deep navy surfaces, calm blue accent. No neon, no heavy gradients.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF5B9BFF),
    onPrimary = Color(0xFF00214D),
    primaryContainer = Color(0xFF12305E),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFF8FB4E8),
    onSecondary = Color(0xFF0B2343),
    secondaryContainer = Color(0xFF1C3354),
    onSecondaryContainer = Color(0xFFD5E3FA),
    tertiary = Color(0xFF7FD1C6),
    background = Color(0xFF0A1222),
    onBackground = Color(0xFFE3E8F2),
    surface = Color(0xFF0D1729),
    onSurface = Color(0xFFE3E8F2),
    surfaceVariant = Color(0xFF18263F),
    onSurfaceVariant = Color(0xFFB3BFD4),
    surfaceContainerLowest = Color(0xFF070E1B),
    surfaceContainerLow = Color(0xFF0F1A2E),
    surfaceContainer = Color(0xFF132036),
    surfaceContainerHigh = Color(0xFF18263F),
    surfaceContainerHighest = Color(0xFF1E2E4A),
    outline = Color(0xFF3A4A66),
    outlineVariant = Color(0xFF26354F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F5FD1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E5FF),
    onPrimaryContainer = Color(0xFF001A43),
    secondary = Color(0xFF4A6491),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE6F9),
    onSecondaryContainer = Color(0xFF0B2343),
    tertiary = Color(0xFF00695F),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE3E9F4),
    onSurfaceVariant = Color(0xFF44506A),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F6FB),
    surfaceContainer = Color(0xFFEDF1F8),
    surfaceContainerHigh = Color(0xFFE7ECF5),
    surfaceContainerHighest = Color(0xFFE1E7F1),
    outline = Color(0xFF74809A),
    outlineVariant = Color(0xFFC6CEDD),
)

private val TubeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val TubeTypography = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.Medium),
        bodySmall = bodySmall.copy(lineHeight = 18.sp),
    )
}

val MetaTextStyle: TextStyle @Composable get() = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun TubeTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = TubeTypography,
        shapes = TubeShapes,
        content = content,
    )
}
