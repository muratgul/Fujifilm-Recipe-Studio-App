package com.xt5recipe.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun XT5StudioTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    DarkroomColors.applyDarkTheme(isDark)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = DarkroomColors.Surface.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = DarkroomColors.Surface.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = DarkroomColors.FujiGreen,
            onPrimary = Color(0xFF031A10),
            primaryContainer = DarkroomColors.FujiGreenContainer,
            onPrimaryContainer = Color(0xFF9BF2C8),
            secondary = DarkroomColors.FilmAmber,
            onSecondary = Color(0xFF1F1403),
            secondaryContainer = DarkroomColors.FilmAmberContainer,
            onSecondaryContainer = Color(0xFFFAD39B),
            tertiary = DarkroomColors.InfoCyan,
            onTertiary = Color(0xFF061B24),
            background = DarkroomColors.Background,
            onBackground = DarkroomColors.TextPrimary,
            surface = DarkroomColors.Surface,
            onSurface = DarkroomColors.TextPrimary,
            surfaceVariant = DarkroomColors.SurfaceCard,
            onSurfaceVariant = DarkroomColors.TextSecondary,
            surfaceContainerLowest = DarkroomColors.Background,
            surfaceContainerLow = DarkroomColors.Surface,
            surfaceContainer = DarkroomColors.SurfaceCard,
            surfaceContainerHigh = DarkroomColors.SurfaceElevated,
            outline = DarkroomColors.Border,
            outlineVariant = DarkroomColors.BorderBright,
            error = DarkroomColors.ShutterRed,
            onError = Color(0xFFFFF5F4),
            errorContainer = DarkroomColors.ShutterRedContainer,
            onErrorContainer = Color(0xFFFFB4AB)
        )
    } else {
        lightColorScheme(
            primary = DarkroomColors.FujiGreen,
            onPrimary = Color.White,
            primaryContainer = DarkroomColors.FujiGreenContainer,
            onPrimaryContainer = Color(0xFF004D2C),
            secondary = DarkroomColors.FilmAmber,
            onSecondary = Color.White,
            secondaryContainer = DarkroomColors.FilmAmberContainer,
            onSecondaryContainer = Color(0xFF6B4000),
            tertiary = DarkroomColors.InfoCyan,
            onTertiary = Color.White,
            background = DarkroomColors.Background,
            onBackground = DarkroomColors.TextPrimary,
            surface = DarkroomColors.Surface,
            onSurface = DarkroomColors.TextPrimary,
            surfaceVariant = DarkroomColors.SurfaceCard,
            onSurfaceVariant = DarkroomColors.TextSecondary,
            surfaceContainerLowest = DarkroomColors.Background,
            surfaceContainerLow = DarkroomColors.Surface,
            surfaceContainer = DarkroomColors.SurfaceCard,
            surfaceContainerHigh = DarkroomColors.SurfaceElevated,
            outline = DarkroomColors.Border,
            outlineVariant = DarkroomColors.BorderBright,
            error = DarkroomColors.ShutterRed,
            onError = Color.White,
            errorContainer = DarkroomColors.ShutterRedContainer,
            onErrorContainer = Color(0xFF7F1D1D)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = XT5Typography,
        content = content
    )
}
