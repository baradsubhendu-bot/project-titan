package com.titan.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object TitanColors {
    val Obsidian = Color(0xFF070B14)
    val DeepSlate = Color(0xFF0F172A)
    val GlassSurface = Color(0xCC111C31)
    val GlassBorder = Color(0x332EE6D6)
    val CyanGlow = Color(0xFF2EE6D6)
    val IndigoAccent = Color(0xFF6366F1)
    val AmberWarn = Color(0xFFF59E0B)
    val DangerRose = Color(0xFFFF4D6D)
    val EmeraldOk = Color(0xFF10B981)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)

    val LightBg = Color(0xFFF8FAFC)
    val LightSurface = Color(0xFFFFFFFF)
    val LightBorder = Color(0x1F0F172A)
}

private val TitanDarkScheme = darkColorScheme(
    primary = TitanColors.CyanGlow,
    onPrimary = TitanColors.Obsidian,
    secondary = TitanColors.IndigoAccent,
    onSecondary = Color.White,
    background = TitanColors.Obsidian,
    onBackground = TitanColors.TextPrimary,
    surface = TitanColors.DeepSlate,
    onSurface = TitanColors.TextPrimary,
    error = TitanColors.DangerRose,
)

private val TitanLightScheme = lightColorScheme(
    primary = Color(0xFF0D9488),
    onPrimary = Color.White,
    secondary = TitanColors.IndigoAccent,
    onSecondary = Color.White,
    background = TitanColors.LightBg,
    onBackground = Color(0xFF0F172A),
    surface = TitanColors.LightSurface,
    onSurface = Color(0xFF0F172A),
    error = Color(0xFFDC2626),
)

private val TitanTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

@Composable
fun ProjectTitanTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) TitanDarkScheme else TitanLightScheme,
        typography = TitanTypography,
        content = content,
    )
}
