package com.enderdev.cubetime.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.enderdev.cubetime.R

val RubikFont = FontFamily(Font(R.font.rubik, FontWeight.Normal))
val MonoTimerFont = FontFamily(Font(R.font.rec_mono_variable, FontWeight.Bold))

object CTColors {
    val Accent = Color(0xFF7B61FF)
    val Green = Color(0xFF34C759)
    val Orange = Color(0xFFFF9500)
    val Red = Color(0xFFFF3B30)
    val Yellow = Color(0xFFFFCC00)
}

private val DarkColors = darkColorScheme(
    primary = CTColors.Accent,
    onPrimary = Color.White,
    background = Color(0xFF0E0E10),
    onBackground = Color(0xFFF2F2F7),
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFF2F2F7),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFFA1A1AA)
)

private val LightColors = lightColorScheme(
    primary = CTColors.Accent,
    onPrimary = Color.White,
    background = Color(0xFFF5F5F7),
    onBackground = Color(0xFF1C1C1E),
    surface = Color.White,
    onSurface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFEBEBF0),
    onSurfaceVariant = Color(0xFF6B7280)
)

@Composable
fun CubeTimeTheme(
    darkModeOverride: Boolean = false,
    darkModeEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val useDark = if (darkModeOverride) darkModeEnabled else isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = Typography().copy(
            displayLarge = Typography().displayLarge.copy(fontFamily = MonoTimerFont),
            titleLarge = Typography().titleLarge.copy(fontFamily = RubikFont),
            bodyLarge = Typography().bodyLarge.copy(fontFamily = RubikFont),
            bodyMedium = Typography().bodyMedium.copy(fontFamily = RubikFont)
        ),
        content = content
    )
}
