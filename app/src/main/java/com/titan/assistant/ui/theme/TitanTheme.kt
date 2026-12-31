package com.titan.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object TitanColors {
    val VoidBlack = Color(0xFF04060A)
    val Obsidian = Color(0xFF070B14)
    val DeepSlate = Color(0xFF0F172A)
    val SheetDark = Color(0xFF0C1220)
    val GlassSurface = Color(0xB8101A2C)
    val GlassBorder = Color(0x28FFFFFF)
    val CyanGlow = Color(0xFF2EE6D6)
    val CrimsonGlow = Color(0xFFFF4D6D)
    val IndigoAccent = Color(0xFF818CF8)
    val AmberWarn = Color(0xFFF59E0B)
    val DangerRose = Color(0xFFFF4D6D)
    val EmeraldOk = Color(0xFF10B981)
    val TextPrimary = Color(0xFFF4F7FB)
    val TextSecondary = Color(0xFF9FB0C6)

    val LightBg = Color(0xFFF8FAFC)
    val LightSurface = Color(0xFFFFFFFF)
    val LightBorder = Color(0x1F0F172A)

    val AccentPresets = listOf(
        "#2EE6D6" to "Cyan",
        "#FF4D6D" to "Crimson",
        "#10B981" to "Emerald",
        "#F59E0B" to "Gold",
        "#818CF8" to "Indigo",
    )
}

val LocalTitanAccent = staticCompositionLocalOf { TitanColors.CyanGlow }

fun parseAccentColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(TitanColors.CyanGlow)

private val TitanTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

@Composable
fun ProjectTitanTheme(
    darkTheme: Boolean = true,
    accentHex: String = "#2EE6D6",
    content: @Composable () -> Unit,
) {
    val accent = parseAccentColor(accentHex)
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = accent,
            onPrimary = TitanColors.VoidBlack,
            secondary = TitanColors.IndigoAccent,
            onSecondary = Color.White,
            background = TitanColors.VoidBlack,
            onBackground = TitanColors.TextPrimary,
            surface = TitanColors.DeepSlate,
            onSurface = TitanColors.TextPrimary,
            error = TitanColors.DangerRose,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            secondary = TitanColors.IndigoAccent,
            onSecondary = Color.White,
            background = TitanColors.LightBg,
            onBackground = Color(0xFF0F172A),
            surface = TitanColors.LightSurface,
            onSurface = Color(0xFF0F172A),
            error = Color(0xFFDC2626),
        )
    }
    CompositionLocalProvider(LocalTitanAccent provides accent) {
        MaterialTheme(
            colorScheme = scheme,
            typography = TitanTypography,
            content = content,
        )
    }
}
