package com.zenspace.focus.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import com.zenspace.focus.MainActivity
import com.zenspace.focus.R
import com.zenspace.focus.ZenFocusApp
import com.zenspace.focus.domain.model.FocusMode
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 接收每日固定 00:25 提前提醒（无声强弹窗 + 无声高优通知）与 00:30–06:00 自动超禅触发广播。
 */
class NightAutoZenReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()
        val exceptionHandler = CoroutineExceptionHandler { _, t ->
            Log.e(TAG, "Unhandled error in NightAutoZenReceiver", t)
        }
        CoroutineScope(Dispatchers.IO + exceptionHandler).launch {
            try {
                val app = context.applicationContext as? ZenFocusApp ?: return@launch
                val prefs = app.repository.prefs.userPrefsFlow.first()
                if (!prefs.nightAutoZenEnabled) {
                    NightAutoZenScheduler.cancelAll(app)
                    return@launch
                }

                when (action) {
                    NightAutoZenScheduler.ACTION_NIGHT_REMINDER -> {
                        val plannedStartMs = intent.getLongExtra(NightAutoZenScheduler.EXTRA_PLANNED_START_MS, -1L)
                        val isStale = plannedStartMs > 0L && System.currentTimeMillis() >= plannedStartMs
                        if (!isStale) {
                            NightReminderOverlayManager.show(
                                context = app,
                                badgeText = "00:25 · 夜间自动超禅提醒",
                                titleText = "5 分钟后将自动进入超禅",
                                bodyText = "00:30 将自动开启超禅并锁定至 06:00，期间不可退出或修改。\n请提前保存进度、收尾手头事务。",
                                themeId = prefs.themeId,
                            )
                            postSilentPreFocusReminderNotification(app)
                        } else {
                            Log.i(TAG, "Skipped stale night reminder broadcast")
                        }
                        NightAutoZenScheduler.scheduleNextReminder(app)
                    }
                    NightAutoZenScheduler.ACTION_NIGHT_START -> {
                        NightReminderOverlayManager.dismiss()
                        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        nm?.cancel(REMINDER_NOTIFICATION_ID)

                        val plannedEndMs = intent.getLongExtra(NightAutoZenScheduler.EXTRA_PLANNED_END_MS, -1L)
                        val targetEndMs = NightAutoZenScheduler.resolveActiveNightEndMs(
                            now = ZonedDateTime.now(ZoneId.systemDefault()),
                            plannedEndMs = plannedEndMs,
                        )
                        if (targetEndMs == null) {
                            Log.i(TAG, "Discarded expired night auto-zen broadcast")
                            NightAutoZenScheduler.scheduleNextStart(app)
                            return@launch
                        }
                        val currentSnapshot = app.repository.prefs.getActiveSessionOnce()
                        val alreadyInLongerSuperZen = currentSnapshot != null &&
                            !currentSnapshot.isExpired() &&
                            currentSnapshot.mode == FocusMode.SUPER_ZEN &&
                            currentSnapshot.endTimestampMs >= targetEndMs

                        if (!alreadyInLongerSuperZen) {
                            FocusForegroundService.startFocusUntil(
                                context = app,
                                mode = FocusMode.SUPER_ZEN,
                                endTimestampMs = targetEndMs,
                                spaceId = null,
                                isNightAutoZen = true,
                            )
                            val launchIntent = Intent(app, MainActivity::class.java).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                                )
                            }
                            runCatching { app.startActivity(launchIntent) }
                        }
                        NightAutoZenScheduler.scheduleNextStart(app)
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Error handling $action", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postSilentPreFocusReminderNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            REMINDER_CHANNEL_ID,
            "夜间自动超禅提醒（无声强弹窗）",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "在每日 00:30 自动超禅前 5 分钟弹出无声强提醒"
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        val pi = PendingIntent.getActivity(
            context,
            REMINDER_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_zen_notification)
            .setContentTitle("5 分钟后将自动进入超禅模式")
            .setContentText("00:30 将自动开启超禅并持续至 06:00，请提前收尾手头事务。")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()

        nm.notify(REMINDER_NOTIFICATION_ID, notification)
    }

    companion object {
        private const val TAG = "NightAutoZenReceiver"
        private const val REMINDER_CHANNEL_ID = "zen_night_reminder_silent_v2"
        private const val REMINDER_NOTIFICATION_ID = 2027
    }
}
