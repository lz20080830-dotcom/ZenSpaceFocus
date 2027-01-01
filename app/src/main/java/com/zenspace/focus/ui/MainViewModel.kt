package com.zenspace.focus.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zenspace.focus.ZenFocusApp
import com.zenspace.focus.data.local.entity.FocusSessionEntity
import com.zenspace.focus.data.local.entity.QuoteEntity
import com.zenspace.focus.data.local.entity.ScheduledFocusEntity
import com.zenspace.focus.data.local.entity.WhitelistSpaceEntity
import com.zenspace.focus.data.prefs.NoteUnlockPolicy
import com.zenspace.focus.data.prefs.UserPrefs
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.domain.model.InstalledAppInfo
import com.zenspace.focus.domain.model.SoundItem
import com.zenspace.focus.domain.model.VaultCodec
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.service.ActiveFocusUiState
import com.zenspace.focus.service.CustomScheduleManager
import com.zenspace.focus.service.FocusAccessibilityService
import com.zenspace.focus.service.FocusForegroundService
import com.zenspace.focus.service.FocusRuntimeState
import com.zenspace.focus.service.NightAutoZenScheduler
import com.zenspace.focus.shizuku.AccessibilityRepairResult
import com.zenspace.focus.shizuku.ShizukuStatus
import com.zenspace.focus.ui.components.SpeedSliderStyle
import com.zenspace.focus.ui.theme.ZenThemeId
import com.zenspace.focus.util.PermissionHelper
import com.zenspace.focus.util.PermissionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ZenFocusApp
    private val repo = app.repository
    val shizukuController = app.shizukuController

    val userPrefs: StateFlow<UserPrefs> = repo.prefs.userPrefsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserPrefs(),
    )

    val activeNoteState: StateFlow<Pair<Long?, String>> = repo.prefs.activeNoteStateFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null to "",
    )

    val activeFocusState: StateFlow<ActiveFocusUiState> = FocusRuntimeState.state

    val shizukuStatus: StateFlow<ShizukuStatus> = shizukuController.status

    val sessions: StateFlow<List<FocusSessionEntity>> = repo.observeSessions().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val whitelistSpaces: StateFlow<List<WhitelistSpaceEntity>> = repo.observeSpaces().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val spaceAppCounts: StateFlow<Map<Long, Int>> = repo.observeSpaceAppCounts().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyMap(),
    )

    val quotes: StateFlow<List<QuoteEntity>> = repo.observeQuotes().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val scheduledFocusList: StateFlow<List<ScheduledFocusEntity>> = repo.observeSchedules().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    private val _permissionStatus = MutableStateFlow(PermissionHelper.checkAll(application))
    val permissionStatus: StateFlow<PermissionStatus> = _permissionStatus.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _appsLoading = MutableStateFlow(false)
    val appsLoading: StateFlow<Boolean> = _appsLoading.asStateFlow()

    private val _isRepairingAccessibility = MutableStateFlow(false)
    val isRepairingAccessibility: StateFlow<Boolean> = _isRepairingAccessibility.asStateFlow()

    init {
        viewModelScope.launch {
            FocusAccessibilityService.serviceBoundFlow.collect {
                _permissionStatus.value = PermissionHelper.checkAll(app)
            }
        }
    }

    fun refreshPermissions() {
        _permissionStatus.value = PermissionHelper.checkAll(app)
        shizukuController.refreshStatus()
    }

    fun repairAccessibilityViaShizuku(onResult: (AccessibilityRepairResult) -> Unit) {
        if (_isRepairingAccessibility.value) return
        viewModelScope.launch {
            _isRepairingAccessibility.value = true
            val result = try {
                shizukuController.repairAccessibilityService()
            } finally {
                refreshPermissions()
                _isRepairingAccessibility.value = false
            }
            onResult(result)
        }
    }

    fun selectMode(mode: FocusMode) {
        viewModelScope.launch {
            repo.prefs.setLastMode(mode)
            if (mode == FocusMode.SUPER_ZEN && !userPrefs.value.allowVideoInNormalSuperZen) {
                val filtered = userPrefs.value.vaultPreselectedResources.filterNot { it.fileType.isVideo }
                if (filtered.size != userPrefs.value.vaultPreselectedResources.size) {
                    repo.prefs.setVaultPreselectedResources(filtered)
                }
            }
        }
    }

    fun selectDurationMinutes(minutes: Int) {
        viewModelScope.launch { repo.prefs.setLastDurationMinutes(minutes) }
    }

    fun selectSpace(spaceId: Long) {
        viewModelScope.launch { repo.prefs.setLastSpaceId(spaceId) }
    }

    fun selectQuoteText(text: String) {
        viewModelScope.launch { repo.prefs.setSelectedQuoteText(text.trim()) }
    }

    fun setAmbientEnabled(enabled: Boolean) {
        viewModelScope.launch { repo.prefs.setAmbientEnabled(enabled) }
    }

    fun setAmbientTrack(item: SoundItem) {
        viewModelScope.launch { repo.prefs.setAmbientTrackId(item.id) }
    }

    fun setAmbientVolume(volume: Float) {
        viewModelScope.launch { repo.prefs.setAmbientVolume(volume) }
    }

    fun setCurrentTrackSpeed(speed: Float) {
        val trackId = userPrefs.value.ambientTrackId
        viewModelScope.launch { repo.prefs.setTrackSpeed(trackId, speed) }
    }

    fun setThemeId(themeId: ZenThemeId) {
        viewModelScope.launch { repo.prefs.setThemeId(themeId) }
    }

    fun setSpeedSliderStyle(style: SpeedSliderStyle) {
        viewModelScope.launch { repo.prefs.setSpeedSliderStyle(style) }
    }

    fun setNoteUnlockPolicy(policy: NoteUnlockPolicy) {
        viewModelScope.launch { repo.prefs.setNoteUnlockPolicy(policy) }
    }

    fun setReaderKeepScreenOn(keepOn: Boolean) {
        viewModelScope.launch { repo.prefs.setReaderKeepScreenOn(keepOn) }
    }

    fun setAllowVideoInNormalSuperZen(allowed: Boolean) {
        val prefs = userPrefs.value
        val inNightLock = prefs.nightAutoZenEnabled && NightAutoZenScheduler.isInNightLockWindow()
        if (inNightLock || activeFocusState.value.isActive) return
        viewModelScope.launch {
            repo.prefs.setAllowVideoInNormalSuperZen(allowed)
            if (!allowed && prefs.lastMode == FocusMode.SUPER_ZEN) {
                val filtered = prefs.vaultPreselectedResources.filterNot { it.fileType.isVideo }
                if (filtered.size != prefs.vaultPreselectedResources.size) {
                    repo.prefs.setVaultPreselectedResources(filtered)
                }
            }
        }
    }

    fun onVaultUrisPicked(
        uris: List<Uri>,
        onFeedback: (String) -> Unit,
    ) {
        if (uris.isEmpty() || activeFocusState.value.isActive) return
        val prefs = userPrefs.value
        val inNightLock = prefs.nightAutoZenEnabled && NightAutoZenScheduler.isInNightLockWindow()
        val videoAllowed = when {
            inNightLock -> false
            prefs.lastMode == FocusMode.LIGHT_ZEN -> true
            else -> prefs.allowVideoInNormalSuperZen
        }

        viewModelScope.launch {
            val (current, rejectedVideos, rejectedUnsupported) = withContext(Dispatchers.IO) {
                val list = prefs.vaultPreselectedResources.toMutableList()
                val existingUris = list.map { it.uriString }.toHashSet()
                val badVideos = mutableListOf<String>()
                val badUnsupported = mutableListOf<String>()

                for (uri in uris) {
                    val (displayName, sizeBytes) = VaultCodec.queryMeta(app, uri)
                    val mimeType = app.contentResolver.getType(uri).orEmpty()
                    val fileType = VaultCodec.detectFileType(displayName, mimeType)

                    if (fileType == null) {
                        badUnsupported.add(displayName)
                        continue
                    }
                    if (fileType.isVideo && !videoAllowed) {
                        badVideos.add(displayName)
                        continue
                    }

                    runCatching {
                        app.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }

                    val uriStr = uri.toString()
                    if (existingUris.add(uriStr)) {
                        list.add(
                            VaultResourceItem(
                                uriString = uriStr,
                                displayName = displayName,
                                mimeType = mimeType,
                                fileType = fileType,
                                sizeBytes = sizeBytes,
                            )
                        )
                    }
                }
                Triple(list, badVideos, badUnsupported)
            }

            repo.prefs.setVaultPreselectedResources(current)

            if (rejectedVideos.isNotEmpty() || rejectedUnsupported.isNotEmpty()) {
                val parts = mutableListOf<String>()
                if (rejectedVideos.isNotEmpty()) {
                    val reason = if (inNightLock) {
                        "夜间自动超禅锁窗期（00:25–06:00）强制仅限电子书，已拒绝视频："
                    } else {
                        "当前模式不允许带入视频（如需带入请先勾选「本次允许带入视频」），已拒绝："
                    }
                    parts.add("$reason${rejectedVideos.joinToString("、")}")
                }
                if (rejectedUnsupported.isNotEmpty()) {
                    parts.add("不支持的格式（仅支持 PDF / TXT / EPUB / 本地视频）：${rejectedUnsupported.joinToString("、")}")
                }
                onFeedback(parts.joinToString("\n"))
            }
        }
    }

    fun removeVaultPreselectedResource(uriString: String) {
        if (activeFocusState.value.isActive) return
        viewModelScope.launch {
            val updated = userPrefs.value.vaultPreselectedResources.filterNot { it.uriString == uriString }
            repo.prefs.setVaultPreselectedResources(updated)
        }
    }

    fun updateVaultProgress(uriString: String, progress: VaultProgress) {
        viewModelScope.launch {
            repo.prefs.saveVaultProgress(uriString, progress)
        }
    }

    fun saveActiveSessionNote(sessionId: Long, text: String) {
        viewModelScope.launch {
            repo.prefs.setActiveSessionNote(sessionId, text)
        }
    }

    fun clearSessionNote(sessionId: Long) {
        viewModelScope.launch {
            repo.clearSessionNote(sessionId)
        }
    }

    fun setNightAutoZenEnabled(enabled: Boolean) {
        // 中途不可改变：在 00:25-06:00 锁定窗口或专注进行中，禁止手动关闭已开启的固定夜间超禅
        if (!enabled && (NightAutoZenScheduler.isInNightLockWindow() || activeFocusState.value.isActive)) {
            return
        }
        viewModelScope.launch {
            repo.prefs.setNightAutoZenEnabled(enabled)
            if (enabled) {
                NightAutoZenScheduler.scheduleAll(app)
            } else {
                NightAutoZenScheduler.cancelAll(app)
            }
        }
    }

    fun saveCustomSchedule(entity: ScheduledFocusEntity) {
        viewModelScope.launch {
            if (entity.id > 0L) {
                val existing = repo.getScheduleByIdOnce(entity.id)
                if (existing != null && CustomScheduleManager.isInSuperZenLockWindow(existing)) {
                    return@launch
                }
            }
            val saved = repo.saveSchedule(entity)
            if (saved.enabled) {
                CustomScheduleManager.scheduleRule(app, saved)
            } else {
                CustomScheduleManager.cancelRule(app, saved.id)
            }
        }
    }

    fun toggleCustomSchedule(rule: ScheduledFocusEntity, enabled: Boolean) {
        if (!enabled && CustomScheduleManager.isInSuperZenLockWindow(rule)) {
            return
        }
        viewModelScope.launch {
            repo.setScheduleEnabled(rule.id, enabled)
            val updated = rule.copy(enabled = enabled)
            if (enabled) {
                CustomScheduleManager.scheduleRule(app, updated)
            } else {
                CustomScheduleManager.cancelRule(app, rule.id)
            }
        }
    }

    fun deleteCustomSchedule(rule: ScheduledFocusEntity) {
        if (CustomScheduleManager.isInSuperZenLockWindow(rule)) {
            return
        }
        viewModelScope.launch {
            CustomScheduleManager.cancelRule(app, rule.id)
            repo.deleteSchedule(rule.id)
        }
    }

    fun startFocusSession() {
        viewModelScope.launch {
            if (!FocusAccessibilityService.isServiceBound.get() &&
                shizukuController.refreshStatus() == ShizukuStatus.READY
            ) {
                runCatching {
                    shizukuController.repairAccessibilityService()
                }
                refreshPermissions()
            }
            val prefs = userPrefs.value
            val spaceId = if (prefs.lastMode == FocusMode.LIGHT_ZEN) {
                prefs.lastSpaceId ?: whitelistSpaces.value.firstOrNull()?.id
            } else {
                null
            }
            FocusForegroundService.startFocus(
                context = app,
                mode = prefs.lastMode,
                durationMinutes = prefs.lastDurationMinutes,
                spaceId = spaceId,
            )
        }
    }

    fun stopLightZen() {
        FocusForegroundService.stopLightZen(app)
    }

    fun createSpace(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repo.createSpace(name)
            if (userPrefs.value.lastSpaceId == null) {
                repo.prefs.setLastSpaceId(id)
            }
        }
    }

    fun renameSpace(spaceId: Long, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { repo.renameSpace(spaceId, newName) }
    }

    fun deleteSpace(spaceId: Long) {
        viewModelScope.launch {
            repo.deleteSpace(spaceId)
            if (userPrefs.value.lastSpaceId == spaceId) {
                val fallback = whitelistSpaces.value.firstOrNull { it.id != spaceId }?.id
                repo.prefs.setLastSpaceId(fallback)
            }
        }
    }

    fun observeSpacePackages(spaceId: Long): Flow<Set<String>> = repo.observePackagesForSpace(spaceId)

    fun toggleAppInSpace(spaceId: Long, packageName: String, allowed: Boolean) {
        viewModelScope.launch { repo.toggleAppInSpace(spaceId, packageName, allowed) }
    }

    fun loadInstalledAppsIfNeeded() {
        if (_installedApps.value.isNotEmpty() || _appsLoading.value) return
        viewModelScope.launch {
            _appsLoading.value = true
            _installedApps.value = repo.loadLaunchableApps()
            _appsLoading.value = false
        }
    }

    fun addCustomQuote(content: String, selectImmediately: Boolean = true) {
        if (content.isBlank()) return
        viewModelScope.launch {
            repo.addCustomQuote(content)
            if (selectImmediately) {
                repo.prefs.setSelectedQuoteText(content.trim())
            }
        }
    }

    fun updateCustomQuote(id: Long, content: String) {
        if (content.isBlank()) return
        viewModelScope.launch { repo.updateCustomQuote(id, content) }
    }

    fun deleteCustomQuote(id: Long) {
        viewModelScope.launch { repo.deleteCustomQuote(id) }
    }

    fun runManualSafetyReset(onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = app.recoveryManager.manualSafetyResetIfIdle()
            onResult(ok)
        }
    }
}
