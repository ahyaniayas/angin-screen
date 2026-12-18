package io.github.ahyaniayas.anginscreen.ui.theme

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
import io.github.ahyaniayas.anginscreen.ui.isTv

private val TvColorScheme = lightColorScheme(
    primary = Color(0xFF0758D0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDAEEFF),
    onPrimaryContainer = Color(0xFF102549),
    inversePrimary = Color(0xFF8CCBFF),
    secondary = Color(0xFF425D7B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9ECFF),
    onSecondaryContainer = Color(0xFF102549),
    tertiary = Color(0xFF1C6682),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDAF5FF),
    onTertiaryContainer = Color(0xFF133C51),
    background = Color(0xFFF5FBFF),
    onBackground = Color(0xFF102549),
    surface = Color(0xFFF5FBFF),
    onSurface = Color(0xFF102549),
    surfaceVariant = Color(0xFFE1F2FF),
    onSurfaceVariant = Color(0xFF425D7B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F9FF),
    surfaceContainer = Color(0xFFEAF6FF),
    surfaceContainerHigh = Color(0xFFE4F2FF),
    surfaceContainerHighest = Color(0xFFDCEEFF),
    outline = Color(0xFF607C98),
    outlineVariant = Color(0xFFCDDFED),
)

@Composable
fun AirPlayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        isTv() -> TvColorScheme
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }

    MaterialTheme(colorScheme = colorScheme, content = content)
}
