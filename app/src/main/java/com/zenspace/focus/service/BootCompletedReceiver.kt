package com.zenspace.focus.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.zenspace.focus.ZenFocusApp
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 手机重启解锁或应用更新后自动检查：
 * - 未结束的专注会话：未到期则重启前台服务继续限制，已到期则执行安全解锁
 * - 固定夜间自动超禅（00:30–06:00）：若已开启则重新注册每日闹钟
 * - 自定义定时专注（轻禅 / 超禅）：重新注册所有已启用规则的闹钟
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val pendingResult = goAsync()
        val exceptionHandler = CoroutineExceptionHandler { _, t ->
            Log.e(TAG, "Unhandled error in BootCompletedReceiver", t)
        }
        CoroutineScope(Dispatchers.IO + exceptionHandler).launch {
            try {
                val app = context.applicationContext as? ZenFocusApp ?: return@launch
                if (app.repository.prefs.isNightAutoZenEnabledOnce()) {
                    NightAutoZenScheduler.scheduleAll(app)
                }
                CustomScheduleManager.rescheduleAll(app, app.repository.getSchedulesOnce())

                val snapshot = app.repository.prefs.getActiveSessionOnce()
                if (snapshot != null) {
                    if (snapshot.isExpired()) {
                        app.recoveryManager.recoverExpiredOrOrphanedLocks()
                    } else {
                        FocusForegroundService.restoreFocus(context.applicationContext)
                    }
                } else {
                    app.recoveryManager.recoverExpiredOrOrphanedLocks()
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Error handling $action", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }
}
