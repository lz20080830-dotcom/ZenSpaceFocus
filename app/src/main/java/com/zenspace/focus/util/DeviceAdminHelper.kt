package com.zenspace.focus.util

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.zenspace.focus.service.ZenDeviceAdminReceiver

object DeviceAdminHelper {

    fun componentName(context: Context): ComponentName {
        return ComponentName(context, ZenDeviceAdminReceiver::class.java)
    }

    fun isAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        return dpm.isAdminActive(componentName(context))
    }

    fun requestActivation(context: Context) {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName(context))
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "仅用于超禅专注期间在连续切出逃逸时触发强制息屏锁屏，不涉及任何数据清除权限。",
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun lockScreenNow(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        if (!dpm.isAdminActive(componentName(context))) return false
        return runCatching {
            dpm.lockNow()
            true
        }.getOrDefault(false)
    }
}
