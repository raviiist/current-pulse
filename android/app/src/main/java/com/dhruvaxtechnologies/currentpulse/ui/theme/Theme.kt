package com.dhruvaxtechnologies.currentpulse.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Navy = Color(0xFF1B3A6B)
val NavyDeep = Color(0xFF10264A)
val Saffron = Color(0xFFF59E0B)
val SaffronSoft = Color(0xFFFFE7B8)
val Ok = Color(0xFF15803D)
val OkSoft = Color(0xFFDCF5E3)
val Bad = Color(0xFFC62828)
val BadSoft = Color(0xFFFBE0E0)
val Warn = Color(0xFFEA7A0B)

private val Light = lightColorScheme(
    primary = Navy, onPrimary = Color.White, primaryContainer = Color(0xFFDCE6F7), onPrimaryContainer = NavyDeep,
    secondary = Saffron, onSecondary = Color(0xFF2B1A00), secondaryContainer = SaffronSoft, onSecondaryContainer = Color(0xFF3A2500),
    tertiary = Ok, background = Color(0xFFF4F6FA), onBackground = Color(0xFF151B26), surface = Color.White,
    onSurface = Color(0xFF151B26), surfaceVariant = Color(0xFFE8ECF3), onSurfaceVariant = Color(0xFF4A5468),
    outline = Color(0xFFB6BFCE), outlineVariant = Color(0xFFDDE2EA), error = Bad,
)
private val Dark = darkColorScheme(
    primary = Color(0xFF9DBBF0), onPrimary = NavyDeep, primaryContainer = Color(0xFF263F69), onPrimaryContainer = Color(0xFFDCE6F7),
    secondary = Color(0xFFFFC155), onSecondary = Color(0xFF3A2500), secondaryContainer = Color(0xFF5A3D00),
    onSecondaryContainer = Color(0xFFFFE7B8), tertiary = Color(0xFF7FD69B), background = Color(0xFF0E131B),
    onBackground = Color(0xFFE6EAF2), surface = Color(0xFF171E2A), onSurface = Color(0xFFE6EAF2),
    surfaceVariant = Color(0xFF252E3D), onSurfaceVariant = Color(0xFFC0C8D6), outline = Color(0xFF5B6678),
    outlineVariant = Color(0xFF323C4D), error = Color(0xFFFF8A80),
)

private val Type = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 29.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun PulseTheme(theme: String = "system", textScale: Float = 1f, content: @Composable () -> Unit) {
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * textScale)) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, shapes = AppShapes) {
            // A Surface at the root gives every screen the right default text colour (white-ish in dark theme,
            // dark in light theme). Without it, plain Text outside a card stays black and vanishes on dark backgrounds.
            Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground,
                    content = content)
        }
    }
}

@Composable
fun isDark(): Boolean = MaterialTheme.colorScheme.background.red < 0.3f
