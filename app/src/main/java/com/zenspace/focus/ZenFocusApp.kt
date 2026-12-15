package com.zenspace.focus

import android.app.Application
import com.zenspace.focus.data.local.ZenDatabase
import com.zenspace.focus.data.prefs.UserPreferencesRepository
import com.zenspace.focus.data.repository.FocusRepository
import com.zenspace.focus.service.CustomScheduleManager
import com.zenspace.focus.service.FocusRecoveryManager
import com.zenspace.focus.service.NightAutoZenScheduler
import com.zenspace.focus.shizuku.ShizukuController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ZenFocusApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

        appScope.launch {
            repository.ensureSeedData()
            recoveryManager.recoverExpiredOrOrphanedLocks()
            if (repository.prefs.isNightAutoZenEnabledOnce()) {
                NightAutoZenScheduler.scheduleAll(this@ZenFocusApp)
            }
            CustomScheduleManager.rescheduleAll(this@ZenFocusApp, repository.getSchedulesOnce())
        }
    }
}
