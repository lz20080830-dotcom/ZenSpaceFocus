package com.zenspace.focus.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zenspace.focus.R
import com.zenspace.focus.data.prefs.UserPrefs
import com.zenspace.focus.domain.model.AmbientTrack
import com.zenspace.focus.domain.model.DurationDialMapper
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.service.ActiveFocusUiState
import com.zenspace.focus.ui.components.AmbientSoundSheet
import com.zenspace.focus.ui.theme.ZenAmber
import com.zenspace.focus.ui.theme.ZenBackground
import com.zenspace.focus.ui.theme.ZenDanger
import com.zenspace.focus.ui.theme.ZenJade
import com.zenspace.focus.ui.theme.ZenMintStrong
import com.zenspace.focus.ui.theme.ZenOnAccent
import com.zenspace.focus.ui.theme.ZenSurfaceSolid
import com.zenspace.focus.ui.theme.ZenTextBright
import com.zenspace.focus.ui.theme.ZenTextPrimary
import com.zenspace.focus.ui.theme.ZenTextSecondary

@Composable
fun FocusActiveScreen(
    activeState: ActiveFocusUiState,
    prefs: UserPrefs,
    onExitLightZen: () -> Unit,
    onAmbientEnabledChange: (Boolean) -> Unit,
    onAmbientTrackChange: (AmbientTrack) -> Unit,
    onAmbientVolumeChange: (Float) -> Unit,
) {
    val context = LocalContext.current
    val isSuperZen = activeState.mode == FocusMode.SUPER_ZEN
    val accentColor = if (isSuperZen) ZenAmber else ZenMintStrong

    var showExitConfirm by remember { mutableStateOf(false) }
    var showAmbientSheet by remember { mutableStateOf(false) }

    // 超禅期间隐藏系统状态栏与导航栏，结束后自动还原
    DisposableEffect(isSuperZen) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (isSuperZen && controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // 超禅期间拦截应用内返回键
    BackHandler(enabled = isSuperZen) {
        // 故意吞掉返回事件
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenBackground),
    ) {
        // 雾间山谷暗调背景层
        Image(
            painter = painterResource(id = R.drawable.zen_valley_dawn),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.34f),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ZenBackground.copy(alpha = 0.72f),
                            ZenBackground.copy(alpha = 0.48f),
                            ZenBackground.copy(alpha = 0.90f),
                        ),
                    ),
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 48.dp),
        ) {
            // 顶部模式标识
            Column(
                modifier = Modifier.align(Alignment.TopCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f))
                        .border(1.dp, accentColor.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${activeState.mode.displayName}进行中",
                        color = accentColor,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }

                if (isSuperZen) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (activeState.shizukuLockActive) {
                            "Shizuku 强锁已生效 · 结束后自动解除"
                        } else {
                            "无障碍降级守护中（状态栏下拉限制已减弱）"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ZenTextSecondary,
                    )
                }
            }

            // 中央大字剩余时间 + 文案
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = DurationDialMapper.formatRemainingMillis(activeState.remainingMs),
                    fontSize = 64.sp,
                    fontWeight = FontWeight.ExtraLight,
                    color = ZenTextBright,
                    letterSpacing = 2.sp,
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = prefs.selectedQuoteText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Light,
                    color = ZenTextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            // 底部操作栏：氛围声 + 紧急拨号 / 退出按钮（仅轻禅显示）
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { showAmbientSheet = true },
                        shape = CircleShape,
                        modifier = Modifier.height(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = if (prefs.ambientEnabled) ZenMintStrong else ZenTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (prefs.ambientEnabled) prefs.ambientTrack.displayName else "氛围声",
                            color = ZenTextPrimary,
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(dialIntent)
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.height(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = null,
                            tint = ZenTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "紧急电话", color = ZenTextSecondary)
                    }
                }

                if (!isSuperZen) {
                    TextButton(onClick = { showExitConfirm = true }) {
                        Text(
                            text = "提前退出轻禅",
                            color = ZenDanger,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    Text(
                        text = "超禅模式不提供退出按钮，请安心放下手机",
                        style = MaterialTheme.typography.bodySmall,
                        color = ZenTextSecondary.copy(alpha = 0.72f),
                    )
                }
            }
        }
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = ZenSurfaceSolid,
            title = { Text("退出本次轻禅？", color = ZenTextBright) },
            text = { Text("提前退出后，本次专注将被记录为「未完成」。", color = ZenTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        showExitConfirm = false
                        onExitLightZen()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ZenDanger),
                ) {
                    Text("确认退出", color = ZenOnAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("继续专注", color = ZenJade)
                }
            },
        )
    }

    if (showAmbientSheet) {
        AmbientSoundSheet(
            enabled = prefs.ambientEnabled,
            selectedTrack = prefs.ambientTrack,
            volume = prefs.ambientVolume,
            onToggleEnabled = onAmbientEnabledChange,
            onSelectTrack = onAmbientTrackChange,
            onVolumeChange = onAmbientVolumeChange,
            onDismiss = { showAmbientSheet = false },
        )
    }
}
