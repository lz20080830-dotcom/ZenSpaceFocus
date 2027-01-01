package com.zenspace.focus.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import com.zenspace.focus.BuildConfig
import com.zenspace.focus.service.FocusAccessibilityService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuStatus(val label: String, val detail: String) {
    NOT_INSTALLED("未安装 Shizuku", "将自动降级为「无障碍 + 全屏覆盖」方案，无法禁用下拉状态栏"),
    NOT_RUNNING("Shizuku 服务未启动", "请打开 Shizuku 并通过无线调试启动服务；当前为降级模式"),
    NOT_AUTHORIZED("Shizuku 未授权", "已检测到 Shizuku 服务，点击授权以启用超禅强锁能力"),
    READY("Shizuku 已就绪", "超禅模式将启用状态栏下拉禁用与增强拦截"),
}

enum class AccessibilityRepairResult {
    ALREADY_BOUND,
    REPAIRED,
    SHIZUKU_NOT_READY,
    COMMAND_FAILED,
    NOT_BOUND_AFTER_RESTART,
}

class ShizukuController(private val context: Context) {

    private val _status = MutableStateFlow(ShizukuStatus.NOT_INSTALLED)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    var onBinderReady: (() -> Unit)? = null

    @Volatile
    private var shellService: IZenShellService? = null

    @Volatile
    private var pendingBind: CompletableDeferred<IZenShellService?>? = null
    private val bindMutex = Mutex()
    private val repairMutex = Mutex()

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ZenShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("zen_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val bound = if (service != null && service.pingBinder()) {
                IZenShellService.Stub.asInterface(service)
            } else {
                null
            }
            shellService = bound
            pendingBind?.complete(bound)
            pendingBind = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
            pendingBind?.complete(null)
            pendingBind = null
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        if (refreshStatus() == ShizukuStatus.READY) {
            onBinderReady?.invoke()
        }
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shellService = null
        pendingBind?.complete(null)
        pendingBind = null
        refreshStatus()
    }
    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == REQUEST_CODE && refreshStatus() == ShizukuStatus.READY) {
                onBinderReady?.invoke()
            }
        }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        refreshStatus()
    }

    /**
     * 优先检测 Binder 连通性（兼容官方 Shizuku、Sui 及各类分支），
     * 仅在 Binder 未连通时再检查官方包名是否已安装。
     */
    fun refreshStatus(): ShizukuStatus {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val computed = when {
            binderAlive -> {
                val granted = runCatching {
                    !Shizuku.isPreV11() &&
                        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                }.getOrDefault(false)
                if (granted) ShizukuStatus.READY else ShizukuStatus.NOT_AUTHORIZED
            }
            isShizukuInstalled() -> ShizukuStatus.NOT_RUNNING
            else -> ShizukuStatus.NOT_INSTALLED
        }
        _status.value = computed
        return computed
    }

    fun isShizukuInstalled(): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        }.getOrDefault(false)
    }

    fun requestPermission() {
        if (refreshStatus() == ShizukuStatus.NOT_AUTHORIZED) {
            runCatching {
                if (!Shizuku.isPreV11()) {
                    Shizuku.requestPermission(REQUEST_CODE)
                }
            }.onFailure {
                Log.w(TAG, "requestPermission failed", it)
            }
        }
    }

    private suspend fun getOrBindService(): IZenShellService? {
        if (refreshStatus() != ShizukuStatus.READY) return null
        shellService?.takeIf { it.asBinder().pingBinder() }?.let { return it }

        return bindMutex.withLock {
            if (refreshStatus() != ShizukuStatus.READY) return@withLock null
            shellService?.takeIf { it.asBinder().pingBinder() }?.let { return@withLock it }

            val deferred = CompletableDeferred<IZenShellService?>()
            pendingBind = deferred
            try {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
                withTimeoutOrNull(3000L) { deferred.await() }
            } catch (e: Throwable) {
                Log.w(TAG, "bindUserService failed", e)
                null
            } finally {
                if (pendingBind === deferred) {
                    pendingBind = null
                }
            }
        }
    }

    suspend fun setStatusBarDisabled(disabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        val svc = getOrBindService() ?: return@withContext false
        withTimeoutOrNull(if (disabled) 4000L else 5000L) {
            runCatching { svc.setStatusBarDisabled(disabled) }.getOrDefault(false)
        } ?: false
    }

    suspend fun collapseStatusBar(): Boolean = withContext(Dispatchers.IO) {
        val svc = getOrBindService() ?: return@withContext false
        withTimeoutOrNull(3000L) {
            runCatching { svc.collapseStatusBar() }.getOrDefault(false)
        } ?: false
    }

    suspend fun forceStopPackage(packageName: String): Boolean = withContext(Dispatchers.IO) {
        val svc = getOrBindService() ?: return@withContext false
        withTimeoutOrNull(4000L) {
            runCatching { svc.forceStopPackage(packageName) }.getOrDefault(false)
        } ?: false
    }

    suspend fun repairAccessibilityService(): AccessibilityRepairResult = withContext(Dispatchers.IO) {
        repairMutex.withLock {
            if (FocusAccessibilityService.isServiceBound.get()) {
                return@withLock AccessibilityRepairResult.ALREADY_BOUND
            }
            if (refreshStatus() != ShizukuStatus.READY) {
                return@withLock AccessibilityRepairResult.SHIZUKU_NOT_READY
            }
            val svc = getOrBindService() ?: return@withLock AccessibilityRepairResult.SHIZUKU_NOT_READY
            val restarted = withTimeoutOrNull(8000L) {
                runCatching {
                    svc.restartAccessibilityService(
                        context.packageName,
                        FocusAccessibilityService::class.java.name,
                    )
                }.onFailure {
                    Log.w(TAG, "restartAccessibilityService IPC failed", it)
                }.getOrDefault(false)
            } ?: false
            if (!restarted) {
                return@withLock AccessibilityRepairResult.COMMAND_FAILED
            }

            var waitedMs = 0L
            while (waitedMs < 2500L) {
                if (FocusAccessibilityService.isServiceBound.get()) {
                    return@withLock AccessibilityRepairResult.REPAIRED
                }
                delay(150L)
                waitedMs += 150L
            }
            if (FocusAccessibilityService.isServiceBound.get()) {
                AccessibilityRepairResult.REPAIRED
            } else {
                AccessibilityRepairResult.NOT_BOUND_AFTER_RESTART
            }
        }
    }

    fun unbindSafely() {
        runCatching {
            if (shellService != null) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            }
        }
        shellService = null
        pendingBind?.complete(null)
        pendingBind = null
    }

    companion object {
        private const val TAG = "ShizukuController"
        private const val REQUEST_CODE = 10086
    }
}
