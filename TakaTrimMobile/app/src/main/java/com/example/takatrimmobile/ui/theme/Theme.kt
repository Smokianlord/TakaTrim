package com.example.takatrimmobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = PinkLight,
    onPrimary = Color.White,
    background = PageLight,
    onBackground = TextLight,
    surface = PanelLight,
    onSurface = TextLight,
    onSurfaceVariant = MutedLight,
    surfaceContainer = PanelLight,
    surfaceContainerLow = StubLight,
    tertiaryContainer = MintLight,
    onTertiaryContainer = OnMintLight,
    secondaryContainer = AmberLight,
    onSecondaryContainer = OnAmberLight,
    surfaceContainerHighest = TrackLight,
    outline = LineLight,
    outlineVariant = LineLight,
    error = Color(0xFFB42318),
)

private val DarkColors = darkColorScheme(
    primary = PinkDark,
    onPrimary = PanelDark,
    background = PageDark,
    onBackground = TextDark,
    surface = PanelDark,
    onSurface = TextDark,
    onSurfaceVariant = MutedDark,
    surfaceContainer = PanelDark,
    surfaceContainerLow = StubDark,
    tertiaryContainer = MintDark,
    onTertiaryContainer = OnMintDark,
    secondaryContainer = AmberDark,
    onSecondaryContainer = OnAmberDark,
    surfaceContainerHighest = TrackDark,
    outline = LineDark,
    outlineVariant = LineDark,
    error = Color(0xFFFF9B8F),
)

@Composable
fun TakaTrimTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
