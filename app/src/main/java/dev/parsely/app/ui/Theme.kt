package dev.parsely.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Green = Color(0xFF2E7D32)

val DebitColor = Color(0xFFC62828)
val CreditColor = Color(0xFF2E7D32)
val DebitColorDark = Color(0xFFEF9A9A)
val CreditColorDark = Color(0xFFA5D6A7)

@Composable
fun ParselyTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = CreditColorDark)
        else -> lightColorScheme(primary = Green)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun debitColor() = if (isSystemInDarkTheme()) DebitColorDark else DebitColor

@Composable
fun creditColor() = if (isSystemInDarkTheme()) CreditColorDark else CreditColor
