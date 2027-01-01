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
import com.zenspace.focus.data.local.entity.ScheduledFocusEntity
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.ui.theme.ZenThemeId
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 接收用户自定义的定时专注（轻禅 / 超禅）提前 5 分钟无声强弹窗提醒与准点启动广播。
 */
class CustomScheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val ruleId = intent.getLongExtra(CustomScheduleManager.EXTRA_SCHEDULE_ID, -1L)
        if (ruleId <= 0L) return

        val pendingResult = goAsync()
        val exceptionHandler = CoroutineExceptionHandler { _, t ->
            Log.e(TAG, "Unhandled error in CustomScheduleReceiver", t)
        }
        CoroutineScope(Dispatchers.IO + exceptionHandler).launch {
            try {
                val app = context.applicationContext as? ZenFocusApp ?: return@launch
                val rule = app.repository.getScheduleByIdOnce(ruleId) ?: run {
                    CustomScheduleManager.cancelRule(app, ruleId)
                    return@launch
                }
                if (!rule.enabled) {
                    CustomScheduleManager.cancelRule(app, ruleId)
                    return@launch
                }

                when (action) {
                    CustomScheduleManager.ACTION_CUSTOM_REMINDER -> {
                        val plannedStartMs = intent.getLongExtra(CustomScheduleManager.EXTRA_PLANNED_START_MS, -1L)
                        val isStale = plannedStartMs > 0L && System.currentTimeMillis() >= plannedStartMs
                        if (!isStale) {
                            val themeId = app.repository.prefs.userPrefsFlow.first().themeId
                            showCustomSilentReminder(app, rule, themeId)
                        } else {
                            Log.i(TAG, "Skipped stale reminder for ruleId=$ruleId")
                        }
                        CustomScheduleManager.scheduleNextReminderAfterTrigger(app, rule)
                    }
                    CustomScheduleManager.ACTION_CUSTOM_START -> {
                        NightReminderOverlayManager.dismiss()
                        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        nm?.cancel(notificationIdFor(rule.id))

                        val plannedEndMs = intent.getLongExtra(CustomScheduleManager.EXTRA_PLANNED_END_MS, -1L)
                        val targetEndMs = CustomScheduleManager.resolveActiveWindowEndMs(
                            rule = rule,
                            now = ZonedDateTime.now(ZoneId.systemDefault()),
                            plannedEndMs = plannedEndMs,
                        )
                        if (targetEndMs == null) {
                            Log.i(TAG, "Discarded expired schedule start broadcast for ruleId=$ruleId")
                            CustomScheduleManager.scheduleNextStartAfterTrigger(app, rule)
                            return@launch
                        }
                        val mode = rule.focusMode()
                        val current = app.repository.prefs.getActiveSessionOnce()
                        val blockedByActiveSuperZen = current != null &&
                            !current.isExpired() &&
                            current.mode == FocusMode.SUPER_ZEN &&
                            (mode == FocusMode.LIGHT_ZEN || current.endTimestampMs >= targetEndMs)

                        if (!blockedByActiveSuperZen) {
                            FocusForegroundService.startFocusUntil(
                                context = app,
                                mode = mode,
                                endTimestampMs = targetEndMs,
                                spaceId = if (mode == FocusMode.LIGHT_ZEN) rule.spaceId else null,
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
                        CustomScheduleManager.scheduleNextStartAfterTrigger(app, rule)
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Error handling $action for ruleId=$ruleId", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showCustomSilentReminder(context: Context, rule: ScheduledFocusEntity, themeId: ZenThemeId) {
        val mode = rule.focusMode()
        val startStr = CustomScheduleManager.formatTime(rule.startHour, rule.startMinute)
        val endStr = CustomScheduleManager.formatTime(rule.endHour, rule.endMinute)
        val label = rule.name.takeIf { it.isNotBlank() } ?: "定时${mode.displayName}"

        val badgeText = "$startStr · $label"
        val titleText = "5 分钟后将自动进入${mode.displayName}"
        val bodyText = if (mode == FocusMode.SUPER_ZEN) {
            "$startStr 将自动开启超禅并锁定至 $endStr，期间不可退出或修改。\n请提前保存进度、收尾手头事务。"
        } else {
            "$startStr 将自动开启轻禅并持续至 $endStr（可在白名单空间内使用允许的应用）。"
        }

        NightReminderOverlayManager.show(
            context = context,
            badgeText = badgeText,
            titleText = titleText,
            bodyText = bodyText,
            themeId = themeId,
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "自定义定时专注提醒（无声强弹窗）",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "在自定义定时轻禅/超禅开始前 5 分钟弹出无声强提醒"
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        val notifId = notificationIdFor(rule.id)
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_zen_notification)
            .setContentTitle(titleText)
            .setContentText("$label：$startStr – $endStr")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()

        nm.notify(notifId, notification)
    }

    private fun notificationIdFor(ruleId: Long): Int = 2100 + (ruleId % 900L).toInt()

    companion object {
        private const val TAG = "CustomScheduleReceiver"
        private const val CHANNEL_ID = "zen_custom_schedule_silent_v1"
    }
}
