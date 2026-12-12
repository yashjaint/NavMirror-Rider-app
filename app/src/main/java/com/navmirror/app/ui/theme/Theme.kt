package com.navmirror.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object NavColors {
    val CockpitBg = Color(0xFF0B111B)
    val CockpitSurface = Color(0xFF151F2E)
    val CockpitBorder = Color(0xFF26354B)
    val NavBlue = Color(0xFF2B7FFF)
    val NavGreen = Color(0xFF1DB954)
    val NavAmber = Color(0xFFFFB020)
    val NavRed = Color(0xFFE5484D)
    val TextPrimaryLight = Color(0xFFF3F7FC)
    val TextSecondaryLight = Color(0xFF9FB0C7)
}

private val LightColors = lightColorScheme(
    primary = NavColors.NavBlue,
    secondary = NavColors.NavGreen,
    tertiary = NavColors.NavAmber,
)

private val DarkColors = darkColorScheme(
    primary = NavColors.NavBlue,
    secondary = NavColors.NavGreen,
    tertiary = NavColors.NavAmber,
    background = NavColors.CockpitBg,
    surface = NavColors.CockpitSurface,
    onBackground = NavColors.TextPrimaryLight,
    onSurface = NavColors.TextPrimaryLight,
)

@Composable
fun NavMirrorTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
