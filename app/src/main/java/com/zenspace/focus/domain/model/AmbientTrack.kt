package com.zenspace.focus.domain.model

import androidx.annotation.RawRes
import com.zenspace.focus.R

/**
 * 离线内置自然氛围声与双耳节拍音源。
 *
 * 来源与授权说明：
 * 以下全部 7 首循环音频均通过本项目程序化 DSP 合成生成（粉红/带通噪声、木柴爆裂包络、
 * 立体声 180Hz/190Hz 相位连续正弦双耳节拍 + 无缝交叉淡入淡出），
 * 以 CC0 1.0 Universal (Public Domain) 免费授权内置于 App `res/raw/` 目录中，
 * 无任何第三方版权依赖，也不需要网络权限。
 */
enum class AmbientTrack(
    val id: String,
    val displayName: String,
    val subtitle: String,
    @RawRes val rawResId: Int,
) {
    WHEATFIELD(
        id = "wheatfield",
        displayName = "麦田",
        subtitle = "轻风拂过麦浪",
        rawResId = R.raw.ambient_wheatfield,
    ),
    OCEAN(
        id = "ocean",
        displayName = "海浪",
        subtitle = "潮汐舒缓拍岸",
        rawResId = R.raw.ambient_ocean,
    ),
    SUMMER_NIGHT(
        id = "summer_night",
        displayName = "夏夜",
        subtitle = "晚风与稀疏虫鸣",
        rawResId = R.raw.ambient_summer_night,
    ),
    RAIN(
        id = "rain",
        displayName = "雨声",
        subtitle = "细雨绵密落檐",
        rawResId = R.raw.ambient_rain,
    ),
    FOREST(
        id = "forest",
        displayName = "森林",
        subtitle = "林间微风与远鸣",
        rawResId = R.raw.ambient_forest,
    ),
    FIREPLACE(
        id = "fireplace",
        displayName = "壁炉",
        subtitle = "暖火微燃与木柴轻爆",
        rawResId = R.raw.ambient_fireplace,
    ),
    ALPHA_10HZ(
        id = "alpha_10hz",
        displayName = "10Hz Alpha 波",
        subtitle = "180/190Hz 立体声双耳节拍（建议佩戴耳机）",
        rawResId = R.raw.ambient_alpha_10hz,
    ),
    ;

    companion object {
        fun fromIdOrDefault(id: String?): AmbientTrack {
            return entries.firstOrNull { it.id == id } ?: RAIN
        }
    }
}
