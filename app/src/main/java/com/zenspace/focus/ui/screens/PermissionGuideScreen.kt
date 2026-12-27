package com.zenspace.focus.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zenspace.focus.shizuku.AccessibilityRepairResult
import com.zenspace.focus.shizuku.ShizukuStatus
import com.zenspace.focus.ui.theme.ZenTheme
import com.zenspace.focus.util.CapabilityHealth
import com.zenspace.focus.util.DeviceAdminHelper
import com.zenspace.focus.util.PermissionHelper
import com.zenspace.focus.util.PermissionStatus
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionGuideScreen(
    permissionStatus: PermissionStatus,
    shizukuStatus: ShizukuStatus,
    isRepairingAccessibility: Boolean,
    onRequestShizukuPermission: () -> Unit,
    onRepairAccessibilityViaShizuku: ((AccessibilityRepairResult) -> Unit) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = ZenTheme.colors
    val colorScheme = MaterialTheme.colorScheme
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { onRefresh() },
    )
    val a11yHealth = permissionStatus.accessibilityHealth
    val tier = permissionStatus.protectionTier(shizukuStatus)

    Scaffold(
        containerColor = colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("权限引导与 vivo 适配") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.background,
                    titleContentColor = colorScheme.onBackground,
                    navigationIconContentColor = colorScheme.onBackground,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 顶部实时能力分级摘要卡片
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface)
                    .border(1.dp, colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "当前守护等级：${tier.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.secondary,
                    )
                    Text(
                        text = "${permissionStatus.readyCount(shizukuStatus)} / ${permissionStatus.totalCount} 项就绪",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.primary,
                    )
                }
                Text(
                    text = tier.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            val canRepairViaShizuku = a11yHealth != CapabilityHealth.READY && shizukuStatus == ShizukuStatus.READY
            if (canRepairViaShizuku) {
                val warning = a11yHealth == CapabilityHealth.REVOKED
                val borderColor = if (warning) colorScheme.error.copy(alpha = 0.65f) else colorScheme.outline
                val primaryActionColor = if (warning) colorScheme.error else colorScheme.primary
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                ) {
                    Text(
                        text = "1. 无障碍服务（必需）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (a11yHealth == CapabilityHealth.REVOKED) {
                            "检测到系统开关仍开但服务未绑定（可能出现「此服务出现故障」）：可直接点下方「Shizuku 一键修复」自动重置拉活，或手动进系统设置先关再开。"
                        } else {
                            "Shizuku 已就绪：可直接点下方「Shizuku 一键开启」自动授权并绑定，也可手动前往系统无障碍设置开启。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            enabled = !isRepairingAccessibility,
                            onClick = {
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
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = when {
                                    isRepairingAccessibility -> "修复中…"
                                    a11yHealth == CapabilityHealth.REVOKED -> "Shizuku 一键修复"
                                    else -> "Shizuku 一键开启"
                                },
                                color = primaryActionColor,
                            )
                        }
                        OutlinedButton(
                            onClick = { PermissionHelper.openAccessibilitySettings(context) },
                        ) {
                            Text(
                                text = "系统无障碍设置",
                                color = colorScheme.tertiary,
                            )
                        }
                    }
                }
            } else {
                PermissionRowCard(
                    title = "1. 无障碍服务（必需）",
                    description = when (a11yHealth) {
                        CapabilityHealth.REVOKED ->
                            "疑似掉线（系统开关仍开但服务未绑定）：vivo 后台回收后常见，请点右侧进入无障碍，先关闭再重新开启。"
                        CapabilityHealth.READY ->
                            "服务进程已实时绑定。若专注期间被系统回收，前台服务将发出声音与通知告警。"
                        else ->
                            "用于监听前台应用切换并拦回专注界面。若专注期间被系统自动关闭，前台服务将发出声音与通知告警。"
                    },
                    granted = a11yHealth == CapabilityHealth.READY,
                    warning = a11yHealth == CapabilityHealth.REVOKED,
                    actionLabel = when (a11yHealth) {
                        CapabilityHealth.READY -> "已绑定"
                        CapabilityHealth.REVOKED -> "疑似掉线·重开"
                        else -> "去开启"
                    },
                    onClick = { PermissionHelper.openAccessibilitySettings(context) },
                )
            }

            PermissionRowCard(
                title = "2. Shizuku 增强授权（推荐 · 超禅强锁）",
                description = shizukuStatus.detail,
                granted = shizukuStatus == ShizukuStatus.READY,
                actionLabel = when (shizukuStatus) {
                    ShizukuStatus.READY -> "已就绪"
                    ShizukuStatus.NOT_AUTHORIZED -> "点击授权"
                    ShizukuStatus.NOT_RUNNING -> "打开 Shizuku"
                    ShizukuStatus.NOT_INSTALLED -> "请先安装 Shizuku"
                },
                onClick = {
                    when (shizukuStatus) {
                        ShizukuStatus.NOT_AUTHORIZED -> onRequestShizukuPermission()
                        ShizukuStatus.NOT_RUNNING -> PermissionHelper.openShizukuApp(context)
                        else -> onRefresh()
                    }
                },
            )

            PermissionRowCard(
                title = "3. 设备管理器 · 强制锁屏（推荐 · 防逃逸）",
                description = "仅申请 force-lock 权限：超禅期间连续尝试切出逃逸时，直接触发系统息屏锁屏。",
                granted = permissionStatus.deviceAdminEnabled,
                actionLabel = if (permissionStatus.deviceAdminEnabled) "已激活" else "去激活",
                onClick = { DeviceAdminHelper.requestActivation(context) },
            )

            PermissionRowCard(
                title = "4. 勿扰模式权限（推荐）",
                description = "专注期间自动屏蔽其他应用通知，同时放行来电；专注结束后自动恢复原勿扰状态。",
                granted = permissionStatus.notificationPolicyGranted,
                actionLabel = if (permissionStatus.notificationPolicyGranted) "已授权" else "去授权",
                onClick = { PermissionHelper.openNotificationPolicySettings(context) },
            )

            PermissionRowCard(
                title = "5. 悬浮窗权限（vivo 必需）",
                description = "用于在 vivo 上可靠拉回专注界面，以及在 Shizuku 不可用时启用顶部状态栏降级保护。",
                granted = permissionStatus.overlayGranted,
                actionLabel = if (permissionStatus.overlayGranted) "已允许" else "去允许",
                onClick = { PermissionHelper.openOverlaySettings(context) },
            )

            PermissionRowCard(
                title = "6. 通知权限",
                description = "用于常驻显示剩余专注时间、00:25 夜间超禅提前提醒及无障碍掉线告警。",
                granted = permissionStatus.postNotificationsGranted,
                actionLabel = if (permissionStatus.postNotificationsGranted) "已允许" else "去开启",
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        PermissionHelper.openAppDetailsSettings(context)
                    }
                },
            )

            PermissionRowCard(
                title = "7. 精确闹钟权限（夜间自动超禅必需）",
                description = "确保每日 00:25 提前提醒、00:30–06:00 夜间超禅及自定义定时专注准时触发。",
                granted = permissionStatus.exactAlarmGranted,
                actionLabel = if (permissionStatus.exactAlarmGranted) "已允许" else "去允许",
                onClick = { PermissionHelper.openExactAlarmSettings(context) },
            )

            PermissionRowCard(
                title = "8. 忽略电池优化（后台保活）",
                description = "避免长时段专注（如 24–72 小时）或锁屏播放氛围声时被系统休眠杀进程。",
                granted = permissionStatus.batteryOptimizationIgnored,
                actionLabel = if (permissionStatus.batteryOptimizationIgnored) "已设置" else "去设置",
                onClick = { PermissionHelper.openBatteryOptimizationSettings(context) },
            )

            // vivo 专属手动步骤卡片
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface)
                    .border(1.dp, colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "vivo（OriginOS / Android 16）手动保活清单",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.tertiary,
                )
                Text(
                    text = "• 应用管理 -> 禅静空间 -> 权限 -> 开启「自启动」与「关联启动」\n" +
                        "• 电池 -> 后台耗电管理 -> 禅静空间 -> 设为「允许后台高耗电」\n" +
                        "• 在系统最近任务界面下拉/长按「禅静空间」卡片 -> 点击「锁定」\n" +
                        "• Android 15/16 侧载安装若提示「受限制的设置」，请先在「应用详情右上角」点击「允许受限制的设置」，再开启无障碍服务\n" +
                        "• 若应用详情页「强行停止」置灰，属于已激活设备管理器的正常现象，直接关/开无障碍开关或用 Shizuku 一键修复即可",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { PermissionHelper.openVivoAutostartOrAppDetails(context) },
                ) {
                    Text("前往 vivo 后台/应用设置", color = colorScheme.tertiary)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PermissionRowCard(
    title: String,
    description: String,
    granted: Boolean,
    warning: Boolean = false,
    actionLabel: String,
    onClick: () -> Unit,
) {
    val colors = ZenTheme.colors
    val colorScheme = MaterialTheme.colorScheme
    val borderColor = when {
        warning -> colorScheme.error.copy(alpha = 0.65f)
        granted -> colorScheme.primary.copy(alpha = 0.45f)
        else -> colorScheme.outline
    }
    val actionColor = when {
        warning -> colorScheme.error
        granted -> colorScheme.primary
        else -> colorScheme.tertiary
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = onClick) {
                Text(
                    text = actionLabel,
                    color = actionColor,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
        )
    }
}
