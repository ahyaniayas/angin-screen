package io.github.jqssun.airplay.ui.theme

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
import io.github.jqssun.airplay.ui.isTv

private val TvColorScheme = darkColorScheme(
    primary = Color(0xFFA6EFDA),
    onPrimary = Color(0xFF102320),
    secondaryContainer = Color(0xFF2E5148),
    onSecondaryContainer = Color(0xFFF4FAF6),
    background = Color(0xFF0A1513),
    surface = Color(0xFF102320),
    surfaceVariant = Color(0xFF203B34),
    onSurface = Color(0xFFF4FAF6),
    onSurfaceVariant = Color(0xFFCEDED8),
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
