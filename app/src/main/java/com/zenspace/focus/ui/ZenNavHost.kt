package com.zenspace.focus.ui

import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.zenspace.focus.ui.screens.AppPickerScreen
import com.zenspace.focus.ui.screens.FocusActiveScreen
import com.zenspace.focus.ui.screens.FocusHistoryScreen
import com.zenspace.focus.ui.screens.HomeScreen
import com.zenspace.focus.ui.screens.PermissionGuideScreen
import com.zenspace.focus.ui.screens.QuoteLibraryScreen
import com.zenspace.focus.ui.screens.SettingsScreen
import com.zenspace.focus.ui.screens.WhitelistSpacesScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val SPACES = "spaces"
    const val APP_PICKER = "app_picker/{spaceId}/{spaceName}"
    const val QUOTES = "quotes"
    const val PERMISSIONS = "permissions"

    fun appPicker(spaceId: Long, spaceName: String): String {
        return "app_picker/$spaceId/${Uri.encode(spaceName)}"
    }
}

@Composable
fun ZenNavHost(viewModel: MainViewModel) {
    // 顶层仅订阅 isActive 布尔切换，避免 1Hz 倒计时触发整棵导航树重组
    val isFocusActiveState by remember(viewModel) {
        viewModel.activeFocusState.map { it.isActive }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = viewModel.activeFocusState.value.isActive)
    val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val activeNotePair by viewModel.activeNoteState.collectAsStateWithLifecycle()
    val spaces by viewModel.whitelistSpaces.collectAsStateWithLifecycle()
    val spaceAppCounts by viewModel.spaceAppCounts.collectAsStateWithLifecycle()
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val schedules by viewModel.scheduledFocusList.collectAsStateWithLifecycle()
    val permissionStatus by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val appsLoading by viewModel.appsLoading.collectAsStateWithLifecycle()
    val isRepairingAccessibility by viewModel.isRepairingAccessibility.collectAsStateWithLifecycle()

    // 每次回到前台刷新权限与 Shizuku 状态（适配 vivo 自动关闭无障碍的检测）
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 专注状态与主页之间平滑淡入淡出过渡
    Crossfade(
        targetState = isFocusActiveState,
        animationSpec = tween(durationMillis = 320),
        label = "active_focus_crossfade",
    ) { isFocusActive ->
        if (isFocusActive) {
            val activeFocusState by viewModel.activeFocusState.collectAsStateWithLifecycle()
            val activeSpaceName = spaces.firstOrNull { it.id == activeFocusState.spaceId }?.name
            val currentSessionId = activeFocusState.sessionId
            val restoredNoteText = if (currentSessionId != null && activeNotePair.first == currentSessionId) {
                activeNotePair.second
            } else {
                ""
            }
            FocusActiveScreen(
                activeState = activeFocusState,
                prefs = prefs,
                activeSpaceName = activeSpaceName,
                activeNoteText = restoredNoteText,
                onNoteTextChange = { text ->
                    if (currentSessionId != null) {
                        viewModel.saveActiveSessionNote(currentSessionId, text)
                    }
                },
                onUpdateVaultProgress = viewModel::updateVaultProgress,
                onExitLightZen = { viewModel.stopLightZen() },
                onAmbientEnabledChange = { viewModel.setAmbientEnabled(it) },
                onAmbientTrackChange = { viewModel.setAmbientTrack(it) },
                onAmbientVolumeChange = { viewModel.setAmbientVolume(it) },
                onAmbientSpeedChange = { viewModel.setCurrentTrackSpeed(it) },
            )
        } else {
            val navController = rememberNavController()

            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                enterTransition = {
                    fadeIn(animationSpec = tween(240)) + slideInHorizontally(
                        animationSpec = tween(240),
                        initialOffsetX = { it / 14 },
                    )
                },
                exitTransition = {
                    fadeOut(animationSpec = tween(180))
                },
                popEnterTransition = {
                    fadeIn(animationSpec = tween(220))
                },
                popExitTransition = {
                    fadeOut(animationSpec = tween(200)) + slideOutHorizontally(
                        animationSpec = tween(200),
                        targetOffsetX = { it / 14 },
                    )
                },
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        prefs = prefs,
                        spaces = spaces,
                        spaceAppCounts = spaceAppCounts,
                        schedules = schedules,
                        permissionStatus = permissionStatus,
                        shizukuStatus = shizukuStatus,
                        onSelectMode = viewModel::selectMode,
                        onDurationChange = viewModel::selectDurationMinutes,
                        onSelectSpace = viewModel::selectSpace,
                        onEditQuoteQuick = { text, saveToLibrary ->
                            if (saveToLibrary) {
                                viewModel.addCustomQuote(text, selectImmediately = true)
                            } else {
                                viewModel.selectQuoteText(text)
                            }
                        },
                        onAmbientEnabledChange = viewModel::setAmbientEnabled,
                        onAmbientTrackChange = viewModel::setAmbientTrack,
                        onAmbientVolumeChange = viewModel::setAmbientVolume,
                        onAmbientSpeedChange = viewModel::setCurrentTrackSpeed,
                        onNightAutoZenChange = viewModel::setNightAutoZenEnabled,
                        onAllowVideoInNormalSuperZenChange = viewModel::setAllowVideoInNormalSuperZen,
                        onPickVaultUris = viewModel::onVaultUrisPicked,
                        onRemoveVaultResource = viewModel::removeVaultPreselectedResource,
                        onSaveSchedule = viewModel::saveCustomSchedule,
                        onToggleSchedule = viewModel::toggleCustomSchedule,
                        onDeleteSchedule = viewModel::deleteCustomSchedule,
                        onStartFocus = viewModel::startFocusSession,
                        onOpenHistory = { navController.navigate(Routes.HISTORY) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenSpaces = { navController.navigate(Routes.SPACES) },
                        onOpenQuotes = { navController.navigate(Routes.QUOTES) },
                        onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                    )
                }

                composable(Routes.HISTORY) {
                    FocusHistoryScreen(
                        sessions = sessions,
                        onClearSessionNote = viewModel::clearSessionNote,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        permissionStatus = permissionStatus,
                        shizukuStatus = shizukuStatus,
                        isRepairingAccessibility = isRepairingAccessibility,
                        nightAutoZenEnabled = prefs.nightAutoZenEnabled,
                        currentTheme = prefs.themeId,
                        currentSpeedSliderStyle = prefs.speedSliderStyle,
                        currentNoteUnlockPolicy = prefs.noteUnlockPolicy,
                        readerKeepScreenOn = prefs.readerKeepScreenOn,
                        onNightAutoZenChange = viewModel::setNightAutoZenEnabled,
                        onSelectTheme = viewModel::setThemeId,
                        onSelectSpeedSliderStyle = viewModel::setSpeedSliderStyle,
                        onSelectNoteUnlockPolicy = viewModel::setNoteUnlockPolicy,
                        onReaderKeepScreenOnChange = viewModel::setReaderKeepScreenOn,
                        onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                        onOpenSpaces = { navController.navigate(Routes.SPACES) },
                        onOpenQuotes = { navController.navigate(Routes.QUOTES) },
                        onRepairAccessibilityViaShizuku = viewModel::repairAccessibilityViaShizuku,
                        onManualSafetyReset = viewModel::runManualSafetyReset,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.SPACES) {
                    WhitelistSpacesScreen(
                        spaces = spaces,
                        selectedSpaceId = prefs.lastSpaceId ?: spaces.firstOrNull()?.id,
                        spaceAppCounts = spaceAppCounts,
                        onSelectSpace = viewModel::selectSpace,
                        onEditApps = { spaceId, spaceName ->
                            navController.navigate(Routes.appPicker(spaceId, spaceName))
                        },
                        onCreateSpace = viewModel::createSpace,
                        onRenameSpace = viewModel::renameSpace,
                        onDeleteSpace = viewModel::deleteSpace,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(
                    route = Routes.APP_PICKER,
                    arguments = listOf(
                        navArgument("spaceId") { type = NavType.LongType },
                        navArgument("spaceName") { type = NavType.StringType },
                    ),
                ) { backStackEntry ->
                    val spaceId = backStackEntry.arguments?.getLong("spaceId") ?: return@composable
                    val spaceName = Uri.decode(backStackEntry.arguments?.getString("spaceName") ?: "白名单")
                    val allowedPackages by viewModel.observeSpacePackages(spaceId)
                        .collectAsStateWithLifecycle(initialValue = emptySet())

                    AppPickerScreen(
                        spaceName = spaceName,
                        installedApps = installedApps,
                        isLoading = appsLoading,
                        allowedPackages = allowedPackages,
                        onLoadApps = viewModel::loadInstalledAppsIfNeeded,
                        onToggleApp = { pkg, allowed -> viewModel.toggleAppInSpace(spaceId, pkg, allowed) },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.QUOTES) {
                    QuoteLibraryScreen(
                        quotes = quotes,
                        selectedQuoteText = prefs.selectedQuoteText,
                        onSelectQuote = viewModel::selectQuoteText,
                        onAddQuote = { viewModel.addCustomQuote(it, selectImmediately = true) },
                        onDeleteQuote = viewModel::deleteCustomQuote,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.PERMISSIONS) {
                    PermissionGuideScreen(
                        permissionStatus = permissionStatus,
                        shizukuStatus = shizukuStatus,
                        isRepairingAccessibility = isRepairingAccessibility,
                        onRequestShizukuPermission = { viewModel.shizukuController.requestPermission() },
                        onRepairAccessibilityViaShizuku = viewModel::repairAccessibilityViaShizuku,
                        onRefresh = viewModel::refreshPermissions,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}
