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

    fun update(transform: (ActiveFocusUiState) -> ActiveFocusUiState) {
        _state.value = transform(_state.value)
    }

    fun clear() {
        _state.value = ActiveFocusUiState()
    }
}
