package com.zenspace.focus.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.zenspace.focus.data.local.ZenDatabase
import com.zenspace.focus.data.local.entity.FocusSessionEntity
import com.zenspace.focus.data.local.entity.QuoteEntity
import com.zenspace.focus.data.local.entity.ScheduledFocusEntity
import com.zenspace.focus.data.local.entity.WhitelistSpaceAppEntity
import com.zenspace.focus.data.local.entity.WhitelistSpaceEntity
import com.zenspace.focus.data.prefs.ActiveSessionSnapshot
import com.zenspace.focus.data.prefs.UserPreferencesRepository
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.domain.model.InstalledAppInfo
import com.zenspace.focus.domain.model.VaultResourceItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class FocusRepository(
    private val context: Context,
    private val database: ZenDatabase,
    val prefs: UserPreferencesRepository,
) {
    private val sessionDao = database.focusSessionDao()
    private val whitelistDao = database.whitelistDao()
    private val quoteDao = database.quoteDao()
    private val scheduledFocusDao = database.scheduledFocusDao()

    suspend fun ensureSeedData() = withContext(Dispatchers.IO) {
        if (quoteDao.countQuotes() == 0) {
            val now = System.currentTimeMillis()
            quoteDao.insertAll(
                ZenDatabase.BUILTIN_QUOTES.mapIndexed { index, text ->
                    QuoteEntity(
                        content = text,
                        isBuiltin = true,
                        createdAtMs = now - index * 1000L,
                    )
                }
            )
        }
        val spaces = whitelistDao.getSpacesOnce()
        if (spaces.isEmpty()) {
            val now = System.currentTimeMillis()
            val studyId = whitelistDao.insertSpace(
                WhitelistSpaceEntity(name = "学习空间", createdAtMs = now, sortOrder = 0)
            )
            whitelistDao.insertSpace(
                WhitelistSpaceEntity(name = "工作空间", createdAtMs = now + 1, sortOrder = 1)
            )
            prefs.setLastSpaceId(studyId)
        }
    }

    fun observeSessions(): Flow<List<FocusSessionEntity>> = sessionDao.observeAllSessions()

    suspend fun clearSessionNote(sessionId: Long) = withContext(Dispatchers.IO) {
        sessionDao.clearNoteSummary(sessionId)
    }

    fun observeSpaces(): Flow<List<WhitelistSpaceEntity>> = whitelistDao.observeSpaces()

    fun observeSpaceAppCounts(): Flow<Map<Long, Int>> =
        whitelistDao.observeSpaceAppCounts().map { list -> list.associate { it.space_id to it.app_count } }

    fun observePackagesForSpace(spaceId: Long): Flow<Set<String>> =
        whitelistDao.observePackagesForSpace(spaceId).map { it.toSet() }

    suspend fun getPackagesForSpaceOnce(spaceId: Long): Set<String> = withContext(Dispatchers.IO) {
        whitelistDao.getPackagesForSpaceOnce(spaceId).toSet()
    }

    suspend fun createSpace(name: String): Long = withContext(Dispatchers.IO) {
        val spaces = whitelistDao.getSpacesOnce()
        whitelistDao.insertSpace(
            WhitelistSpaceEntity(
                name = name.trim(),
                createdAtMs = System.currentTimeMillis(),
                sortOrder = spaces.size,
            )
        )
    }

    suspend fun renameSpace(spaceId: Long, newName: String) = withContext(Dispatchers.IO) {
        whitelistDao.renameSpace(spaceId, newName.trim())
    }

    suspend fun deleteSpace(spaceId: Long) = withContext(Dispatchers.IO) {
        whitelistDao.deleteSpace(spaceId)
    }

    suspend fun toggleAppInSpace(spaceId: Long, packageName: String, allowed: Boolean) =
        withContext(Dispatchers.IO) {
            if (allowed) {
                whitelistDao.addAppToSpace(WhitelistSpaceAppEntity(spaceId, packageName))
            } else {
                whitelistDao.removeAppFromSpace(spaceId, packageName)
            }
        }

    fun observeQuotes(): Flow<List<QuoteEntity>> = quoteDao.observeAllQuotes()

    suspend fun addCustomQuote(content: String): Long = withContext(Dispatchers.IO) {
        quoteDao.insert(
            QuoteEntity(
                content = content.trim(),
                isBuiltin = false,
                createdAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun updateCustomQuote(id: Long, content: String) = withContext(Dispatchers.IO) {
        quoteDao.updateCustomQuote(id, content.trim())
    }

    suspend fun deleteCustomQuote(id: Long) = withContext(Dispatchers.IO) {
        quoteDao.deleteCustomQuote(id)
    }

    // ---- 自定义定时专注（轻禅 / 超禅） ----

    fun observeSchedules(): Flow<List<ScheduledFocusEntity>> = scheduledFocusDao.observeAll()

    suspend fun getSchedulesOnce(): List<ScheduledFocusEntity> = withContext(Dispatchers.IO) {
        scheduledFocusDao.getAllOnce()
    }

    suspend fun getScheduleByIdOnce(id: Long): ScheduledFocusEntity? = withContext(Dispatchers.IO) {
        scheduledFocusDao.getByIdOnce(id)
    }

    suspend fun saveSchedule(entity: ScheduledFocusEntity): ScheduledFocusEntity = withContext(Dispatchers.IO) {
        if (entity.id <= 0L) {
            val newId = scheduledFocusDao.insert(entity.copy(id = 0L, createdAtMs = System.currentTimeMillis()))
            entity.copy(id = newId)
        } else {
            scheduledFocusDao.update(entity)
            entity
        }
    }

    suspend fun setScheduleEnabled(id: Long, enabled: Boolean) = withContext(Dispatchers.IO) {
        scheduledFocusDao.setEnabled(id, enabled)
    }

    suspend fun deleteSchedule(id: Long) = withContext(Dispatchers.IO) {
        scheduledFocusDao.deleteById(id)
    }

    // ---- 专注会话 ----

    suspend fun startNewSession(
        mode: FocusMode,
        durationMinutes: Int,
        spaceId: Long?,
        previousDndFilter: Int,
        isNightAutoZen: Boolean = false,
    ): ActiveSessionSnapshot {
        val now = System.currentTimeMillis()
        val endTs = now + durationMinutes * 60_000L
        return startNewSessionUntil(
            mode = mode,
            endTimestampMs = endTs,
            spaceId = spaceId,
            previousDndFilter = previousDndFilter,
            isNightAutoZen = isNightAutoZen,
        )
    }

    suspend fun startNewSessionUntil(
        mode: FocusMode,
        endTimestampMs: Long,
        spaceId: Long?,
        previousDndFilter: Int,
        isNightAutoZen: Boolean = false,
    ): ActiveSessionSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val safeEndTs = endTimestampMs.coerceAtLeast(now + 60_000L)
        val plannedDurationMin = (((safeEndTs - now) + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
        val currentPrefs = prefs.getUserPrefsOnce()
        val allowVideo = when {
            isNightAutoZen -> false
            mode == FocusMode.LIGHT_ZEN -> true
            else -> currentPrefs.allowVideoInNormalSuperZen
        }
        val lockedResources: List<VaultResourceItem> = currentPrefs.vaultPreselectedResources.filter { item ->
            allowVideo || !item.fileType.isVideo
        }

        val sessionId = sessionDao.insert(
            FocusSessionEntity(
                mode = mode.name,
                startTimeMs = now,
                plannedEndTimeMs = safeEndTs,
                actualEndTimeMs = safeEndTs,
                plannedDurationMin = plannedDurationMin,
                isCompleted = false,
                spaceId = if (mode == FocusMode.LIGHT_ZEN) spaceId else null,
                noteSummary = "",
            )
        )
        val snapshot = ActiveSessionSnapshot(
            sessionId = sessionId,
            mode = mode,
            startTimestampMs = now,
            endTimestampMs = safeEndTs,
            plannedDurationMin = plannedDurationMin,
            spaceId = if (mode == FocusMode.LIGHT_ZEN) spaceId else null,
            previousDndFilter = previousDndFilter,
            statusBarDisabledByApp = false,
            activeResources = lockedResources,
        )
        prefs.saveActiveSession(snapshot)
        snapshot
    }

    suspend fun finishActiveSession(
        sessionId: Long,
        isCompleted: Boolean,
        actualEndTimeMs: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        val noteSummary = prefs.getActiveSessionNoteOnce(sessionId)
        sessionDao.finishSession(sessionId, actualEndTimeMs, isCompleted, noteSummary)
        prefs.clearActiveSession()
    }

    suspend fun loadLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val seen = HashSet<String>()
        val result = ArrayList<InstalledAppInfo>()
        for (ri in resolveInfos) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val label = ri.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
            val icon = runCatching { ri.loadIcon(pm) }.getOrNull()
            result.add(InstalledAppInfo(packageName = pkg, label = label, icon = icon))
        }
        result.sortBy { it.label.lowercase() }
        result
    }
}
