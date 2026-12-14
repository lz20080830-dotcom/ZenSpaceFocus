package com.zenspace.focus.shizuku

import android.util.Log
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

    private fun runCommand(cmd: Array<String>): Boolean {
        var process: Process? = null
        return try {
            process = ProcessBuilder(*cmd)
                .redirectErrorStream(true)
                .start()
            // 排空输出缓冲，避免某些 ROM 输出日志导致 waitFor 死锁
            process.inputStream.use { stream ->
                val buf = ByteArray(1024)
                while (stream.read(buf) != -1) {
                    // discard output
                }
            }
            val finished = process.waitFor(3, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                Log.w(TAG, "Command timed out: ${cmd.joinToString(" ")}")
                false
            } else {
                process.exitValue() == 0
            }
        } catch (e: Throwable) {
            process?.destroyForcibly()
            Log.w(TAG, "Command failed: ${cmd.joinToString(" ")}", e)
            false
        }
    }

    companion object {
        private const val TAG = "ZenShellUserService"
        private const val STRATEGY_NONE = 0
        private const val STRATEGY_DISABLE_FOR_SETUP = 1
        private const val STRATEGY_SEND_DISABLE_FLAG = 2
    }
}
