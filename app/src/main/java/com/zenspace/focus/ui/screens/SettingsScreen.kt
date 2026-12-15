package com.zenspace.focus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.service.NightAutoZenScheduler
import com.zenspace.focus.shizuku.ShizukuStatus
import com.zenspace.focus.ui.theme.ZenAmber
import com.zenspace.focus.ui.theme.ZenBackground
import com.zenspace.focus.ui.theme.ZenBorder
import com.zenspace.focus.ui.theme.ZenJade
import com.zenspace.focus.ui.theme.ZenMintStrong
import com.zenspace.focus.ui.theme.ZenSurface
import com.zenspace.focus.ui.theme.ZenTextPrimary
import com.zenspace.focus.ui.theme.ZenTextSecondary
import com.zenspace.focus.util.CapabilityHealth
import com.zenspace.focus.util.PermissionStatus
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    permissionStatus: PermissionStatus,
    shizukuStatus: ShizukuStatus,
    nightAutoZenEnabled: Boolean,
    onNightAutoZenChange: (Boolean) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSpaces: () -> Unit,
    onOpenQuotes: () -> Unit,
    onManualSafetyReset: ((Boolean) -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val nightSwitchLocked = nightAutoZenEnabled && NightAutoZenScheduler.isInNightLockWindow()
    val a11yReady = permissionStatus.accessibilityHealth == CapabilityHealth.READY
    val coreLockReady = a11yReady && shizukuStatus == ShizukuStatus.READY

    Scaffold(
        containerColor = ZenBackground,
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
                    containerColor = ZenBackground,
                    titleContentColor = ZenTextPrimary,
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
                    .background(ZenSurface)
                    .border(1.dp, ZenBorder, RoundedCornerShape(16.dp))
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
                        color = if (nightSwitchLocked) ZenAmber else ZenTextSecondary,
                    )
                }
                Switch(
                    checked = nightAutoZenEnabled,
                    enabled = !nightSwitchLocked,
                    onCheckedChange = onNightAutoZenChange,
                )
            }

            // 将原网页版「设备权限：不可用」三项升级为可交互原生实时状态卡片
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

            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ZenSurface)
                    .border(1.dp, ZenBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp),
            ) {
                Text("关于 禅静空间（Android 原生版）", style = MaterialTheme.typography.titleMedium, color = ZenMintStrong)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "纯本地离线运行，未申请任何网络权限。所有专注记录、白名单配置与文案均仅保存在本机。",
                    style = MaterialTheme.typography.bodySmall,
                    color = ZenTextSecondary,
                )
            }
        }
    }
}

@Composable
private fun NativeCapabilityStatusCard(
    title: String,
    subtitle: String,
    ready: Boolean,
    badge: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ZenSurface)
            .border(1.dp, if (ready) ZenJade.copy(alpha = 0.4f) else ZenAmber.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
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
            color = if (ready) ZenMintStrong else ZenAmber,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (ready) ZenJade.copy(alpha = 0.16f) else ZenAmber.copy(alpha = 0.14f))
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ZenSurface)
            .border(1.dp, ZenBorder, RoundedCornerShape(16.dp))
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
            tint = ZenTextSecondary,
        )
    }
}
