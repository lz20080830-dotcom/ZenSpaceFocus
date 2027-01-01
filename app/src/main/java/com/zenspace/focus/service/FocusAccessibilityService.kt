package com.zenspace.focus.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.zenspace.focus.MainActivity
import com.zenspace.focus.ZenFocusApp
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.util.DeviceAdminHelper
import com.zenspace.focus.util.SystemPackages
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 专注守护无障碍服务：
 * - 维护真实 Binder 连接态 `isServiceBound` 与响应式流 `serviceBoundFlow`，
 *   彻底解决 vivo / Android 16 上系统设置仍显示「已开启」但服务已被回收的假阳性问题
 * - 监听窗口切换事件，在超禅/轻禅期间拦截非允许应用并立即拉回专注界面
 * - 超禅期间若 3 秒内连续触发 2 次以上违规切出，直接调用 DeviceAdmin 强制息屏锁屏
 * - 严格保护系统桌面（如 vivo com.bbk.launcher2）与系统组件，绝不误杀系统进程
 */
class FocusAccessibilityService : AccessibilityService() {

    private val exceptionHandler = CoroutineExceptionHandler { _, t ->
        Log.w(TAG, "Unhandled coroutine error in FocusAccessibilityService", t)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private var lastRedirectElapsedMs: Long = 0L
    private var lastEscapeElapsedMs: Long = 0L
    private var consecutiveEscapeCount: Int = 0
    private var cachedDefaultImePkg: String? = null
    private var lastImeQueryElapsedMs: Long = 0L

    private fun getDefaultImePackageCached(): String? {
        val now = SystemClock.elapsedRealtime()
        if (now - lastImeQueryElapsedMs >= 2_000L) {
            cachedDefaultImePkg = SystemPackages.getDefaultImePackage(this)
            lastImeQueryElapsedMs = now
        }
        return cachedDefaultImePkg
    }

    override fun onServiceConnected() {
        try {
            super.onServiceConnected()
            setBoundState(true)
            Log.i(TAG, "onServiceConnected: FocusAccessibilityService bound")
        } catch (t: Throwable) {
            Log.e(TAG, "Error in onServiceConnected", t)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
            val pkg = event.packageName?.toString() ?: return
            val cls = event.className?.toString()

            val state = FocusRuntimeState.state.value
            if (!state.isActive) {
                consecutiveEscapeCount = 0
                return
            }
            if (System.currentTimeMillis() >= state.endTimestampMs) return

            val defaultImePkg = getDefaultImePackageCached()
            val eventWindowId = event.windowId
            val isImeWindowType = runCatching {
                windows?.any { it.id == eventWindowId && it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
            }.getOrDefault(false)

            when (state.mode) {
                FocusMode.SUPER_ZEN -> {
                    if (SystemPackages.isAllowedInSuperZen(
                            context = this,
                            packageName = pkg,
                            ownPackageName = packageName,
                            className = cls,
                            isInputMethodWindowType = isImeWindowType,
                            defaultImePackage = defaultImePkg,
                        )
                    ) {
                        if (pkg == packageName) consecutiveEscapeCount = 0
                        return
                    }

                    if (pkg == "com.android.systemui" && state.shizukuLockActive) {
                        scope.launch {
                            (application as? ZenFocusApp)?.shizukuController?.collapseStatusBar()
                        }
                    } else if (state.shizukuLockActive && isSafeToForceStopUserApp(pkg, defaultImePkg)) {
                        scope.launch {
                            (application as? ZenFocusApp)?.shizukuController?.forceStopPackage(pkg)
                        }
                    }

                    val now = SystemClock.elapsedRealtime()
                    if (now - lastEscapeElapsedMs <= 3000L) {
                        consecutiveEscapeCount++
                    } else {
                        consecutiveEscapeCount = 1
                    }
                    lastEscapeElapsedMs = now

                    bringFocusToFrontThrottled()

                    if (consecutiveEscapeCount >= 2 && DeviceAdminHelper.isAdminActive(this)) {
                        consecutiveEscapeCount = 0
                        DeviceAdminHelper.lockScreenNow(this)
                    }
                }
                FocusMode.LIGHT_ZEN -> {
                    if (SystemPackages.isAllowedInLightZen(
                            packageName = pkg,
                            ownPackageName = packageName,
                            userWhitelist = state.allowedPackages,
                            defaultImePackage = defaultImePkg,
                            context = this,
                        )
                    ) {
                        return
                    }
                    bringFocusToFrontThrottled()
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error in onAccessibilityEvent", t)
        }
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        return try {
            val state = FocusRuntimeState.state.value
            if (!state.isActive || state.mode != FocusMode.SUPER_ZEN) {
                return super.onKeyEvent(event)
            }
            if (System.currentTimeMillis() >= state.endTimestampMs) {
                return super.onKeyEvent(event)
            }
            val keyCode = event?.keyCode ?: return super.onKeyEvent(event)
            // 超禅期间若正在应用内浏览资料匣（PDF/EPUB/TXT/视频）或速记抽屉，放行返回键交由应用内 BackHandler 关闭阅读器
            if (keyCode == KeyEvent.KEYCODE_BACK && FocusRuntimeState.isVaultViewerOpen.value) {
                return super.onKeyEvent(event)
            }
            when (keyCode) {
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_HOME,
                KeyEvent.KEYCODE_APP_SWITCH,
                KeyEvent.KEYCODE_MENU,
                -> {
                    if (event.action == KeyEvent.ACTION_UP) {
                        bringFocusToFrontThrottled()
                    }
                    true
                }
                else -> super.onKeyEvent(event)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error in onKeyEvent", t)
            super.onKeyEvent(event)
        }
    }

    private fun isSafeToForceStopUserApp(pkg: String, defaultImePkg: String?): Boolean {
        if (defaultImePkg != null && pkg == defaultImePkg) {
            return false
        }
        val lower = pkg.lowercase()
        if (lower.contains("launcher") ||
            lower.contains("systemui") ||
            lower.contains("inputmethod") ||
            lower.contains("shizuku") ||
            pkg == "com.android.settings"
        ) {
            return false
        }
        return runCatching {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0
        }.getOrDefault(false)
    }

    private fun bringFocusToFrontThrottled() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastRedirectElapsedMs < 250L) return
        lastRedirectElapsedMs = now

        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        runCatching { startActivity(intent) }
    }

    override fun onInterrupt() {
        // Service remains bound; keep flag true unless unbound/destroyed.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i(TAG, "onUnbind: FocusAccessibilityService unbound")
        setBoundState(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        Log.i(TAG, "onDestroy: FocusAccessibilityService destroyed")
        setBoundState(false)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusAccessibility"
        val isServiceBound = AtomicBoolean(false)
        private val _serviceBoundFlow = MutableStateFlow(false)
        val serviceBoundFlow: StateFlow<Boolean> = _serviceBoundFlow.asStateFlow()

        private fun setBoundState(bound: Boolean) {
            isServiceBound.set(bound)
            _serviceBoundFlow.value = bound
        }
    }
}
