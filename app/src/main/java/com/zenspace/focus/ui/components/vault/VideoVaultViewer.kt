package com.zenspace.focus.ui.components.vault

import android.app.Activity
import android.content.pm.ActivityInfo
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.delay
import java.util.Locale

private val VIDEO_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun VideoVaultViewer(
    item: VaultResourceItem,
    initialProgress: VaultProgress,
    onUpdateProgress: (VaultProgress) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val colors = ZenTheme.colors

    var isLandscapeFullscreen by remember { mutableStateOf(false) }
    var currentSpeed by remember(item.uriString) {
        mutableFloatStateOf(initialProgress.videoSpeed.coerceIn(0.5f, 2.0f))
    }

    val isLocalUri = remember(item.uriString) {
        val scheme = item.uri.scheme?.lowercase()
        scheme == "content" || scheme == "file"
    }

    val exoPlayer = remember(item.uriString) {
        ExoPlayer.Builder(context).build().apply {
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

    // 切换横竖屏时直接更改 Activity 方向，退出或关闭时强制恢复竖屏，绝不中断计时
    LaunchedEffect(isLandscapeFullscreen) {
        activity?.requestedOrientation = if (isLandscapeFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    // 每 2 秒自动记忆断点续播位置
    LaunchedEffect(exoPlayer) {
        while (true) {
            delay(2000L)
            if (isLocalUri && exoPlayer.currentPosition > 0L) {
                onUpdateProgress(
                    initialProgress.copy(
                        videoPositionMs = exoPlayer.currentPosition,
                        videoSpeed = currentSpeed,
                    )
                )
            }
        }
    }

    DisposableEffect(item.uriString) {
        onDispose {
            if (isLocalUri) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                onUpdateProgress(
                    initialProgress.copy(
                        videoPositionMs = pos,
                        videoSpeed = currentSpeed,
                    )
                )
            }
            exoPlayer.release()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .let { if (!isLandscapeFullscreen) it.statusBarsPadding().navigationBarsPadding() else it },
    ) {
        // 顶部栏：返回 + 文件名 + 倍速 + 横竖屏切换
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceSolid)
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
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        onClose()
                    },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "关闭视频", tint = colors.textPrimary)
                }
                Text(
                    text = item.displayName,
                    color = colors.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.14f))
                        .border(1.dp, colors.accent.copy(alpha = 0.35f), CircleShape)
                        .clickable {
                            val curIdx = VIDEO_SPEEDS.indexOfFirst { kotlin.math.abs(it - currentSpeed) < 0.05f }
                            val next = VIDEO_SPEEDS[(curIdx + 1) % VIDEO_SPEEDS.size]
                            currentSpeed = next
                            exoPlayer.setPlaybackSpeed(next)
                            onUpdateProgress(
                                initialProgress.copy(
                                    videoPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                                    videoSpeed = next,
                                )
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.2gx", currentSpeed),
                        color = colors.accentStrong,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(onClick = { isLandscapeFullscreen = !isLandscapeFullscreen }) {
                    Icon(
                        imageVector = if (isLandscapeFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = if (isLandscapeFullscreen) "退出横屏" else "横屏全屏",
                        tint = colors.textPrimary,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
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
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                    },
                )
            }
        }
    }
}
