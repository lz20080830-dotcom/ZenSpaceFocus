package com.zenspace.focus.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.zenspace.focus.MainActivity
import com.zenspace.focus.R
import com.zenspace.focus.ZenFocusApp
import com.zenspace.focus.data.prefs.ActiveSessionSnapshot
import com.zenspace.focus.domain.model.DurationDialMapper
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.domain.model.SoundLibrary
import com.zenspace.focus.domain.model.VaultCodec
import com.zenspace.focus.shizuku.AccessibilityRepairResult
import com.zenspace.focus.shizuku.ShizukuStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 专注前台服务：
 * - 基于持久化结束时间戳驱动倒计时，不依赖界面存活
 * - 维护常驻通知、勿扰模式开关与还原、氛围声播放、超禅 Shizuku 锁与降级保护
 * - 内置无障碍服务真实绑定态巡检：基于 `FocusAccessibilityService.isServiceBound`，
 *   即使 vivo 系统开关仍显示开启但后台已回收进程，也能立即触发声音与高优通知告警
 * - 防篡改保护：活跃超禅期间拒绝任何提前终止或缩短时长的覆盖请求
 */
class FocusForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickerJob: Job? = null
    private var ambientObserveJob: Job? = null
    private val sessionMutex = Mutex()
    private val isCompleting = AtomicBoolean(false)
    @Volatile
    private var latestStartId: Int = -1

    private lateinit var audioPlayer: AmbientAudioPlayer
    private lateinit var overlayManager: SuperZenOverlayManager

    private var lastAccessibilityAlertElapsedMs: Long = 0L
    private var lastAccessibilityAutoRepairElapsedMs: Long = 0L
    private val isAutoRepairingAccessibility = AtomicBoolean(false)
    private var accessibilityWasDown: Boolean = false

    private val app: ZenFocusApp
        get() = application as ZenFocusApp

    override fun onCreate() {
        super.onCreate()
        audioPlayer = AmbientAudioPlayer(this)
        overlayManager = SuperZenOverlayManager(this)
        createNotificationChannels()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        when (intent?.action) {
            ACTION_START -> {
                val mode = FocusMode.fromNameOrDefault(intent.getStringExtra(EXTRA_MODE))
                val durationMin = intent.getIntExtra(EXTRA_DURATION_MIN, 25).coerceIn(1, 72 * 60)
                val spaceId = intent.getLongExtra(EXTRA_SPACE_ID, -1L).takeIf { it > 0L }
                val approxEndTs = System.currentTimeMillis() + durationMin * 60_000L
                startForegroundSafe(buildNotification("${mode.displayName}进行中", durationMin * 60_000L, approxEndTs))
                serviceScope.launch {
                    sessionMutex.withLock { beginNewSession(mode, durationMin, spaceId) }
                }
            }
            ACTION_START_UNTIL -> {
                val mode = FocusMode.fromNameOrDefault(intent.getStringExtra(EXTRA_MODE))
                val endTs = intent.getLongExtra(EXTRA_END_TIMESTAMP_MS, 0L)
                val spaceId = intent.getLongExtra(EXTRA_SPACE_ID, -1L).takeIf { it > 0L }
                val isNightAutoZen = intent.getBooleanExtra(EXTRA_IS_NIGHT_AUTO_ZEN, false)
                val remaining = (endTs - System.currentTimeMillis()).coerceAtLeast(60_000L)
                startForegroundSafe(buildNotification("${mode.displayName}进行中", remaining, endTs))
                serviceScope.launch {
                    sessionMutex.withLock { beginNewSessionUntil(mode, endTs, spaceId, isNightAutoZen) }
                }
            }
            ACTION_RESTORE -> {
                startForegroundSafe(buildNotification("正在恢复专注状态", 0L))
                serviceScope.launch {
                    sessionMutex.withLock { restoreExistingSession() }
                }
            }
            ACTION_STOP_LIGHT_ZEN -> {
                serviceScope.launch {
                    sessionMutex.withLock { stopLightZenEarly() }
                }
            }
            else -> {
                startForegroundSafe(buildNotification("正在恢复专注状态", 0L))
                serviceScope.launch {
                    sessionMutex.withLock { restoreExistingSession() }
                }
            }
        }
        return START_STICKY
    }

    private suspend fun beginNewSession(mode: FocusMode, durationMin: Int, spaceId: Long?) {
        val existing = app.repository.prefs.getActiveSessionOnce()
        if (existing != null && !existing.isExpired() && existing.mode == FocusMode.SUPER_ZEN) {
            Log.w(TAG, "Refused to overwrite an active Super Zen session")
            activateSessionRuntime(existing)
            return
        }
        val previousDnd = if (existing != null && !existing.isExpired()) {
            app.repository.finishActiveSession(
                sessionId = existing.sessionId,
                isCompleted = false,
                actualEndTimeMs = System.currentTimeMillis(),
            )
            if (existing.previousDndFilter > 0) existing.previousDndFilter else enableFocusDnd()
        } else {
            enableFocusDnd()
        }
        val snapshot = app.repository.startNewSession(
            mode = mode,
            durationMinutes = durationMin,
            spaceId = spaceId,
            previousDndFilter = previousDnd,
        )
        activateSessionRuntime(snapshot)
    }

    private suspend fun beginNewSessionUntil(
        mode: FocusMode,
        endTimestampMs: Long,
        spaceId: Long?,
        isNightAutoZen: Boolean = false,
    ) {
        val existing = app.repository.prefs.getActiveSessionOnce()
        if (existing != null && !existing.isExpired()) {
            if (existing.mode == FocusMode.SUPER_ZEN && (mode != FocusMode.SUPER_ZEN || existing.endTimestampMs >= endTimestampMs)) {
                Log.w(TAG, "Refused to downgrade or shorten an active Super Zen session")
                activateSessionRuntime(existing)
                return
            }
        }

        val previousDnd = if (existing != null && !existing.isExpired()) {
            app.repository.finishActiveSession(
                sessionId = existing.sessionId,
                isCompleted = false,
                actualEndTimeMs = System.currentTimeMillis(),
            )
            if (existing.previousDndFilter > 0) existing.previousDndFilter else enableFocusDnd()
        } else {
            enableFocusDnd()
        }

        val snapshot = app.repository.startNewSessionUntil(
            mode = mode,
            endTimestampMs = endTimestampMs,
            spaceId = spaceId,
            previousDndFilter = previousDnd,
            isNightAutoZen = isNightAutoZen,
        )
        activateSessionRuntime(snapshot)
    }

    private suspend fun restoreExistingSession() {
        val snapshot = app.repository.prefs.getActiveSessionOnce()
        if (snapshot == null) {
            cleanupAndStopSelf()
            return
        }
        if (snapshot.isExpired()) {
            completeSessionAndRelease(snapshot, isCompleted = true)
            return
        }
        enableFocusDnd(sessionAlreadyEnabled = snapshot.previousDndFilter > 0)
        activateSessionRuntime(snapshot)
    }

    private suspend fun activateSessionRuntime(snapshot: ActiveSessionSnapshot) {
        isCompleting.set(false)
        NightReminderOverlayManager.dismiss()
        val allowedPackages = if (snapshot.mode == FocusMode.LIGHT_ZEN && snapshot.spaceId != null) {
            app.repository.getPackagesForSpaceOnce(snapshot.spaceId)
        } else {
            emptySet()
        }

        var shizukuLocked = false
        var overlayActive = false
        if (snapshot.mode == FocusMode.SUPER_ZEN) {
            shizukuLocked = app.shizukuController.setStatusBarDisabled(true)
            if (shizukuLocked) {
                app.repository.prefs.setStatusBarDisabledFlag(true)
            } else {
                overlayActive = overlayManager.showStatusBarShield()
            }
        }

        val remaining = (snapshot.endTimestampMs - System.currentTimeMillis()).coerceAtLeast(0L)
        FocusRuntimeState.update {
            ActiveFocusUiState(
                isActive = true,
                sessionId = snapshot.sessionId,
                mode = snapshot.mode,
                endTimestampMs = snapshot.endTimestampMs,
                remainingMs = remaining,
                plannedDurationMin = snapshot.plannedDurationMin,
                spaceId = snapshot.spaceId,
                allowedPackages = allowedPackages,
                activeResources = snapshot.activeResources,
                shizukuLockActive = shizukuLocked,
                fallbackOverlayActive = overlayActive,
            )
        }

        startObservingAmbientSettings()
        startCountdownLoop(snapshot)
    }

    private fun startObservingAmbientSettings() {
        ambientObserveJob?.cancel()
        ambientObserveJob = serviceScope.launch {
            combine(
                app.repository.prefs.userPrefsFlow,
                FocusRuntimeState.isVideoPlaying,
            ) { prefs, videoPlaying -> prefs to videoPlaying }.collect { (prefs, videoPlaying) ->
                val soundItem = SoundLibrary.findByIdOrDefault(this@FocusForegroundService, prefs.ambientTrackId)
                audioPlayer.applyConfig(
                    enabled = prefs.ambientEnabled && !videoPlaying,
                    track = soundItem,
                    volume = prefs.ambientVolume,
                    speed = prefs.speedForTrack(soundItem.id),
                )
            }
        }
    }

    private fun startCountdownLoop(snapshot: ActiveSessionSnapshot) {
        tickerJob?.cancel()
        var tickCount = 0
        var lastNotifiedMinute = -1L
        tickerJob = serviceScope.launch {
            // 启动瞬间同步一次原生系统倒计时通知，此后按分钟节流刷新以降低长时间超禅功耗
            val initialRemaining = (snapshot.endTimestampMs - System.currentTimeMillis()).coerceAtLeast(0L)
            if (initialRemaining > 0L) {
                updateNotification("${snapshot.mode.displayName}进行中", initialRemaining, snapshot.endTimestampMs)
                lastNotifiedMinute = initialRemaining / 60_000L
            }
            while (isActive) {
                val now = System.currentTimeMillis()
                val remaining = snapshot.endTimestampMs - now
                if (remaining <= 0L) {
                    FocusRuntimeState.update { it.copy(remainingMs = 0L) }
                    // 在独立的 NonCancellable 协程中执行收尾，严禁在 tickerJob 内部自我 cancel 导致跳过清理
                    serviceScope.launch(NonCancellable) {
                        completeSessionAndRelease(snapshot, isCompleted = true)
                    }
                    break
                }
                FocusRuntimeState.update { it.copy(remainingMs = remaining) }
                val currentMinute = remaining / 60_000L
                if (currentMinute != lastNotifiedMinute) {
                    lastNotifiedMinute = currentMinute
                    updateNotification("${snapshot.mode.displayName}进行中", remaining, snapshot.endTimestampMs)
                }

                // 每 5 秒巡检一次无障碍真实绑定态，防 vivo 后台悄悄回收无障碍
                if (tickCount % 5 == 0) {
                    checkAccessibilityWatchdog()
                }
                tickCount++
                delay(remaining.coerceIn(50L, 1000L))
            }
        }
    }

    private fun checkAccessibilityWatchdog() {
        val liveBound = FocusAccessibilityService.isServiceBound.get()
        if (liveBound) {
            if (accessibilityWasDown) {
                accessibilityWasDown = false
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(ALERT_NOTIFICATION_ID)
            }
            return
        }

        accessibilityWasDown = true
        if (isAutoRepairingAccessibility.get()) return
        val elapsed = SystemClock.elapsedRealtime()
        if (elapsed - lastAccessibilityAutoRepairElapsedMs >= 30_000L) {
            if (isAutoRepairingAccessibility.compareAndSet(false, true)) {
                lastAccessibilityAutoRepairElapsedMs = elapsed
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        val shizukuReady = app.shizukuController.refreshStatus() == ShizukuStatus.READY
                        if (shizukuReady) {
                            val result = app.shizukuController.repairAccessibilityService()
                            if (result == AccessibilityRepairResult.REPAIRED ||
                                result == AccessibilityRepairResult.ALREADY_BOUND
                            ) {
                                accessibilityWasDown = false
                                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                                nm?.cancel(ALERT_NOTIFICATION_ID)
                                return@launch
                            }
                        }
                        withContext(Dispatchers.Main.immediate) {
                            triggerAccessibilityLostAlertThrottled()
                        }
                    } catch (t: Throwable) {
                        Log.w(TAG, "Auto accessibility repair failed", t)
                        withContext(Dispatchers.Main.immediate) {
                            triggerAccessibilityLostAlertThrottled()
                        }
                    } finally {
                        isAutoRepairingAccessibility.set(false)
                    }
                }
            }
            return
        }

        triggerAccessibilityLostAlertThrottled()
    }

    private fun triggerAccessibilityLostAlertThrottled() {
        val elapsed = SystemClock.elapsedRealtime()
        if (elapsed - lastAccessibilityAlertElapsedMs < 60_000L) return
        lastAccessibilityAlertElapsedMs = elapsed

        postAccessibilityLostAlert()
        playAccessibilityLostChime()
    }

    private fun postAccessibilityLostAlert() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val settingsIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pi = PendingIntent.getActivity(
            this,
            ALERT_NOTIFICATION_ID,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_zen_notification)
            .setContentTitle("无障碍守护已掉线")
            .setContentText("检测到无障碍服务已被系统解绑或关闭，点击前往重新开启「禅静空间专注守护」。")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(ALERT_NOTIFICATION_ID, notification)
    }

    private fun playAccessibilityLostChime() {
        serviceScope.launch(Dispatchers.IO) {
            var player: MediaPlayer? = null
            runCatching {
                val afd = resources.openRawResourceFd(R.raw.alert_accessibility_lost) ?: return@launch
                player = MediaPlayer()
                afd.use { fd ->
                    player!!.apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                        setOnCompletionListener { it.release() }
                        setOnErrorListener { mp, _, _ ->
                            mp.release()
                            true
                        }
                        prepare()
                        setVolume(0.85f, 0.85f)
                        start()
                    }
                }
            }.onFailure {
                runCatching { player?.release() }
                Log.w(TAG, "Failed to play accessibility lost chime", it)
            }
        }
    }

    private suspend fun stopLightZenEarly() {
        val snapshot = app.repository.prefs.getActiveSessionOnce() ?: run {
            FocusRuntimeState.clear()
            cleanupAndStopSelf()
            return
        }
        if (snapshot.mode == FocusMode.SUPER_ZEN && !snapshot.isExpired()) {
            Log.w(TAG, "Ignored early exit attempt during Super Zen")
            return
        }
        completeSessionAndRelease(snapshot, isCompleted = false)
    }

    private suspend fun completeSessionAndRelease(
        snapshot: ActiveSessionSnapshot,
        isCompleted: Boolean,
    ) {
        if (!isCompleting.compareAndSet(false, true)) return
        withContext(NonCancellable) {
            try {
                tickerJob?.cancel()
                tickerJob = null
                ambientObserveJob?.cancel()
                ambientObserveJob = null
                audioPlayer.stop()
                overlayManager.hideStatusBarShield()

                runCatching {
                    val needUnlockStatusBar = snapshot.mode == FocusMode.SUPER_ZEN ||
                        app.repository.prefs.isStatusBarDisabledFlagSet()
                    if (needUnlockStatusBar) {
                        val unlocked = withTimeoutOrNull(3500L) {
                            app.shizukuController.setStatusBarDisabled(false)
                        } ?: false
                        if (unlocked || !app.repository.prefs.isStatusBarDisabledFlagSet()) {
                            app.repository.prefs.setStatusBarDisabledFlag(false)
                        } else {
                            Log.w(TAG, "Status bar unlock unconfirmed; keeping flag for next Shizuku recovery")
                        }
                    }
                }.onFailure {
                    Log.w(TAG, "Failed to unlock status bar cleanly", it)
                }

                runCatching {
                    restoreDnd(snapshot.previousDndFilter)
                }.onFailure {
                    Log.w(TAG, "Failed to restore DND", it)
                }

                runCatching {
                    app.repository.finishActiveSession(
                        sessionId = snapshot.sessionId,
                        isCompleted = isCompleted,
                        actualEndTimeMs = System.currentTimeMillis(),
                    )
                }.onFailure {
                    Log.w(TAG, "Failed to persist finished session", it)
                }

                // 专注结束后自动清理资料匣本地临时缓存（vault_txt / vault_epub）
                runCatching {
                    withContext(Dispatchers.IO) {
                        VaultCodec.cleanVaultCaches(applicationContext)
                    }
                }.onFailure {
                    Log.w(TAG, "Failed to clean vault cache", it)
                }
            } finally {
                FocusRuntimeState.clear()
                isCompleting.set(false)
                cleanupAndStopSelf()
            }
        }
    }

    private val dndPolicyManager by lazy { DndPolicyManager(this, app.repository.prefs) }

    private suspend fun enableFocusDnd(sessionAlreadyEnabled: Boolean = false): Int =
        dndPolicyManager.enableFocusDnd(sessionAlreadyEnabled)

    private suspend fun restoreDnd(previousFilter: Int) {
        if (!dndPolicyManager.restore(previousFilter)) {
            Log.w(TAG, "DND not fully restored; backup kept for the next recovery")
        }
    }

    private fun startForegroundSafe(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } catch (e: Throwable) {
                Log.w(TAG, "startForeground with MEDIA_PLAYBACK failed, falling back to SPECIAL_USE", e)
                try {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                    )
                } catch (fallbackError: Throwable) {
                    Log.e(TAG, "startForeground fallback failed, stopping service safely", fallbackError)
                    stopSelf()
                }
            }
        } else {
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (e: Throwable) {
                Log.e(TAG, "startForeground failed, stopping service safely", e)
                stopSelf()
            }
        }
    }

    private fun updateNotification(title: String, remainingMs: Long, endTimestampMs: Long = 0L) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(title, remainingMs, endTimestampMs))
    }

    private fun buildNotification(title: String, remainingMs: Long, endTimestampMs: Long = 0L): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val contentText = when {
            remainingMs >= 60_000L -> "专注守护中 · 剩余约 ${(remainingMs + 59_999L) / 60_000L} 分钟"
            remainingMs > 0L -> "专注守护中 · 剩余不足 1 分钟"
            else -> "正在同步计时…"
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_zen_notification)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (endTimestampMs > System.currentTimeMillis()) {
            builder
                .setWhen(endTimestampMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        }
        return builder.build()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val focusChannel = NotificationChannel(
            CHANNEL_ID,
            "专注倒计时",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "在专注期间持续显示剩余时间与状态"
            setShowBadge(false)
        }
        val alertChannel = NotificationChannel(
            ALERT_CHANNEL_ID,
            "无障碍掉线告警",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "当无障碍守护被系统关闭或解绑时发出声音与强通知提醒"
            enableVibration(true)
        }
        nm.createNotificationChannel(focusChannel)
        nm.createNotificationChannel(alertChannel)
    }

    private fun cleanupAndStopSelf() {
        audioPlayer.stop()
        overlayManager.hideStatusBarShield()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(ALERT_NOTIFICATION_ID)
        stopForeground(STOP_FOREGROUND_REMOVE)
        val sid = latestStartId
        if (sid > 0) {
            stopSelfResult(sid)
        } else {
            stopSelf()
        }
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        ambientObserveJob?.cancel()
        audioPlayer.release()
        overlayManager.hideStatusBarShield()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusForegroundService"
        private const val CHANNEL_ID = "zen_focus_channel"
        private const val ALERT_CHANNEL_ID = "zen_accessibility_alert_channel"
        private const val NOTIFICATION_ID = 2026
        private const val ALERT_NOTIFICATION_ID = 2028

        const val ACTION_START = "com.zenspace.focus.action.START"
        const val ACTION_START_UNTIL = "com.zenspace.focus.action.START_UNTIL"
        const val ACTION_RESTORE = "com.zenspace.focus.action.RESTORE"
        const val ACTION_STOP_LIGHT_ZEN = "com.zenspace.focus.action.STOP_LIGHT_ZEN"

        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_DURATION_MIN = "extra_duration_min"
        const val EXTRA_END_TIMESTAMP_MS = "extra_end_timestamp_ms"
        const val EXTRA_SPACE_ID = "extra_space_id"
        const val EXTRA_IS_NIGHT_AUTO_ZEN = "extra_is_night_auto_zen"

        fun startFocus(
            context: Context,
            mode: FocusMode,
            durationMinutes: Int,
            spaceId: Long?,
        ) {
            val intent = Intent(context, FocusForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_DURATION_MIN, durationMinutes)
                if (spaceId != null) putExtra(EXTRA_SPACE_ID, spaceId)
            }
            runCatching { context.startForegroundService(intent) }
                .onFailure { Log.w(TAG, "startFocus failed", it) }
        }

        fun startFocusUntil(
            context: Context,
            mode: FocusMode,
            endTimestampMs: Long,
            spaceId: Long?,
            isNightAutoZen: Boolean = false,
        ) {
            val intent = Intent(context, FocusForegroundService::class.java).apply {
                action = ACTION_START_UNTIL
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_END_TIMESTAMP_MS, endTimestampMs)
                if (spaceId != null) putExtra(EXTRA_SPACE_ID, spaceId)
                putExtra(EXTRA_IS_NIGHT_AUTO_ZEN, isNightAutoZen)
            }
            runCatching { context.startForegroundService(intent) }
                .onFailure { Log.w(TAG, "startFocusUntil failed", it) }
        }

        fun restoreFocus(context: Context) {
            val intent = Intent(context, FocusForegroundService::class.java).apply {
                action = ACTION_RESTORE
            }
            runCatching { context.startForegroundService(intent) }
                .onFailure { Log.w(TAG, "restoreFocus failed", it) }
        }

        fun stopLightZen(context: Context) {
            val intent = Intent(context, FocusForegroundService::class.java).apply {
                action = ACTION_STOP_LIGHT_ZEN
            }
            runCatching { context.startService(intent) }
                .onFailure { Log.w(TAG, "stopLightZen failed", it) }
        }
    }
}
