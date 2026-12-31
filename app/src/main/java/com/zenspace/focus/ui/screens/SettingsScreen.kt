package com.zenspace.focus.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.BuildConfig
import com.zenspace.focus.data.prefs.NoteUnlockPolicy
import com.zenspace.focus.domain.model.SoundLibrary
import com.zenspace.focus.service.NightAutoZenScheduler
import com.zenspace.focus.shizuku.AccessibilityRepairResult
import com.zenspace.focus.shizuku.ShizukuStatus
import com.zenspace.focus.ui.components.SpeedSliderStyle
import com.zenspace.focus.ui.theme.ZenTheme
import com.zenspace.focus.ui.theme.ZenThemeId
import com.zenspace.focus.ui.theme.paletteForTheme
import com.zenspace.focus.util.CapabilityHealth
import com.zenspace.focus.util.PermissionStatus
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    permissionStatus: PermissionStatus,
    shizukuStatus: ShizukuStatus,
    isRepairingAccessibility: Boolean,
    nightAutoZenEnabled: Boolean,
    currentTheme: ZenThemeId,
    currentSpeedSliderStyle: SpeedSliderStyle,
    currentNoteUnlockPolicy: NoteUnlockPolicy,
    readerKeepScreenOn: Boolean,
    onNightAutoZenChange: (Boolean) -> Unit,
    onSelectTheme: (ZenThemeId) -> Unit,
    onSelectSpeedSliderStyle: (SpeedSliderStyle) -> Unit,
    onSelectNoteUnlockPolicy: (NoteUnlockPolicy) -> Unit,
    onReaderKeepScreenOnChange: (Boolean) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSpaces: () -> Unit,
    onOpenQuotes: () -> Unit,
    onRepairAccessibilityViaShizuku: ((AccessibilityRepairResult) -> Unit) -> Unit,
    onManualSafetyReset: ((Boolean) -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = ZenTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val nightSwitchLocked = nightAutoZenEnabled && NightAutoZenScheduler.isInNightLockWindow()
    val a11yReady = permissionStatus.accessibilityHealth == CapabilityHealth.READY
    val coreLockReady = a11yReady && shizukuStatus == ShizukuStatus.READY

    var showThemeDialog by remember { mutableStateOf(false) }
    var showSpeedStyleDialog by remember { mutableStateOf(false) }
    var showNotePolicyDialog by remember { mutableStateOf(false) }
    var showAudioCreditsDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("空间设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.textPrimary,
                    navigationIconContentColor = colors.textPrimary,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "夜间自动超禅（00:30 – 06:00）", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (nightSwitchLocked) {
                            "00:25 – 06:00 锁定中，中途不可手动关闭或修改"
                        } else {
                            "每日 00:25 提前 5 分钟提醒，00:30 自动锁定至 06:00"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (nightSwitchLocked) colors.amber else colors.textSecondary,
                    )
                }
                Switch(
                    checked = nightAutoZenEnabled,
                    enabled = !nightSwitchLocked,
                    onCheckedChange = onNightAutoZenChange,
                )
            }

            NativeCapabilityStatusCard(
                title = "Shizuku 与无障碍服务",
                subtitle = "无障碍：${permissionStatus.accessibilityHealth.badge} · ${shizukuStatus.label}",
                ready = coreLockReady,
                badge = when {
                    coreLockReady -> "满血就绪"
                    permissionStatus.accessibilityHealth == CapabilityHealth.REVOKED -> "疑似掉线"
                    else -> "点击配置"
                },
                onClick = onOpenPermissions,
            )
            NativeCapabilityStatusCard(
                title = "轻禅应用白名单空间",
                subtitle = "已原生接入已安装应用列表，支持多套空间切换与拦截",
                ready = true,
                badge = "可用",
                onClick = onOpenSpaces,
            )
            NativeCapabilityStatusCard(
                title = "系统勿扰、精确闹钟与后台运行",
                subtitle = "勿扰：${if (permissionStatus.notificationPolicyGranted) "已授权" else "未授权"} · 闹钟：${if (permissionStatus.exactAlarmGranted) "已允许" else "未允许"} · 电池：${if (permissionStatus.batteryOptimizationIgnored) "不限制" else "待优化"}",
                ready = permissionStatus.notificationPolicyGranted && permissionStatus.exactAlarmGranted && permissionStatus.batteryOptimizationIgnored,
                badge = if (permissionStatus.notificationPolicyGranted && permissionStatus.exactAlarmGranted && permissionStatus.batteryOptimizationIgnored) "已就绪" else "待完善",
                onClick = onOpenPermissions,
            )

            SettingsItemCard(
                title = "专注文案库",
                subtitle = "管理内置 10 句与自定义专注文案",
                onClick = onOpenQuotes,
            )
            SettingsItemCard(
                title = "清心便签解锁门槛",
                subtitle = "当前：${currentNoteUnlockPolicy.displayName.removeSuffix("（默认）")}",
                onClick = { showNotePolicyDialog = true },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "阅读与播放时保持屏幕常亮", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "打开专注资料匣看书或看视频时不自动息屏，关闭阅读器后恢复省电",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                Switch(
                    checked = readerKeepScreenOn,
                    onCheckedChange = onReaderKeepScreenOnChange,
                )
            }
            SettingsItemCard(
                title = "无障碍一键修复（Shizuku）",
                subtitle = if (isRepairingAccessibility) {
                    "正在通过 Shizuku 重置并重新绑定无障碍服务…"
                } else {
                    "当无障碍提示「此服务出现故障」或疑似掉线时，自动清除故障态并重拉"
                },
                onClick = {
                    if (isRepairingAccessibility) return@SettingsItemCard
                    onRepairAccessibilityViaShizuku { result ->
                        scope.launch {
                            val msg = when (result) {
                                AccessibilityRepairResult.REPAIRED ->
                                    "已通过 Shizuku 修复并重新绑定无障碍服务"
                                AccessibilityRepairResult.ALREADY_BOUND ->
                                    "无障碍服务当前已正常绑定"
                                AccessibilityRepairResult.SHIZUKU_NOT_READY ->
                                    "Shizuku 当前未就绪，请先启动并授权"
                                AccessibilityRepairResult.COMMAND_FAILED ->
                                    "Shizuku 重启命令执行失败，请尝试手动关/开无障碍"
                                AccessibilityRepairResult.NOT_BOUND_AFTER_RESTART ->
                                    "已重置开关但系统尚未完成绑定，请稍候或手动开关一次"
                            }
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                },
            )
            SettingsItemCard(
                title = "状态栏安全复位（兜底）",
                subtitle = "仅在非专注状态下可用：按对称策略强制恢复系统状态栏",
                onClick = {
                    onManualSafetyReset { ok ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (ok) "已按对称策略恢复系统状态栏" else "当前专注尚未结束，无法复位"
                            )
                        }
                    }
                },
            )

            Spacer(modifier = Modifier.height(6.dp))

            // 「关于」区域：低调收纳版本信息、外观主题切换（点开即改）与音频来源说明
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "关于 禅静空间",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.accentStrong,
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        fontSize = 11.5.sp,
                        color = colors.textFaint,
                    )
                }
                Text(
                    text = "纯本地离线运行，未申请任何网络权限。所有专注记录、白名单配置与文案均仅保存在本机。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )

                // 低调入口 1：主题色切换（点开直接切换，带平滑过渡动画）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSoft, RoundedCornerShape(12.dp))
                        .clickable { showThemeDialog = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(colors.accent),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "外观主题",
                            fontSize = 13.sp,
                            color = colors.textPrimary,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${currentTheme.displayName} · ${currentTheme.sceneTitle}",
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textFaint,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // 低调入口 2：倍速滑块动效样式切换（波浪追光 / 光学胶囊 / 精密刻度尺）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSoft, RoundedCornerShape(12.dp))
                        .clickable { showSpeedStyleDialog = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "倍速滑块动效",
                        fontSize = 13.sp,
                        color = colors.textPrimary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = currentSpeedSliderStyle.displayName.removeSuffix("（默认）"),
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textFaint,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // 低调入口 3：音频来源与授权说明
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSoft, RoundedCornerShape(12.dp))
                        .clickable { showAudioCreditsDialog = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "音频来源与授权",
                        fontSize = 13.sp,
                        color = colors.textPrimary,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textFaint,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showThemeDialog) {
        ThemePickerDialog(
            currentTheme = currentTheme,
            onSelect = { picked ->
                onSelectTheme(picked)
            },
            onDismiss = { showThemeDialog = false },
        )
    }

    if (showSpeedStyleDialog) {
        SpeedSliderStyleDialog(
            currentStyle = currentSpeedSliderStyle,
            onSelect = { picked ->
                onSelectSpeedSliderStyle(picked)
            },
            onDismiss = { showSpeedStyleDialog = false },
        )
    }

    if (showNotePolicyDialog) {
        NoteUnlockPolicyDialog(
            currentPolicy = currentNoteUnlockPolicy,
            onSelect = { picked ->
                onSelectNoteUnlockPolicy(picked)
            },
            onDismiss = { showNotePolicyDialog = false },
        )
    }

    if (showAudioCreditsDialog) {
        val creditsText = remember(context) { SoundLibrary.loadCreditsText(context) }
        AlertDialog(
            onDismissRequest = { showAudioCreditsDialog = false },
            containerColor = colors.surfaceSolid,
            title = { Text("音频来源与授权", color = colors.textBright) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = creditsText,
                        fontSize = 11.5.sp,
                        lineHeight = 18.sp,
                        color = colors.textSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioCreditsDialog = false }) {
                    Text("关闭", color = colors.accentStrong)
                }
            },
        )
    }
}

@Composable
private fun ThemePickerDialog(
    currentTheme: ZenThemeId,
    onSelect: (ZenThemeId) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ZenTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceSolid,
        title = {
            Column {
                Text("外观主题", color = colors.textBright)
                Text(
                    text = "切换配色与山谷背景，本地保存即时生效",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val isDark = ZenTheme.isDark
                ZenThemeId.entries.forEach { theme ->
                    val palette = paletteForTheme(theme, darkTheme = isDark)
                    val selected = theme == currentTheme
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) palette.accent.copy(alpha = 0.16f) else colors.surfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (selected) palette.accent else colors.borderSoft,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelect(theme) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(palette.background)
                                    .border(2.dp, palette.accent, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(palette.accentStrong),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "${theme.displayName} · ${theme.sceneTitle}",
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) colors.textBright else colors.textPrimary,
                                )
                                Text(
                                    text = theme.subtitle,
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "当前主题",
                                tint = palette.accentStrong,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = colors.accentStrong)
            }
        },
    )
}

@Composable
private fun SpeedSliderStyleDialog(
    currentStyle: SpeedSliderStyle,
    onSelect: (SpeedSliderStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ZenTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceSolid,
        title = {
            Column {
                Text("倍速滑块动效", color = colors.textBright)
                Text(
                    text = "切换声景弹窗内的倍速跟手交互样式",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpeedSliderStyle.entries.forEach { style ->
                    val selected = style == currentStyle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) colors.accent.copy(alpha = 0.16f) else colors.surfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (selected) colors.accent else colors.borderSoft,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelect(style) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = style.displayName,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) colors.textBright else colors.textPrimary,
                            )
                            Text(
                                text = style.subtitle,
                                fontSize = 11.5.sp,
                                color = colors.textSecondary,
                            )
                        }
                        if (selected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "当前样式",
                                tint = colors.accentStrong,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = colors.accentStrong)
            }
        },
    )
}

@Composable
private fun NoteUnlockPolicyDialog(
    currentPolicy: NoteUnlockPolicy,
    onSelect: (NoteUnlockPolicy) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ZenTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceSolid,
        title = {
            Column {
                Text("清心便签解锁门槛", color = colors.textBright)
                Text(
                    text = "决定在哪些专注场景下解锁左滑便签与阅读器速记入口",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NoteUnlockPolicy.entries.forEach { policy ->
                    val selected = policy == currentPolicy
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) colors.accent.copy(alpha = 0.16f) else colors.surfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (selected) colors.accent else colors.borderSoft,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelect(policy) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = policy.displayName,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) colors.textBright else colors.textPrimary,
                            )
                            Text(
                                text = policy.subtitle,
                                fontSize = 11.5.sp,
                                color = colors.textSecondary,
                            )
                        }
                        if (selected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "当前规则",
                                tint = colors.accentStrong,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = colors.accentStrong)
            }
        },
    )
}

@Composable
private fun NativeCapabilityStatusCard(
    title: String,
    subtitle: String,
    ready: Boolean,
    badge: String,
    onClick: () -> Unit,
) {
    val colors = ZenTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(
                1.dp,
                if (ready) colors.accent.copy(alpha = 0.4f) else colors.amber.copy(alpha = 0.42f),
                RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            text = badge,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (ready) colors.accentStrong else colors.amber,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (ready) colors.accent.copy(alpha = 0.16f) else colors.amber.copy(alpha = 0.14f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SettingsItemCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = ZenTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary,
        )
    }
}
