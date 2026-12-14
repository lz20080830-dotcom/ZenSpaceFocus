package com.zenspace.focus.util

/**
 * 始终放行的系统核心包名：
 * - 来电界面、电话拨号、紧急呼叫（包含 AOSP 与 vivo OriginOS / Funtouch OS 常见包名）
 * - 系统权限弹窗与安全组件（仅在轻禅或必要授权时允许）
 */
object SystemPackages {
    val CALL_AND_EMERGENCY_PACKAGES: Set<String> = setOf(
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.incallui",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.emergency",
        // vivo OriginOS / Funtouch OS 通话与紧急拨号相关包名
        "com.vivo.dialer",
        "com.android.contacts",
        "com.vivo.sos",
        "com.vivo.emergency",
    )

    val LIGHT_ZEN_SYSTEM_ESSENTIALS: Set<String> = CALL_AND_EMERGENCY_PACKAGES + setOf(
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.vivo.permissionmanager",
        "com.android.settings",
        "com.android.systemui",
        "com.android.inputmethod.latin",
        "com.sohu.inputmethod.sogou.vivo",
        "com.baidu.input_vivo",
        "com.iflytek.inputmethod",
    )

    fun isCallOrEmergency(packageName: String): Boolean {
        if (packageName in CALL_AND_EMERGENCY_PACKAGES) return true
        val lower = packageName.lowercase()
        return lower.contains("incallui") ||
            lower.contains("dialer") ||
            lower.contains("telecom") ||
            lower.contains("emergency")
    }

    fun isAllowedInLightZen(
        packageName: String,
        ownPackageName: String,
        userWhitelist: Set<String>,
    ): Boolean {
        if (packageName == ownPackageName) return true
        if (packageName in userWhitelist) return true
        if (packageName in LIGHT_ZEN_SYSTEM_ESSENTIALS) return true
        if (isCallOrEmergency(packageName)) return true
        return false
    }

    fun isAllowedInSuperZen(
        packageName: String,
        ownPackageName: String,
        className: String?,
    ): Boolean {
        if (packageName == ownPackageName) return true
        if (isCallOrEmergency(packageName)) return true
        // 放行锁屏/熄屏状态下的 Keyguard，避免锁屏界面无限抢焦点
        if (packageName == "com.android.systemui" && className != null) {
            val lowerClass = className.lowercase()
            if (lowerClass.contains("keyguard") || lowerClass.contains("lockscreen")) {
                return true
            }
        }
        return false
    }
}
