package com.zenspace.focus.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val LocalZenColors = staticCompositionLocalOf { paletteForTheme(ZenThemeId.CYAN_VALLEY, darkTheme = true) }
val LocalZenThemeId = staticCompositionLocalOf { ZenThemeId.CYAN_VALLEY }
val LocalZenIsDark = staticCompositionLocalOf { true }

object ZenTheme {
    val colors: ZenColorPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalZenColors.current

    val themeId: ZenThemeId
        @Composable
        @ReadOnlyComposable
        get() = LocalZenThemeId.current

    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalZenIsDark.current
}

private fun zenTypography(palette: ZenColorPalette) = Typography(
    displayLarge = TextStyle(
        fontSize = 52.sp,
        fontWeight = FontWeight.ExtraLight,
        letterSpacing = 1.sp,
        color = palette.textBright,
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        color = palette.textPrimary,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = palette.textPrimary,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        color = palette.textPrimary,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        color = palette.textSecondary,
    ),
)

@Composable
fun ZenSpaceTheme(
    themeId: ZenThemeId = ZenThemeId.CYAN_VALLEY,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val target = paletteForTheme(themeId, darkTheme = darkTheme)
    val animSpec = tween<Color>(durationMillis = 420)

    val bg by animateColorAsState(target.background, animSpec, label = "theme_bg")
    val surface by animateColorAsState(target.surface, animSpec, label = "theme_surface")
    val surfaceSolid by animateColorAsState(target.surfaceSolid, animSpec, label = "theme_surface_solid")
    val surfaceElevated by animateColorAsState(target.surfaceElevated, animSpec, label = "theme_surface_elevated")
    val surfaceOpaque by animateColorAsState(target.surfaceOpaque, animSpec, label = "theme_surface_opaque")
    val surfaceVariantOpaque by animateColorAsState(target.surfaceVariantOpaque, animSpec, label = "theme_surface_variant")
    val textPrimary by animateColorAsState(target.textPrimary, animSpec, label = "theme_text_primary")
    val textBright by animateColorAsState(target.textBright, animSpec, label = "theme_text_bright")
    val textSecondary by animateColorAsState(target.textSecondary, animSpec, label = "theme_text_secondary")
    val textFaint by animateColorAsState(target.textFaint, animSpec, label = "theme_text_faint")
    val border by animateColorAsState(target.border, animSpec, label = "theme_border")
    val borderSoft by animateColorAsState(target.borderSoft, animSpec, label = "theme_border_soft")
    val accent by animateColorAsState(target.accent, animSpec, label = "theme_accent")
    val accentStrong by animateColorAsState(target.accentStrong, animSpec, label = "theme_accent_strong")
    val onAccent by animateColorAsState(target.onAccent, animSpec, label = "theme_on_accent")
    val amber by animateColorAsState(target.amber, animSpec, label = "theme_amber")
    val danger by animateColorAsState(target.danger, animSpec, label = "theme_danger")

    val animatedPalette = ZenColorPalette(
        background = bg,
        surface = surface,
        surfaceSolid = surfaceSolid,
        surfaceElevated = surfaceElevated,
        surfaceOpaque = surfaceOpaque,
        surfaceVariantOpaque = surfaceVariantOpaque,
        textPrimary = textPrimary,
        textBright = textBright,
        textSecondary = textSecondary,
        textFaint = textFaint,
        border = border,
        borderSoft = borderSoft,
        accent = accent,
        accentStrong = accentStrong,
        onAccent = onAccent,
        amber = amber,
        danger = danger,
    )

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = animatedPalette.accent,
            onPrimary = animatedPalette.onAccent,
            secondary = animatedPalette.accentStrong,
            onSecondary = animatedPalette.onAccent,
            tertiary = animatedPalette.amber,
            onTertiary = animatedPalette.onAccent,
            background = animatedPalette.background,
            onBackground = animatedPalette.textPrimary,
            surface = animatedPalette.surfaceOpaque,
            onSurface = animatedPalette.textPrimary,
            surfaceVariant = animatedPalette.surfaceVariantOpaque,
            onSurfaceVariant = animatedPalette.textSecondary,
            outline = animatedPalette.border,
            outlineVariant = animatedPalette.borderSoft,
            error = animatedPalette.danger,
            onError = animatedPalette.onAccent,
        )
    } else {
        lightColorScheme(
            primary = animatedPalette.accent,
            onPrimary = animatedPalette.onAccent,
            secondary = animatedPalette.accentStrong,
            onSecondary = animatedPalette.onAccent,
            tertiary = animatedPalette.amber,
            onTertiary = animatedPalette.onAccent,
            background = animatedPalette.background,
            onBackground = animatedPalette.textPrimary,
            surface = animatedPalette.surfaceOpaque,
            onSurface = animatedPalette.textPrimary,
            surfaceVariant = animatedPalette.surfaceVariantOpaque,
            onSurfaceVariant = animatedPalette.textSecondary,
            outline = animatedPalette.border,
            outlineVariant = animatedPalette.borderSoft,
            error = animatedPalette.danger,
            onError = animatedPalette.onAccent,
        )
    }

    CompositionLocalProvider(
        LocalZenColors provides animatedPalette,
        LocalZenThemeId provides themeId,
        LocalZenIsDark provides darkTheme,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = zenTypography(animatedPalette),
            content = content,
        )
    }
}
