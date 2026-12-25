package id.turbo.gameturbo.engine

import android.app.NotificationManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.util.DisplayMetrics
import android.view.Display
import id.turbo.gameturbo.data.DeviceInfo
import id.turbo.gameturbo.shell.ShizukuShell
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Menerapkan dan memulihkan pengaturan sistem untuk satu sesi main.
 *
 * Semua perubahan memakai perintah resmi Android (settings, cmd game, cmd power,
 * setprop debug.*) lewat Shizuku. Nilai asli disimpan dulu agar bisa dipulihkan.
 * Sengaja TIDAK menyentuh file game (aman dari banned) dan TIDAK mematikan
 * pembatas suhu (thermal), karena itu bisa merusak baterai/chip.
 */
class TurboEngine(private val context: Context) {

    private val prefs = context.getSharedPreferences("turbo_session", Context.MODE_PRIVATE)

    val activePackage: String?
        get() = if (prefs.getBoolean(K_ACTIVE, false)) prefs.getString(K_PKG, null) else null

    /** Resolusi layar sedang diturunkan oleh Turbo dan belum dipulihkan. */
    val resolutionLowered: Boolean
        get() = prefs.getBoolean(K_RES, false)

    /** Kunci pengaturan "driver GPU terbaru" (Developer options > Graphics driver). */
    private val driverKey: String?
        get() = when {
            Build.VERSION.SDK_INT >= 30 -> "updatable_driver_production_opt_in_apps"
            Build.VERSION.SDK_INT == 29 -> "game_driver_opt_in_apps"
            else -> null
        }

    suspend fun apply(pkg: String, o: TurboOptions, maxHz: Float, log: (LogLine) -> Unit) {
        if (!isValidPackage(pkg)) {
            log(LogLine(LogStatus.FAIL, "Nama paket tidak valid: $pkg"))
            return
        }
        if (activePackage != null) {
            log(LogLine(LogStatus.INFO, "Memulihkan sesi Turbo sebelumnya…"))
            if (!restore(log)) {
                // Jangan menimpa nilai asli yang belum berhasil dikembalikan.
                log(LogLine(LogStatus.FAIL, "Turbo dibatalkan: sesi sebelumnya belum pulih. Tekan PULIHKAN lalu coba lagi"))
                return
            }
        }
        prefs.edit().clear().putBoolean(K_ACTIVE, true).putString(K_PKG, pkg).apply()

        val power = context.getSystemService(PowerManager::class.java)
        val notif = context.getSystemService(NotificationManager::class.java)

        // 1. Bersihkan RAM
        if (o.killBackground) {
            val before = DeviceInfo.availRamMb(context)
            if (step(log, "Aplikasi latar ditutup", "am kill-all")) {
                delay(600)
                val freed = DeviceInfo.availRamMb(context) - before
                if (freed > 0) log(LogLine(LogStatus.INFO, "RAM lega +$freed MB"))
            }
        }

        // 2. Kunci refresh rate tertinggi
        if (o.maxRefreshRate) {
            if (maxHz > 60.5f) {
                val hz = String.format(Locale.US, "%.1f", maxHz)
                prefs.edit()
                    .putString(K_PEAK, get("settings get system peak_refresh_rate"))
                    .putString(K_MIN, get("settings get system min_refresh_rate"))
                    .putBoolean(K_REFRESH, true)
                    .apply()
                step(
                    log, "Refresh rate dikunci ${maxHz.roundToInt()} Hz",
                    "settings put system peak_refresh_rate $hz && settings put system min_refresh_rate $hz"
                )
            } else {
                log(LogLine(LogStatus.SKIP, "Layar hanya 60 Hz, tidak ada yang bisa dinaikkan"))
            }
        }

        // 3. Game Mode performa + tanpa downscale resolusi
        if (o.gameModePerformance) {
            if (Build.VERSION.SDK_INT >= 31) {
                prefs.edit().putBoolean(K_GAMEMODE, true).apply()
                step(log, "Game Mode: Performa", "cmd game mode performance $pkg")
                if (Build.VERSION.SDK_INT >= 33) {
                    step(
                        log, "Resolusi penuh (tanpa downscale)",
                        "cmd game set --mode 2 --downscale disable $pkg"
                    )
                } else {
                    step(log, "Resolusi penuh (tanpa downscale)", "cmd game downscale disable $pkg")
                }
            } else {
                log(LogLine(LogStatus.SKIP, "Game Mode butuh Android 12 ke atas"))
            }
        }

        // 4. Driver GPU terbaru (hanya jika HP menyediakannya)
        if (o.gpuDriver) {
            val key = driverKey
            val driverPkg = if (key != null) get("getprop ro.gfx.driver.0").orEmpty() else ""
            when {
                key == null -> log(LogLine(LogStatus.SKIP, "Driver GPU terbaru butuh Android 10 ke atas"))
                driverPkg.isBlank() -> log(LogLine(LogStatus.SKIP, "HP ini tidak menyediakan driver GPU yang bisa diperbarui"))
                else -> {
                    val orig = get("settings get global $key")
                    val list = parseList(orig).toMutableSet()
                    if (list.add(pkg)) {
                        prefs.edit().putString(K_DRIVER, orig).putBoolean(K_DRIVER_SET, true).apply()
                        step(log, "Pakai driver GPU terbaru", "settings put global $key '${list.joinToString(",")}'")
                    } else {
                        log(LogLine(LogStatus.OK, "Driver GPU terbaru sudah aktif untuk game ini"))
                    }
                }
            }
        }

        // 5. Paksa 4x MSAA (anti-aliasing) untuk game OpenGL ES 2.0
        if (o.forceMsaa) {
            prefs.edit().putBoolean(K_MSAA, true).apply()
            step(log, "Paksa 4x MSAA aktif", "setprop debug.egl.force_msaa true")
        }

        // 6. Matikan penghemat baterai (membatasi CPU/GPU)
        if (o.disableBatterySaver) {
            if (power.isPowerSaveMode) {
                prefs.edit().putBoolean(K_POWERSAVE, true).apply()
                step(log, "Penghemat baterai dimatikan", "cmd power set-mode 0 || settings put global low_power 0")
            } else {
                log(LogLine(LogStatus.OK, "Penghemat baterai sudah mati"))
            }
        }

        // 7. Jangan Ganggu
        if (o.dnd) {
            if (notif.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                prefs.edit().putBoolean(K_DND, true).apply()
                step(log, "Mode Jangan Ganggu aktif", "cmd notification set_dnd priority")
            } else {
                log(LogLine(LogStatus.OK, "Mode Jangan Ganggu sudah aktif"))
            }
        }

        // 8. Turunkan resolusi render. Terakhir, karena layar akan berkedip sesaat.
        if (o.resolutionPercent < 100) lowerResolution(o.resolutionPercent, log)

        if (o.gpuDriver || o.forceMsaa) {
            log(LogLine(LogStatus.INFO, "Jika game sudah terbuka, tutup penuh lalu buka lagi agar driver/MSAA berlaku"))
        }
    }

    private suspend fun lowerResolution(percent: Int, log: (LogLine) -> Unit) {
        val screen = ScreenConfig.parse(get("wm size").orEmpty(), get("wm density").orEmpty())
        if (screen == null) {
            log(LogLine(LogStatus.FAIL, "Resolusi tidak diubah: ukuran layar tidak terbaca"))
            return
        }
        // commit(), bukan apply(): nilai asli harus tersimpan sebelum layar diubah.
        prefs.edit()
            .putString(K_RES_SIZE, screen.sizeOverride)
            .putString(K_RES_DENSITY, screen.densityOverride)
            .putBoolean(K_RES, true)
            .commit()
        val s = screen.scaled(percent)
        val ok = step(
            log, "Resolusi render ${s.width}×${s.height} ($percent%)",
            "wm size ${s.width}x${s.height} && wm density ${s.density}"
        )
        if (ok) {
            delay(800) // beri waktu sistem menyusun ulang layar sebelum game dibuka
        } else if (restoreResolution(log)) {
            prefs.edit().remove(K_RES).apply()
        }
    }

    private suspend fun restoreResolution(log: (LogLine) -> Unit): Boolean {
        val size = prefs.getString(K_RES_SIZE, null) ?: "reset"
        val density = prefs.getString(K_RES_DENSITY, null) ?: "reset"
        return step(log, "Resolusi layar dipulihkan", "wm size $size && wm density $density")
    }

    /**
     * Mengembalikan pengaturan. Hasil false berarti ada pengaturan tersimpan yang gagal
     * dipulihkan; catatan sesi dipertahankan supaya bisa dicoba lagi.
     */
    suspend fun restore(log: (LogLine) -> Unit): Boolean {
        val pkg = prefs.getString(K_PKG, null)
        var complete = true

        if (prefs.getBoolean(K_RES, false)) {
            if (restoreResolution(log)) prefs.edit().remove(K_RES).apply() else complete = false
        }
        if (prefs.getBoolean(K_REFRESH, false)) {
            val ok = step(
                log, "Refresh rate dipulihkan",
                restoreSetting("system", "peak_refresh_rate", prefs.getString(K_PEAK, null)) + " && " +
                    restoreSetting("system", "min_refresh_rate", prefs.getString(K_MIN, null))
            )
            if (ok) prefs.edit().remove(K_REFRESH).apply() else complete = false
        }
        if (pkg != null && isValidPackage(pkg) && prefs.getBoolean(K_GAMEMODE, false)) {
            val cmd = if (Build.VERSION.SDK_INT >= 33) {
                "cmd game reset $pkg ; cmd game mode standard $pkg"
            } else {
                "cmd game mode standard $pkg"
            }
            step(log, "Game Mode kembali Standar", cmd)
        }
        val key = driverKey
        if (key != null && prefs.getBoolean(K_DRIVER_SET, false)) {
            val ok = step(log, "Pilihan driver GPU dipulihkan", restoreSetting("global", key, prefs.getString(K_DRIVER, null)))
            if (ok) prefs.edit().remove(K_DRIVER_SET).apply() else complete = false
        }
        if (prefs.getBoolean(K_MSAA, false)) {
            step(log, "Paksa MSAA dimatikan", "setprop debug.egl.force_msaa false")
        }
        if (prefs.getBoolean(K_POWERSAVE, false)) {
            step(log, "Penghemat baterai dinyalakan lagi", "cmd power set-mode 1 || settings put global low_power 1")
        }
        if (prefs.getBoolean(K_DND, false)) {
            step(log, "Mode Jangan Ganggu dimatikan", "cmd notification set_dnd off")
        }
        if (complete) forget()
        return complete
    }

    /** Hapus catatan sesi tanpa memulihkan apa pun. */
    fun forget() {
        prefs.edit().clear().apply()
    }

    /** Perintah setara untuk dijalankan manual dari PC lewat ADB (tanpa Shizuku). */
    fun adbScript(pkg: String, o: TurboOptions, maxHz: Float): String = buildString {
        if (!isValidPackage(pkg)) return@buildString
        val hz = String.format(Locale.US, "%.1f", maxHz)
        appendLine("# Game Turbo - perintah ADB untuk $pkg")
        appendLine("# Sambungkan HP ke PC (USB debugging aktif), lalu jalankan:")
        if (o.killBackground) appendLine("adb shell am kill-all")
        if (o.maxRefreshRate && maxHz > 60.5f) {
            appendLine("adb shell settings put system peak_refresh_rate $hz")
            appendLine("adb shell settings put system min_refresh_rate $hz")
        }
        if (o.gameModePerformance && Build.VERSION.SDK_INT >= 31) {
            appendLine("adb shell cmd game mode performance $pkg")
            if (Build.VERSION.SDK_INT >= 33) {
                appendLine("adb shell cmd game set --mode 2 --downscale disable $pkg")
            } else {
                appendLine("adb shell cmd game downscale disable $pkg")
            }
        }
        val key = driverKey
        if (o.gpuDriver && key != null) {
            appendLine("# Hanya berguna jika 'adb shell getprop ro.gfx.driver.0' tidak kosong:")
            appendLine("adb shell settings put global $key $pkg")
        }
        if (o.forceMsaa) appendLine("adb shell setprop debug.egl.force_msaa true")
        if (o.disableBatterySaver) appendLine("adb shell cmd power set-mode 0")
        if (o.dnd) appendLine("adb shell cmd notification set_dnd priority")
        if (o.resolutionPercent < 100) {
            appendLine("# Resolusi render ${o.resolutionPercent}% (hitungan dari layar ini):")
            val s = currentScreen().scaled(o.resolutionPercent)
            appendLine("adb shell wm size ${s.width}x${s.height}")
            appendLine("adb shell wm density ${s.density}")
        }
        appendLine()
        appendLine("# Untuk memulihkan setelah selesai main:")
        appendLine("adb shell wm size reset")
        appendLine("adb shell wm density reset")
        appendLine("adb shell settings delete system peak_refresh_rate")
        appendLine("adb shell settings delete system min_refresh_rate")
        if (Build.VERSION.SDK_INT >= 31) appendLine("adb shell cmd game mode standard $pkg")
        if (Build.VERSION.SDK_INT >= 33) appendLine("adb shell cmd game reset $pkg")
        if (key != null) appendLine("adb shell settings delete global $key")
        appendLine("adb shell setprop debug.egl.force_msaa false")
        appendLine("adb shell cmd notification set_dnd off")
    }

    // ---------------------------------------------------------------- helper

    /** Ukuran asli panel, dalam orientasi alami, tanpa perlu Shizuku. */
    private fun currentScreen(): ScreenConfig {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val mode = display.mode
        return ScreenConfig(
            mode.physicalWidth, mode.physicalHeight, DisplayMetrics.DENSITY_DEVICE_STABLE, null, null
        )
    }

    private suspend fun step(log: (LogLine) -> Unit, label: String, cmd: String): Boolean {
        val r = ShizukuShell.exec(cmd)
        val looksFailed = ERROR_PATTERN.containsMatchIn(r.output)
        return if (r.ok && !looksFailed) {
            log(LogLine(LogStatus.OK, label))
            true
        } else {
            val reason = r.output.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(140)
            val hint = if (r.output.contains("WRITE_SECURE_SETTINGS") || r.output.contains("Permission Denial")) {
                when (Build.MANUFACTURER.lowercase(Locale.US)) {
                    "realme", "oppo", "oneplus" ->
                        " (aktifkan 'Nonaktifkan pemantauan izin' di Opsi pengembang, jika ada)"
                    "xiaomi" -> " (aktifkan 'USB debugging (Security settings)' di Opsi pengembang)"
                    else -> ""
                }
            } else {
                ""
            }
            log(LogLine(LogStatus.FAIL, "$label gagal: $reason$hint"))
            false
        }
    }

    private suspend fun get(cmd: String): String? {
        val r = ShizukuShell.exec(cmd)
        return if (r.ok) r.output.trim() else null
    }

    private fun restoreSetting(namespace: String, key: String, original: String?): String {
        val clean = original.orEmpty().replace(SAFE_VALUE, "")
        return if (clean.isBlank() || clean == "null") {
            "settings delete $namespace $key"
        } else {
            "settings put $namespace $key '$clean'"
        }
    }

    private fun parseList(raw: String?): List<String> =
        raw.orEmpty().takeUnless { it == "null" }.orEmpty()
            .split(',').map { it.trim() }.filter { isValidPackage(it) }

    companion object {
        private const val K_ACTIVE = "active"
        private const val K_PKG = "pkg"
        private const val K_REFRESH = "refresh"
        private const val K_PEAK = "peak"
        private const val K_MIN = "min"
        private const val K_GAMEMODE = "gamemode"
        private const val K_DRIVER = "driver"
        private const val K_DRIVER_SET = "driverSet"
        private const val K_MSAA = "msaa"
        private const val K_POWERSAVE = "powersave"
        private const val K_DND = "dnd"
        private const val K_RES = "resolution"
        private const val K_RES_SIZE = "resolutionSize"
        private const val K_RES_DENSITY = "resolutionDensity"

        private val PACKAGE_PATTERN = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
        private val SAFE_VALUE = Regex("[^A-Za-z0-9._,:-]")
        private val ERROR_PATTERN =
            Regex("Exception|Error:|Unknown command|not supported|Invalid|No shell command", RegexOption.IGNORE_CASE)

        /** Nama paket divalidasi ketat sebelum masuk ke perintah shell. */
        fun isValidPackage(pkg: String) = PACKAGE_PATTERN.matches(pkg)
    }
}
