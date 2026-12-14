package com.zenspace.focus.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * Shizuku 不可用时的超禅降级辅助覆盖层：
 * 利用 SYSTEM_ALERT_WINDOW 在屏幕顶部状态栏区域放置透明触摸拦截条，
 * 降低下滑通知栏的概率（系统权限限制下作为尽最大努力的降级保护）。
 */
class SuperZenOverlayManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var shieldView: View? = null

    fun showStatusBarShield(): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        mainHandler.post {
            if (shieldView != null) return@post
            val statusBarHeight = getStatusBarHeightPx()
            val view = View(context).apply {
                setBackgroundColor(Color.TRANSPARENT)
                setOnTouchListener { _, _ -> true }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                statusBarHeight.coerceAtLeast(80),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0
                y = 0
            }
            runCatching {
                windowManager.addView(view, params)
                shieldView = view
            }
        }
        return true
    }

    fun hideStatusBarShield() {
        mainHandler.post {
            shieldView?.let { view ->
                runCatching { windowManager.removeViewImmediate(view) }
            }
            shieldView = null
        }
    }

    private fun getStatusBarHeightPx(): Int {
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else 96
    }
}
