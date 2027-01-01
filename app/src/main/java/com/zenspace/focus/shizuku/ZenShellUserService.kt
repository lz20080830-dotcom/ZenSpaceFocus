package com.zenspace.focus.shizuku

import android.util.Log
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * 运行在 Shizuku shell 权限进程中的 UserService。
 * 针对 Android 16 / vivo OriginOS 做多策略适配与对称还原：
 * 1) 首选 `cmd statusbar disable-for-setup true/false`
 * 2) 备选 `cmd statusbar send-disable-flag expand statusbar` / `none`
 * 记录实际生效的策略编号，确保解锁时按原路径对称还原，绝不残留状态栏禁用。
 * 所有子进程均消耗输出流并带 3 秒超时保护，防止阻塞 Binder 线程。
 */
class ZenShellUserService : IZenShellService.Stub() {

    @Volatile
    private var activeDisableStrategy: Int = STRATEGY_NONE

    override fun destroy() {
        if (activeDisableStrategy != STRATEGY_NONE) {
            restoreByStrategy(activeDisableStrategy)
            activeDisableStrategy = STRATEGY_NONE
        }
        exitProcess(0)
    }

    override fun setStatusBarDisabled(disabled: Boolean): Boolean {
        if (!disabled) {
            val restoredSetup = runCommand(arrayOf("cmd", "statusbar", "disable-for-setup", "false"))
            val restoredFlag = runCommand(arrayOf("cmd", "statusbar", "send-disable-flag", "none"))
            activeDisableStrategy = STRATEGY_NONE
            return restoredSetup || restoredFlag
        }

        runCommand(arrayOf("cmd", "statusbar", "collapse"))

        if (runCommand(arrayOf("cmd", "statusbar", "disable-for-setup", "true"))) {
            activeDisableStrategy = STRATEGY_DISABLE_FOR_SETUP
            return true
        }
        if (runCommand(arrayOf("cmd", "statusbar", "send-disable-flag", "expand", "statusbar"))) {
            activeDisableStrategy = STRATEGY_SEND_DISABLE_FLAG
            return true
        }
        return false
    }

    private fun restoreByStrategy(strategy: Int) {
        when (strategy) {
            STRATEGY_DISABLE_FOR_SETUP -> {
                runCommand(arrayOf("cmd", "statusbar", "disable-for-setup", "false"))
            }
            STRATEGY_SEND_DISABLE_FLAG -> {
                runCommand(arrayOf("cmd", "statusbar", "send-disable-flag", "none"))
            }
        }
    }

    override fun collapseStatusBar(): Boolean {
        return runCommand(arrayOf("cmd", "statusbar", "collapse"))
    }

    override fun forceStopPackage(packageName: String): Boolean {
        if (packageName.isBlank() || !packageName.matches(Regex("^[a-zA-Z0-9._]+$"))) {
            return false
        }
        return runCommand(arrayOf("am", "force-stop", packageName))
    }

    override fun restartAccessibilityService(
        packageName: String,
        serviceClassName: String,
    ): Boolean {
        if (packageName.isBlank() ||
            serviceClassName.isBlank() ||
            !SAFE_NAME_REGEX.matches(packageName) ||
            !SAFE_NAME_REGEX.matches(serviceClassName)
        ) {
            return false
        }

        // 兼容 Android 13–16 侧载受限设置，尽力放行（忽略返回值）
        runCommand(arrayOf("appops", "set", packageName, "ACCESS_RESTRICTED_SETTINGS", "allow"))

        val (readOk, currentRaw) = runCommandWithOutput(
            arrayOf("settings", "get", "secure", "enabled_accessibility_services")
        )
        if (!readOk) {
            Log.w(TAG, "Failed to read enabled_accessibility_services")
            return false
        }

        val fullComponent = "$packageName/$serviceClassName"
        val shortComponent = if (serviceClassName.startsWith("$packageName.")) {
            "$packageName/${serviceClassName.removePrefix(packageName)}"
        } else {
            fullComponent
        }

        val trimmed = currentRaw.trim()
        val others = if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) {
            emptyList()
        } else {
            trimmed.split(':')
                .map { it.trim() }
                .filter {
                    it.isNotEmpty() &&
                        !it.equals("null", ignoreCase = true) &&
                        it != fullComponent &&
                        it != shortComponent
                }
                .distinct()
        }

        // 先从系统列表中移除本服务，清除 AccessibilityManagerService 的故障隔离态
        val removedOk = if (others.isNotEmpty()) {
            runCommand(
                arrayOf("settings", "put", "secure", "enabled_accessibility_services", others.joinToString(":"))
            )
        } else {
            runCommand(arrayOf("settings", "put", "secure", "enabled_accessibility_services", "")) ||
                runCommand(arrayOf("settings", "delete", "secure", "enabled_accessibility_services"))
        }
        if (!removedOk) {
            Log.w(TAG, "Failed to clear target service from enabled_accessibility_services")
        }

        try {
            Thread.sleep(500L)
        } catch (_: InterruptedException) {
            // ignore
        }

        val updated = (others + fullComponent).joinToString(":")
        val putOk = runCommand(
            arrayOf("settings", "put", "secure", "enabled_accessibility_services", updated)
        )
        val enableOk = runCommand(arrayOf("settings", "put", "secure", "accessibility_enabled", "1"))
        return putOk && enableOk
    }

    private fun runCommand(cmd: Array<String>): Boolean {
        return runCommandWithOutput(cmd).first
    }

    private fun runCommandWithOutput(cmd: Array<String>): Pair<Boolean, String> {
        var process: Process? = null
        return try {
            process = ProcessBuilder(*cmd)
                .redirectErrorStream(false)
                .start()
            val proc = process
            val stdoutBytes = ByteArrayOutputStream()
            val outThread = Thread {
                runCatching {
                    proc.inputStream.use { out ->
                        val buf = ByteArray(1024)
                        var total = 0
                        while (true) {
                            val read = out.read(buf)
                            if (read == -1) break
                            if (total < MAX_OUTPUT_BYTES) {
                                val toWrite = minOf(read, MAX_OUTPUT_BYTES - total)
                                stdoutBytes.write(buf, 0, toWrite)
                                total += toWrite
                            }
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }
            val errThread = Thread {
                runCatching {
                    proc.errorStream.use { err ->
                        val buf = ByteArray(1024)
                        while (err.read(buf) != -1) {
                            // discard stderr to avoid deadlock
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }
            val finished = proc.waitFor(3, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                outThread.join(300L)
                errThread.join(300L)
                Log.w(TAG, "Command timed out: ${cmd.joinToString(" ")}")
                false to ""
            } else {
                outThread.join(500L)
                errThread.join(300L)
                (proc.exitValue() == 0) to stdoutBytes.toString(Charsets.UTF_8.name())
            }
        } catch (e: Throwable) {
            process?.destroyForcibly()
            Log.w(TAG, "Command failed: ${cmd.joinToString(" ")}", e)
            false to ""
        }
    }

    companion object {
        private const val TAG = "ZenShellUserService"
        private const val STRATEGY_NONE = 0
        private const val STRATEGY_DISABLE_FOR_SETUP = 1
        private const val STRATEGY_SEND_DISABLE_FLAG = 2
        private const val MAX_OUTPUT_BYTES = 256 * 1024
        private val SAFE_NAME_REGEX = Regex("^[a-zA-Z0-9._]+$")
    }
}
