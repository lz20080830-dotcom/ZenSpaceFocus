package com.zenspace.focus.ui.components.vault

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.View
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.service.FocusRuntimeState
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.delay
import java.util.Locale

private val VIDEO_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@OptIn(UnstableApi::class)
@Composable
fun VideoVaultViewer(
    item: VaultResourceItem,
    initialProgress: VaultProgress,
    isSuperZen: Boolean = false,
    keepScreenOn: Boolean = true,
    onUpdateProgress: (VaultProgress) -> Unit,
    onOpenQuickNote: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = ZenTheme.colors

    val latestProgress by rememberUpdatedState(initialProgress)
    val latestOnUpdateProgress by rememberUpdatedState(onUpdateProgress)

    var isLandscapeFullscreen by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var currentSpeed by remember(item.uriString) {
        mutableFloatStateOf(initialProgress.videoSpeed.coerceIn(0.5f, 2.0f))
    }

    val isLocalUri = remember(item.uriString) {
        val scheme = item.uri.scheme?.lowercase()
        scheme == "content" || scheme == "file"
    }

    val exoPlayer = remember(item.uriString) {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                if (isLocalUri) {
                    setMediaItem(MediaItem.fromUri(item.uri))
                    prepare()
                    if (initialProgress.videoPositionMs > 0L) {
                        seekTo(initialProgress.videoPositionMs)
                    }
                    setPlaybackSpeed(currentSpeed)
                    playWhenReady = true
                }
            }
    }

    // 播放时保持屏幕常亮，退出视频器自动恢复
    DisposableEffect(activity, keepScreenOn) {
        val window = activity?.window
        if (keepScreenOn && window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (keepScreenOn && window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // 与背景声景自动互斥：视频发声播放时自动暂停声景，暂停/关闭视频后自动恢复
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                FocusRuntimeState.setVideoPlaying(isPlaying)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                    FocusRuntimeState.setVideoPlaying(false)
                }
            }
        }
        exoPlayer.addListener(listener)
        FocusRuntimeState.setVideoPlaying(exoPlayer.isPlaying)
        onDispose {
            exoPlayer.removeListener(listener)
            FocusRuntimeState.setVideoPlaying(false)
        }
    }

    // 切后台、锁屏或接听电话时自动暂停视频并保存进度
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                if (exoPlayer.isPlaying) {
                    exoPlayer.pause()
                }
                FocusRuntimeState.setVideoPlaying(false)
                if (isLocalUri) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    latestOnUpdateProgress(
                        latestProgress.copy(
                            videoPositionMs = pos,
                            videoSpeed = currentSpeed,
                        )
                    )
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 切换横竖屏并控制全屏系统栏沉浸显隐
    DisposableEffect(isLandscapeFullscreen, isSuperZen) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        activity?.requestedOrientation = if (isLandscapeFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        if (isLandscapeFullscreen && controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else if (!isSuperZen && controller != null) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (!isSuperZen && controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // 仅在播放中且位置或倍速有变化时持久化进度，避免暂停时无意义刷写磁盘
    LaunchedEffect(exoPlayer) {
        var lastSavedPosMs = initialProgress.videoPositionMs
        var lastSavedSpeed = currentSpeed
        while (true) {
            delay(2000L)
            if (isLocalUri && exoPlayer.isPlaying) {
                val pos = exoPlayer.currentPosition
                if (pos > 0L && (kotlin.math.abs(pos - lastSavedPosMs) >= 1000L || currentSpeed != lastSavedSpeed)) {
                    lastSavedPosMs = pos
                    lastSavedSpeed = currentSpeed
                    latestOnUpdateProgress(
                        latestProgress.copy(
                            videoPositionMs = pos,
                            videoSpeed = currentSpeed,
                        )
                    )
                }
            }
        }
    }

    DisposableEffect(item.uriString) {
        onDispose {
            FocusRuntimeState.setVideoPlaying(false)
            if (isLocalUri) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                latestOnUpdateProgress(
                    latestProgress.copy(
                        videoPositionMs = pos,
                        videoSpeed = currentSpeed,
                    )
                )
            }
            exoPlayer.release()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    val topBarContent: @Composable (Boolean) -> Unit = { overlayMode ->
        val barBg = if (overlayMode) Color.Black.copy(alpha = 0.56f) else colors.surfaceSolid
        val barText = if (overlayMode) Color.White else colors.textPrimary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(barBg)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (isLandscapeFullscreen) {
                            isLandscapeFullscreen = false
                        } else {
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            onClose()
                        }
                    },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "关闭视频", tint = barText)
                }
                Text(
                    text = item.displayName,
                    color = barText,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onOpenQuickNote != null) {
                    IconButton(onClick = onOpenQuickNote) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = "速记便签",
                            tint = if (overlayMode) Color.White else colors.accentStrong,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = if (overlayMode) 0.28f else 0.14f))
                        .border(1.dp, colors.accent.copy(alpha = 0.45f), CircleShape)
                        .clickable {
                            val curIdx = VIDEO_SPEEDS.indexOfFirst { kotlin.math.abs(it - currentSpeed) < 0.05f }
                            val next = VIDEO_SPEEDS[(curIdx + 1) % VIDEO_SPEEDS.size]
                            currentSpeed = next
                            exoPlayer.setPlaybackSpeed(next)
                            latestOnUpdateProgress(
                                latestProgress.copy(
                                    videoPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                                    videoSpeed = next,
                                )
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.2gx", currentSpeed),
                        color = if (overlayMode) Color.White else colors.accentStrong,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(onClick = { isLandscapeFullscreen = !isLandscapeFullscreen }) {
                    Icon(
                        imageVector = if (isLandscapeFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = if (isLandscapeFullscreen) "退出横屏" else "横屏全屏",
                        tint = barText,
                    )
                }
            }
        }
    }

    if (isLandscapeFullscreen) {
        // 沉浸横屏模式：视频全画面铺满，顶部控制栏随播控显隐浮动覆盖
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            if (!isLocalUri) {
                Text(
                    text = "仅支持本地视频文件播放",
                    color = colors.danger,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                            setKeepScreenOn(keepScreenOn)
                            setControllerVisibilityListener(
                                PlayerView.ControllerVisibilityListener { visibility ->
                                    controlsVisible = (visibility == View.VISIBLE)
                                }
                            )
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                        view.keepScreenOn = keepScreenOn
                    },
                )
            }

            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
            ) {
                topBarContent(true)
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            topBarContent(false)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (!isLocalUri) {
                    Text(
                        text = "仅支持本地视频文件播放",
                        color = colors.danger,
                    )
                } else {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = true
                                setKeepScreenOn(keepScreenOn)
                                setControllerVisibilityListener(
                                    PlayerView.ControllerVisibilityListener { visibility ->
                                        controlsVisible = (visibility == View.VISIBLE)
                                    }
                                )
                            }
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) {
                                view.player = exoPlayer
                            }
                            view.keepScreenOn = keepScreenOn
                        },
                    )
                }
            }
        }
    }
}
