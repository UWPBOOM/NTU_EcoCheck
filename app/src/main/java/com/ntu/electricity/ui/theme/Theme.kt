package com.ntu.electricity.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Preserve old color indices. A clean install uses the new green palette.
data class Palette(val name: String, val primary: Color, val accent: Color)
val palettes = listOf(
    Palette("海蓝", Color(0xFF2153AE), Color(0xFFB7D6FF)),
    Palette("青松", Color(0xFF006859), Color(0xFF7DE9C9)),
    Palette("石榴", Color(0xFF9C3835), Color(0xFFFFB9AF)),
    Palette("紫藤", Color(0xFF6140A0), Color(0xFFD8C2FF)),
    Palette("琥珀", Color(0xFF8D4900), Color(0xFFFFCC7C)),
    Palette("玫瑰", Color(0xFF993966), Color(0xFFFFBDDD)),
    Palette("青柠", Color(0xFF285B3B), Color(0xFFC4F588))
)
const val SYSTEM_COLOR = -1

private val type = Typography(
    headlineLarge = TextStyle(fontSize = 33.sp, lineHeight = 44.sp, fontWeight = FontWeight.Medium),
    headlineMedium = TextStyle(fontSize = 27.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
)

private fun Palette.scheme(dark: Boolean): ColorScheme {
    val ink = lerp(primary, Color(0xFF101411), .76f)
    val foreground = if (dark) lerp(Color.White, accent, .10f) else ink
    val surface = if (dark) lerp(Color(0xFF101111), primary, .055f)
        else lerp(Color.White, primary, .049f)
    val raised = if (dark) lerp(surface, Color.White, .075f) else Color.White
    val tint = if (dark) accent else primary
    val onTint = if (dark) ink else Color.White
    val tonal = lerp(surface, tint, if (dark) .17f else .135f)
    val highlight = if (dark) lerp(primary, Color.Black, .15f) else accent
    val onHighlight = if (dark) lerp(accent, Color.White, .22f) else ink
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = tint, onPrimary = onTint,
        primaryContainer = highlight, onPrimaryContainer = onHighlight,
        secondary = tint, onSecondary = onTint,
        secondaryContainer = tonal, onSecondaryContainer = if (dark) accent else primary,
        tertiary = if (dark) Color(0xFFFFD891) else Color(0xFF7C520A),
        tertiaryContainer = if (dark) Color(0xFF5B420F) else Color(0xFFFFE1A6),
        onTertiaryContainer = if (dark) Color(0xFFFFE1A6) else Color(0xFF573900),
        background = surface, onBackground = foreground,
        surface = surface, onSurface = foreground,
        surfaceContainerLowest = if (dark) Color(0xFF090B0A) else Color.White,
        surfaceContainerLow = raised,
        surfaceContainer = lerp(surface, foreground, .055f),
        surfaceContainerHigh = lerp(surface, foreground, .092f),
        surfaceContainerHighest = lerp(surface, foreground, .14f),
        surfaceBright = if (dark) lerp(surface, Color.White, .17f) else Color.White,
        surfaceDim = if (dark) surface else lerp(surface, foreground, .13f),
        surfaceVariant = tonal,
        surfaceTint = tint,
        onSurfaceVariant = lerp(foreground, surface, if (dark) .25f else .29f),
        outline = lerp(foreground, surface, .46f),
        outlineVariant = lerp(surface, foreground, .20f),
        inverseSurface = foreground, inverseOnSurface = surface, inversePrimary = if (dark) primary else accent
    )
}

@Composable
fun NTUElectricityTheme(
    colorIndex: Int = palettes.lastIndex,
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val scheme = if (colorIndex == SYSTEM_COLOR && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        palettes.getOrElse(colorIndex) { palettes.last() }.scheme(dark)
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        typography = type,
        shapes = Shapes(
            small = RoundedCornerShape(9.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(32.dp)
        ),
        content = content
    )
}
