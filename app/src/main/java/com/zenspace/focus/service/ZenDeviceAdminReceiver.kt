package com.zenspace.focus.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * 设备管理器接收器：仅声明 force-lock 权限，用于在超禅期间连续尝试逃逸时直接触发系统息屏锁屏。
 */
class ZenDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "关闭设备管理器后，超禅模式将无法在违规切出时触发强制息屏锁屏。"
    }
}
