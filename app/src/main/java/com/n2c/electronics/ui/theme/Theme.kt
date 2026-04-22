package com.n2c.electronics.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val N2CDarkColorScheme = darkColorScheme(
    primary = N2COrange,
    onPrimary = N2CWhite,
    primaryContainer = N2COrangeDark,
    onPrimaryContainer = N2CWhite,
    secondary = N2COrangeLight,
    onSecondary = N2CDark,
    background = N2CDark,
    onBackground = N2CWhite,
    surface = N2CSurface,
    onSurface = N2CWhite,
    surfaceVariant = N2CSurfaceVariant,
    onSurfaceVariant = N2CTextSecondary,
    outline = N2CBorder,
    error = N2CError,
    onError = N2CWhite
)

@Composable
fun N2CTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = N2CDark.toArgb()
            window.navigationBarColor = N2CDark.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = N2CDarkColorScheme,
        typography = N2CTypography,
        content = content
    )
}
