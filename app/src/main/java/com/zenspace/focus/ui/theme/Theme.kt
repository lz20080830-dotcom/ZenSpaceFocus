package com.zenspace.focus.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 禅静空间 — 深青夜山配色体系（严格还原参考前端 `src/styles/zen.css`）
 */
val ZenBackground = Color(0xFF071718)           // --zen-bg
val ZenSurface = Color(0xB80E292A)              // --zen-panel: rgba(14, 41, 42, 0.72)
val ZenSurfaceSolid = Color(0xEB113232)         // --zen-panel-strong: rgba(17, 50, 50, 0.92)
val ZenSurfaceElevated = Color(0x8C071718)      // rgba(7, 23, 24, 0.55)
val ZenTextPrimary = Color(0xFFDCEFE7)          // --zen-text
val ZenTextBright = Color(0xFFECFFF6)           // dial time highlight
val ZenTextSecondary = Color(0xFF8FB3AB)        // --zen-dim
val ZenTextFaint = Color(0xFF5F837D)            // --zen-faint
val ZenBorder = Color(0x24A3D6C5)               // --zen-border: rgba(163, 214, 197, 0.14)
val ZenBorderSoft = Color(0x17A3D6C5)           // --zen-border-soft: rgba(163, 214, 197, 0.09)

val ZenJade = Color(0xFF73C9AD)                 // --zen-accent
val ZenMintStrong = Color(0xFFC8FBE4)           // --zen-accent-strong
val ZenOnAccent = Color(0xFF06231F)             // button text on luminous mint gradient
val ZenAmber = Color(0xFFE8C98A)                // warm gold used on 07:00 step & warnings
val ZenDanger = Color(0xFFE08B8B)

private val ZenDarkColorScheme = darkColorScheme(
    primary = ZenJade,
    onPrimary = ZenOnAccent,
    secondary = ZenMintStrong,
    onSecondary = ZenOnAccent,
    tertiary = ZenAmber,
    background = ZenBackground,
    onBackground = ZenTextPrimary,
    surface = Color(0xFF0E292A),
    onSurface = ZenTextPrimary,
    surfaceVariant = Color(0xFF113232),
    onSurfaceVariant = ZenTextSecondary,
    outline = ZenBorder,
    error = ZenDanger,
)

private val ZenTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 52.sp,
        fontWeight = FontWeight.ExtraLight,
        letterSpacing = 1.sp,
        color = ZenTextBright,
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        color = ZenTextPrimary,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = ZenTextPrimary,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        color = ZenTextPrimary,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        color = ZenTextSecondary,
    ),
)

@Composable
fun ZenSpaceTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZenDarkColorScheme,
        typography = ZenTypography,
        content = content,
    )
}
