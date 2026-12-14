package com.zenspace.focus.service

import android.content.Context
import com.zenspace.focus.data.repository.FocusRepository
import com.zenspace.focus.shizuku.ShizukuController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 崩溃或被系统查杀后的安全兜底管理器：
 * 下次冷启动时自动检查是否存在已过期但未释放的超禅锁（状态栏、勿扰），确保绝不永久锁死手机。
 */
class FocusRecoveryManager(
    private val context: Context,
    private val repository: FocusRepository,
    private val shizukuController: ShizukuController,
) {
    suspend fun recoverExpiredOrOrphanedLocks() = withContext(Dispatchers.IO) {
        val snapshot = repository.prefs.getActiveSessionOnce()
        val statusBarFlag = repository.prefs.isStatusBarDisabledFlagSet()

        if (snapshot == null) {
            if (statusBarFlag) {
                shizukuController.setStatusBarDisabled(false)
                repository.prefs.setStatusBarDisabledFlag(false)
            }
            DndPolicyManager(context, repository.prefs).restoreOrphanedBackup()
            return@withContext
        }

        if (snapshot.isExpired()) {
            if (statusBarFlag) {
                shizukuController.setStatusBarDisabled(false)
                repository.prefs.setStatusBarDisabledFlag(false)
            }
            DndPolicyManager(context, repository.prefs).restore(snapshot.previousDndFilter)
            repository.finishActiveSession(
                sessionId = snapshot.sessionId,
                isCompleted = true,
                actualEndTimeMs = snapshot.endTimestampMs,
            )
            FocusRuntimeState.clear()
        } else if (!FocusRuntimeState.state.value.isActive) {
            FocusForegroundService.restoreFocus(context)
        }
    }

    /**
     * 供设置页在非专注状态下手动触发一次安全复位（恢复状态栏）。
     */
    suspend fun manualSafetyResetIfIdle(): Boolean = withContext(Dispatchers.IO) {
        val snapshot = repository.prefs.getActiveSessionOnce()
        if (snapshot != null && !snapshot.isExpired()) {
            return@withContext false
        }
        shizukuController.setStatusBarDisabled(false)
        repository.prefs.setStatusBarDisabledFlag(false)
        true
    }
}
