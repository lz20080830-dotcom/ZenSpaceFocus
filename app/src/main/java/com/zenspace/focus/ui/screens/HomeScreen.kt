package com.zenspace.focus.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.R
import com.zenspace.focus.data.local.entity.WhitelistSpaceEntity
import com.zenspace.focus.data.prefs.UserPrefs
import com.zenspace.focus.domain.model.AmbientTrack
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.service.NightAutoZenScheduler
import com.zenspace.focus.shizuku.ShizukuStatus
import com.zenspace.focus.ui.components.AmbientSoundSheet
import com.zenspace.focus.ui.components.DurationDial
import com.zenspace.focus.ui.theme.ZenAmber
import com.zenspace.focus.ui.theme.ZenBackground
import com.zenspace.focus.ui.theme.ZenBorder
import com.zenspace.focus.ui.theme.ZenBorderSoft
import com.zenspace.focus.ui.theme.ZenJade
import com.zenspace.focus.ui.theme.ZenMintStrong
import com.zenspace.focus.ui.theme.ZenOnAccent
import com.zenspace.focus.ui.theme.ZenSurface
import com.zenspace.focus.ui.theme.ZenSurfaceSolid
import com.zenspace.focus.ui.theme.ZenTextFaint
import com.zenspace.focus.ui.theme.ZenTextPrimary
import com.zenspace.focus.ui.theme.ZenTextSecondary
import com.zenspace.focus.util.PermissionStatus
import com.zenspace.focus.util.ProtectionTier

@Composable
fun HomeScreen(
    prefs: UserPrefs,
    spaces: List<WhitelistSpaceEntity>,
    spaceAppCounts: Map<Long, Int>,
    permissionStatus: PermissionStatus,
    shizukuStatus: ShizukuStatus,
    onSelectMode: (FocusMode) -> Unit,
    onDurationChange: (Int) -> Unit,
    onSelectSpace: (Long) -> Unit,
    onEditQuoteQuick: (String, Boolean) -> Unit,
    onAmbientEnabledChange: (Boolean) -> Unit,
    onAmbientTrackChange: (AmbientTrack) -> Unit,
    onAmbientVolumeChange: (Float) -> Unit,
    onNightAutoZenChange: (Boolean) -> Unit,
    onStartFocus: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSpaces: () -> Unit,
    onOpenQuotes: () -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val accentColor = if (prefs.lastMode == FocusMode.SUPER_ZEN) ZenAmber else ZenJade
    var showAmbientSheet by remember { mutableStateOf(false) }
    var showQuickQuoteDialog by remember { mutableStateOf(false) }
    var showSuperZenConfirmDialog by remember { mutableStateOf(false) }
    var showExactAlarmPrompt by remember { mutableStateOf(false) }

    val selectedSpace = spaces.firstOrNull { it.id == prefs.lastSpaceId } ?: spaces.firstOrNull()
    val tier = permissionStatus.protectionTier(shizukuStatus)
    val readyCount = permissionStatus.readyCount(shizukuStatus)
    val nightSwitchLocked = prefs.nightAutoZenEnabled && NightAutoZenScheduler.isInNightLockWindow()

    Scaffold(containerColor = ZenBackground) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 顶部品牌栏：禅静空间 / 留一点时间给自己 + 氛围声胶囊 + 记录/设置
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "禅静空间",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        color = ZenTextPrimary,
                    )
                    Text(
                        text = "留一点时间给自己",
                        fontSize = 11.sp,
                        color = ZenTextFaint,
                        letterSpacing = 0.8.sp,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 参考前端右上角氛围声触发胶囊
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ZenSurface)
                            .border(1.dp, ZenBorder, CircleShape)
                            .clickable { showAmbientSheet = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (prefs.ambientEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = "氛围声",
                            tint = if (prefs.ambientEnabled) ZenMintStrong else ZenTextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (prefs.ambientEnabled) prefs.ambientTrack.displayName else "静默",
                            fontSize = 12.sp,
                            color = if (prefs.ambientEnabled) ZenMintStrong else ZenTextSecondary,
                        )
                    }
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Rounded.History, contentDescription = "专注记录", tint = ZenTextSecondary)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "空间设置", tint = ZenTextSecondary)
                    }
                }
            }

            // 原生防护能力状态条（把原网页端的「不可用」重构成实时自检胶囊）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ZenSurface)
                    .border(
                        width = 1.dp,
                        color = if (tier == ProtectionTier.UNPROTECTED) ZenAmber.copy(alpha = 0.55f) else ZenBorder,
                        shape = RoundedCornerShape(16.dp),
                    )
                    .clickable { onOpenPermissions() }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "原生守护 · ${tier.label}（$readyCount/${permissionStatus.totalCount}）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (tier == ProtectionTier.UNPROTECTED) ZenAmber else ZenMintStrong,
                    )
                    Text(
                        text = tier.summary,
                        fontSize = 11.5.sp,
                        color = ZenTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "配置",
                    fontSize = 12.sp,
                    color = ZenJade,
                )
            }

            // 雾间山谷主舞台卡片（完整还原参考前端 focus-stage + zen-valley-dawn.webp）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .border(1.dp, ZenBorder, RoundedCornerShape(26.dp)),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.zen_valley_dawn),
                    contentDescription = "雾间山谷",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x9E071718),
                                    Color(0x3D071718),
                                    Color(0xC7071718),
                                )
                            )
                        ),
                )

                // 右上角「雾间山谷」角标
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 16.dp, end = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Landscape,
                        contentDescription = null,
                        tint = ZenTextPrimary.copy(alpha = 0.68f),
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "雾间山谷",
                        fontSize = 11.5.sp,
                        color = ZenTextPrimary.copy(alpha = 0.68f),
                        letterSpacing = 1.sp,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(modifier = Modifier.height(6.dp))

                    // 轻禅 / 超禅 胶囊切换器
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x8C071718))
                            .border(1.dp, ZenBorder, CircleShape)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(FocusMode.LIGHT_ZEN, FocusMode.SUPER_ZEN).forEach { mode ->
                            val selected = prefs.lastMode == mode
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) {
                                            Brush.linearGradient(listOf(ZenMintStrong, ZenJade))
                                        } else {
                                            Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                                        }
                                    )
                                    .clickable { onSelectMode(mode) }
                                    .padding(horizontal = 22.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (mode == FocusMode.LIGHT_ZEN) Icons.Rounded.Spa else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (selected) ZenOnAccent else ZenTextSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = mode.displayName,
                                    color = if (selected) ZenOnAccent else ZenTextSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }

                    // 轻禅模式下内嵌当前白名单空间入口
                    if (prefs.lastMode == FocusMode.LIGHT_ZEN) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x99071718))
                                .border(1.dp, ZenBorder, CircleShape)
                                .clickable { onOpenSpaces() }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = null,
                                tint = ZenJade,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val count = selectedSpace?.let { spaceAppCounts[it.id] ?: 0 } ?: 0
                            Text(
                                text = "${selectedSpace?.name ?: "未选空间"} · 已放行 $count 个应用",
                                fontSize = 12.sp,
                                color = ZenTextPrimary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    DurationDial(
                        durationMinutes = prefs.lastDurationMinutes,
                        accentColor = accentColor,
                        onDurationChange = onDurationChange,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            if (tier == ProtectionTier.UNPROTECTED) {
                                onOpenPermissions()
                            } else if (prefs.lastMode == FocusMode.SUPER_ZEN) {
                                showSuperZenConfirmDialog = true
                            } else {
                                onStartFocus()
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ZenJade,
                            contentColor = ZenOnAccent,
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .width(196.dp),
                    ) {
                        Text(
                            text = "开始${prefs.lastMode.displayName}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 引号文案按钮
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showQuickQuoteDialog = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "「 ${prefs.selectedQuoteText} 」",
                            fontSize = 14.sp,
                            color = ZenTextPrimary.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "编辑文案",
                            tint = ZenTextSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                    }

                    TextButton(onClick = onOpenQuotes) {
                        Text(text = "打开文案库", fontSize = 12.sp, color = ZenJade)
                    }

                    Text(
                        text = if (prefs.lastMode == FocusMode.LIGHT_ZEN) {
                            "轻禅可随时结束 · 拖动圆盘或点击时长输入"
                        } else {
                            "超禅到时自动结束 · 拖动圆盘或点击时长输入"
                        },
                        fontSize = 11.5.sp,
                        color = ZenTextPrimary.copy(alpha = 0.65f),
                    )
                }
            }

            // 夜间自动超禅三段式时间轴卡片（严格还原 NightCard: 00:25 / 00:30 / 07:00）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ZenSurface)
                    .border(1.dp, ZenBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ZenJade.copy(alpha = 0.14f))
                                .border(1.dp, ZenJade.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = ZenMintStrong, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "夜间自动超禅",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZenTextPrimary,
                            )
                            Text(
                                text = if (nightSwitchLocked) {
                                    "00:25–07:00 锁定中，中途不可关闭"
                                } else {
                                    "每天固定时段，给休息留一份安静。"
                                },
                                fontSize = 12.sp,
                                color = if (nightSwitchLocked) ZenAmber else ZenTextSecondary,
                            )
                        }
                    }
                    Switch(
                        checked = prefs.nightAutoZenEnabled,
                        enabled = !nightSwitchLocked,
                        onCheckedChange = { enabled ->
                            onNightAutoZenChange(enabled)
                            if (enabled && (!permissionStatus.exactAlarmGranted || !permissionStatus.postNotificationsGranted)) {
                                showExactAlarmPrompt = true
                            }
                        },
                    )
                }

                NightStepRow(icon = Icons.Rounded.NotificationsActive, time = "00:25", label = "提前提醒（开始前 5 分钟）", tint = ZenJade)
                NightStepRow(icon = Icons.Rounded.Lock, time = "00:30", label = "自动进入超禅（中途不可修改）", tint = ZenJade)
                NightStepRow(icon = Icons.Rounded.WbTwilight, time = "07:00", label = "自动结束并恢复状态栏与勿扰", tint = ZenAmber)
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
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

    if (showQuickQuoteDialog) {
        var draft by remember(prefs.selectedQuoteText) { mutableStateOf(prefs.selectedQuoteText) }
        AlertDialog(
            onDismissRequest = { showQuickQuoteDialog = false },
            containerColor = ZenSurfaceSolid,
            title = { Text("专注文案") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("选一句话，在专注时陪着你") },
                    singleLine = false,
                    maxLines = 3,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onEditQuoteQuick(draft.trim(), true)
                            showQuickQuoteDialog = false
                        }
                    },
                ) {
                    Text("保存并存入文案库", color = ZenMintStrong)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onEditQuoteQuick(draft.trim(), false)
                        }
                        showQuickQuoteDialog = false
                    },
                ) {
                    Text("仅本次使用", color = ZenTextSecondary)
                }
            },
        )
    }

    if (showSuperZenConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showSuperZenConfirmDialog = false },
            containerColor = ZenSurfaceSolid,
            title = { Text("开始超禅？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("倒计时结束前没有提前结束入口，仅支持接听来电与拨打紧急电话；结束后自动解除所有限制。")
                    Text(
                        text = "当前防护等级：${tier.label} — ${tier.summary}",
                        color = if (tier == ProtectionTier.FULL_LOCK) ZenMintStrong else ZenAmber,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSuperZenConfirmDialog = false
                        onStartFocus()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZenJade,
                        contentColor = ZenOnAccent,
                    ),
                ) {
                    Text("进入超禅")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showSuperZenConfirmDialog = false }) {
                    Text("再想想", color = ZenTextSecondary)
                }
            },
        )
    }

    if (showExactAlarmPrompt) {
        AlertDialog(
            onDismissRequest = { showExactAlarmPrompt = false },
            containerColor = ZenSurfaceSolid,
            title = { Text("建议开启精确闹钟与通知权限") },
            text = {
                Text("为确保每日 00:25 准时发送提前提醒、00:30 准时唤醒并进入超禅，请前往权限引导页允许「闹钟和提醒」与「通知」。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExactAlarmPrompt = false
                        onOpenPermissions()
                    },
                ) {
                    Text("前往配置", color = ZenMintStrong)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExactAlarmPrompt = false }) {
                    Text("稍后", color = ZenTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun NightStepRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    time: String,
    label: String,
    tint: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x73071718))
            .border(1.dp, ZenBorderSoft, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = time,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = ZenMintStrong,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 12.5.sp,
            color = ZenTextSecondary,
        )
    }
}
