package com.xt5recipe.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val labelTr: String) {
    DARK("Karanlık"),
    LIGHT("Açık"),
    SYSTEM("Sistem")
}

data class StudioPalette(
    val background: Color,
    val surface: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val dialWell: Color,
    val border: Color,
    val borderBright: Color,
    val fujiGreen: Color,
    val fujiGreenContainer: Color,
    val filmAmber: Color,
    val filmAmberContainer: Color,
    val shutterRed: Color,
    val shutterRedContainer: Color,
    val infoCyan: Color,
    val coolBlue: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

private val DarkStudioPalette = StudioPalette(
    background = Color(0xFF0D0F12),
    surface = Color(0xFF15191F),
    surfaceCard = Color(0xFF1C2129),
    surfaceElevated = Color(0xFF232A34),
    dialWell = Color(0xFF101318),
    border = Color(0xFF2A313C),
    borderBright = Color(0xFF394250),
    fujiGreen = Color(0xFF00B36B),
    fujiGreenContainer = Color(0xFF0C3B28),
    filmAmber = Color(0xFFE59A38),
    filmAmberContainer = Color(0xFF3D2C14),
    shutterRed = Color(0xFFE04332),
    shutterRedContainer = Color(0xFF3D1916),
    infoCyan = Color(0xFF4DA6C8),
    coolBlue = Color(0xFF4B7ED4),
    textPrimary = Color(0xFFF7F8FA),
    textSecondary = Color(0xFFBAC3D0),
    textMuted = Color(0xFF8F9AA8)
)

private val LightStudioPalette = StudioPalette(
    background = Color(0xFFF4F6F8),
    surface = Color(0xFFFFFFFF),
    surfaceCard = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEEF2F6),
    dialWell = Color(0xFFE7ECF2),
    border = Color(0xFFD5DCE4),
    borderBright = Color(0xFFB5C0CD),
    fujiGreen = Color(0xFF008F54),
    fujiGreenContainer = Color(0xFFDDF5EA),
    filmAmber = Color(0xFFC2780A),
    filmAmberContainer = Color(0xFFFDF0D5),
    shutterRed = Color(0xFFC93224),
    shutterRedContainer = Color(0xFFFDE3E0),
    infoCyan = Color(0xFF0E7490),
    coolBlue = Color(0xFF2563EB),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF374151),
    textMuted = Color(0xFF6B7280)
)

/**
 * Reactive semantic color tokens supporting both Darkroom (Dark) and Daylight (Light) modes.
 */
object DarkroomColors {
    private var current by mutableStateOf(DarkStudioPalette)
    var isDark by mutableStateOf(true)
        private set

    fun applyDarkTheme(dark: Boolean) {
        isDark = dark
        current = if (dark) DarkStudioPalette else LightStudioPalette
    }

    val Background: Color get() = current.background
    val Surface: Color get() = current.surface
    val SurfaceCard: Color get() = current.surfaceCard
    val SurfaceElevated: Color get() = current.surfaceElevated
    val DialWell: Color get() = current.dialWell

    val Border: Color get() = current.border
    val BorderBright: Color get() = current.borderBright

    val FujiGreen: Color get() = current.fujiGreen
    val FujiGreenContainer: Color get() = current.fujiGreenContainer
    val FilmAmber: Color get() = current.filmAmber
    val FilmAmberContainer: Color get() = current.filmAmberContainer
    val ShutterRed: Color get() = current.shutterRed
    val ShutterRedContainer: Color get() = current.shutterRedContainer

    val InfoCyan: Color get() = current.infoCyan
    val CoolBlue: Color get() = current.coolBlue

    val TextPrimary: Color get() = current.textPrimary
    val TextSecondary: Color get() = current.textSecondary
    val TextMuted: Color get() = current.textMuted
}
