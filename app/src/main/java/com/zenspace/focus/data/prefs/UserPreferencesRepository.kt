package com.zenspace.focus.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.zenspace.focus.domain.model.AmbientTrack
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.domain.model.VaultCodec
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.ui.components.SpeedSliderStyle
import com.zenspace.focus.ui.theme.ZenThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.zenPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "zen_user_prefs")

enum class NoteUnlockPolicy(
    val id: String,
    val displayName: String,
    val subtitle: String,
) {
    SUPER_ZEN_60_MIN(
        id = "super_60",
        displayName = "超禅 ≥ 60 分钟（默认）",
        subtitle = "长时超禅自动解锁左滑清心便签",
    ),
    SUPER_ZEN_30_MIN(
        id = "super_30",
        displayName = "超禅 ≥ 30 分钟",
        subtitle = "半小时及以上超禅均可使用便签",
    ),
    ALL_SUPER_ZEN(
        id = "super_all",
        displayName = "所有超禅",
        subtitle = "不限时长，每次超禅均可左滑记录杂念",
    ),
    ALL_FOCUS(
        id = "all_focus",
        displayName = "轻禅与超禅全部开启",
        subtitle = "轻禅与超禅期间均支持清心便签与速记",
    ),
    ;

    fun isUnlocked(mode: FocusMode, plannedDurationMin: Int): Boolean {
        return when (this) {
            SUPER_ZEN_60_MIN -> mode == FocusMode.SUPER_ZEN && plannedDurationMin >= 60
            SUPER_ZEN_30_MIN -> mode == FocusMode.SUPER_ZEN && plannedDurationMin >= 30
            ALL_SUPER_ZEN -> mode == FocusMode.SUPER_ZEN
            ALL_FOCUS -> true
        }
    }

    companion object {
        fun fromIdOrDefault(id: String?): NoteUnlockPolicy {
            return entries.firstOrNull { it.id == id } ?: SUPER_ZEN_60_MIN
        }
    }
}

data class UserPrefs(
    val lastMode: FocusMode = FocusMode.SUPER_ZEN,
    val lastDurationMinutes: Int = 25,
    val lastSpaceId: Long? = null,
    val selectedQuoteText: String = "此刻只做一件事。",
    val ambientEnabled: Boolean = false,
    val ambientTrackId: String = AmbientTrack.RAIN.id,
    val ambientVolume: Float = 0.65f,
    val ambientSpeedMap: Map<String, Float> = emptyMap(),
    val nightAutoZenEnabled: Boolean = false,
    val themeId: ZenThemeId = ZenThemeId.CYAN_VALLEY,
    val speedSliderStyle: SpeedSliderStyle = SpeedSliderStyle.WAVY,
    val allowVideoInNormalSuperZen: Boolean = false,
    val vaultPreselectedResources: List<VaultResourceItem> = emptyList(),
    val vaultProgressMap: Map<String, VaultProgress> = emptyMap(),
    val noteUnlockPolicy: NoteUnlockPolicy = NoteUnlockPolicy.SUPER_ZEN_60_MIN,
    val readerKeepScreenOn: Boolean = true,
) {
    val ambientTrack: AmbientTrack
        get() = AmbientTrack.fromIdOrDefault(ambientTrackId)

    fun speedForTrack(trackId: String = ambientTrackId): Float {
        return (ambientSpeedMap[trackId] ?: 1.0f).coerceIn(MIN_SPEED, MAX_SPEED)
    }

    companion object {
        const val MIN_SPEED = 0.50f
        const val MAX_SPEED = 1.50f
        const val DEFAULT_SPEED = 1.00f
    }
}

/** 开启专注勿扰前保存的系统勿扰策略与中断过滤级别，还原成功后才清除。 */
data class DndPolicyBackup(
    val interruptionFilter: Int,
    val priorityCategories: Int,
    val priorityCallSenders: Int,
    val priorityMessageSenders: Int,
    val suppressedVisualEffects: Int,
    val priorityConversationSenders: Int,
)

data class ActiveSessionSnapshot(
    val sessionId: Long,
    val mode: FocusMode,
    val startTimestampMs: Long,
    val endTimestampMs: Long,
    val plannedDurationMin: Int,
    val spaceId: Long?,
    val previousDndFilter: Int,
    val statusBarDisabledByApp: Boolean,
    val activeResources: List<VaultResourceItem> = emptyList(),
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs >= endTimestampMs
}

class UserPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.zenPrefsDataStore

    private object Keys {
        val LAST_MODE = stringPreferencesKey("last_mode")
        val LAST_DURATION_MIN = intPreferencesKey("last_duration_min")
        val LAST_SPACE_ID = longPreferencesKey("last_space_id")
        val SELECTED_QUOTE_TEXT = stringPreferencesKey("selected_quote_text")
        val AMBIENT_ENABLED = booleanPreferencesKey("ambient_enabled")
        val AMBIENT_TRACK_ID = stringPreferencesKey("ambient_track_id")
        val AMBIENT_VOLUME = floatPreferencesKey("ambient_volume")
        val AMBIENT_SPEED_MAP = stringPreferencesKey("ambient_speed_map")
        val NIGHT_AUTO_ZEN_ENABLED = booleanPreferencesKey("night_auto_zen_enabled")
        val THEME_ID = stringPreferencesKey("zen_theme_id")
        val SPEED_SLIDER_STYLE = stringPreferencesKey("speed_slider_style")

        // 专注资料匣与视频权限
        val ALLOW_VIDEO_NORMAL_SUPER_ZEN = booleanPreferencesKey("allow_video_normal_super_zen")
        val VAULT_PRESELECTED_JSON = stringPreferencesKey("vault_preselected_json")
        val VAULT_ACTIVE_JSON = stringPreferencesKey("vault_active_json")
        val VAULT_PROGRESS_JSON = stringPreferencesKey("vault_progress_json")
        val NOTE_UNLOCK_POLICY = stringPreferencesKey("note_unlock_policy")
        val READER_KEEP_SCREEN_ON = booleanPreferencesKey("reader_keep_screen_on")

        // 超禅清心便签暂存（进程被杀/重启可恢复）
        val ACTIVE_NOTE_SESSION_ID = longPreferencesKey("active_note_session_id")
        val ACTIVE_NOTE_TEXT = stringPreferencesKey("active_note_text")

        val ACTIVE_SESSION_ID = longPreferencesKey("active_session_id")
        val ACTIVE_MODE = stringPreferencesKey("active_mode")
        val ACTIVE_START_TS = longPreferencesKey("active_start_ts")
        val ACTIVE_END_TS = longPreferencesKey("active_end_ts")
        val ACTIVE_DURATION_MIN = intPreferencesKey("active_duration_min")
        val ACTIVE_SPACE_ID = longPreferencesKey("active_space_id")
        val PREVIOUS_DND_FILTER = intPreferencesKey("previous_dnd_filter")
        val STATUS_BAR_DISABLED = booleanPreferencesKey("status_bar_disabled_by_app")

        val DND_BACKUP_FILTER = intPreferencesKey("dnd_backup_filter")
        val DND_BACKUP_CATEGORIES = intPreferencesKey("dnd_backup_categories")
        val DND_BACKUP_CALL_SENDERS = intPreferencesKey("dnd_backup_call_senders")
        val DND_BACKUP_MESSAGE_SENDERS = intPreferencesKey("dnd_backup_message_senders")
        val DND_BACKUP_SUPPRESSED_EFFECTS = intPreferencesKey("dnd_backup_suppressed_effects")
        val DND_BACKUP_CONVERSATION_SENDERS = intPreferencesKey("dnd_backup_conversation_senders")
    }

    val userPrefsFlow: Flow<UserPrefs> = dataStore.data.map { prefs ->
        UserPrefs(
            lastMode = FocusMode.fromNameOrDefault(prefs[Keys.LAST_MODE]),
            lastDurationMinutes = (prefs[Keys.LAST_DURATION_MIN] ?: 25).coerceIn(1, 72 * 60),
            lastSpaceId = prefs[Keys.LAST_SPACE_ID],
            selectedQuoteText = prefs[Keys.SELECTED_QUOTE_TEXT] ?: "此刻只做一件事。",
            ambientEnabled = prefs[Keys.AMBIENT_ENABLED] ?: false,
            ambientTrackId = prefs[Keys.AMBIENT_TRACK_ID]?.takeIf { it.isNotBlank() } ?: AmbientTrack.RAIN.id,
            ambientVolume = (prefs[Keys.AMBIENT_VOLUME] ?: 0.65f).coerceIn(0f, 1f),
            ambientSpeedMap = decodeSpeedMap(prefs[Keys.AMBIENT_SPEED_MAP]),
            nightAutoZenEnabled = prefs[Keys.NIGHT_AUTO_ZEN_ENABLED] ?: false,
            themeId = ZenThemeId.fromIdOrDefault(prefs[Keys.THEME_ID]),
            speedSliderStyle = SpeedSliderStyle.fromIdOrDefault(prefs[Keys.SPEED_SLIDER_STYLE]),
            allowVideoInNormalSuperZen = prefs[Keys.ALLOW_VIDEO_NORMAL_SUPER_ZEN] ?: false,
            vaultPreselectedResources = VaultCodec.decodeItems(prefs[Keys.VAULT_PRESELECTED_JSON]),
            vaultProgressMap = VaultCodec.decodeProgressMap(prefs[Keys.VAULT_PROGRESS_JSON]),
            noteUnlockPolicy = NoteUnlockPolicy.fromIdOrDefault(prefs[Keys.NOTE_UNLOCK_POLICY]),
            readerKeepScreenOn = prefs[Keys.READER_KEEP_SCREEN_ON] ?: true,
        )
    }

    val activeSessionFlow: Flow<ActiveSessionSnapshot?> = dataStore.data.map { prefs ->
        parseActiveSnapshot(prefs)
    }

    val activeNoteStateFlow: Flow<Pair<Long?, String>> = dataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_NOTE_SESSION_ID] to (prefs[Keys.ACTIVE_NOTE_TEXT] ?: "")
    }

    suspend fun getActiveSessionOnce(): ActiveSessionSnapshot? {
        return parseActiveSnapshot(dataStore.data.first())
    }

    suspend fun getUserPrefsOnce(): UserPrefs = userPrefsFlow.first()

    suspend fun isStatusBarDisabledFlagSet(): Boolean {
        return dataStore.data.first()[Keys.STATUS_BAR_DISABLED] ?: false
    }

    suspend fun isNightAutoZenEnabledOnce(): Boolean {
        return dataStore.data.first()[Keys.NIGHT_AUTO_ZEN_ENABLED] ?: false
    }

    private fun parseActiveSnapshot(prefs: Preferences): ActiveSessionSnapshot? {
        val sessionId = prefs[Keys.ACTIVE_SESSION_ID] ?: return null
        val endTs = prefs[Keys.ACTIVE_END_TS] ?: return null
        return ActiveSessionSnapshot(
            sessionId = sessionId,
            mode = FocusMode.fromNameOrDefault(prefs[Keys.ACTIVE_MODE]),
            startTimestampMs = prefs[Keys.ACTIVE_START_TS] ?: System.currentTimeMillis(),
            endTimestampMs = endTs,
            plannedDurationMin = prefs[Keys.ACTIVE_DURATION_MIN] ?: 25,
            spaceId = prefs[Keys.ACTIVE_SPACE_ID],
            previousDndFilter = prefs[Keys.PREVIOUS_DND_FILTER] ?: -1,
            statusBarDisabledByApp = prefs[Keys.STATUS_BAR_DISABLED] ?: false,
            activeResources = VaultCodec.decodeItems(prefs[Keys.VAULT_ACTIVE_JSON]),
        )
    }

    suspend fun setLastMode(mode: FocusMode) {
        dataStore.edit { it[Keys.LAST_MODE] = mode.name }
    }

    suspend fun setLastDurationMinutes(minutes: Int) {
        dataStore.edit { it[Keys.LAST_DURATION_MIN] = minutes.coerceIn(1, 72 * 60) }
    }

    suspend fun setLastSpaceId(spaceId: Long?) {
        dataStore.edit {
            if (spaceId == null) it.remove(Keys.LAST_SPACE_ID) else it[Keys.LAST_SPACE_ID] = spaceId
        }
    }

    suspend fun setSelectedQuoteText(text: String) {
        dataStore.edit { it[Keys.SELECTED_QUOTE_TEXT] = text }
    }

    suspend fun setAmbientEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.AMBIENT_ENABLED] = enabled }
    }

    suspend fun setAmbientTrackId(trackId: String) {
        dataStore.edit { it[Keys.AMBIENT_TRACK_ID] = trackId }
    }

    suspend fun setAmbientTrack(track: AmbientTrack) {
        setAmbientTrackId(track.id)
    }

    suspend fun setAmbientVolume(volume: Float) {
        dataStore.edit { it[Keys.AMBIENT_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setTrackSpeed(trackId: String, speed: Float) {
        val clamped = speed.coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED)
        dataStore.edit { prefs ->
            val map = decodeSpeedMap(prefs[Keys.AMBIENT_SPEED_MAP]).toMutableMap()
            map[trackId] = clamped
            prefs[Keys.AMBIENT_SPEED_MAP] = encodeSpeedMap(map)
        }
    }

    suspend fun setThemeId(themeId: ZenThemeId) {
        dataStore.edit { it[Keys.THEME_ID] = themeId.id }
    }

    suspend fun setSpeedSliderStyle(style: SpeedSliderStyle) {
        dataStore.edit { it[Keys.SPEED_SLIDER_STYLE] = style.id }
    }

    suspend fun setNightAutoZenEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NIGHT_AUTO_ZEN_ENABLED] = enabled }
    }

    suspend fun setAllowVideoInNormalSuperZen(allowed: Boolean) {
        dataStore.edit { it[Keys.ALLOW_VIDEO_NORMAL_SUPER_ZEN] = allowed }
    }

    suspend fun setNoteUnlockPolicy(policy: NoteUnlockPolicy) {
        dataStore.edit { it[Keys.NOTE_UNLOCK_POLICY] = policy.id }
    }

    suspend fun setReaderKeepScreenOn(keepOn: Boolean) {
        dataStore.edit { it[Keys.READER_KEEP_SCREEN_ON] = keepOn }
    }

    suspend fun setVaultPreselectedResources(items: List<VaultResourceItem>) {
        dataStore.edit {
            if (items.isEmpty()) {
                it.remove(Keys.VAULT_PRESELECTED_JSON)
            } else {
                it[Keys.VAULT_PRESELECTED_JSON] = VaultCodec.encodeItems(items)
            }
        }
    }

    suspend fun saveVaultProgress(uriString: String, progress: VaultProgress) {
        dataStore.edit { prefs ->
            val map = VaultCodec.decodeProgressMap(prefs[Keys.VAULT_PROGRESS_JSON]).toMutableMap()
            map[uriString] = progress
            prefs[Keys.VAULT_PROGRESS_JSON] = VaultCodec.encodeProgressMap(map)
        }
    }

    suspend fun setActiveSessionNote(sessionId: Long, text: String) {
        dataStore.edit {
            it[Keys.ACTIVE_NOTE_SESSION_ID] = sessionId
            it[Keys.ACTIVE_NOTE_TEXT] = text
        }
    }

    suspend fun getActiveSessionNoteOnce(sessionId: Long): String {
        val prefs = dataStore.data.first()
        val storedId = prefs[Keys.ACTIVE_NOTE_SESSION_ID]
        return if (storedId == sessionId) {
            (prefs[Keys.ACTIVE_NOTE_TEXT] ?: "").trim()
        } else {
            ""
        }
    }

    suspend fun saveActiveSession(snapshot: ActiveSessionSnapshot) {
        dataStore.edit {
            it[Keys.ACTIVE_SESSION_ID] = snapshot.sessionId
            it[Keys.ACTIVE_MODE] = snapshot.mode.name
            it[Keys.ACTIVE_START_TS] = snapshot.startTimestampMs
            it[Keys.ACTIVE_END_TS] = snapshot.endTimestampMs
            it[Keys.ACTIVE_DURATION_MIN] = snapshot.plannedDurationMin
            if (snapshot.spaceId != null) {
                it[Keys.ACTIVE_SPACE_ID] = snapshot.spaceId
            } else {
                it.remove(Keys.ACTIVE_SPACE_ID)
            }
            it[Keys.PREVIOUS_DND_FILTER] = snapshot.previousDndFilter
            it[Keys.STATUS_BAR_DISABLED] = snapshot.statusBarDisabledByApp
            if (snapshot.activeResources.isEmpty()) {
                it.remove(Keys.VAULT_ACTIVE_JSON)
            } else {
                it[Keys.VAULT_ACTIVE_JSON] = VaultCodec.encodeItems(snapshot.activeResources)
            }
        }
    }

    suspend fun getDndPolicyBackup(): DndPolicyBackup? {
        val prefs = dataStore.data.first()
        val filter = prefs[Keys.DND_BACKUP_FILTER] ?: return null
        return DndPolicyBackup(
            interruptionFilter = filter,
            priorityCategories = prefs[Keys.DND_BACKUP_CATEGORIES] ?: 0,
            priorityCallSenders = prefs[Keys.DND_BACKUP_CALL_SENDERS] ?: 0,
            priorityMessageSenders = prefs[Keys.DND_BACKUP_MESSAGE_SENDERS] ?: 0,
            suppressedVisualEffects = prefs[Keys.DND_BACKUP_SUPPRESSED_EFFECTS] ?: -1,
            priorityConversationSenders = prefs[Keys.DND_BACKUP_CONVERSATION_SENDERS] ?: -1,
        )
    }

    suspend fun saveDndPolicyBackup(backup: DndPolicyBackup) {
        dataStore.edit {
            it[Keys.DND_BACKUP_CATEGORIES] = backup.priorityCategories
            it[Keys.DND_BACKUP_CALL_SENDERS] = backup.priorityCallSenders
            it[Keys.DND_BACKUP_MESSAGE_SENDERS] = backup.priorityMessageSenders
            it[Keys.DND_BACKUP_SUPPRESSED_EFFECTS] = backup.suppressedVisualEffects
            it[Keys.DND_BACKUP_CONVERSATION_SENDERS] = backup.priorityConversationSenders
            // 最后写入过滤级别：它存在即代表备份完整
            it[Keys.DND_BACKUP_FILTER] = backup.interruptionFilter
        }
    }

    suspend fun clearDndPolicyBackup() {
        dataStore.edit {
            it.remove(Keys.DND_BACKUP_FILTER)
            it.remove(Keys.DND_BACKUP_CATEGORIES)
            it.remove(Keys.DND_BACKUP_CALL_SENDERS)
            it.remove(Keys.DND_BACKUP_MESSAGE_SENDERS)
            it.remove(Keys.DND_BACKUP_SUPPRESSED_EFFECTS)
            it.remove(Keys.DND_BACKUP_CONVERSATION_SENDERS)
        }
    }

    suspend fun setStatusBarDisabledFlag(disabled: Boolean) {
        dataStore.edit { it[Keys.STATUS_BAR_DISABLED] = disabled }
    }

    suspend fun clearActiveSession() {
        dataStore.edit {
            it.remove(Keys.ACTIVE_SESSION_ID)
            it.remove(Keys.ACTIVE_MODE)
            it.remove(Keys.ACTIVE_START_TS)
            it.remove(Keys.ACTIVE_END_TS)
            it.remove(Keys.ACTIVE_DURATION_MIN)
            it.remove(Keys.ACTIVE_SPACE_ID)
            it.remove(Keys.PREVIOUS_DND_FILTER)
            it.remove(Keys.VAULT_ACTIVE_JSON)
            it.remove(Keys.ACTIVE_NOTE_SESSION_ID)
            it.remove(Keys.ACTIVE_NOTE_TEXT)
            // 保留 STATUS_BAR_DISABLED 标志，仅在 Shizuku 实际确认解锁状态栏后显式清零
        }
    }

    private fun decodeSpeedMap(raw: String?): Map<String, Float> {
        if (raw.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, Float>()
        raw.split(';').forEach { entry ->
            val idx = entry.indexOf('=')
            if (idx <= 0 || idx >= entry.lastIndex) return@forEach
            val key = entry.substring(0, idx)
            val value = entry.substring(idx + 1).toFloatOrNull() ?: return@forEach
            result[key] = value.coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED)
        }
        return result
    }

    private fun encodeSpeedMap(map: Map<String, Float>): String {
        return map.entries.joinToString(";") { (k, v) ->
            "$k=${String.format(Locale.US, "%.2f", v.coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED))}"
        }
    }
}
