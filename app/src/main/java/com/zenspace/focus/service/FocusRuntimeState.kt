package com.zenspace.focus.service

import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.domain.model.VaultResourceItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveFocusUiState(
    val isActive: Boolean = false,
    val sessionId: Long? = null,
    val mode: FocusMode = FocusMode.SUPER_ZEN,
    val endTimestampMs: Long = 0L,
    val remainingMs: Long = 0L,
    val plannedDurationMin: Int = 25,
    val spaceId: Long? = null,
    val allowedPackages: Set<String> = emptySet(),
    val activeResources: List<VaultResourceItem> = emptyList(),
    val shizukuLockActive: Boolean = false,
    val fallbackOverlayActive: Boolean = false,
)

/**
 * 进程内共享的实时专注状态，供前台服务、无障碍服务与 Compose UI 零延迟同步。
 */
object FocusRuntimeState {
    private val _state = MutableStateFlow(ActiveFocusUiState())
    val state: StateFlow<ActiveFocusUiState> = _state.asStateFlow()

    /** 资料匣阅读器/视频播放器是否打开（供超禅无障碍放行应用内返回键） */
    private val _isVaultViewerOpen = MutableStateFlow(false)
    val isVaultViewerOpen: StateFlow<Boolean> = _isVaultViewerOpen.asStateFlow()

    /** 本地视频播放器是否正在发声播放（供前台服务自动暂停/恢复背景声景） */
    private val _isVideoPlaying = MutableStateFlow(false)
    val isVideoPlaying: StateFlow<Boolean> = _isVideoPlaying.asStateFlow()

    fun update(transform: (ActiveFocusUiState) -> ActiveFocusUiState) {
        _state.value = transform(_state.value)
    }

    fun setVaultViewerOpen(open: Boolean) {
        _isVaultViewerOpen.value = open
    }

    fun setVideoPlaying(playing: Boolean) {
        _isVideoPlaying.value = playing
    }

    fun clear() {
        _state.value = ActiveFocusUiState()
        _isVaultViewerOpen.value = false
        _isVideoPlaying.value = false
    }
}
