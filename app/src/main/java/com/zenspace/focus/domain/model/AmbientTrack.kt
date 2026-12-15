package com.zenspace.focus.domain.model

import androidx.annotation.RawRes
import com.zenspace.focus.R

/**
 * 离线内置自然氛围声与双耳节拍音源。
 *
 * 来源与授权说明（详见仓库根目录 AUDIO_CREDITS.md）：
 * - 麦田、夏夜、海浪、森林、山涧溪流、小雨、雷雨：BigSoundBank（Joseph SARDIN）真实录音，站点标注 CC0。
 * - 雨声：Wikimedia Commons 轻雨录音（作者 kvgarlic，据用户提供的信息；文件名带 cc0），详见 AUDIO_CREDITS.md。
 * - 壁炉：Freesound "Fire.wav"（PagDev），CC0。
 * - 棕噪音：本项目程序化合成。
 * - 10Hz Alpha 波：本项目程序化合成的立体声 180Hz/190Hz 相位连续双耳节拍，CC0 1.0。
 * 全部音频已统一响度并制成无缝循环，离线内置，不需要网络权限。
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
    MOUNTAIN_STREAM(
        id = "mountain_stream",
        displayName = "山涧溪流",
        subtitle = "清澈溪水潺潺流过",
        rawResId = R.raw.ambient_mountain_stream,
    ),
    LIGHT_RAIN(
        id = "light_rain",
        displayName = "小雨",
        subtitle = "雨点落在帐篷顶",
        rawResId = R.raw.ambient_light_rain,
    ),
    THUNDERSTORM(
        id = "thunderstorm",
        displayName = "雷雨",
        subtitle = "远雷与雨声交织",
        rawResId = R.raw.ambient_thunderstorm,
    ),
    BROWN_NOISE(
        id = "brown_noise",
        displayName = "棕噪音",
        subtitle = "低沉柔和的合成噪声",
        rawResId = R.raw.ambient_brown_noise,
    ),
    ;

    companion object {
        fun fromIdOrDefault(id: String?): AmbientTrack {
            return entries.firstOrNull { it.id == id } ?: RAIN
        }
    }
}
