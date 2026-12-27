package com.zenspace.focus.util

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.zenspace.focus.service.FocusAccessibilityService
import com.zenspace.focus.shizuku.ShizukuStatus

enum class CapabilityHealth(val badge: String) {
    READY("已就绪"),
    DEGRADED("已降级"),
    REVOKED("疑似掉线"),
    MISSING("未授权"),
}

enum class ProtectionTier(val label: String, val summary: String) {
    FULL_LOCK("满血强锁", "Shizuku + 无障碍 + 强制锁屏已就绪，可拦截切换与状态栏下拉"),
    STANDARD_GUARD("标准守护", "无障碍守护运行中；未启用 Shizuku 时状态栏下拉拦截会降级"),
    UNPROTECTED("缺少核心守护", "请先开启「无障碍服务」，否则无法拦回非允许应用"),
}

data class PermissionStatus(
    val accessibilityEnabled: Boolean,
    val accessibilitySettingOn: Boolean,
    val accessibilityLiveBound: Boolean,
    val notificationPolicyGranted: Boolean,
    val overlayGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val postNotificationsGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val deviceAdminEnabled: Boolean,
) {
    val accessibilityHealth: CapabilityHealth
        get() = when {
            accessibilityLiveBound -> CapabilityHealth.READY
            accessibilitySettingOn || accessibilityEnabled -> CapabilityHealth.REVOKED
            else -> CapabilityHealth.MISSING
        }

    fun protectionTier(shizukuStatus: ShizukuStatus): ProtectionTier = when {
        accessibilityHealth != CapabilityHealth.READY -> ProtectionTier.UNPROTECTED
        shizukuStatus == ShizukuStatus.READY -> ProtectionTier.FULL_LOCK
        else -> ProtectionTier.STANDARD_GUARD
    }

    fun readyCount(shizukuStatus: ShizukuStatus): Int {
        var count = 0
        if (accessibilityHealth == CapabilityHealth.READY) count++
        if (shizukuStatus == ShizukuStatus.READY) count++
        if (deviceAdminEnabled) count++
        if (notificationPolicyGranted) count++
        if (overlayGranted) count++
        if (postNotificationsGranted) count++
        if (exactAlarmGranted) count++
        if (batteryOptimizationIgnored) count++
        return count
    }

    val totalCount: Int get() = 8
}

object PermissionHelper {

    fun checkAll(context: Context): PermissionStatus {
        val settingOn = isAccessibilityListedInSettings(context)
        val systemServiceListed = isAccessibilityListedInManager(context)
        val liveBound = FocusAccessibilityService.isServiceBound.get()
        return PermissionStatus(
            accessibilityEnabled = liveBound || systemServiceListed || settingOn,
            accessibilitySettingOn = settingOn,
            accessibilityLiveBound = liveBound,
            notificationPolicyGranted = isNotificationPolicyGranted(context),
            overlayGranted = Settings.canDrawOverlays(context),
            batteryOptimizationIgnored = isIgnoringBatteryOptimizations(context),
            postNotificationsGranted = isPostNotificationsGranted(context),
            exactAlarmGranted = isExactAlarmGranted(context),
            deviceAdminEnabled = DeviceAdminHelper.isAdminActive(context),
        )
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        return FocusAccessibilityService.isServiceBound.get() ||
            isAccessibilityListedInManager(context) ||
            isAccessibilityListedInSettings(context)
    }

    private fun isAccessibilityListedInManager(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val expectedComponent = ComponentName(context, FocusAccessibilityService::class.java)
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return enabledServices.any {
            it.resolveInfo?.serviceInfo?.let { si ->
                si.packageName == expectedComponent.packageName && si.name == expectedComponent.className
            } == true
        }
    }

    fun isAccessibilitySettingOn(context: Context): Boolean = isAccessibilityListedInSettings(context)

    private fun isAccessibilityListedInSettings(context: Context): Boolean {
        val expectedComponent = ComponentName(context, FocusAccessibilityService::class.java)
        val settingValue = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return settingValue.split(':').any {
            ComponentName.unflattenFromString(it) == expectedComponent
        }
    }

    fun isNotificationPolicyGranted(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isPostNotificationsGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isExactAlarmGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    fun openAccessibilitySettings(context: Context) {
        startSafe(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun openNotificationPolicySettings(context: Context) {
        startSafe(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        startSafe(context, intent)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val requestIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        )
        if (!tryStart(context, requestIntent)) {
            startSafe(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}"),
            )
            if (tryStart(context, intent)) return
        }
        openAppDetailsSettings(context)
    }

    fun openVivoAutostartOrAppDetails(context: Context) {
        val vivoIntents = listOf(
            Intent().setComponent(
                ComponentName(
                    "com.vivo.permissionmanager",
                    "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
                )
            ),
            Intent().setComponent(
                ComponentName(
                    "com.iqoo.secure",
                    "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
                )
            ),
            Intent().setComponent(
                ComponentName(
                    "com.vivo.abe",
                    "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity",
                )
            ),
        )
        for (intent in vivoIntents) {
            if (tryStart(context, intent)) return
        }
        openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        )
        startSafe(context, intent)
    }

    fun openShizukuApp(context: Context): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        return if (launchIntent != null) {
            tryStart(context, launchIntent)
        } else {
            false
        }
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun startSafe(context: Context, intent: Intent) {
        if (!tryStart(context, intent)) {
            tryStart(context, Intent(Settings.ACTION_SETTINGS))
        }
    }
}
