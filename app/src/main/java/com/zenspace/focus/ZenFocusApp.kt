package com.zenspace.focus

import android.app.Application
import android.util.Log
import com.zenspace.focus.data.local.ZenDatabase
import com.zenspace.focus.data.prefs.UserPreferencesRepository
import com.zenspace.focus.data.repository.FocusRepository
import com.zenspace.focus.service.CustomScheduleManager
import com.zenspace.focus.service.FocusAccessibilityService
import com.zenspace.focus.service.FocusRecoveryManager
import com.zenspace.focus.service.NightAutoZenScheduler
import com.zenspace.focus.shizuku.ShizukuController
import com.zenspace.focus.shizuku.ShizukuStatus
import com.zenspace.focus.util.PermissionHelper
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ZenFocusApp : Application() {

    private val appExceptionHandler = CoroutineExceptionHandler { _, t ->
        Log.e(TAG, "Unhandled error in appScope", t)
    }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + appExceptionHandler)

    lateinit var database: ZenDatabase
        private set

    lateinit var repository: FocusRepository
        private set

    lateinit var shizukuController: ShizukuController
        private set

    lateinit var recoveryManager: FocusRecoveryManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = ZenDatabase.create(this)
        val prefs = UserPreferencesRepository(this)
        repository = FocusRepository(this, database, prefs)
        shizukuController = ShizukuController(this)
        recoveryManager = FocusRecoveryManager(this, repository, shizukuController)
        shizukuController.onBinderReady = {
            appScope.launch {
                runCatching { recoveryManager.recoverOrphanedStatusBarIfIdle() }
                    .onFailure { Log.w(TAG, "recoverOrphanedStatusBarIfIdle failed", it) }
            }
        }

        appScope.launch {
            runCatching {
                repository.ensureSeedData()
            }.onFailure {
                Log.w(TAG, "ensureSeedData failed", it)
            }
            runCatching {
                recoveryManager.recoverExpiredOrOrphanedLocks()
            }.onFailure {
                Log.w(TAG, "recoverExpiredOrOrphanedLocks failed", it)
            }
            runCatching {
                if (repository.prefs.isNightAutoZenEnabledOnce()) {
                    NightAutoZenScheduler.scheduleAll(this@ZenFocusApp)
                }
            }.onFailure {
                Log.w(TAG, "NightAutoZenScheduler.scheduleAll failed", it)
            }
            runCatching {
                CustomScheduleManager.rescheduleAll(this@ZenFocusApp, repository.getSchedulesOnce())
            }.onFailure {
                Log.w(TAG, "CustomScheduleManager.rescheduleAll failed", it)
            }

            delay(2000L)
            runCatching {
                if (PermissionHelper.isAccessibilitySettingOn(this@ZenFocusApp) &&
                    !FocusAccessibilityService.isServiceBound.get() &&
                    shizukuController.refreshStatus() == ShizukuStatus.READY
                ) {
                    val result = shizukuController.repairAccessibilityService()
                    Log.i(TAG, "Startup silent accessibility repair result: $result")
                }
            }.onFailure {
                Log.w(TAG, "Startup silent accessibility repair failed", it)
            }
        }
    }

    companion object {
        private const val TAG = "ZenFocusApp"
    }
}
