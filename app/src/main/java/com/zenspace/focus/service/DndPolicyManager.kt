package com.zenspace.focus.service

import android.app.NotificationManager
import android.content.Context
import android.util.Log
import com.zenspace.focus.data.prefs.DndPolicyBackup
import com.zenspace.focus.data.prefs.UserPreferencesRepository

/**
 * 专注期间的勿扰（DND）开关与还原。
 *
 * 开启前先把系统原有的勿扰策略（NotificationManager.Policy）与中断过滤级别持久化，
 * 再写入放行「来电 / 闹钟 / 媒体声音」的专注策略并切到 INTERRUPTION_FILTER_PRIORITY；
 * 否则 vivo OriginOS 等系统会在勿扰期间把媒体音量压成 0（氛围声、白名单应用音频无声）。
 * 结束、取消、崩溃恢复时统一由 [restore] 还原，只有还原成功后才清除备份。
 *
 * 项目 minSdk = 31，PRIORITY_CATEGORY_MEDIA(API 28) 与会话发送者(API 30) 均无需再做版本判断。
 */
class DndPolicyManager(
    private val context: Context,
    private val prefs: UserPreferencesRepository,
) {
    private fun notificationManager(): NotificationManager? =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    /**
     * @param sessionAlreadyEnabled 该会话在旧版本已开启过勿扰（没有策略备份），此时只重新应用专注策略，
     * 不把当前（已是专注策略的）设置误存为备份。
     * @return 开启前的中断过滤级别；没有授权或失败返回 -1。
     */
    suspend fun enableFocusDnd(sessionAlreadyEnabled: Boolean = false): Int {
        val nm = notificationManager() ?: return -1
        if (!nm.isNotificationPolicyAccessGranted) return -1
        return try {
            val existing = prefs.getDndPolicyBackup()
            val previous = existing?.interruptionFilter ?: nm.currentInterruptionFilter
            if (existing == null && !sessionAlreadyEnabled) {
                val current = nm.notificationPolicy
                prefs.saveDndPolicyBackup(
                    DndPolicyBackup(
                        interruptionFilter = previous,
                        priorityCategories = current.priorityCategories,
                        priorityCallSenders = current.priorityCallSenders,
                        priorityMessageSenders = current.priorityMessageSenders,
                        suppressedVisualEffects = current.suppressedVisualEffects,
                        priorityConversationSenders = current.priorityConversationSenders,
                    )
                )
            }
            val focusPolicy = NotificationManager.Policy(
                NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or
                    NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS or
                    NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA,
                NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                NotificationManager.Policy.PRIORITY_SENDERS_STARRED,
            )
            nm.notificationPolicy = focusPolicy
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            previous
        } catch (e: SecurityException) {
            Log.w(TAG, "No notification policy access", e)
            -1
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enable focus DND", e)
            -1
        }
    }

    /**
     * 还原勿扰策略与过滤级别。成功（或本来就无需还原）返回 true；失败时保留备份，供下次恢复重试。
     */
    suspend fun restore(previousFilter: Int): Boolean {
        val backup = try {
            prefs.getDndPolicyBackup()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read DND backup", e)
            null
        }
        if (backup == null && previousFilter <= 0) return true
        val nm = notificationManager() ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false
        return try {
            if (backup != null) {
                nm.notificationPolicy = NotificationManager.Policy(
                    backup.priorityCategories,
                    backup.priorityCallSenders,
                    backup.priorityMessageSenders,
                    backup.suppressedVisualEffects,
                    backup.priorityConversationSenders,
                )
            }
            val filter = backup?.interruptionFilter?.takeIf { it > 0 } ?: previousFilter
            if (filter > 0) nm.setInterruptionFilter(filter)
            if (backup != null) prefs.clearDndPolicyBackup()
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "No notification policy access while restoring DND", e)
            false
        } catch (e: Exception) {
            Log.w(TAG, "Failed to restore DND", e)
            false
        }
    }

    /** 没有活动会话但还留着备份（例如开启勿扰后、会话记录写入前崩溃）时还原。 */
    suspend fun restoreOrphanedBackup() {
        if (prefs.getDndPolicyBackup() != null) restore(-1)
    }

    private companion object {
        const val TAG = "DndPolicyManager"
    }
}
