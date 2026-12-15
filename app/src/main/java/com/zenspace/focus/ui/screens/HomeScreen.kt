package com.zenspace.focus.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.R
import com.zenspace.focus.data.local.entity.ScheduledFocusEntity
import com.zenspace.focus.data.local.entity.WhitelistSpaceEntity
import com.zenspace.focus.data.prefs.UserPrefs
import com.zenspace.focus.domain.model.AmbientTrack
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.service.CustomScheduleManager
import com.zenspace.focus.service.NightAutoZenScheduler
import com.zenspace.focus.shizuku.ShizukuStatus
import com.zenspace.focus.ui.components.AmbientSoundSheet
import com.zenspace.focus.ui.components.DurationDial
import com.zenspace.focus.ui.theme.ZenAmber
import com.zenspace.focus.ui.theme.ZenBackground
import com.zenspace.focus.ui.theme.ZenBorder
import com.zenspace.focus.ui.theme.ZenBorderSoft
import com.zenspace.focus.ui.theme.ZenDanger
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
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    prefs: UserPrefs,
    spaces: List<WhitelistSpaceEntity>,
    spaceAppCounts: Map<Long, Int>,
    schedules: List<ScheduledFocusEntity>,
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
    onSaveSchedule: (ScheduledFocusEntity) -> Unit,
    onToggleSchedule: (ScheduledFocusEntity, Boolean) -> Unit,
    onDeleteSchedule: (ScheduledFocusEntity) -> Unit,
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
    var editingSchedule by remember { mutableStateOf<ScheduledFocusEntity?>(null) }
    var showScheduleEditor by remember { mutableStateOf(false) }
    var pendingDeleteSchedule by remember { mutableStateOf<ScheduledFocusEntity?>(null) }

    val selectedSpace = spaces.firstOrNull { it.id == prefs.lastSpaceId } ?: spaces.firstOrNull()
    val tier = permissionStatus.protectionTier(shizukuStatus)
    val readyCount = permissionStatus.readyCount(shizukuStatus)
    val nightSwitchLocked = prefs.nightAutoZenEnabled && NightAutoZenScheduler.isInNightLockWindow()

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = ZenBackground,
        bottomBar = {
            HomeBottomNavBar(
                currentPage = pagerState.currentPage,
                onSelectPage = { page ->
                    scope.launch {
                        pagerState.animateScrollToPage(page)
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // 顶部品牌栏固定在上方：禅静空间 / 留一点时间给自己 + 氛围声胶囊 + 记录/设置
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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

            // 左右滑动 + 底部按钮联动切换：Page 0 专注主界面，Page 1 定时专注界面
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                if (page == 0) {
                    FocusMainPage(
                        prefs = prefs,
                        accentColor = accentColor,
                        selectedSpace = selectedSpace,
                        spaceAppCounts = spaceAppCounts,
                        tier = tier,
                        readyCount = readyCount,
                        totalPermissionCount = permissionStatus.totalCount,
                        onSelectMode = onSelectMode,
                        onDurationChange = onDurationChange,
                        onOpenPermissions = onOpenPermissions,
                        onOpenSpaces = onOpenSpaces,
                        onOpenQuotes = onOpenQuotes,
                        onQuickQuoteClick = { showQuickQuoteDialog = true },
                        onStartClick = {
                            if (tier == ProtectionTier.UNPROTECTED) {
                                onOpenPermissions()
                            } else if (prefs.lastMode == FocusMode.SUPER_ZEN) {
                                showSuperZenConfirmDialog = true
                            } else {
                                onStartFocus()
                            }
                        },
                    )
                } else {
                    SchedulePage(
                        nightAutoZenEnabled = prefs.nightAutoZenEnabled,
                        nightSwitchLocked = nightSwitchLocked,
                        schedules = schedules,
                        spaces = spaces,
                        onNightAutoZenChange = { enabled ->
                            onNightAutoZenChange(enabled)
                            if (enabled && (!permissionStatus.exactAlarmGranted || !permissionStatus.postNotificationsGranted)) {
                                showExactAlarmPrompt = true
                            }
                        },
                        onAddScheduleClick = {
                            editingSchedule = null
                            showScheduleEditor = true
                        },
                        onEditScheduleClick = { rule ->
                            editingSchedule = rule
                            showScheduleEditor = true
                        },
                        onToggleSchedule = { rule, enabled ->
                            onToggleSchedule(rule, enabled)
                            if (enabled && (!permissionStatus.exactAlarmGranted || !permissionStatus.postNotificationsGranted)) {
                                showExactAlarmPrompt = true
                            }
                        },
                        onDeleteScheduleClick = { rule ->
                            pendingDeleteSchedule = rule
                        },
                    )
                }
            }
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
                Text("为确保每日 00:25 提前提醒、00:30–06:00 夜间超禅及自定义定时专注准时触发，请前往权限引导页允许「闹钟和提醒」与「通知」。")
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

    if (showScheduleEditor) {
        CustomScheduleEditorDialog(
            initial = editingSchedule,
            spaces = spaces,
            defaultSpaceId = selectedSpace?.id,
            onDismiss = {
                showScheduleEditor = false
                editingSchedule = null
            },
            onConfirm = { saved ->
                onSaveSchedule(saved)
                showScheduleEditor = false
                editingSchedule = null
                if (saved.enabled && (!permissionStatus.exactAlarmGranted || !permissionStatus.postNotificationsGranted)) {
                    showExactAlarmPrompt = true
                }
            },
        )
    }

    pendingDeleteSchedule?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSchedule = null },
            containerColor = ZenSurfaceSolid,
            title = { Text("删除该定时规则？") },
            text = {
                val range = "${CustomScheduleManager.formatTime(target.startHour, target.startMinute)} – ${
                    CustomScheduleManager.formatTime(target.endHour, target.endMinute)
                }"
                Text("删除后将取消「${target.name.ifBlank { target.focusMode().displayName }}（$range）」的自动触发。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSchedule(target)
                        pendingDeleteSchedule = null
                    },
                ) {
                    Text("删除", color = ZenDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSchedule = null }) {
                    Text("取消", color = ZenTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun HomeBottomNavBar(
    currentPage: Int,
    onSelectPage: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ZenSurfaceSolid)
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ZenBorderSoft),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomNavTabItem(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Spa,
                label = "专注",
                selected = currentPage == 0,
                onClick = { onSelectPage(0) },
            )
            BottomNavTabItem(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Alarm,
                label = "定时",
                selected = currentPage == 1,
                onClick = { onSelectPage(1) },
            )
        }
    }
}

@Composable
private fun BottomNavTabItem(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bgColor = if (selected) ZenJade.copy(alpha = 0.16f) else Color.Transparent
    val borderColor = if (selected) ZenJade.copy(alpha = 0.35f) else Color.Transparent
    val contentColor = if (selected) ZenMintStrong else ZenTextSecondary

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = contentColor,
        )
    }
}

@Composable
private fun FocusMainPage(
    prefs: UserPrefs,
    accentColor: Color,
    selectedSpace: WhitelistSpaceEntity?,
    spaceAppCounts: Map<Long, Int>,
    tier: ProtectionTier,
    readyCount: Int,
    totalPermissionCount: Int,
    onSelectMode: (FocusMode) -> Unit,
    onDurationChange: (Int) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSpaces: () -> Unit,
    onOpenQuotes: () -> Unit,
    onQuickQuoteClick: () -> Unit,
    onStartClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 原生防护能力状态条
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
                    text = "原生守护 · ${tier.label}（$readyCount/$totalPermissionCount）",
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

        // 雾间山谷主舞台卡片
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
                    .padding(horizontal = 16.dp, vertical = 30.dp),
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
                    onClick = onStartClick,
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
                        .clickable { onQuickQuoteClick() }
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

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SchedulePage(
    nightAutoZenEnabled: Boolean,
    nightSwitchLocked: Boolean,
    schedules: List<ScheduledFocusEntity>,
    spaces: List<WhitelistSpaceEntity>,
    onNightAutoZenChange: (Boolean) -> Unit,
    onAddScheduleClick: () -> Unit,
    onEditScheduleClick: (ScheduledFocusEntity) -> Unit,
    onToggleSchedule: (ScheduledFocusEntity, Boolean) -> Unit,
    onDeleteScheduleClick: (ScheduledFocusEntity) -> Unit,
) {
    val spaceNameById = remember(spaces) { spaces.associate { it.id to it.name } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. 固定夜间自动超禅卡片（00:25 / 00:30 / 06:00，不可删除）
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
                        Icon(
                            Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = ZenMintStrong,
                            modifier = Modifier.size(20.dp),
                        )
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
                                "00:25–06:00 锁定中，中途不可关闭"
                            } else {
                                "每天固定时段，给休息留一份安静"
                            },
                            fontSize = 12.sp,
                            color = if (nightSwitchLocked) ZenAmber else ZenTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = nightAutoZenEnabled,
                    enabled = !nightSwitchLocked,
                    onCheckedChange = onNightAutoZenChange,
                )
            }

            NightStepRow(
                icon = Icons.Rounded.NotificationsActive,
                time = "00:25",
                label = "提前 5 分钟无声强弹窗提醒",
                tint = ZenJade,
            )
            NightStepRow(
                icon = Icons.Rounded.Lock,
                time = "00:30",
                label = "自动进入超禅（中途不可修改）",
                tint = ZenJade,
            )
            NightStepRow(
                icon = Icons.Rounded.WbTwilight,
                time = "06:00",
                label = "自动结束并恢复勿扰与状态栏",
                tint = ZenAmber,
            )
        }

        // 2. 可自由选择增添的自定义定时专注（轻禅 / 超禅）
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "自定义定时专注",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenTextPrimary,
                    )
                    Text(
                        text = "自由增添轻禅 / 超禅时段，支持跨午夜",
                        fontSize = 12.sp,
                        color = ZenTextSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ZenJade)
                        .clickable(onClick = onAddScheduleClick)
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "添加定时",
                        tint = ZenOnAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "添加",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenOnAccent,
                    )
                }
            }

            if (schedules.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x66071718))
                        .border(1.dp, ZenBorderSoft, RoundedCornerShape(14.dp))
                        .clickable(onClick = onAddScheduleClick)
                        .padding(horizontal = 16.dp, vertical = 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "暂无自定义定时，点击右上角「+ 添加」自由设定轻禅或超禅时段",
                        fontSize = 12.5.sp,
                        color = ZenTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                schedules.forEach { rule ->
                    val locked = CustomScheduleManager.isInSuperZenLockWindow(rule)
                    CustomScheduleCard(
                        rule = rule,
                        spaceName = rule.spaceId?.let { spaceNameById[it] },
                        locked = locked,
                        onEdit = { if (!locked) onEditScheduleClick(rule) },
                        onToggle = { enabled -> onToggleSchedule(rule, enabled) },
                        onDelete = { if (!locked) onDeleteScheduleClick(rule) },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun CustomScheduleCard(
    rule: ScheduledFocusEntity,
    spaceName: String?,
    locked: Boolean,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val mode = rule.focusMode()
    val isSuper = mode == FocusMode.SUPER_ZEN
    val accent = if (isSuper) ZenAmber else ZenJade
    val startText = CustomScheduleManager.formatTime(rule.startHour, rule.startMinute)
    val endText = CustomScheduleManager.formatTime(rule.endHour, rule.endMinute)
    val spansMidnight = (rule.endHour * 60 + rule.endMinute) <= (rule.startHour * 60 + rule.startMinute)
    val durationMin = CustomScheduleManager.computeDurationMinutes(
        rule.startHour,
        rule.startMinute,
        rule.endHour,
        rule.endMinute,
    )
    val durationLabel = formatDurationBrief(durationMin)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Color(0x7A071718))
            .border(
                width = 1.dp,
                color = if (locked) ZenAmber.copy(alpha = 0.5f) else ZenBorderSoft,
                shape = RoundedCornerShape(15.dp),
            )
            .clickable(enabled = !locked, onClick = onEdit)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = mode.displayName,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$startText – ${if (spansMidnight) "次日 " else ""}$endText",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (rule.enabled) ZenMintStrong else ZenTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onDelete,
                    enabled = !locked,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "删除定时",
                        tint = if (locked) ZenTextFaint.copy(alpha = 0.4f) else ZenTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Switch(
                    checked = rule.enabled,
                    enabled = !locked,
                    onCheckedChange = onToggle,
                )
            }
        }

        val metaParts = buildList {
            if (rule.name.isNotBlank()) add(rule.name)
            add(CustomScheduleManager.formatDays(rule.daysMask))
            add(durationLabel)
            if (!isSuper && !spaceName.isNullOrBlank()) add(spaceName)
            if (rule.remindBefore5Min) add("提前5分强弹窗")
        }
        Text(
            text = if (locked) {
                "超禅锁定窗口中，中途不可关闭或删除"
            } else {
                metaParts.joinToString(" · ")
            },
            fontSize = 11.5.sp,
            color = if (locked) ZenAmber else ZenTextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CustomScheduleEditorDialog(
    initial: ScheduledFocusEntity?,
    spaces: List<WhitelistSpaceEntity>,
    defaultSpaceId: Long?,
    onDismiss: () -> Unit,
    onConfirm: (ScheduledFocusEntity) -> Unit,
) {
    var mode by remember { mutableStateOf(initial?.focusMode() ?: FocusMode.LIGHT_ZEN) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var startHour by remember { mutableIntStateOf(initial?.startHour ?: 20) }
    var startMinute by remember { mutableIntStateOf(initial?.startMinute ?: 0) }
    var endHour by remember { mutableIntStateOf(initial?.endHour ?: 21) }
    var endMinute by remember { mutableIntStateOf(initial?.endMinute ?: 0) }
    var daysMask by remember { mutableIntStateOf(initial?.daysMask ?: ScheduledFocusEntity.ALL_DAYS_MASK) }
    var spaceId by remember { mutableStateOf(initial?.spaceId ?: defaultSpaceId) }
    var remindBefore5Min by remember { mutableStateOf(initial?.remindBefore5Min ?: true) }

    val durationMin = CustomScheduleManager.computeDurationMinutes(startHour, startMinute, endHour, endMinute)
    val spansMidnight = (endHour * 60 + endMinute) <= (startHour * 60 + startMinute)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ZenSurfaceSolid,
        title = {
            Text(
                text = if (initial == null) "添加定时专注" else "编辑定时专注",
                color = ZenTextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 模式选择：轻禅 / 超禅
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Color(0x8C071718))
                        .border(1.dp, ZenBorder, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(FocusMode.LIGHT_ZEN, FocusMode.SUPER_ZEN).forEach { item ->
                        val selected = mode == item
                        val activeColor = if (item == FocusMode.SUPER_ZEN) ZenAmber else ZenJade
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (selected) activeColor else Color.Transparent)
                                .clickable { mode = item }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = item.displayName,
                                fontSize = 13.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) ZenOnAccent else ZenTextSecondary,
                            )
                        }
                    }
                }

                // 轻禅白名单空间选择
                if (mode == FocusMode.LIGHT_ZEN && spaces.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "轻禅放行空间",
                            fontSize = 12.sp,
                            color = ZenTextSecondary,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            spaces.forEach { space ->
                                val picked = spaceId == space.id
                                Text(
                                    text = space.name,
                                    fontSize = 12.sp,
                                    color = if (picked) ZenOnAccent else ZenTextPrimary,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (picked) ZenJade else Color(0x73071718))
                                        .border(1.dp, if (picked) ZenJade else ZenBorderSoft, CircleShape)
                                        .clickable { spaceId = space.id }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                // 可选名称
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 20) name = it },
                    label = { Text("备注名称（可选）") },
                    placeholder = { Text("如：晚自习、午休、睡前") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                // 开始与结束时间调节
                TimePickerStepperRow(
                    label = "开始时间",
                    hour = startHour,
                    minute = startMinute,
                    onChange = { h, m ->
                        startHour = h
                        startMinute = m
                    },
                )
                TimePickerStepperRow(
                    label = "结束时间",
                    hour = endHour,
                    minute = endMinute,
                    onChange = { h, m ->
                        endHour = h
                        endMinute = m
                    },
                )

                Text(
                    text = "预计时长：${formatDurationBrief(durationMin)}${if (spansMidnight) "（跨午夜至次日）" else ""}",
                    fontSize = 12.sp,
                    color = if (mode == FocusMode.SUPER_ZEN) ZenAmber else ZenMintStrong,
                )

                // 重复日期选择
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = "重复日期", fontSize = 12.sp, color = ZenTextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "每天" to ScheduledFocusEntity.ALL_DAYS_MASK,
                                "工作日" to ScheduledFocusEntity.WEEKDAYS_MASK,
                                "周末" to ScheduledFocusEntity.WEEKENDS_MASK,
                            ).forEach { (presetLabel, presetMask) ->
                                val active = daysMask == presetMask
                                Text(
                                    text = presetLabel,
                                    fontSize = 11.sp,
                                    color = if (active) ZenOnAccent else ZenTextSecondary,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) ZenJade else Color(0x73071718))
                                        .clickable { daysMask = presetMask }
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val dayLabels = listOf("一", "二", "三", "四", "五", "六", "日")
                        dayLabels.forEachIndexed { idx, label ->
                            val bit = 1 shl idx
                            val checked = (daysMask and bit) != 0
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (checked) ZenJade else Color(0x73071718))
                                    .border(1.dp, if (checked) ZenJade else ZenBorderSoft, CircleShape)
                                    .clickable {
                                        val toggled = daysMask xor bit
                                        if (toggled != 0) {
                                            daysMask = toggled
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (checked) ZenOnAccent else ZenTextSecondary,
                                )
                            }
                        }
                    }
                }

                // 提前 5 分钟无声强弹窗提醒
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "提前 5 分钟无声强弹窗",
                            fontSize = 13.sp,
                            color = ZenTextPrimary,
                        )
                        Text(
                            text = "开始前 5 分钟弹出居中提醒",
                            fontSize = 11.sp,
                            color = ZenTextSecondary,
                        )
                    }
                    Switch(
                        checked = remindBefore5Min,
                        onCheckedChange = { remindBefore5Min = it },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val entity = ScheduledFocusEntity(
                        id = initial?.id ?: 0L,
                        name = name.trim(),
                        mode = mode.name,
                        startHour = startHour.coerceIn(0, 23),
                        startMinute = startMinute.coerceIn(0, 59),
                        endHour = endHour.coerceIn(0, 23),
                        endMinute = endMinute.coerceIn(0, 59),
                        daysMask = if (daysMask == 0) ScheduledFocusEntity.ALL_DAYS_MASK else daysMask,
                        spaceId = if (mode == FocusMode.LIGHT_ZEN) spaceId else null,
                        remindBefore5Min = remindBefore5Min,
                        enabled = initial?.enabled ?: true,
                        createdAtMs = initial?.createdAtMs ?: System.currentTimeMillis(),
                    )
                    onConfirm(entity)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZenJade,
                    contentColor = ZenOnAccent,
                ),
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = ZenTextSecondary)
            }
        },
    )
}

@Composable
private fun TimePickerStepperRow(
    label: String,
    hour: Int,
    minute: Int,
    onChange: (Int, Int) -> Unit,
) {
    var hourText by remember(hour) { mutableStateOf(String.format("%02d", hour)) }
    var minuteText by remember(minute) { mutableStateOf(String.format("%02d", minute)) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x66071718))
            .border(1.dp, ZenBorderSoft, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = label, fontSize = 12.sp, color = ZenTextSecondary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TimeStepperButton(text = "-") {
                onChange((hour + 23) % 24, minute)
            }
            OutlinedTextField(
                value = hourText,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(2)
                    hourText = digits
                    digits.toIntOrNull()?.let { parsed ->
                        if (parsed in 0..23) onChange(parsed, minute)
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            TimeStepperButton(text = "+") {
                onChange((hour + 1) % 24, minute)
            }

            Text(
                text = ":",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = ZenMintStrong,
            )

            TimeStepperButton(text = "-") {
                onChange(hour, (minute + 55) % 60)
            }
            OutlinedTextField(
                value = minuteText,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(2)
                    minuteText = digits
                    digits.toIntOrNull()?.let { parsed ->
                        if (parsed in 0..59) onChange(hour, parsed)
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            TimeStepperButton(text = "+") {
                onChange(hour, (minute + 5) % 60)
            }
        }
    }
}

@Composable
private fun TimeStepperButton(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ZenJade.copy(alpha = 0.14f))
            .border(1.dp, ZenBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = ZenMintStrong,
        )
    }
}

@Composable
private fun NightStepRow(
    icon: ImageVector,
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
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = time,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = ZenMintStrong,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            color = ZenTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatDurationBrief(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h == 0 -> "$m 分钟"
        m == 0 -> "$h 小时"
        else -> "$h 小时 $m 分"
    }
}
