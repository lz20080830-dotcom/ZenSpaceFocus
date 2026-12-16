package com.zenspace.focus.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.zenspace.focus.R

enum class ZenThemeId(
    val id: String,
    val displayName: String,
    val sceneTitle: String,
    val subtitle: String,
    @DrawableRes val backgroundResId: Int,
) {
    CYAN_VALLEY(
        id = "cyan_valley",
        displayName = "青黛",
        sceneTitle = "雾间山谷",
        subtitle = "默认青黛山色",
        backgroundResId = R.drawable.zen_valley_dawn,
    ),
    TWILIGHT_PURPLE(
        id = "twilight_purple",
        displayName = "暮山紫",
        sceneTitle = "暮色云峦",
        subtitle = "烟紫暮霭",
        backgroundResId = R.drawable.zen_twilight_purple,
    ),
    PINE_MOSS(
        id = "pine_moss",
        displayName = "松烟绿",
        sceneTitle = "松林晨岚",
        subtitle = "深林青苔",
        backgroundResId = R.drawable.zen_pine_moss,
    ),
    MIST_BLUE(
        id = "mist_blue",
        displayName = "晨雾蓝",
        sceneTitle = "沧海晓雾",
        subtitle = "静谧冰川蓝",
        backgroundResId = R.drawable.zen_mist_blue,
    ),
    AMBER_DUSK(
        id = "amber_dusk",
        displayName = "琥珀橙",
        sceneTitle = "落日秋岚",
        subtitle = "暖木暮光",
        backgroundResId = R.drawable.zen_amber_dusk,
    ),
    INK_NIGHT(
        id = "ink_night",
        displayName = "墨夜黑",
        sceneTitle = "寒潭墨山",
        subtitle = "极简水墨",
        backgroundResId = R.drawable.zen_ink_night,
    ),
    ;

    companion object {
        fun fromIdOrDefault(id: String?): ZenThemeId {
            return entries.firstOrNull { it.id == id } ?: CYAN_VALLEY
        }
    }
}

@Immutable
data class ZenColorPalette(
    val background: Color,
    val surface: Color,
    val surfaceSolid: Color,
    val surfaceElevated: Color,
    val surfaceOpaque: Color,
    val surfaceVariantOpaque: Color,
    val textPrimary: Color,
    val textBright: Color,
    val textSecondary: Color,
    val textFaint: Color,
    val border: Color,
    val borderSoft: Color,
    val accent: Color,
    val accentStrong: Color,
    val onAccent: Color,
    val amber: Color,
    val danger: Color,
)

fun paletteForTheme(
    themeId: ZenThemeId,
    darkTheme: Boolean = true,
): ZenColorPalette = if (darkTheme) {
    darkPaletteForTheme(themeId)
} else {
    lightPaletteForTheme(themeId)
}

private fun darkPaletteForTheme(themeId: ZenThemeId): ZenColorPalette = when (themeId) {
    ZenThemeId.CYAN_VALLEY -> ZenColorPalette(
        background = Color(0xFF071718),
        surface = Color(0xB80E292A),
        surfaceSolid = Color(0xEB113232),
        surfaceElevated = Color(0x8C071718),
        surfaceOpaque = Color(0xFF0E292A),
        surfaceVariantOpaque = Color(0xFF113232),
        textPrimary = Color(0xFFDCEFE7),
        textBright = Color(0xFFECFFF6),
        textSecondary = Color(0xFF8FB3AB),
        textFaint = Color(0xFF5F837D),
        border = Color(0x28A3D6C5),
        borderSoft = Color(0x18A3D6C5),
        accent = Color(0xFF73C9AD),
        accentStrong = Color(0xFFC8FBE4),
        onAccent = Color(0xFF06231F),
        amber = Color(0xFFE8C98A),
        danger = Color(0xFFE08B8B),
    )

    ZenThemeId.TWILIGHT_PURPLE -> ZenColorPalette(
        background = Color(0xFF140D22),
        surface = Color(0xBD24193B),
        surfaceSolid = Color(0xEE2B1E47),
        surfaceElevated = Color(0x94140D22),
        surfaceOpaque = Color(0xFF24193B),
        surfaceVariantOpaque = Color(0xFF2B1E47),
        textPrimary = Color(0xFFEEE6FA),
        textBright = Color(0xFFF8F2FF),
        textSecondary = Color(0xFFB39FD4),
        textFaint = Color(0xFF7D699E),
        border = Color(0x30CAAFF5),
        borderSoft = Color(0x1CCAAFF5),
        accent = Color(0xFFBB92F5),
        accentStrong = Color(0xFFEAD9FF),
        onAccent = Color(0xFF1F1038),
        amber = Color(0xFFEAC88F),
        danger = Color(0xFFE58C9A),
    )

    ZenThemeId.PINE_MOSS -> ZenColorPalette(
        background = Color(0xFF0A190D),
        surface = Color(0xBD162E1B),
        surfaceSolid = Color(0xEE1B3821),
        surfaceElevated = Color(0x940A190D),
        surfaceOpaque = Color(0xFF162E1B),
        surfaceVariantOpaque = Color(0xFF1B3821),
        textPrimary = Color(0xFFE2F2E2),
        textBright = Color(0xFFF2FFF2),
        textSecondary = Color(0xFF96BA98),
        textFaint = Color(0xFF638566),
        border = Color(0x2CA3DCAA),
        borderSoft = Color(0x1AA3DCAA),
        accent = Color(0xFF7FD184),
        accentStrong = Color(0xFFD4FAD6),
        onAccent = Color(0xFF0B240E),
        amber = Color(0xFFE5C887),
        danger = Color(0xFFE08B8B),
    )

    ZenThemeId.MIST_BLUE -> ZenColorPalette(
        background = Color(0xFF081424),
        surface = Color(0xBD122742),
        surfaceSolid = Color(0xEE163052),
        surfaceElevated = Color(0x94081424),
        surfaceOpaque = Color(0xFF122742),
        surfaceVariantOpaque = Color(0xFF163052),
        textPrimary = Color(0xFFE1EFFC),
        textBright = Color(0xFFF2F9FF),
        textSecondary = Color(0xFF90B2D4),
        textFaint = Color(0xFF5D7FA1),
        border = Color(0x3094C5F5),
        borderSoft = Color(0x1C94C5F5),
        accent = Color(0xFF6FB2F2),
        accentStrong = Color(0xFFCDE7FF),
        onAccent = Color(0xFF071E36),
        amber = Color(0xFFEAC98A),
        danger = Color(0xFFE28C94),
    )

    ZenThemeId.AMBER_DUSK -> ZenColorPalette(
        background = Color(0xFF1C1108),
        surface = Color(0xBD332011),
        surfaceSolid = Color(0xEE3D2715),
        surfaceElevated = Color(0x941C1108),
        surfaceOpaque = Color(0xFF332011),
        surfaceVariantOpaque = Color(0xFF3D2715),
        textPrimary = Color(0xFFF7EADF),
        textBright = Color(0xFFFFF6EE),
        textSecondary = Color(0xFFC7A88C),
        textFaint = Color(0xFF8F745C),
        border = Color(0x30F0BD8B),
        borderSoft = Color(0x1CF0BD8B),
        accent = Color(0xFFEB9F57),
        accentStrong = Color(0xFFFFE0BE),
        onAccent = Color(0xFF2E1604),
        amber = Color(0xFFF4CE86),
        danger = Color(0xFFE38882),
    )

    ZenThemeId.INK_NIGHT -> ZenColorPalette(
        background = Color(0xFF0A0B0D),
        surface = Color(0xBD181A1F),
        surfaceSolid = Color(0xEE202329),
        surfaceElevated = Color(0x940A0B0D),
        surfaceOpaque = Color(0xFF181A1F),
        surfaceVariantOpaque = Color(0xFF202329),
        textPrimary = Color(0xFFE8EBF0),
        textBright = Color(0xFFF9FBFF),
        textSecondary = Color(0xFF9DA4B0),
        textFaint = Color(0xFF6A717D),
        border = Color(0x2AC8CFD9),
        borderSoft = Color(0x18C8CFD9),
        accent = Color(0xFFB5BFC9),
        accentStrong = Color(0xFFECF1F7),
        onAccent = Color(0xFF101216),
        amber = Color(0xFFE3C68F),
        danger = Color(0xFFDE8A8A),
    )
}

private fun lightPaletteForTheme(themeId: ZenThemeId): ZenColorPalette = when (themeId) {
    ZenThemeId.CYAN_VALLEY -> ZenColorPalette(
        background = Color(0xFFE8F3EF),
        surface = Color(0xE8F7FCFA),
        surfaceSolid = Color(0xFFF7FCFA),
        surfaceElevated = Color(0xE6D6EAE3),
        surfaceOpaque = Color(0xFFF7FCFA),
        surfaceVariantOpaque = Color(0xFFDCEEE7),
        textPrimary = Color(0xFF102A26),
        textBright = Color(0xFF061B18),
        textSecondary = Color(0xFF42635D),
        textFaint = Color(0xFF62817B),
        border = Color(0x33165248),
        borderSoft = Color(0x1E165248),
        accent = Color(0xFF1A7C69),
        accentStrong = Color(0xFF0E5749),
        onAccent = Color(0xFFFFFFFF),
        amber = Color(0xFFA06410),
        danger = Color(0xFFC43D43),
    )

    ZenThemeId.TWILIGHT_PURPLE -> ZenColorPalette(
        background = Color(0xFFEEE5FA),
        surface = Color(0xE8FBF7FF),
        surfaceSolid = Color(0xFFFBF7FF),
        surfaceElevated = Color(0xE6DFD0F5),
        surfaceOpaque = Color(0xFFFBF7FF),
        surfaceVariantOpaque = Color(0xFFE5D8F7),
        textPrimary = Color(0xFF221436),
        textBright = Color(0xFF140924),
        textSecondary = Color(0xFF5D487A),
        textFaint = Color(0xFF7C6899),
        border = Color(0x364E298A),
        borderSoft = Color(0x204E298A),
        accent = Color(0xFF6F42C1),
        accentStrong = Color(0xFF4B2394),
        onAccent = Color(0xFFFFFFFF),
        amber = Color(0xFFA36614),
        danger = Color(0xFFC23C52),
    )

    ZenThemeId.PINE_MOSS -> ZenColorPalette(
        background = Color(0xFFE7F2E4),
        surface = Color(0xE8F8FCF7),
        surfaceSolid = Color(0xFFF8FCF7),
        surfaceElevated = Color(0xE6D3E7CE),
        surfaceOpaque = Color(0xFFF8FCF7),
        surfaceVariantOpaque = Color(0xFFDAEBD5),
        textPrimary = Color(0xFF142B17),
        textBright = Color(0xFF091C0B),
        textSecondary = Color(0xFF46694A),
        textFaint = Color(0xFF67876B),
        border = Color(0x331F5926),
        borderSoft = Color(0x1E1F5926),
        accent = Color(0xFF2C7F39),
        accentStrong = Color(0xFF195C24),
        onAccent = Color(0xFFFFFFFF),
        amber = Color(0xFF9C6310),
        danger = Color(0xFFC43D43),
    )

    ZenThemeId.MIST_BLUE -> ZenColorPalette(
        background = Color(0xFFE4EFFC),
        surface = Color(0xE8F6FAFF),
        surfaceSolid = Color(0xFFF6FAFF),
        surfaceElevated = Color(0xE6CEE0F7),
        surfaceOpaque = Color(0xFFF6FAFF),
        surfaceVariantOpaque = Color(0xFFD6E6FA),
        textPrimary = Color(0xFF10243B),
        textBright = Color(0xFF061629),
        textSecondary = Color(0xFF436182),
        textFaint = Color(0xFF63809E),
        border = Color(0x36184B85),
        borderSoft = Color(0x20184B85),
        accent = Color(0xFF1E6BC7),
        accentStrong = Color(0xFF104991),
        onAccent = Color(0xFFFFFFFF),
        amber = Color(0xFFA06410),
        danger = Color(0xFFC23D4B),
    )

    ZenThemeId.AMBER_DUSK -> ZenColorPalette(
        background = Color(0xFFFBEFE2),
        surface = Color(0xE8FFFBF6),
        surfaceSolid = Color(0xFFFFFBF6),
        surfaceElevated = Color(0xE6F2DBC3),
        surfaceOpaque = Color(0xFFFFFBF6),
        surfaceVariantOpaque = Color(0xFFF6E2CD),
        textPrimary = Color(0xFF331E0E),
        textBright = Color(0xFF1F1005),
        textSecondary = Color(0xFF75553C),
        textFaint = Color(0xFF94745B),
        border = Color(0x38804614),
        borderSoft = Color(0x22804614),
        accent = Color(0xFFC86114),
        accentStrong = Color(0xFF944106),
        onAccent = Color(0xFFFFFFFF),
        amber = Color(0xFF9A5C0C),
        danger = Color(0xFFC23C38),
    )

    ZenThemeId.INK_NIGHT -> ZenColorPalette(
        background = Color(0xFFE9ECF0),
        surface = Color(0xE8FAFBFD),
        surfaceSolid = Color(0xFFFAFBFD),
        surfaceElevated = Color(0xE6D7DCE3),
        surfaceOpaque = Color(0xFFFAFBFD),
        surfaceVariantOpaque = Color(0xFFDFE3E9),
        textPrimary = Color(0xFF161A20),
        textBright = Color(0xFF080A0E),
        textSecondary = Color(0xFF505864),
        textFaint = Color(0xFF707885),
        border = Color(0x331E242E),
        borderSoft = Color(0x1E1E242E),
        accent = Color(0xFF333C4A),
        accentStrong = Color(0xFF181D26),
        onAccent = Color(0xFFFFFFFF),
        amber = Color(0xFF9E6212),
        danger = Color(0xFFC23D3D),
    )
}
