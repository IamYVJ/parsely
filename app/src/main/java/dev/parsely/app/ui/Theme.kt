package dev.parsely.app.ui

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

val CreditColor = Color(0xFF2E7D32)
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
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF161A16),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF161A16),
    surfaceVariant = Color(0xFFE9EEE8),
    onSurfaceVariant = Color(0xFF5A625A),
    surfaceTint = Color(0xFF2E7D32),
    inverseSurface = Color(0xFF2D322C),
    inverseOnSurface = Color(0xFFEFF2EB),
    outline = Color(0xFF7A827A),
    outlineVariant = Color(0xFFDEE3DD),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDDE1DC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAF7),
    surfaceContainer = Color(0xFFF4F7F3),
    surfaceContainerHigh = Color(0xFFF4F7F3),
    surfaceContainerHighest = Color(0xFFEFF3EE),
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
    background = Color(0xFF0E110E),
    onBackground = Color(0xFFE9ECE8),
    surface = Color(0xFF0E110E),
    onSurface = Color(0xFFE9ECE8),
    surfaceVariant = Color(0xFF2B302B),
    onSurfaceVariant = Color(0xFFA3ABA2),
    surfaceTint = Color(0xFFA5D6A7),
    inverseSurface = Color(0xFFE1E4DD),
    inverseOnSurface = Color(0xFF2D322C),
    outline = Color(0xFF838B82),
    outlineVariant = Color(0xFF2B302B),
    surfaceBright = Color(0xFF343834),
    surfaceDim = Color(0xFF0E110E),
    surfaceContainerLowest = Color(0xFF090B09),
    surfaceContainerLow = Color(0xFF141814),
    surfaceContainer = Color(0xFF1A1E1A),
    surfaceContainerHigh = Color(0xFF212621),
    surfaceContainerHighest = Color(0xFF292E29),
)

private val ParselyShapes = Shapes(
    extraSmall = RoundedCornerShape(16.dp), // menus and text fields
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
)

/** The phone's own font, without the wide letter spacing, and with figures that line up in columns. */
private val ParselyType = Typography().run {
    fun TextStyle.plain(weight: FontWeight? = null) =
        copy(letterSpacing = 0.sp, fontWeight = weight ?: fontWeight, fontFeatureSettings = "tnum")
    copy(
        displaySmall = displaySmall.plain(FontWeight.SemiBold).copy(fontSize = 40.sp, letterSpacing = (-1).sp),
        headlineSmall = headlineSmall.plain(FontWeight.SemiBold),
        titleLarge = titleLarge.plain(FontWeight.SemiBold),
        titleMedium = titleMedium.plain(),
        titleSmall = titleSmall.plain(),
        bodyLarge = bodyLarge.plain(),
        bodyMedium = bodyMedium.plain(),
        bodySmall = bodySmall.plain().copy(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = labelLarge.plain(),
        labelMedium = labelMedium.plain(),
        labelSmall = labelSmall.plain(),
    )
}

@Composable
fun ParselyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        shapes = ParselyShapes,
        typography = ParselyType,
        content = content,
    )
}

/** Money received. Money spent is in the text colour, so that the exceptions stand out. */
@Composable
fun creditColor() = if (isSystemInDarkTheme()) CreditColorDark else CreditColor
