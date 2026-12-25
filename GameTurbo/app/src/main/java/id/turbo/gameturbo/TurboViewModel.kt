package id.turbo.gameturbo

import android.app.ActivityManager
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.turbo.gameturbo.data.DeviceInfo
import id.turbo.gameturbo.data.DeviceSnapshot
import id.turbo.gameturbo.data.GameApp
import id.turbo.gameturbo.data.GameRepository
import id.turbo.gameturbo.data.LiveStats
import id.turbo.gameturbo.engine.LogLine
import id.turbo.gameturbo.engine.LogStatus
import id.turbo.gameturbo.engine.OptionStore
import id.turbo.gameturbo.engine.TurboEngine
import id.turbo.gameturbo.engine.TurboOptions
import id.turbo.gameturbo.shell.ShizukuShell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

data class UiState(
    val shizukuInstalled: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val device: DeviceSnapshot? = null,
    val live: LiveStats? = null,
    val apps: List<GameApp> = emptyList(),
    val loadingApps: Boolean = true,
    val showAllApps: Boolean = false,
    val options: TurboOptions = TurboOptions(),
    val busy: Boolean = false,
    val activePackage: String? = null,
    val log: List<LogLine> = emptyList(),
) {
    val maxRefreshRate: Float get() = device?.maxRefreshRate ?: 60f
    fun labelOf(pkg: String): String = apps.firstOrNull { it.packageName == pkg }?.label ?: pkg
}

class TurboViewModel(app: Application) : AndroidViewModel(app) {

    private val appCtx: Application get() = getApplication()
    private val repo = GameRepository(app)
    private val engine = TurboEngine(app)
    private val optionStore = OptionStore(app)

    private val _state = MutableStateFlow(
        UiState(options = optionStore.load(), activePackage = engine.activePackage)
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val onBinderReceived = Shizuku.OnBinderReceivedListener { refreshShizuku() }
    private val onBinderDead = Shizuku.OnBinderDeadListener { refreshShizuku() }
    private val onPermissionResult = Shizuku.OnRequestPermissionResultListener { _, _ -> refreshShizuku() }

    init {
        Shizuku.addBinderReceivedListenerSticky(onBinderReceived)
        Shizuku.addBinderDeadListener(onBinderDead)
        Shizuku.addRequestPermissionResultListener(onPermissionResult)
        refreshShizuku()
        loadDevice()
        loadApps()
        refreshLive()
    }

    // ------------------------------------------------------------ status

    fun refreshShizuku() {
        _state.update {
            it.copy(
                shizukuInstalled = isInstalled(ShizukuShell.SHIZUKU_APP),
                shizukuRunning = ShizukuShell.isRunning(),
                shizukuGranted = ShizukuShell.hasPermission(),
            )
        }
    }

    fun requestShizuku() {
        if (ShizukuShell.isRunning()) ShizukuShell.requestPermission()
        refreshShizuku()
    }

    fun refreshLive() {
        viewModelScope.launch(Dispatchers.Default) {
            val live = runCatching { DeviceInfo.live(appCtx) }.getOrNull() ?: return@launch
            _state.update { it.copy(live = live) }
        }
    }

    private fun loadDevice() {
        viewModelScope.launch(Dispatchers.Default) {
            val d = runCatching { DeviceInfo.snapshot(appCtx) }.getOrNull() ?: return@launch
            _state.update { it.copy(device = d) }
        }
    }

    private fun loadApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val apps = runCatching { repo.loadAll() }.getOrDefault(emptyList())
            _state.update { it.copy(apps = apps, loadingApps = false) }
        }
    }

    // ------------------------------------------------------------ pengaturan & pustaka

    fun setOptions(o: TurboOptions) {
        optionStore.save(o)
        _state.update { it.copy(options = o) }
    }

    fun toggleShowAll() {
        _state.update { it.copy(showAllApps = !it.showAllApps) }
    }

    fun toggleLibrary(pkg: String) {
        val app = _state.value.apps.firstOrNull { it.packageName == pkg } ?: return
        val include = !app.inLibrary
        repo.setInLibrary(app, include)
        _state.update { s ->
            s.copy(apps = s.apps.map { if (it.packageName == pkg) it.copy(inLibrary = include) else it })
        }
    }

    fun adbScript(pkg: String): String {
        val s = _state.value
        return engine.adbScript(pkg, s.options, s.maxRefreshRate)
    }

    // ------------------------------------------------------------ turbo

    fun turboLaunch(pkg: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, log = emptyList()) }
        viewModelScope.launch {
            val s = _state.value
            log(LogLine(LogStatus.INFO, "⚡ Turbo untuk ${s.labelOf(pkg)}"))
            try {
                if (ShizukuShell.hasPermission()) {
                    engine.apply(pkg, s.options, s.maxRefreshRate, this@TurboViewModel::log)
                } else {
                    basicBoost(pkg, s)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                log(LogLine(LogStatus.FAIL, "Error: ${e.message}"))
            }
            if (launchGame(pkg)) {
                log(LogLine(LogStatus.OK, "Game dibuka — selamat main!"))
            } else {
                log(LogLine(LogStatus.FAIL, "Game tidak bisa dibuka"))
            }
            _state.update { it.copy(busy = false, activePackage = engine.activePackage) }
            refreshLive()
        }
    }

    fun restore() {
        if (_state.value.busy) return
        if (!ShizukuShell.hasPermission()) {
            log(LogLine(LogStatus.FAIL, "Aktifkan Shizuku dulu untuk memulihkan pengaturan"))
            return
        }
        _state.update { it.copy(busy = true, log = emptyList()) }
        viewModelScope.launch {
            log(LogLine(LogStatus.INFO, "Memulihkan pengaturan HP…"))
            try {
                if (engine.restore(this@TurboViewModel::log)) {
                    log(LogLine(LogStatus.OK, "Selesai, pengaturan kembali normal"))
                } else {
                    log(LogLine(LogStatus.FAIL, "Sebagian pengaturan belum pulih, tekan PULIHKAN lagi"))
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                log(LogLine(LogStatus.FAIL, "Error: ${e.message}"))
            }
            _state.update { it.copy(busy = false, activePackage = engine.activePackage) }
            refreshLive()
        }
    }

    fun forgetSession() {
        if (engine.resolutionLowered) {
            log(LogLine(LogStatus.FAIL, "Resolusi masih diturunkan. Aktifkan Shizuku lalu tekan PULIHKAN dulu"))
            return
        }
        engine.forget()
        _state.update { it.copy(activePackage = null) }
    }

    /** Mode dasar tanpa Shizuku: hanya hal yang diizinkan untuk aplikasi biasa. */
    private suspend fun basicBoost(pkg: String, s: UiState) {
        log(LogLine(LogStatus.INFO, "Mode dasar (Shizuku belum aktif)"))
        if (s.options.killBackground) {
            if (Build.VERSION.SDK_INT >= 34) {
                log(LogLine(LogStatus.SKIP, "Android 14+ hanya mengizinkan bersih RAM lewat Shizuku"))
            } else {
                val freed = withContext(Dispatchers.IO) {
                    val am = appCtx.getSystemService(ActivityManager::class.java)
                    val before = DeviceInfo.availRamMb(appCtx)
                    s.apps.forEach { if (it.packageName != pkg) am.killBackgroundProcesses(it.packageName) }
                    Thread.sleep(500)
                    DeviceInfo.availRamMb(appCtx) - before
                }
                val extra = if (freed > 0) " (+$freed MB)" else ""
                log(LogLine(LogStatus.OK, "Aplikasi latar ditutup$extra"))
            }
        }
        log(LogLine(LogStatus.SKIP, "Resolusi render, refresh rate, Game Mode, driver GPU & MSAA butuh Shizuku"))
    }

    private fun launchGame(pkg: String): Boolean {
        val intent = appCtx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            appCtx.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun isInstalled(pkg: String): Boolean = try {
        @Suppress("DEPRECATION")
        appCtx.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun log(line: LogLine) {
        _state.update { it.copy(log = (it.log + line).takeLast(40)) }
    }

    override fun onCleared() {
        Shizuku.removeBinderReceivedListener(onBinderReceived)
        Shizuku.removeBinderDeadListener(onBinderDead)
        Shizuku.removeRequestPermissionResultListener(onPermissionResult)
        ShizukuShell.unbind()
        super.onCleared()
    }
}
