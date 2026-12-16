package com.zenspace.focus.service

import android.content.Context
import android.content.res.Configuration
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
import androidx.compose.ui.graphics.toArgb
import com.zenspace.focus.ui.theme.ZenThemeId
import com.zenspace.focus.ui.theme.paletteForTheme

/**
 * 定时自动专注提前 5 分钟强弹窗（纯视觉、无声）：
 * - 同时服务于固定夜间超禅（00:25 -> 00:30–06:00）与用户自定义的任意轻/超禅定时规则
 * - 利用已授予的悬浮窗权限（SYSTEM_ALERT_WINDOW），在任意前台应用上方直接弹出居中提示卡片
 * - 自动跟随当前所选外观主题与系统深浅色模式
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
        themeId: ZenThemeId = ZenThemeId.CYAN_VALLEY,
    ): Boolean {
        val appContext = context.applicationContext
        if (!Settings.canDrawOverlays(appContext)) return false

        mainHandler.post {
            dismissInternal()

            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                ?: return@post
            val density = appContext.resources.displayMetrics.density
            fun dp(value: Int): Int = (value * density).toInt()

            val isDark = (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val palette = paletteForTheme(themeId, darkTheme = isDark)

            val scrim = FrameLayout(appContext).apply {
                setBackgroundColor(palette.background.copy(alpha = if (isDark) 0.72f else 0.56f).toArgb())
                setPadding(dp(24), dp(24), dp(24), dp(24))
            }

            val cardBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(palette.surfaceSolid.toArgb())
                setStroke(dp(1), palette.accent.copy(alpha = 0.42f).toArgb())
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
                setColor(palette.accent.copy(alpha = 0.14f).toArgb())
                setStroke(dp(1), palette.accent.copy(alpha = 0.34f).toArgb())
            }

            val badge = TextView(appContext).apply {
                text = badgeText
                setTextColor(palette.accentStrong.toArgb())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                background = badgeBg
                setPadding(dp(12), dp(5), dp(12), dp(5))
            }

            val title = TextView(appContext).apply {
                text = titleText
                setTextColor(palette.textBright.toArgb())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(0, dp(14), 0, dp(8))
            }

            val body = TextView(appContext).apply {
                text = bodyText
                setTextColor(palette.textSecondary.toArgb())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                gravity = Gravity.CENTER
                setLineSpacing(dp(4).toFloat(), 1f)
                setPadding(0, 0, 0, dp(18))
            }

            val buttonBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(palette.accent.toArgb())
            }

            val confirmBtn = TextView(appContext).apply {
                text = "我知道了"
                setTextColor(palette.onAccent.toArgb())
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
