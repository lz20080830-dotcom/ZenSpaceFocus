package com.zenspace.focus.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.data.local.entity.ScheduledFocusEntity
import com.zenspace.focus.data.local.entity.WhitelistSpaceEntity
import com.zenspace.focus.data.prefs.UserPrefs
import com.zenspace.focus.domain.model.DurationDialMapper
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.domain.model.SoundItem
import com.zenspace.focus.domain.model.SoundLibrary
import com.zenspace.focus.service.CustomScheduleManager
import com.zenspace.focus.service.NightAutoZenScheduler
import com.zenspace.focus.shizuku.ShizukuStatus
import com.zenspace.focus.ui.components.AmbientSoundSheet
import com.zenspace.focus.ui.components.DurationDial
import com.zenspace.focus.ui.components.zenBounceClickable
import com.zenspace.focus.ui.theme.ZenTheme
import com.zenspace.focus.util.PermissionStatus
import com.zenspace.focus.util.ProtectionTier
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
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
    onAmbientTrackChange: (SoundItem) -> Unit,
    onAmbientVolumeChange: (Float) -> Unit,
    onAmbientSpeedChange: (Float) -> Unit,
    onNightAutoZenChange: (Boolean) -> Unit,
    onAllowVideoInNormalSuperZenChange: (Boolean) -> Unit,
    onPickVaultUris: (List<Uri>, (String) -> Unit) -> Unit,
    onRemoveVaultResource: (String) -> Unit,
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
    val context = LocalContext.current
    val colors = ZenTheme.colors
    val themeId = ZenTheme.themeId
    val accentColor = if (prefs.lastMode == FocusMode.SUPER_ZEN) colors.amber else colors.accent
    val currentSound = remember(context, prefs.ambientTrackId) {
        SoundLibrary.findByIdOrDefault(context, prefs.ambientTrackId)
    }
    val currentSpeed = prefs.speedForTrack(currentSound.id)

    var showAmbientSheet by remember { mutableStateOf(false) }
    var showQuickQuoteDialog by remember { mutableStateOf(false) }
    var showSuperZenConfirmDialog by remember { mutableStateOf(false) }
    var showExactAlarmPrompt by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<ScheduledFocusEntity?>(null) }
    var showScheduleEditor by remember { mutableStateOf(false) }
    var pendingDeleteSchedule by remember { mutableStateOf<ScheduledFocusEntity?>(null) }
    var vaultRejectionMessage by remember { mutableStateOf<String?>(null) }
    var showVaultManageSheet by remember { mutableStateOf(false) }
    var pendingRemoveVaultResource by remember { mutableStateOf<VaultResourceItem?>(null) }
    var isDialDragging by remember { mutableStateOf(false) }

    val vaultPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            onPickVaultUris(uris) { rejectionMsg ->
                vaultRejectionMessage = rejectionMsg
            }
        }
    }

    val selectedSpace = spaces.firstOrNull { it.id == prefs.lastSpaceId } ?: spaces.firstOrNull()
    val tier = permissionStatus.protectionTier(shizukuStatus)
    val readyCount = permissionStatus.readyCount(shizukuStatus)
    val nightSwitchLocked = prefs.nightAutoZenEnabled && NightAutoZenScheduler.isInNightLockWindow()

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = colors.background,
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
            // 顶部品牌栏固定在上方：禅静空间 / 留一点时间给自己 + 声景胶囊 + 记录/设置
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
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "留一点时间给自己",
                        fontSize = 11.sp,
                        color = colors.textFaint,
                        letterSpacing = 0.8.sp,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val soundBadgeText = if (prefs.ambientEnabled) {
                        if (abs(currentSpeed - UserPrefs.DEFAULT_SPEED) >= 0.01f) {
                            "${currentSound.displayName} ${String.format(Locale.US, "%.2fx", currentSpeed)}"
                        } else {
                            currentSound.displayName
                        }
                    } else {
                        "静默"
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (prefs.ambientEnabled) colors.accent.copy(alpha = 0.14f) else colors.surface
                            )
                            .border(
                                1.dp,
                                if (prefs.ambientEnabled) colors.accent.copy(alpha = 0.36f) else colors.border,
                                CircleShape,
                            )
                            .zenBounceClickable { showAmbientSheet = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (prefs.ambientEnabled) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentStrong),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Icon(
                            imageVector = if (prefs.ambientEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = "专注声景",
                            tint = if (prefs.ambientEnabled) colors.accentStrong else colors.textSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = soundBadgeText,
                            fontSize = 12.sp,
                            fontWeight = if (prefs.ambientEnabled) FontWeight.Medium else FontWeight.Normal,
                            color = if (prefs.ambientEnabled) colors.accentStrong else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.surface)
                            .border(1.dp, colors.borderSoft, CircleShape)
                            .zenBounceClickable(pressedScale = 0.92f, onClick = onOpenHistory),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.History,
                            contentDescription = "专注记录",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.surface)
                            .border(1.dp, colors.borderSoft, CircleShape)
                            .zenBounceClickable(pressedScale = 0.92f, onClick = onOpenSettings),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "空间设置",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // 左右滑动 + 底部按钮联动切换：Page 0 专注主界面，Page 1 定时专注界面（拖动圆盘时自动锁定翻页防误触）
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isDialDragging,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                if (page == 0) {
                    FocusMainPage(
                        prefs = prefs,
                        accentColor = accentColor,
                        sceneTitle = themeId.sceneTitle,
                        backgroundResId = themeId.backgroundResId,
                        selectedSpace = selectedSpace,
                        spaceAppCounts = spaceAppCounts,
                        tier = tier,
                        readyCount = readyCount,
                        totalPermissionCount = permissionStatus.totalCount,
                        isDialDragging = isDialDragging,
                        onDialDragActiveChange = { isDialDragging = it },
                        onSelectMode = onSelectMode,
                        onDurationChange = onDurationChange,
                        onOpenPermissions = onOpenPermissions,
                        onOpenSpaces = onOpenSpaces,
                        onOpenQuotes = onOpenQuotes,
                        nightSwitchLocked = nightSwitchLocked,
                        onAllowVideoInNormalSuperZenChange = onAllowVideoInNormalSuperZenChange,
                        onPickVaultFiles = {
                            vaultPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/plain",
                                    "application/epub+zip",
                                    "video/*",
                                    "application/octet-stream",
                                )
                            )
                        },
                        onOpenVaultManager = { showVaultManageSheet = true },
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
            selectedTrackId = currentSound.id,
            volume = prefs.ambientVolume,
            currentSpeed = currentSpeed,
            speedSliderStyle = prefs.speedSliderStyle,
            onToggleEnabled = onAmbientEnabledChange,
            onSelectTrack = onAmbientTrackChange,
            onVolumeChange = onAmbientVolumeChange,
            onSpeedChange = onAmbientSpeedChange,
            onDismiss = { showAmbientSheet = false },
        )
    }

    if (showQuickQuoteDialog) {
        var draft by remember(prefs.selectedQuoteText) { mutableStateOf(prefs.selectedQuoteText) }
        AlertDialog(
            onDismissRequest = { showQuickQuoteDialog = false },
            containerColor = colors.surfaceSolid,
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
                    Text("保存并存入文案库", color = colors.accentStrong)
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
                    Text("仅本次使用", color = colors.textSecondary)
                }
            },
        )
    }

    if (showSuperZenConfirmDialog) {
        val effectiveResources = prefs.vaultPreselectedResources.filter { res ->
            (!nightSwitchLocked && prefs.allowVideoInNormalSuperZen) || !res.fileType.isVideo
        }
        val videoCount = effectiveResources.count { it.fileType.isVideo }
        val noteUnlocked = prefs.noteUnlockPolicy.isUnlocked(FocusMode.SUPER_ZEN, prefs.lastDurationMinutes)
        val noteHint = if (noteUnlocked) {
            "清心便签：本次将启用左滑便签与阅读器速记"
        } else {
            "清心便签：当前规则（${prefs.noteUnlockPolicy.displayName.removeSuffix("（默认）")}）下暂不启用"
        }
        AlertDialog(
            onDismissRequest = { showSuperZenConfirmDialog = false },
            containerColor = colors.surfaceSolid,
            title = { Text("确认开始超禅？", color = colors.textBright) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "倒计时结束前不可退出，仅支持接听来电、紧急电话与查看本次锁定的本地资料；结束后自动解除所有限制。",
                        color = colors.textPrimary,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.borderSoft, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "设定时长：${DurationDialMapper.formatDuration(prefs.lastDurationMinutes)}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textBright,
                        )
                        Text(
                            text = if (effectiveResources.isEmpty()) {
                                "专注资料匣：未带入任何资料（开始后不可添加）"
                            } else if (videoCount > 0) {
                                "专注资料匣：已带入 ${effectiveResources.size} 份资料（含 $videoCount 个视频），开始后锁定"
                            } else {
                                "专注资料匣：已带入 ${effectiveResources.size} 份电子书/文档，开始后锁定"
                            },
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = noteHint,
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                        )
                    }
                    Text(
                        text = "当前防护等级：${tier.label} — ${tier.summary}",
                        color = if (tier == ProtectionTier.FULL_LOCK) colors.accentStrong else colors.amber,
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
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                ) {
                    Text("进入超禅")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showSuperZenConfirmDialog = false }) {
                    Text("再想想", color = colors.textSecondary)
                }
            },
        )
    }

    if (showExactAlarmPrompt) {
        AlertDialog(
            onDismissRequest = { showExactAlarmPrompt = false },
            containerColor = colors.surfaceSolid,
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
                    Text("前往配置", color = colors.accentStrong)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExactAlarmPrompt = false }) {
                    Text("稍后", color = colors.textSecondary)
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

    if (showVaultManageSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showVaultManageSheet = false },
            sheetState = sheetState,
            containerColor = colors.surfaceSolid,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "已选资料（${prefs.vaultPreselectedResources.size} 份）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textBright,
                    )
                    TextButton(
                        onClick = {
                            vaultPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/plain",
                                    "application/epub+zip",
                                    "video/*",
                                    "application/octet-stream",
                                )
                            )
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colors.accentStrong,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("添加资料", color = colors.accentStrong, fontSize = 13.sp)
                    }
                }

                Text(
                    text = "专注开始后将锁定此列表，仅可查看已选本地资料。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(14.dp))

                if (prefs.vaultPreselectedResources.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.borderSoft, RoundedCornerShape(14.dp))
                            .padding(vertical = 24.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "尚未添加任何资料，点击右上角「添加资料」选择本地 PDF、TXT、EPUB 或视频。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        prefs.vaultPreselectedResources.forEach { res ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.surfaceElevated)
                                    .border(1.dp, colors.borderSoft, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "[${res.fileType.displayName}] ${res.displayName}",
                                    fontSize = 13.sp,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                IconButton(
                                    onClick = { pendingRemoveVaultResource = res },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "移除资料",
                                        tint = colors.danger,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    pendingRemoveVaultResource?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemoveVaultResource = null },
            containerColor = colors.surfaceSolid,
            title = { Text("移出专注资料匣？", color = colors.textBright) },
            text = {
                Text(
                    text = "确定将「${target.displayName}」从资料匣移除吗？仅移出本应用列表，不会删除手机原文件。",
                    color = colors.textSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveVaultResource(target.uriString)
                        pendingRemoveVaultResource = null
                    },
                ) {
                    Text("移除", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveVaultResource = null }) {
                    Text("取消", color = colors.textSecondary)
                }
            },
        )
    }

    vaultRejectionMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { vaultRejectionMessage = null },
            containerColor = colors.surfaceSolid,
            title = { Text("部分资料未添加", color = colors.textBright) },
            text = { Text(msg, color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = { vaultRejectionMessage = null }) {
                    Text("知道了", color = colors.accentStrong)
                }
            },
        )
    }

    pendingDeleteSchedule?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSchedule = null },
            containerColor = colors.surfaceSolid,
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
                    Text("删除", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSchedule = null }) {
                    Text("取消", color = colors.textSecondary)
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
    val colors = ZenTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceSolid)
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.borderSoft),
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
    val colors = ZenTheme.colors
    val bgColor by animateColorAsState(
        targetValue = if (selected) colors.accent.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(220),
        label = "nav_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.accent.copy(alpha = 0.36f) else Color.Transparent,
        animationSpec = tween(220),
        label = "nav_border",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.accentStrong else colors.textSecondary,
        animationSpec = tween(220),
        label = "nav_content",
    )

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .zenBounceClickable(pressedScale = 0.96f, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(19.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = contentColor,
        )
    }
}

@Composable
private fun FocusMainPage(
    prefs: UserPrefs,
    accentColor: Color,
    sceneTitle: String,
    backgroundResId: Int,
    selectedSpace: WhitelistSpaceEntity?,
    spaceAppCounts: Map<Long, Int>,
    tier: ProtectionTier,
    readyCount: Int,
    totalPermissionCount: Int,
    isDialDragging: Boolean,
    onDialDragActiveChange: (Boolean) -> Unit,
    onSelectMode: (FocusMode) -> Unit,
    onDurationChange: (Int) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSpaces: () -> Unit,
    nightSwitchLocked: Boolean,
    onAllowVideoInNormalSuperZenChange: (Boolean) -> Unit,
    onPickVaultFiles: () -> Unit,
    onOpenVaultManager: () -> Unit,
    onOpenQuotes: () -> Unit,
    onQuickQuoteClick: () -> Unit,
    onStartClick: () -> Unit,
) {
    val colors = ZenTheme.colors
    val isDark = ZenTheme.isDark
    val isSuperZen = prefs.lastMode == FocusMode.SUPER_ZEN
    val modeAccent by animateColorAsState(
        targetValue = if (isSuperZen) colors.amber else colors.accent,
        animationSpec = tween(320),
        label = "home_mode_accent",
    )
    val modeAccentEnd by animateColorAsState(
        targetValue = if (isSuperZen) {
            if (isDark) colors.amber.copy(alpha = 0.78f) else colors.amber
        } else {
            colors.accentStrong
        },
        animationSpec = tween(320),
        label = "home_mode_accent_end",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = !isDialDragging)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 原生防护能力状态条：满血就绪时收拢为克制单行胶囊，把视觉焦点还给山谷舞台与时间盘
        if (tier == ProtectionTier.FULL_LOCK) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, colors.borderSoft, CircleShape)
                    .zenBounceClickable(pressedScale = 0.985f) { onOpenPermissions() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = colors.accentStrong,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "原生守护 · ${tier.label}（$readyCount/$totalPermissionCount）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "权限",
                        fontSize = 11.5.sp,
                        color = colors.textSecondary,
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.textFaint,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface)
                    .border(
                        width = 1.dp,
                        color = if (tier == ProtectionTier.UNPROTECTED) colors.amber.copy(alpha = 0.55f) else colors.border,
                        shape = RoundedCornerShape(16.dp),
                    )
                    .zenBounceClickable(pressedScale = 0.985f) { onOpenPermissions() }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "原生守护 · ${tier.label}（$readyCount/$totalPermissionCount）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (tier == ProtectionTier.UNPROTECTED) colors.amber else colors.accentStrong,
                    )
                    Text(
                        text = tier.summary,
                        fontSize = 11.5.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "去配置",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (tier == ProtectionTier.UNPROTECTED) colors.amber else colors.accent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            (if (tier == ProtectionTier.UNPROTECTED) colors.amber else colors.accent).copy(alpha = 0.14f)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        // 主题山谷主舞台卡片（支持背景图平滑交叉淡化与模式色温平滑过渡）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .border(1.dp, modeAccent.copy(alpha = if (isDark) 0.28f else 0.24f), RoundedCornerShape(28.dp)),
        ) {
            Crossfade(
                targetState = backgroundResId,
                animationSpec = tween(durationMillis = 480),
                modifier = Modifier.matchParentSize(),
                label = "theme_stage_bg",
            ) { resId ->
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = sceneTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(
                                    colors.background.copy(alpha = 0.66f),
                                    colors.background.copy(alpha = 0.26f),
                                    colors.background.copy(alpha = 0.82f),
                                )
                            } else {
                                listOf(
                                    colors.background.copy(alpha = 0.46f),
                                    colors.background.copy(alpha = 0.20f),
                                    colors.background.copy(alpha = 0.62f),
                                )
                            }
                        )
                    ),
            )

            // 右上角场景角标
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 16.dp)
                    .clip(CircleShape)
                    .background(colors.background.copy(alpha = if (isDark) 0.42f else 0.56f))
                    .padding(horizontal = 9.dp, vertical = 3.5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Landscape,
                    contentDescription = null,
                    tint = colors.textPrimary.copy(alpha = 0.72f),
                    modifier = Modifier.size(12.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = sceneTitle,
                    fontSize = 10.5.sp,
                    color = colors.textPrimary.copy(alpha = 0.76f),
                    letterSpacing = 0.8.sp,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(10.dp))

                // 轻禅 / 超禅 模式切换胶囊（轻禅清雅青调 · 超禅沉稳琥珀调）
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(FocusMode.LIGHT_ZEN, FocusMode.SUPER_ZEN).forEach { mode ->
                        val selected = prefs.lastMode == mode
                        val pillBrush = if (selected) {
                            Brush.linearGradient(listOf(modeAccentEnd, modeAccent))
                        } else {
                            Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(pillBrush)
                                .zenBounceClickable(pressedScale = 0.96f) { onSelectMode(mode) }
                                .padding(horizontal = 22.dp, vertical = 8.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (mode == FocusMode.LIGHT_ZEN) Icons.Rounded.Spa else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (selected) colors.onAccent else colors.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = mode.displayName,
                                color = if (selected) colors.onAccent else colors.textSecondary,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }

                // 轻禅模式下内嵌当前白名单空间入口
                if (!isSuperZen) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isDark) colors.background.copy(alpha = 0.62f) else colors.surface)
                            .border(1.dp, colors.border, CircleShape)
                            .zenBounceClickable { onOpenSpaces() }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val count = selectedSpace?.let { spaceAppCounts[it.id] ?: 0 } ?: 0
                        Text(
                            text = "${selectedSpace?.name ?: "未选空间"} · 已放行 $count 个应用",
                            fontSize = 12.sp,
                            color = colors.textPrimary,
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.textFaint,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                DurationDial(
                    durationMinutes = prefs.lastDurationMinutes,
                    accentColor = modeAccent,
                    onDurationChange = onDurationChange,
                    onDragActiveChange = onDialDragActiveChange,
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 带回弹微交互的主开始按钮（随轻禅/超禅色调自然呼应）
                Row(
                    modifier = Modifier
                        .height(50.dp)
                        .width(212.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(modeAccentEnd, modeAccent)))
                        .border(1.dp, Color.White.copy(alpha = if (isDark) 0.22f else 0.35f), CircleShape)
                        .zenBounceClickable(pressedScale = 0.95f, onClick = onStartClick),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (isSuperZen) Icons.Rounded.Lock else Icons.Rounded.Spa,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "开始${prefs.lastMode.displayName}",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        color = colors.onAccent,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 精简合一的专注文案与文案库入口
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.background.copy(alpha = if (isDark) 0.44f else 0.56f))
                        .border(1.dp, colors.borderSoft, CircleShape)
                        .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(CircleShape)
                            .clickable { onQuickQuoteClick() }
                            .padding(vertical = 3.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "「${prefs.selectedQuoteText}」",
                            fontSize = 13.sp,
                            color = colors.textPrimary.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "编辑文案",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(12.dp)
                            .background(colors.border),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "文案库",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = modeAccent,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onOpenQuotes() }
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (!isSuperZen) {
                        "轻禅可随时结束 · 滑环或轻点轨道调时"
                    } else {
                        "超禅到时自动解除 · 滑环或轻点轨道调时"
                    },
                    fontSize = 11.sp,
                    color = colors.textPrimary.copy(alpha = 0.62f),
                )
            }
        }

        // 专注资料匣紧凑入口卡片（展示已选格式徽标，点击展开管理抽屉）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                .clickable {
                    if (prefs.vaultPreselectedResources.isEmpty()) {
                        onPickVaultFiles()
                    } else {
                        onOpenVaultManager()
                    }
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(colors.accent.copy(alpha = 0.14f))
                            .border(1.dp, colors.accent.copy(alpha = 0.28f), RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = colors.accentStrong,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (prefs.vaultPreselectedResources.isEmpty()) {
                                "专注资料匣"
                            } else {
                                "专注资料匣 · ${prefs.vaultPreselectedResources.size} 份"
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                        )
                        val ruleHint = when {
                            nightSwitchLocked -> "夜间锁窗期仅限电子书（PDF / TXT / EPUB）"
                            !isSuperZen -> "轻禅支持 PDF / TXT / EPUB 与本地视频"
                            prefs.allowVideoInNormalSuperZen -> "超禅已允许带入视频 · 开始后锁定"
                            else -> "超禅默认仅限 PDF / TXT / EPUB"
                        }
                        Text(
                            text = ruleHint,
                            fontSize = 11.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (prefs.vaultPreselectedResources.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.borderSoft, CircleShape)
                            .clickable { onOpenVaultManager() }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("管理", fontSize = 12.sp, color = colors.textPrimary)
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.14f))
                            .border(1.dp, colors.accent.copy(alpha = 0.32f), CircleShape)
                            .clickable { onPickVaultFiles() }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colors.accentStrong,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("导入", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.accentStrong)
                    }
                }
            }

            if (prefs.vaultPreselectedResources.isNotEmpty()) {
                val grouped = remember(prefs.vaultPreselectedResources) {
                    prefs.vaultPreselectedResources.groupingBy { it.fileType }.eachCount()
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    grouped.forEach { (type, count) ->
                        Text(
                            text = "${type.displayName} · $count",
                            fontSize = 11.sp,
                            color = colors.accentStrong,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.accent.copy(alpha = 0.12f))
                                .border(1.dp, colors.borderSoft, CircleShape)
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (isSuperZen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSoft, RoundedCornerShape(12.dp))
                        .clickable(enabled = !nightSwitchLocked) {
                            onAllowVideoInNormalSuperZenChange(!prefs.allowVideoInNormalSuperZen)
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "本次允许带入视频",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (nightSwitchLocked) colors.textFaint else colors.textPrimary,
                        )
                        if (nightSwitchLocked) {
                            Text(
                                text = "00:25–06:00 夜间自动超禅锁窗期不可更改",
                                fontSize = 10.5.sp,
                                color = colors.amber,
                            )
                        }
                    }
                    Switch(
                        checked = if (nightSwitchLocked) false else prefs.allowVideoInNormalSuperZen,
                        onCheckedChange = { onAllowVideoInNormalSuperZenChange(it) },
                        enabled = !nightSwitchLocked,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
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
    val colors = ZenTheme.colors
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
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(20.dp))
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
                            .background(colors.accent.copy(alpha = 0.14f))
                            .border(1.dp, colors.accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = colors.accentStrong,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "夜间自动超禅",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = if (nightSwitchLocked) {
                                "00:25–06:00 锁定中，中途不可关闭"
                            } else {
                                "每天固定时段，给休息留一份安静"
                            },
                            fontSize = 12.sp,
                            color = if (nightSwitchLocked) colors.amber else colors.textSecondary,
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.borderSoft, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                NightStepRow(
                    icon = Icons.Rounded.NotificationsActive,
                    time = "00:25",
                    label = "提前 5 分钟无声强弹窗提醒",
                    tint = colors.accent,
                    showConnectorBelow = true,
                )
                NightStepRow(
                    icon = Icons.Rounded.Lock,
                    time = "00:30",
                    label = "自动进入超禅（中途不可修改）",
                    tint = colors.accent,
                    showConnectorBelow = true,
                )
                NightStepRow(
                    icon = Icons.Rounded.WbTwilight,
                    time = "06:00",
                    label = "自动结束并恢复勿扰与状态栏",
                    tint = colors.amber,
                    showConnectorBelow = false,
                )
            }
        }

        // 2. 可自由选择增添的自定义定时专注（轻禅 / 超禅）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(20.dp))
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
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "自由增添轻禅 / 超禅时段，支持跨午夜",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent)
                        .zenBounceClickable(pressedScale = 0.95f, onClick = onAddScheduleClick)
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "添加定时",
                        tint = colors.onAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "添加",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onAccent,
                    )
                }
            }

            if (schedules.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSoft, RoundedCornerShape(14.dp))
                        .clickable(onClick = onAddScheduleClick)
                        .padding(horizontal = 16.dp, vertical = 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "暂无自定义定时，点击右上角「+ 添加」自由设定轻禅或超禅时段",
                        fontSize = 12.5.sp,
                        color = colors.textSecondary,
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
    val colors = ZenTheme.colors
    val mode = rule.focusMode()
    val isSuper = mode == FocusMode.SUPER_ZEN
    val accent = if (isSuper) colors.amber else colors.accent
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
            .background(colors.surfaceElevated)
            .border(
                width = 1.dp,
                color = if (locked) colors.amber.copy(alpha = 0.5f) else colors.borderSoft,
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
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (rule.enabled) colors.accentStrong else colors.textSecondary,
                        fontFeatureSettings = "tnum",
                    ),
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
                        tint = if (locked) colors.textFaint.copy(alpha = 0.4f) else colors.textSecondary,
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
            color = if (locked) colors.amber else colors.textSecondary,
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
    val colors = ZenTheme.colors
    var mode by remember { mutableStateOf(initial?.focusMode() ?: FocusMode.LIGHT_ZEN) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var startHour by remember { mutableIntStateOf(initial?.startHour ?: 20) }
    var startMinute by remember { mutableIntStateOf(initial?.startMinute ?: 0) }
    var endHour by remember { mutableIntStateOf(initial?.endHour ?: 21) }
    var endMinute by remember { mutableIntStateOf(initial?.endMinute ?: 0) }
    var daysMask by remember { mutableIntStateOf(initial?.daysMask ?: ScheduledFocusEntity.ALL_DAYS_MASK) }
    var spaceId by remember { mutableStateOf(initial?.spaceId ?: defaultSpaceId) }
    var remindBefore5Min by remember { mutableStateOf(initial?.remindBefore5Min ?: true) }
    var useKeyboardInput by remember { mutableStateOf(false) }

    val durationMin = CustomScheduleManager.computeDurationMinutes(startHour, startMinute, endHour, endMinute)
    val spansMidnight = (endHour * 60 + endMinute) <= (startHour * 60 + startMinute)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceSolid,
        title = {
            Text(
                text = if (initial == null) "添加定时专注" else "编辑定时专注",
                color = colors.textPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(FocusMode.LIGHT_ZEN, FocusMode.SUPER_ZEN).forEach { item ->
                        val selected = mode == item
                        val activeColor = if (item == FocusMode.SUPER_ZEN) colors.amber else colors.accent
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
                                color = if (selected) colors.onAccent else colors.textSecondary,
                            )
                        }
                    }
                }

                if (mode == FocusMode.LIGHT_ZEN && spaces.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "轻禅放行空间",
                            fontSize = 12.sp,
                            color = colors.textSecondary,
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
                                    color = if (picked) colors.onAccent else colors.textPrimary,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (picked) colors.accent else colors.surfaceElevated)
                                        .border(1.dp, if (picked) colors.accent else colors.borderSoft, CircleShape)
                                        .clickable { spaceId = space.id }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 20) name = it },
                    label = { Text("备注名称（可选）") },
                    placeholder = { Text("如：晚自习、午休、睡前") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "时间段",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.borderSoft, CircleShape)
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        listOf(
                            Triple(false, "微调", Icons.Rounded.Tune),
                            Triple(true, "键盘输入", Icons.Rounded.Keyboard),
                        ).forEach { (isKb, label, icon) ->
                            val active = useKeyboardInput == isKb
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) colors.accent else Color.Transparent)
                                    .clickable { useKeyboardInput = isKb }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (active) colors.onAccent else colors.textSecondary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) colors.onAccent else colors.textSecondary,
                                )
                            }
                        }
                    }
                }

                TimePickerStepperRow(
                    label = "开始时间",
                    hour = startHour,
                    minute = startMinute,
                    useKeyboardInput = useKeyboardInput,
                    onSwitchToKeyboard = { useKeyboardInput = true },
                    onChange = { h, m ->
                        startHour = h
                        startMinute = m
                    },
                )
                TimePickerStepperRow(
                    label = "结束时间",
                    hour = endHour,
                    minute = endMinute,
                    useKeyboardInput = useKeyboardInput,
                    onSwitchToKeyboard = { useKeyboardInput = true },
                    onChange = { h, m ->
                        endHour = h
                        endMinute = m
                    },
                )

                Text(
                    text = "预计时长：${formatDurationBrief(durationMin)}${if (spansMidnight) "（跨午夜至次日）" else ""}",
                    fontSize = 12.sp,
                    color = if (mode == FocusMode.SUPER_ZEN) colors.amber else colors.accentStrong,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = "重复日期", fontSize = 12.sp, color = colors.textSecondary)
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
                                    color = if (active) colors.onAccent else colors.textSecondary,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) colors.accent else colors.surfaceElevated)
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
                                    .background(if (checked) colors.accent else colors.surfaceElevated)
                                    .border(1.dp, if (checked) colors.accent else colors.borderSoft, CircleShape)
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
                                    color = if (checked) colors.onAccent else colors.textSecondary,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "提前 5 分钟无声强弹窗",
                            fontSize = 13.sp,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "开始前 5 分钟弹出居中提醒",
                            fontSize = 11.sp,
                            color = colors.textSecondary,
                        )
                    }
                    Switch(
                        checked = remindBefore5Min,
                        onCheckedChange = { remindBefore5Min = it },
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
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
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun TimePickerStepperRow(
    label: String,
    hour: Int,
    minute: Int,
    useKeyboardInput: Boolean,
    onSwitchToKeyboard: () -> Unit,
    onChange: (Int, Int) -> Unit,
) {
    val colors = ZenTheme.colors
    var hourText by remember(useKeyboardInput) {
        mutableStateOf(String.format(Locale.US, "%02d", hour))
    }
    var minuteText by remember(useKeyboardInput) {
        mutableStateOf(String.format(Locale.US, "%02d", minute))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .border(1.dp, colors.borderSoft, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, fontSize = 12.sp, color = colors.textSecondary)
            if (!useKeyboardInput) {
                Text(
                    text = "点数字可键盘输入",
                    fontSize = 10.5.sp,
                    color = colors.textFaint,
                )
            }
        }

        if (useKeyboardInput) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = hourText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(2)
                        hourText = digits
                        digits.toIntOrNull()?.let { parsed ->
                            if (parsed in 0..23) onChange(parsed, minute)
                        }
                    },
                    label = { Text("时 (0–23)") },
                    singleLine = true,
                    isError = hourText.isNotEmpty() && ((hourText.toIntOrNull() ?: -1) !in 0..23),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = ":",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.accentStrong,
                )
                OutlinedTextField(
                    value = minuteText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(2)
                        minuteText = digits
                        digits.toIntOrNull()?.let { parsed ->
                            if (parsed in 0..59) onChange(hour, parsed)
                        }
                    },
                    label = { Text("分 (0–59)") },
                    singleLine = true,
                    isError = minuteText.isNotEmpty() && ((minuteText.toIntOrNull() ?: -1) !in 0..59),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                TimeStepperButton(text = "-") {
                    onChange((hour + 23) % 24, minute)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                        .clickable(onClick = onSwitchToKeyboard),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = String.format(Locale.US, "%02d", hour),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textBright,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                TimeStepperButton(text = "+") {
                    onChange((hour + 1) % 24, minute)
                }

                Text(
                    text = ":",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.accentStrong,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )

                TimeStepperButton(text = "-") {
                    onChange(hour, (minute + 55) % 60)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                        .clickable(onClick = onSwitchToKeyboard),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = String.format(Locale.US, "%02d", minute),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textBright,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                TimeStepperButton(text = "+") {
                    onChange(hour, (minute + 5) % 60)
                }
            }
        }
    }
}

@Composable
private fun TimeStepperButton(
    text: String,
    onClick: () -> Unit,
) {
    val colors = ZenTheme.colors
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.accent.copy(alpha = 0.14f))
            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.accentStrong,
        )
    }
}

@Composable
private fun NightStepRow(
    icon: ImageVector,
    time: String,
    label: String,
    tint: Color,
    showConnectorBelow: Boolean = false,
) {
    val colors = ZenTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(30.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f))
                    .border(1.dp, tint.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            }
            if (showConnectorBelow) {
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .height(14.dp)
                        .background(colors.border),
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = time,
                style = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentStrong,
                    fontFeatureSettings = "tnum",
                ),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
