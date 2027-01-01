package com.zenspace.focus.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.telecom.TelecomManager

/**
 * 始终放行的系统核心包名与输入法防越狱判定：
 * - 来电界面、电话拨号、紧急呼叫（包含 AOSP 与 vivo OriginOS / Funtouch OS 常见包名）
 * - 动态读取系统当前默认输入法（Settings.Secure.DEFAULT_INPUT_METHOD），结合窗口类型与 Activity 校验区分键盘面板与独立设置/商店/浏览器页面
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

    private val IME_KEYBOARD_NON_ACTIVITY_HINTS = listOf(
        "android.inputmethodservice.",
        "softinputwindow",
        "popupwindow",
        "popupdecorview",
        "android.widget.",
        "android.app.dialog",
        "keyboardview",
        "candidate",
        "emojipanel",
        "symbolpanel",
        "voicepanel",
    )

    private val IME_SAFE_OVERLAY_ACTIVITY_HINTS = listOf(
        "voice",
        "speech",
        "handwrit",
        "dictat",
        "float",
        "candidate",
        "keyboard",
        "inputpanel",
    )

    private val IME_ESCAPE_ACTIVITY_HINTS = listOf(
        "settings",
        "preference",
        "config",
        "skin",
        "theme",
        "store",
        "shop",
        "mall",
        "browser",
        "webview",
        "search",
        "aisearch",
        "account",
        "login",
        "about",
        "help",
        "feedback",
        "update",
        "clipboard",
        "cloud",
    )

    fun getDefaultImePackage(context: Context): String? {
        val imeId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return ComponentName.unflattenFromString(imeId)?.packageName
            ?: imeId.substringBefore('/').takeIf { it.isNotBlank() }
    }

    fun isCallOrEmergency(packageName: String, context: Context? = null): Boolean {
        if (packageName in CALL_AND_EMERGENCY_PACKAGES) return true
        if (context == null) return false
        val defaultDialer = runCatching {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            tm?.defaultDialerPackage
        }.getOrNull()
        if (!defaultDialer.isNullOrBlank() && packageName == defaultDialer) return true

        val lower = packageName.lowercase()
        val looksLikeCallOrEmergency = lower.contains("incallui") ||
            lower.contains("dialer") ||
            lower.contains("telecom") ||
            lower.contains("emergency")
        if (!looksLikeCallOrEmergency) return false

        // 仅允许系统预装通话/紧急组件命中关键词，防止第三方应用通过包名伪装绕过超禅锁定
        return runCatching {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            (appInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
        }.getOrDefault(false)
    }

    fun isAllowedInLightZen(
        packageName: String,
        ownPackageName: String,
        userWhitelist: Set<String>,
        defaultImePackage: String? = null,
        context: Context? = null,
    ): Boolean {
        if (packageName == ownPackageName) return true
        if (packageName in userWhitelist) return true
        if (defaultImePackage != null && packageName == defaultImePackage) return true
        if (packageName in LIGHT_ZEN_SYSTEM_ESSENTIALS) return true
        if (isCallOrEmergency(packageName, context)) return true
        return false
    }

    /**
     * 判断超禅期间是否放行当前窗口：
     * - 本应用、来电与紧急呼叫、锁屏 Keyguard 放行
     * - 当前默认输入法的键盘弹窗与内部面板（候选/符号/表情/语音面板）放行
     * - 输入法自身的独立 Activity（设置页、皮肤商店、AI 搜索、内置浏览器等）判定为逃逸并拦截
     */
    fun isAllowedInSuperZen(
        context: Context,
        packageName: String,
        ownPackageName: String,
        className: String?,
        isInputMethodWindowType: Boolean = false,
        defaultImePackage: String? = getDefaultImePackage(context),
    ): Boolean {
        if (packageName == ownPackageName) return true
        if (isCallOrEmergency(packageName, context)) return true

        // 放行锁屏/熄屏状态下的 Keyguard，避免锁屏界面无限抢焦点
        if (packageName == "com.android.systemui" && className != null) {
            val lowerClass = className.lowercase()
            if (lowerClass.contains("keyguard") || lowerClass.contains("lockscreen")) {
                return true
            }
        }

        // 结合默认输入法包名 + 窗口类型 + Activity 校验综合判断
        if (defaultImePackage != null && packageName == defaultImePackage) {
            return isImeKeyboardOrPanelWindow(
                context = context,
                imePackage = packageName,
                className = className,
                isInputMethodWindowType = isInputMethodWindowType,
            )
        }

        // 若系统未能解析出默认输入法包名，但窗口类型明确是 TYPE_INPUT_METHOD，则兜底放行
        if (defaultImePackage == null && isInputMethodWindowType) {
            return true
        }

        return false
    }

    private fun isImeKeyboardOrPanelWindow(
        context: Context,
        imePackage: String,
        className: String?,
        isInputMethodWindowType: Boolean,
    ): Boolean {
        if (isInputMethodWindowType) {
            return true
        }
        if (className.isNullOrBlank()) {
            return true
        }
        val lowerClass = className.lowercase()
        if (IME_KEYBOARD_NON_ACTIVITY_HINTS.any { lowerClass.contains(it) }) {
            return true
        }

        // 如果系统能将该类名解析为输入法应用内的独立 Activity：
        // - 若明显属于设置/商店/浏览器/搜索等逃逸页，严格拦截
        // - 若属于语音输入/手写板/悬浮候选等纯输入辅助透明 Activity 且不含逃逸关键词，予以放行防误杀
        val hasEscapeHint = IME_ESCAPE_ACTIVITY_HINTS.any { lowerClass.contains(it) }
        if (hasEscapeHint && lowerClass.endsWith("activity")) {
            return false
        }

        val isDeclaredActivity = runCatching {
            context.packageManager.getActivityInfo(
                ComponentName(imePackage, className),
                PackageManager.MATCH_DISABLED_COMPONENTS,
            )
            true
        }.getOrDefault(false)

        if (isDeclaredActivity) {
            if (!hasEscapeHint && IME_SAFE_OVERLAY_ACTIVITY_HINTS.any { lowerClass.contains(it) }) {
                return true
            }
            return false
        }

        return true
    }
}
