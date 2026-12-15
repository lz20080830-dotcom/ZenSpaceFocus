package com.zenspace.focus.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 定时自动专注提前 5 分钟强弹窗（纯视觉、无声）：
 * - 同时服务于固定夜间超禅（00:25 -> 00:30–06:00）与用户自定义的任意轻/超禅定时规则
 * - 利用已授予的悬浮窗权限（SYSTEM_ALERT_WINDOW），在任意前台应用上方直接弹出居中深青卡片
 * - 完全静音（不播放提示音、不震动、不抢占音频焦点）
 * - 点击「我知道了」或到达开始时间时自动关闭
 */
object NightReminderOverlayManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootView: View? = null
    private var windowManagerRef: WindowManager? = null

    private val autoDismissRunnable = Runnable { dismiss() }

    fun show(
        context: Context,
        badgeText: String = "00:25 · 夜间自动超禅提醒",
        titleText: String = "5 分钟后将自动进入超禅",
        bodyText: String = "00:30 将自动开启超禅并锁定至 06:00，期间不可退出或修改。\n请提前保存进度、收尾手头事务。",
    ): Boolean {
        val appContext = context.applicationContext
        if (!Settings.canDrawOverlays(appContext)) return false

        mainHandler.post {
            dismissInternal()

            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                ?: return@post
            val density = appContext.resources.displayMetrics.density
            fun dp(value: Int): Int = (value * density).toInt()

            val scrim = FrameLayout(appContext).apply {
                setBackgroundColor(Color.parseColor("#B3040E0F"))
                setPadding(dp(24), dp(24), dp(24), dp(24))
            }

            val cardBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#F20E292A"))
                setStroke(dp(1), Color.parseColor("#6673C9AD"))
            }

            val card = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                background = cardBg
                setPadding(dp(22), dp(22), dp(22), dp(20))
                gravity = Gravity.CENTER_HORIZONTAL
            }

            val badgeBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#2473C9AD"))
                setStroke(dp(1), Color.parseColor("#5573C9AD"))
            }

            val badge = TextView(appContext).apply {
                text = badgeText
                setTextColor(Color.parseColor("#C8FBE4"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                background = badgeBg
                setPadding(dp(12), dp(5), dp(12), dp(5))
            }

            val title = TextView(appContext).apply {
                text = titleText
                setTextColor(Color.parseColor("#ECFFF6"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(0, dp(14), 0, dp(8))
            }

            val body = TextView(appContext).apply {
                text = bodyText
                setTextColor(Color.parseColor("#A5C7BF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                gravity = Gravity.CENTER
                setLineSpacing(dp(4).toFloat(), 1f)
                setPadding(0, 0, 0, dp(18))
            }

            val buttonBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#73C9AD"))
            }

            val confirmBtn = TextView(appContext).apply {
                text = "我知道了"
                setTextColor(Color.parseColor("#06231F"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = buttonBg
                setPadding(dp(28), dp(12), dp(28), dp(12))
                setOnClickListener { dismiss() }
            }

            card.addView(
                badge,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
            card.addView(
                title,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
            card.addView(
                body,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
            card.addView(
                confirmBtn,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )

            scrim.addView(
                card,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ),
            )

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.CENTER
            }

            runCatching {
                wm.addView(scrim, params)
                rootView = scrim
                windowManagerRef = wm
                // 5 分钟后自动清理，防止残留
                mainHandler.removeCallbacks(autoDismissRunnable)
                mainHandler.postDelayed(autoDismissRunnable, 5 * 60_000L)
            }
        }
        return true
    }

    fun dismiss() {
        mainHandler.post { dismissInternal() }
    }

    private fun dismissInternal() {
        mainHandler.removeCallbacks(autoDismissRunnable)
        val view = rootView
        val wm = windowManagerRef
        if (view != null && wm != null) {
            runCatching { wm.removeViewImmediate(view) }
        }
        rootView = null
        windowManagerRef = null
    }
}
