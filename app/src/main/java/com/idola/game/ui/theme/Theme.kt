package com.idola.game.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val IdolaPrimary = Color(0xFF9875E9)
val DarkBg = Color(0xFF11111B)
val DarkSurface = Color(0xFF222234)
val DarkSurfaceHigh = Color(0xFF2C2C44)
val LightBg = Color(0xFFF7F6FA)
val TextSecondary = Color(0xFFA1A1AA)
val SuccessColor = Color(0xFF22C55E)
val ErrorColor = Color(0xFFEF4444)
val WarningColor = Color(0xFFF59E0B)

@Immutable
class ExtraColors(val success: Color, val warning: Color)

val LocalExtraColors = staticCompositionLocalOf { ExtraColors(SuccessColor, WarningColor) }

object IdolaColors {
    val extra: ExtraColors @androidx.compose.runtime.Composable get() = LocalExtraColors.current
}

private val darkScheme: ColorScheme = darkColorScheme(
    primary = IdolaPrimary, onPrimary = DarkBg,
    primaryContainer = Color(0xFF3B2D66), onPrimaryContainer = Color(0xFFE6DDFB),
    secondary = Color(0xFFB9A3F0), onSecondary = DarkBg,
    background = DarkBg, onBackground = Color.White,
    surface = DarkBg, onSurface = Color.White,
    surfaceVariant = DarkSurface, onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Color(0xFF0C0C14), surfaceContainerLow = Color(0xFF191926),
    surfaceContainer = DarkSurface, surfaceContainerHigh = DarkSurfaceHigh, surfaceContainerHighest = Color(0xFF36364F),
    outline = Color(0xFF4A4A66), outlineVariant = Color(0xFF34344D),
    error = ErrorColor, onError = Color.White,
)

private val lightScheme: ColorScheme = lightColorScheme(
    primary = IdolaPrimary, onPrimary = DarkBg,
    primaryContainer = Color(0xFFE9E0FD), onPrimaryContainer = Color(0xFF2A1B57),
    secondary = Color(0xFF6A4FC0), onSecondary = Color.White,
    background = LightBg, onBackground = DarkBg,
    surface = LightBg, onSurface = DarkBg,
    surfaceVariant = Color(0xFFECEAF3), onSurfaceVariant = Color(0xFF5B5B6B),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFBFAFD),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEFEDF6), surfaceContainerHighest = Color(0xFFE6E3F0),
    outline = Color(0xFF8A8A99), outlineVariant = Color(0xFFDAD7E6),
    error = Color(0xFFD92D2D), onError = Color.White,
)

private val IdolaTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 120.sp, lineHeight = 120.sp),
    displayMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.4.sp),
)

private val IdolaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun IdolaTheme(dark: Boolean, textScale: Float, content: @Composable () -> Unit) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val c = WindowCompat.getInsetsController(window, view)
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
        }
    }
    val d = LocalDensity.current
    CompositionLocalProvider(
        LocalExtraColors provides ExtraColors(SuccessColor, WarningColor),
        LocalDensity provides Density(d.density, d.fontScale * textScale),
    ) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme else lightScheme,
            typography = IdolaTypography, shapes = IdolaShapes, content = content,
        )
    }
}
