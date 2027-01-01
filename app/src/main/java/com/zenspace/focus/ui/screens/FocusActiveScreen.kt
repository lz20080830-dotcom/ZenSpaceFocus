package com.zenspace.focus.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zenspace.focus.data.prefs.UserPrefs
import com.zenspace.focus.domain.model.DurationDialMapper
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.domain.model.SoundItem
import com.zenspace.focus.domain.model.SoundLibrary
import com.zenspace.focus.domain.model.VaultFileType
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.service.ActiveFocusUiState
import com.zenspace.focus.service.FocusRuntimeState
import com.zenspace.focus.ui.components.AmbientSoundSheet
import com.zenspace.focus.ui.components.zenBounceClickable
import com.zenspace.focus.ui.components.vault.EpubVaultViewer
import com.zenspace.focus.ui.components.vault.PdfVaultViewer
import com.zenspace.focus.ui.components.vault.TxtVaultViewer
import com.zenspace.focus.ui.components.vault.VaultBottomSheet
import com.zenspace.focus.ui.components.vault.VideoVaultViewer
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private data class AllowedAppShortcut(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusActiveScreen(
    activeState: ActiveFocusUiState,
    prefs: UserPrefs,
    activeSpaceName: String? = null,
    activeNoteText: String = "",
    onNoteTextChange: (String) -> Unit = {},
    onUpdateVaultProgress: (String, VaultProgress) -> Unit = { _, _ -> },
    onExitLightZen: () -> Unit,
    onAmbientEnabledChange: (Boolean) -> Unit,
    onAmbientTrackChange: (SoundItem) -> Unit,
    onAmbientVolumeChange: (Float) -> Unit,
    onAmbientSpeedChange: (Float) -> Unit,
) {
    val context = LocalContext.current
    val colors = ZenTheme.colors
    val themeId = ZenTheme.themeId
    val isDark = ZenTheme.isDark
    val isSuperZen = activeState.mode == FocusMode.SUPER_ZEN
    val noteEnabled = prefs.noteUnlockPolicy.isUnlocked(activeState.mode, activeState.plannedDurationMin)
    val accentColor = if (isSuperZen) colors.amber else colors.accentStrong

    val currentSound = remember(context, prefs.ambientTrackId) {
        SoundLibrary.findByIdOrDefault(context, prefs.ambientTrackId)
    }
    val currentSpeed = prefs.speedForTrack(currentSound.id)

    var showExitConfirm by remember { mutableStateOf(false) }
    var showAmbientSheet by remember { mutableStateOf(false) }
    var showSpaceAppsSheet by remember { mutableStateOf(false) }
    var showVaultSheet by remember { mutableStateOf(false) }
    var showQuickNoteSheet by remember { mutableStateOf(false) }
    var openedResource by remember { mutableStateOf<VaultResourceItem?>(null) }

    // 便签采用本地态主导 + 400ms 防抖落盘，消除每敲一字写磁盘与中文输入法回流跳光标问题
    var localNoteText by remember(activeState.sessionId) { mutableStateOf(activeNoteText) }
    var hasSyncedExternalNote by remember(activeState.sessionId) { mutableStateOf(activeNoteText.isNotEmpty()) }
    var lastPersistedNote by remember(activeState.sessionId) { mutableStateOf(activeNoteText) }
    val latestOnNoteTextChange by rememberUpdatedState(onNoteTextChange)

    LaunchedEffect(activeState.sessionId, activeNoteText) {
        if (!hasSyncedExternalNote && localNoteText.isEmpty() && activeNoteText.isNotEmpty()) {
            localNoteText = activeNoteText
            lastPersistedNote = activeNoteText
            hasSyncedExternalNote = true
        }
    }

    LaunchedEffect(activeState.sessionId, localNoteText) {
        if (localNoteText == lastPersistedNote) return@LaunchedEffect
        delay(400L)
        lastPersistedNote = localNoteText
        latestOnNoteTextChange(localNoteText)
    }

    DisposableEffect(activeState.sessionId) {
        onDispose {
            if (localNoteText != lastPersistedNote) {
                lastPersistedNote = localNoteText
                latestOnNoteTextChange(localNoteText)
            }
            FocusRuntimeState.setVaultViewerOpen(false)
        }
    }

    // 通知无障碍服务当前是否处于资料阅读器/速记抽屉中，以便在超禅期间放行应用内系统返回键
    LaunchedEffect(openedResource, showQuickNoteSheet) {
        FocusRuntimeState.setVaultViewerOpen(openedResource != null || showQuickNoteSheet)
    }

    val allowedAppShortcuts by produceState<List<AllowedAppShortcut>>(
        initialValue = emptyList(),
        key1 = activeState.allowedPackages,
        key2 = isSuperZen,
    ) {
        if (isSuperZen || activeState.allowedPackages.isEmpty()) {
            value = emptyList()
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            activeState.allowedPackages
                .asSequence()
                .filter { it != context.packageName }
                .mapNotNull { pkg ->
                    if (pm.getLaunchIntentForPackage(pkg) == null) return@mapNotNull null
                    runCatching {
                        val appInfo = pm.getApplicationInfo(pkg, 0)
                        val label = pm.getApplicationLabel(appInfo)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                        val icon = runCatching {
                            pm.getApplicationIcon(appInfo).toBitmap(112, 112).asImageBitmap()
                        }.getOrNull()
                        AllowedAppShortcut(packageName = pkg, label = label, icon = icon)
                    }.getOrNull()
                }
                .sortedBy { it.label.lowercase(Locale.getDefault()) }
                .toList()
        }
    }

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

    // 返回键：先关闭速记抽屉，再关闭资料阅读器/播放器，超禅期间其余情况吞掉返回事件
    BackHandler(enabled = showQuickNoteSheet || openedResource != null || isSuperZen) {
        when {
            showQuickNoteSheet -> {
                hideSoftKeyboard(context)
                showQuickNoteSheet = false
            }
            openedResource != null -> {
                openedResource = null
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        // 主题山谷暗调背景层
        Crossfade(
            targetState = themeId.backgroundResId,
            animationSpec = tween(durationMillis = 480),
            label = "active_theme_bg",
        ) { resId ->
            Image(
                painter = painterResource(id = resId),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (isDark) 0.36f else 0.50f),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(
                                colors.background.copy(alpha = 0.70f),
                                colors.background.copy(alpha = 0.44f),
                                colors.background.copy(alpha = 0.88f),
                            )
                        } else {
                            listOf(
                                colors.background.copy(alpha = 0.48f),
                                colors.background.copy(alpha = 0.24f),
                                colors.background.copy(alpha = 0.62f),
                            )
                        },
                    ),
                ),
        )

        if (noteEnabled) {
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
            val pagerScope = rememberCoroutineScope()
            LaunchedEffect(pagerState.currentPage) {
                if (pagerState.currentPage == 0) {
                    hideSoftKeyboard(context)
                    if (localNoteText != lastPersistedNote) {
                        lastPersistedNote = localNoteText
                        latestOnNoteTextChange(localNoteText)
                    }
                }
            }
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = openedResource == null && !showVaultSheet && !showAmbientSheet && !showQuickNoteSheet,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                if (page == 0) {
                    FocusCountdownContent(
                        activeState = activeState,
                        prefs = prefs,
                        isSuperZen = isSuperZen,
                        noteEnabled = true,
                        accentColor = accentColor,
                        activeSpaceName = activeSpaceName,
                        allowedAppsCount = allowedAppShortcuts.size,
                        currentSoundName = currentSound.displayName,
                        currentSpeed = currentSpeed,
                        onOpenNotepadPage = {
                            pagerScope.launch { pagerState.animateScrollToPage(1) }
                        },
                        onOpenSpaceApps = { showSpaceAppsSheet = true },
                        onOpenVault = { showVaultSheet = true },
                        onOpenAmbient = { showAmbientSheet = true },
                        onOpenExitConfirm = { showExitConfirm = true },
                        onDialEmergency = {
                            runCatching {
                                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(dialIntent)
                            }
                        },
                    )
                } else {
                    SuperZenNotePadPage(
                        noteText = localNoteText,
                        remainingMs = activeState.remainingMs,
                        onNoteTextChange = { localNoteText = it },
                    )
                }
            }
        } else {
            FocusCountdownContent(
                activeState = activeState,
                prefs = prefs,
                isSuperZen = isSuperZen,
                noteEnabled = false,
                accentColor = accentColor,
                activeSpaceName = activeSpaceName,
                allowedAppsCount = allowedAppShortcuts.size,
                currentSoundName = currentSound.displayName,
                currentSpeed = currentSpeed,
                onOpenSpaceApps = { showSpaceAppsSheet = true },
                onOpenVault = { showVaultSheet = true },
                onOpenAmbient = { showAmbientSheet = true },
                onOpenExitConfirm = { showExitConfirm = true },
                onDialEmergency = {
                    runCatching {
                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(dialIntent)
                    }
                },
            )
        }

        // 全屏资料查看器覆盖层（纯离线、无外链跳转；若便签已解锁则提供顶栏速记入口）
        openedResource?.let { res ->
            val progress = prefs.vaultProgressMap[res.uriString] ?: VaultProgress()
            val openQuickNoteCallback: (() -> Unit)? = if (noteEnabled) {
                { showQuickNoteSheet = true }
            } else {
                null
            }
            when (res.fileType) {
                VaultFileType.PDF -> PdfVaultViewer(
                    item = res,
                    initialProgress = progress,
                    keepScreenOn = prefs.readerKeepScreenOn,
                    onUpdateProgress = { onUpdateVaultProgress(res.uriString, it) },
                    onOpenQuickNote = openQuickNoteCallback,
                    onClose = { openedResource = null },
                )
                VaultFileType.TXT -> TxtVaultViewer(
                    item = res,
                    initialProgress = progress,
                    keepScreenOn = prefs.readerKeepScreenOn,
                    onUpdateProgress = { onUpdateVaultProgress(res.uriString, it) },
                    onOpenQuickNote = openQuickNoteCallback,
                    onClose = { openedResource = null },
                )
                VaultFileType.EPUB -> EpubVaultViewer(
                    item = res,
                    initialProgress = progress,
                    keepScreenOn = prefs.readerKeepScreenOn,
                    onUpdateProgress = { onUpdateVaultProgress(res.uriString, it) },
                    onOpenQuickNote = openQuickNoteCallback,
                    onClose = { openedResource = null },
                )
                VaultFileType.VIDEO -> VideoVaultViewer(
                    item = res,
                    initialProgress = progress,
                    isSuperZen = isSuperZen,
                    keepScreenOn = prefs.readerKeepScreenOn,
                    onUpdateProgress = { onUpdateVaultProgress(res.uriString, it) },
                    onOpenQuickNote = openQuickNoteCallback,
                    onClose = { openedResource = null },
                )
            }
        }
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = colors.surfaceSolid,
            title = { Text("退出本次轻禅？", color = colors.textBright) },
            text = { Text("提前退出后，本次专注将被记录为「未完成」。", color = colors.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        showExitConfirm = false
                        onExitLightZen()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                ) {
                    Text("确认退出", color = colors.onAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("继续专注", color = colors.accent)
                }
            },
        )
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

    if (showVaultSheet) {
        VaultBottomSheet(
            resources = activeState.activeResources,
            onSelectResource = { res ->
                showVaultSheet = false
                openedResource = res
            },
            onDismiss = { showVaultSheet = false },
        )
    }

    if (showQuickNoteSheet && noteEnabled) {
        val quickNoteSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                hideSoftKeyboard(context)
                if (localNoteText != lastPersistedNote) {
                    lastPersistedNote = localNoteText
                    latestOnNoteTextChange(localNoteText)
                }
                showQuickNoteSheet = false
            },
            sheetState = quickNoteSheetState,
            containerColor = colors.surfaceSolid,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 340.dp, max = 520.dp)
                    .navigationBarsPadding(),
            ) {
                SuperZenNotePadPage(
                    noteText = localNoteText,
                    remainingMs = activeState.remainingMs,
                    onNoteTextChange = { localNoteText = it },
                    compactHeader = true,
                    onCloseQuickDrawer = {
                        hideSoftKeyboard(context)
                        if (localNoteText != lastPersistedNote) {
                            lastPersistedNote = localNoteText
                            latestOnNoteTextChange(localNoteText)
                        }
                        showQuickNoteSheet = false
                    },
                )
            }
        }
    }

    if (showSpaceAppsSheet && !isSuperZen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val spaceTitle = activeSpaceName?.takeIf { it.isNotBlank() } ?: "白名单空间"
        ModalBottomSheet(
            onDismissRequest = { showSpaceAppsSheet = false },
            sheetState = sheetState,
            containerColor = colors.surfaceSolid,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
            ) {
                Text(
                    text = "$spaceTitle · 放行应用",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textBright,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "轻禅期间点击下方应用即可直接使用，其余应用将保持拦截。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(16.dp))

                if (allowedAppShortcuts.isEmpty()) {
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
                            text = "当前空间尚未添加放行应用。\n退出轻禅后可在首页「白名单空间」中勾选允许使用的应用。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        allowedAppShortcuts.chunked(4).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowItems.forEach { app ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                showSpaceAppsSheet = false
                                                runCatching {
                                                    val launch = context.packageManager
                                                        .getLaunchIntentForPackage(app.packageName)
                                                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    if (launch != null) {
                                                        context.startActivity(launch)
                                                    }
                                                }
                                            }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        if (app.icon != null) {
                                            Image(
                                                bitmap = app.icon,
                                                contentDescription = app.label,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(12.dp)),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(colors.surfaceElevated),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Apps,
                                                    contentDescription = null,
                                                    tint = colors.accent,
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = app.label,
                                            fontSize = 11.5.sp,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                                repeat(4 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun FocusCountdownContent(
    activeState: ActiveFocusUiState,
    prefs: UserPrefs,
    isSuperZen: Boolean,
    noteEnabled: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    activeSpaceName: String?,
    allowedAppsCount: Int,
    currentSoundName: String,
    currentSpeed: Float,
    onOpenNotepadPage: (() -> Unit)? = null,
    onOpenSpaceApps: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenAmbient: () -> Unit,
    onOpenExitConfirm: () -> Unit,
    onDialEmergency: () -> Unit,
) {
    val colors = ZenTheme.colors
    val isDark = ZenTheme.isDark

    val totalPlannedMs = (activeState.plannedDurationMin.coerceAtLeast(1) * 60_000L)
    val elapsedProgress = (1f - (activeState.remainingMs.toFloat() / totalPlannedMs.toFloat())).coerceIn(0f, 1f)
    val endTimeLabel = remember(activeState.endTimestampMs) {
        if (activeState.endTimestampMs > 0L) {
            val fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
            "预计 ${Instant.ofEpochMilli(activeState.endTimestampMs).atZone(ZoneId.systemDefault()).format(fmt)} 结束"
        } else {
            ""
        }
    }

    // 极克制的 6 秒舒缓呼吸光环（微弱透明度起伏，低功耗不刺眼）
    val breathTransition = rememberInfiniteTransition(label = "focus_breath")
    val breathPhase by breathTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "focus_breath_phase",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 44.dp),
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
                    color = colors.textSecondary,
                )
            }

            if (noteEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(colors.textFaint.copy(alpha = 0.55f))
                            .clickable(enabled = onOpenNotepadPage != null) { onOpenNotepadPage?.invoke() },
                    )
                }
            }
        }

        // 中央呼吸进度光环 + 等宽大字剩余时间 + 专注文案
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(258.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val ringRadius = size.minDimension / 2f - 14.dp.toPx()
                    val topLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                    val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

                    // 极淡呼吸外光环
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = (if (isDark) 0.11f else 0.08f) + breathPhase * 0.07f),
                                androidx.compose.ui.graphics.Color.Transparent,
                            ),
                            center = center,
                            radius = size.minDimension * 0.50f,
                        ),
                        radius = size.minDimension * 0.50f,
                        center = center,
                    )

                    // 细轨道底环
                    drawArc(
                        color = colors.border.copy(alpha = 0.45f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 1.6.dp.toPx()),
                    )

                    // 已专注进度弧
                    val sweep = (elapsedProgress * 360f).coerceIn(2f, 360f)
                    drawArc(
                        color = accentColor.copy(alpha = 0.22f),
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val remainingText = DurationDialMapper.formatRemainingMillis(activeState.remainingMs)
                    Text(
                        text = remainingText,
                        style = TextStyle(
                            fontSize = if (remainingText.length > 5) 46.sp else 58.sp,
                            fontWeight = FontWeight.ExtraLight,
                            color = colors.textBright,
                            letterSpacing = 1.5.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                    if (endTimeLabel.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = endTimeLabel,
                            style = TextStyle(
                                fontSize = 11.5.sp,
                                color = colors.textSecondary,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "已完成 ${(elapsedProgress * 100f).toInt()}%",
                        style = TextStyle(
                            fontSize = 10.5.sp,
                            color = colors.textFaint,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "「${prefs.selectedQuoteText}」",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Light,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (noteEnabled) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surface.copy(alpha = 0.72f))
                        .border(1.dp, colors.borderSoft, CircleShape)
                        .zenBounceClickable(pressedScale = 0.96f) { onOpenNotepadPage?.invoke() }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = null,
                        tint = accentColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "左滑或点此记一笔",
                        fontSize = 11.5.sp,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        // 底部操作栏：轻禅白名单空间入口 + 专注资料匣 + 声景与倍速 + 紧急拨号 / 退出按钮
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!isSuperZen) {
                val spaceTitle = activeSpaceName?.takeIf { it.isNotBlank() } ?: "白名单空间"
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.16f))
                        .border(1.dp, colors.accent.copy(alpha = 0.42f), CircleShape)
                        .zenBounceClickable(pressedScale = 0.96f, onClick = onOpenSpaceApps)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = "打开白名单空间",
                        tint = colors.accentStrong,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "$spaceTitle · 放行 $allowedAppsCount 个应用",
                        color = colors.accentStrong,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            // 专注资料匣入口（严格锁定本次传入的本地文件）
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, colors.border, CircleShape)
                    .zenBounceClickable(pressedScale = 0.96f, onClick = onOpenVault)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = "打开专注资料匣",
                    tint = colors.accentStrong,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                val vaultCount = activeState.activeResources.size
                Text(
                    text = if (vaultCount > 0) "专注资料匣 · $vaultCount 份资料" else "专注资料匣（未传入）",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val soundLabel = if (prefs.ambientEnabled) {
                    if (abs(currentSpeed - UserPrefs.DEFAULT_SPEED) >= 0.01f) {
                        "$currentSoundName · ${String.format(Locale.US, "%.2fx", currentSpeed)}"
                    } else {
                        currentSoundName
                    }
                } else {
                    "专注声景"
                }

                Row(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(if (prefs.ambientEnabled) colors.accent.copy(alpha = 0.14f) else colors.surface)
                        .border(
                            1.dp,
                            if (prefs.ambientEnabled) colors.accent.copy(alpha = 0.38f) else colors.border,
                            CircleShape,
                        )
                        .zenBounceClickable(pressedScale = 0.96f, onClick = onOpenAmbient)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = if (prefs.ambientEnabled) colors.accentStrong else colors.textSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = soundLabel,
                        fontSize = 13.sp,
                        fontWeight = if (prefs.ambientEnabled) FontWeight.Medium else FontWeight.Normal,
                        color = if (prefs.ambientEnabled) colors.accentStrong else colors.textPrimary,
                    )
                }

                Row(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(colors.surface)
                        .border(1.dp, colors.border, CircleShape)
                        .zenBounceClickable(pressedScale = 0.96f, onClick = onDialEmergency)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "紧急电话",
                        fontSize = 13.sp,
                        color = colors.textSecondary,
                    )
                }
            }

            if (!isSuperZen) {
                TextButton(onClick = onOpenExitConfirm) {
                    Text(
                        text = "提前退出轻禅",
                        color = colors.danger,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                Text(
                    text = "超禅模式不提供退出按钮，请安心放下手机",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary.copy(alpha = 0.72f),
                )
            }
        }
    }
}

private fun hideSoftKeyboard(context: Context) {
    runCatching {
        val activity = context as? Activity ?: return
        val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        val token = activity.currentFocus?.windowToken ?: activity.window?.decorView?.windowToken ?: return
        imm.hideSoftInputFromWindow(token, 0)
    }
}

@Composable
private fun SuperZenNotePadPage(
    noteText: String,
    remainingMs: Long,
    onNoteTextChange: (String) -> Unit,
    compactHeader: Boolean = false,
    onCloseQuickDrawer: (() -> Unit)? = null,
) {
    val colors = ZenTheme.colors
    val textColorInt = colors.textPrimary.toArgb()
    val hintColorInt = colors.textFaint.toArgb()
    val latestOnNoteTextChange by rememberUpdatedState(onNoteTextChange)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(
                horizontal = if (compactHeader) 18.dp else 24.dp,
                vertical = if (compactHeader) 8.dp else 42.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 顶部素纸标题与剩余时间
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = null,
                    tint = colors.accentStrong,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (compactHeader) "清心速记" else "清心便签",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textBright,
                    )
                    Text(
                        text = if (compactHeader) {
                            "随时记下灵感，关闭即回到阅读/视频"
                        } else {
                            "写下挂念之事，安心回到当下 · 右滑返回倒计时 →"
                        },
                        fontSize = 11.5.sp,
                        color = colors.textSecondary,
                    )
                }
            }

            if (onCloseQuickDrawer != null) {
                TextButton(onClick = onCloseQuickDrawer) {
                    Text("完成", color = colors.accentStrong, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text(
                    text = DurationDialMapper.formatRemainingMillis(remainingMs),
                    fontSize = 13.sp,
                    color = colors.amber,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // 素纸输入区：使用原生 EditText 以确保应用 IME_FLAG_NO_EXTRACT_UI 等输入法工具栏限制
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surfaceElevated)
                .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                .padding(18.dp),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    EditText(ctx).apply {
                        background = null
                        gravity = Gravity.TOP or Gravity.START
                        isSingleLine = false
                        inputType = InputType.TYPE_CLASS_TEXT or
                            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                            EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or
                            EditorInfo.IME_FLAG_NO_FULLSCREEN
                        privateImeOptions = "nm,com.google.android.inputmethod.latin.noMicrophoneKey"
                        hint = "此刻脑海里还有什么待办、灵感或牵挂？\n先记在这里，专注结束后会自动汇总到「专注记录」。"
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                        setLineSpacing(0f, 1.45f)
                        setTextColor(textColorInt)
                        setHintTextColor(hintColorInt)
                        tag = false // isProgrammaticUpdate 标志，防止外部同步回环
                        setText(noteText)
                        setSelection(noteText.length)
                        addTextChangedListener(
                            object : TextWatcher {
                                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                                override fun afterTextChanged(s: Editable?) {
                                    if (tag == true) return
                                    val updated = s?.toString() ?: ""
                                    latestOnNoteTextChange(updated)
                                }
                            }
                        )
                    }
                },
                update = { editText ->
                    editText.setTextColor(textColorInt)
                    editText.setHintTextColor(hintColorInt)
                    // 仅在输入框未获焦时同步外部状态，绝不打断中文拼音输入法的 composing 态与光标位置
                    if (!editText.isFocused && editText.text?.toString() != noteText) {
                        editText.tag = true
                        editText.setText(noteText)
                        editText.setSelection(noteText.length)
                        editText.tag = false
                    }
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "已自动防抖暂存 · 进程重启可恢复",
                fontSize = 11.5.sp,
                color = colors.textFaint,
            )
            Text(
                text = "${noteText.length} 字",
                fontSize = 11.5.sp,
                color = colors.textSecondary,
            )
        }
    }
}
