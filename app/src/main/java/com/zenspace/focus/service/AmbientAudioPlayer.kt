package com.zenspace.focus.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Log
import androidx.core.content.ContextCompat
import com.zenspace.focus.data.prefs.UserPrefs
import com.zenspace.focus.domain.model.SoundItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 离线自然氛围声与冥想音乐播放器（v2.1.2）：
 * - 双 MediaPlayer 等功率交叉淡化（Equal-Power Crossfade）实现真正无缝循环，
 *   不依赖 MediaPlayer.isLooping，彻底消除 vivo / Android 16 曲尾停顿间隙。
 * - 支持 0.50x – 1.50x 连续无级调速，音调锁定 pitch = 1.0f（API 23+ PlaybackParams，minSdk 31 全支持）。
 * - 循环监测基于实时 currentPosition / currentSpeed 计算墙钟剩余时间，拖动倍速时无缝适配不错位。
 */
class AmbientAudioPlayer(private val context: Context) {

    private val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false
    private var pausedByAudioFocus = false
    private var duckFactor: Float = 1f

    private var activePlayer: MediaPlayer? = null
    private var incomingPlayer: MediaPlayer? = null
    private var prepareJob: Job? = null
    private var loopWatchJob: Job? = null

    private var currentTrack: SoundItem? = null
    private var currentVolume: Float = 0.65f
    private var currentSpeed: Float = UserPrefs.DEFAULT_SPEED
    private var lastAppliedSpeed: Float = UserPrefs.DEFAULT_SPEED
    private var isEnabled: Boolean = false
    private var isCrossfading: Boolean = false
    private var crossfadeProgress: Float = 0f

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pausedByAudioFocus = true
                runCatching { if (activePlayer?.isPlaying == true) activePlayer?.pause() }
                runCatching { if (incomingPlayer?.isPlaying == true) incomingPlayer?.pause() }
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pausedByAudioFocus = true
                runCatching { if (activePlayer?.isPlaying == true) activePlayer?.pause() }
                runCatching { if (incomingPlayer?.isPlaying == true) incomingPlayer?.pause() }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                duckFactor = 0.25f
                applyLiveVolume()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                duckFactor = 1f
                applyLiveVolume()
                if (isEnabled && pausedByAudioFocus) {
                    pausedByAudioFocus = false
                    runCatching { if (activePlayer?.isPlaying == false) activePlayer?.start() }
                }
            }
        }
    }

    fun applyConfig(
        enabled: Boolean,
        track: SoundItem,
        volume: Float,
        speed: Float,
    ) {
        val clampedVol = volume.coerceIn(0f, 1f)
        val clampedSpeed = speed.coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED)
        currentVolume = clampedVol
        currentSpeed = clampedSpeed
        isEnabled = enabled

        if (!enabled) {
            stop()
            return
        }

        if ((activePlayer != null || prepareJob?.isActive == true) && currentTrack?.id == track.id) {
            applyLiveVolume()
            if (abs(clampedSpeed - lastAppliedSpeed) >= 0.005f) {
                applyLiveSpeed(clampedSpeed)
            }
            if (!pausedByAudioFocus) {
                runCatching {
                    if (activePlayer?.isPlaying == false) {
                        activePlayer?.start()
                    }
                }
            }
            return
        }

        startTrack(track, clampedVol, clampedSpeed)
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .setWillPauseWhenDucked(false)
            .build()
        audioFocusRequest = req
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        audioFocusRequest?.let { req ->
            runCatching { audioManager?.abandonAudioFocusRequest(req) }
        }
        audioFocusRequest = null
        pausedByAudioFocus = false
        duckFactor = 1f
    }

    private fun registerNoisyReceiverIfNeeded() {
        if (noisyReceiverRegistered) return
        runCatching {
            ContextCompat.registerReceiver(
                context.applicationContext,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiverIfNeeded() {
        if (!noisyReceiverRegistered) return
        runCatching {
            context.applicationContext.unregisterReceiver(noisyReceiver)
        }
        noisyReceiverRegistered = false
    }

    private fun startTrack(track: SoundItem, volume: Float, speed: Float) {
        stop()
        isEnabled = true
        currentTrack = track
        currentVolume = volume
        currentSpeed = speed
        lastAppliedSpeed = speed
        if (!requestAudioFocus()) {
            Log.w(TAG, "Audio focus not granted for track ${track.id}")
            return
        }
        registerNoisyReceiverIfNeeded()
        prepareJob = playerScope.launch {
            val effVol = (currentVolume * duckFactor).coerceIn(0f, 1f)
            val player = createPreparedPlayer(track.rawResId, effVol) ?: return@launch
            if (!isActive || !isEnabled || currentTrack?.id != track.id) {
                releasePlayerQuietly(player)
                return@launch
            }
            activePlayer = player
            isCrossfading = false
            crossfadeProgress = 0f
            runCatching {
                player.setVolume((currentVolume * duckFactor).coerceIn(0f, 1f), (currentVolume * duckFactor).coerceIn(0f, 1f))
                player.start()
                applyPlaybackParams(player, currentSpeed)
                lastAppliedSpeed = currentSpeed
            }.onFailure {
                Log.w(TAG, "Failed to start track ${track.id}", it)
                stop()
                return@launch
            }
            startGaplessWatchLoop(track)
        }
    }

    private fun startGaplessWatchLoop(track: SoundItem) {
        loopWatchJob?.cancel()
        loopWatchJob = playerScope.launch {
            while (isActive && isEnabled && currentTrack?.id == track.id) {
                val primary = activePlayer ?: break
                val durationMs = runCatching { primary.duration }.getOrDefault(0)
                val positionMs = runCatching { primary.currentPosition }.getOrDefault(0)
                val playing = runCatching { primary.isPlaying }.getOrDefault(false)

                if (durationMs <= 0) {
                    delay(WATCH_INTERVAL_MS)
                    continue
                }

                // 交叉淡化时长：标准 2.5 秒；极短曲目自动缩减为曲长的 1/4，最低 600ms
                val crossfadeWallMs = (durationMs / 4L).coerceIn(MIN_CROSSFADE_MS, TARGET_CROSSFADE_MS)
                val safeSpeed = currentSpeed.coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED)
                val remainingWallMs = ((durationMs - positionMs).coerceAtLeast(0) / safeSpeed).toLong()

                if (pausedByAudioFocus) {
                    delay(500L)
                } else if (!playing || remainingWallMs <= crossfadeWallMs) {
                    performCrossfadeSwap(track, crossfadeWallMs)
                } else {
                    val sleepMs = (remainingWallMs - crossfadeWallMs).coerceIn(WATCH_INTERVAL_MS, 2500L)
                    delay(sleepMs)
                }
            }
        }
    }

    private suspend fun performCrossfadeSwap(track: SoundItem, crossfadeWallMs: Long) {
        val outgoing = activePlayer ?: return
        val next = createPreparedPlayer(track.rawResId, initialVolume = 0f) ?: run {
            // 兜底：若创建新播放器失败，直接复位当前播放器继续播
            runCatching {
                outgoing.seekTo(0)
                outgoing.start()
            }
            return
        }

        incomingPlayer = next
        isCrossfading = true
        crossfadeProgress = 0f

        val started = runCatching {
            next.setVolume(0f, 0f)
            next.start()
            applyPlaybackParams(next, currentSpeed)
            true
        }.getOrDefault(false)

        if (!started) {
            releasePlayerQuietly(next)
            incomingPlayer = null
            isCrossfading = false
            return
        }

        val steps = (crossfadeWallMs / CROSSFADE_STEP_MS).toInt().coerceAtLeast(10)
        val stepDelay = (crossfadeWallMs / steps).coerceAtLeast(25L)

        for (step in 1..steps) {
            if (!isEnabled || currentTrack?.id != track.id) {
                releasePlayerQuietly(next)
                incomingPlayer = null
                isCrossfading = false
                return
            }
            val t = step.toFloat() / steps.toFloat()
            crossfadeProgress = t
            applyCrossfadeGains(outgoing, next, t)
            delay(stepDelay)
        }

        // 交叉淡化完成：新播放器转正，旧播放器平滑释放
        val finalVol = (currentVolume * duckFactor).coerceIn(0f, 1f)
        runCatching { next.setVolume(finalVol, finalVol) }
        activePlayer = next
        incomingPlayer = null
        isCrossfading = false
        crossfadeProgress = 0f
        releasePlayerQuietly(outgoing)
    }

    private fun applyLiveVolume() {
        val effective = (currentVolume * duckFactor).coerceIn(0f, 1f)
        if (isCrossfading && activePlayer != null && incomingPlayer != null) {
            applyCrossfadeGains(activePlayer!!, incomingPlayer!!, crossfadeProgress)
        } else {
            runCatching {
                activePlayer?.setVolume(effective, effective)
            }
        }
    }

    private fun applyCrossfadeGains(outgoing: MediaPlayer, incoming: MediaPlayer, t: Float) {
        val effective = (currentVolume * duckFactor).coerceIn(0f, 1f)
        // 等功率曲线：cos(t * PI/2) 与 sin(t * PI/2)，确保接缝总能量恒定无音量低谷
        val outGain = (cos(t * PI / 2.0) * effective).toFloat().coerceIn(0f, 1f)
        val inGain = (sin(t * PI / 2.0) * effective).toFloat().coerceIn(0f, 1f)
        runCatching { outgoing.setVolume(outGain, outGain) }
        runCatching { incoming.setVolume(inGain, inGain) }
    }

    private fun applyLiveSpeed(speed: Float) {
        lastAppliedSpeed = speed
        applyPlaybackParams(activePlayer, speed)
        applyPlaybackParams(incomingPlayer, speed)
    }

    private suspend fun createPreparedPlayer(rawResId: Int, initialVolume: Float): MediaPlayer? = withContext(Dispatchers.IO) {
        try {
            val afd = context.resources.openRawResourceFd(rawResId) ?: return@withContext null
            val player = MediaPlayer()
            try {
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                player.isLooping = false
                player.setVolume(initialVolume, initialVolume)
                player.prepare()
                if (!isActive) {
                    releasePlayerQuietly(player)
                    return@withContext null
                }
                player
            } catch (inner: Throwable) {
                runCatching { afd.close() }
                releasePlayerQuietly(player)
                throw inner
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to prepare ambient track resId=$rawResId", e)
            null
        }
    }

    private fun applyPlaybackParams(player: MediaPlayer?, speed: Float) {
        if (player == null) return
        runCatching {
            val params = PlaybackParams()
                .setSpeed(speed.coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED))
                .setPitch(1.0f)
            player.playbackParams = params
        }.onFailure {
            Log.w(TAG, "Failed to apply PlaybackParams speed=$speed", it)
        }
    }

    fun stop() {
        prepareJob?.cancel()
        prepareJob = null
        loopWatchJob?.cancel()
        loopWatchJob = null
        isCrossfading = false
        crossfadeProgress = 0f
        releasePlayerQuietly(activePlayer)
        releasePlayerQuietly(incomingPlayer)
        activePlayer = null
        incomingPlayer = null
        currentTrack = null
        unregisterNoisyReceiverIfNeeded()
        abandonAudioFocus()
    }

    fun release() {
        isEnabled = false
        stop()
        playerScope.cancel()
    }

    private fun releasePlayerQuietly(player: MediaPlayer?) {
        if (player == null) return
        runCatching {
            if (player.isPlaying) {
                player.stop()
            }
        }
        runCatching { player.reset() }
        runCatching { player.release() }
    }

    companion object {
        private const val TAG = "AmbientAudioPlayer"
        private const val TARGET_CROSSFADE_MS = 2_500L
        private const val MIN_CROSSFADE_MS = 600L
        private const val WATCH_INTERVAL_MS = 180L
        private const val CROSSFADE_STEP_MS = 70L
    }
}
