package dev.parsely.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DebitColor = Color(0xFFC62828)
val CreditColor = Color(0xFF2E7D32)
val DebitColorDark = Color(0xFFEF9A9A)
val CreditColorDark = Color(0xFFA5D6A7)

// Built around the icon's green, #2E7D32, rather than taken from the phone's wallpaper.
private val LightColors = lightColorScheme(
    primary = Color(0xFF2E7D32),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC8E6C9),
    onPrimaryContainer = Color(0xFF0A3A10),
    inversePrimary = Color(0xFFA5D6A7),
    secondary = Color(0xFF52634F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5E8CF),
    onSecondaryContainer = Color(0xFF101F10),
    tertiary = Color(0xFF38656A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBCEBF0),
    onTertiaryContainer = Color(0xFF002023),
    background = Color(0xFFFCFEFA),
    onBackground = Color(0xFF191D18),
    surface = Color(0xFFFCFEFA),
    onSurface = Color(0xFF191D18),
    surfaceVariant = Color(0xFFDEE5D9),
    onSurfaceVariant = Color(0xFF424940),
    surfaceTint = Color(0xFF2E7D32),
    inverseSurface = Color(0xFF2D322C),
    inverseOnSurface = Color(0xFFEFF2EB),
    outline = Color(0xFF72796F),
    outlineVariant = Color(0xFFC2C9BD),
    surfaceBright = Color(0xFFFCFEFA),
    surfaceDim = Color(0xFFD8DBD5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F9F3),
    surfaceContainer = Color(0xFFF2F6EF),
    surfaceContainerHigh = Color(0xFFEFF4EC),
    surfaceContainerHighest = Color(0xFFEFF4EC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA5D6A7),
    onPrimary = Color(0xFF0B3911),
    primaryContainer = Color(0xFF225126),
    onPrimaryContainer = Color(0xFFC8E6C9),
    inversePrimary = Color(0xFF256B2A),
    secondary = Color(0xFFB9CCB4),
    onSecondary = Color(0xFF253423),
    secondaryContainer = Color(0xFF3B4B39),
    onSecondaryContainer = Color(0xFFD5E8CF),
    tertiary = Color(0xFFA0CFD4),
    onTertiary = Color(0xFF00363B),
    tertiaryContainer = Color(0xFF1F4D52),
    onTertiaryContainer = Color(0xFFBCEBF0),
    background = Color(0xFF10140F),
    onBackground = Color(0xFFE1E4DD),
    surface = Color(0xFF10140F),
    onSurface = Color(0xFFE1E4DD),
    surfaceVariant = Color(0xFF424940),
    onSurfaceVariant = Color(0xFFC2C9BD),
    surfaceTint = Color(0xFFA5D6A7),
    inverseSurface = Color(0xFFE1E4DD),
    inverseOnSurface = Color(0xFF2D322C),
    outline = Color(0xFF8C9388),
    outlineVariant = Color(0xFF424940),
    surfaceBright = Color(0xFF363A34),
    surfaceDim = Color(0xFF10140F),
    surfaceContainerLowest = Color(0xFF0B0F0A),
    surfaceContainerLow = Color(0xFF191D18),
    surfaceContainer = Color(0xFF1D211C),
    surfaceContainerHigh = Color(0xFF272B26),
    surfaceContainerHighest = Color(0xFF323630),
)

@Composable
fun ParselyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}

@Composable
fun debitColor() = if (isSystemInDarkTheme()) DebitColorDark else DebitColor

@Composable
fun creditColor() = if (isSystemInDarkTheme()) CreditColorDark else CreditColor
