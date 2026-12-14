package com.zenspace.focus.service

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.zenspace.focus.domain.model.AmbientTrack

/**
 * 离线自然氛围声播放器（支持无缝循环、切换音轨与实时音量调节）。
 */
class AmbientAudioPlayer(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var currentTrack: AmbientTrack? = null
    private var currentVolume: Float = 0.65f
    private var isEnabled: Boolean = false

    fun applyConfig(enabled: Boolean, track: AmbientTrack, volume: Float) {
        currentVolume = volume.coerceIn(0f, 1f)
        isEnabled = enabled
        if (!enabled) {
            stop()
            return
        }
        if (mediaPlayer != null && currentTrack == track) {
            runCatching {
                mediaPlayer?.setVolume(currentVolume, currentVolume)
                if (mediaPlayer?.isPlaying == false) {
                    mediaPlayer?.start()
                }
            }
            return
        }
        startTrack(track, currentVolume)
    }

    private fun startTrack(track: AmbientTrack, volume: Float) {
        stop()
        try {
            val afd = context.resources.openRawResourceFd(track.rawResId) ?: return
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                isLooping = true
                setVolume(volume, volume)
                prepare()
                start()
            }
            mediaPlayer = player
            currentTrack = track
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to play ambient track ${track.id}", e)
            stop()
        }
    }

    fun stop() {
        runCatching {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.release()
            }
        }
        mediaPlayer = null
        currentTrack = null
    }

    companion object {
        private const val TAG = "AmbientAudioPlayer"
    }
}
