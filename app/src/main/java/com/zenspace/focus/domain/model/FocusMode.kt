package com.zenspace.focus.domain.model

enum class FocusMode(
    val displayName: String,
    val shortDescription: String,
) {
    SUPER_ZEN(
        displayName = "超禅",
        shortDescription = "设定时间内不可退出，仅允许接听来电与紧急呼叫",
    ),
    LIGHT_ZEN(
        displayName = "轻禅",
        shortDescription = "可随时退出，仅允许使用所选白名单空间内的应用",
    ),
    ;

    companion object {
        fun fromNameOrDefault(name: String?): FocusMode {
            return entries.firstOrNull { it.name == name } ?: SUPER_ZEN
        }
    }
}
