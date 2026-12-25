package id.turbo.gameturbo.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.Display

data class DeviceSnapshot(
    val model: String,
    val androidVersion: String,
    val chipset: String,
    val gpu: String,
    val glVersion: String,
    val vulkan: String,
    val resolution: String,
    val maxRefreshRate: Float,
)

data class LiveStats(
    val availRamMb: Long,
    val totalRamMb: Long,
    val batteryTempC: Float?,
    /** 0 = normal … 6 = shutdown, -1 = tidak diketahui (PowerManager.THERMAL_STATUS_*). */
    val thermalLevel: Int,
    val currentRefreshRate: Float,
    val powerSave: Boolean,
)

object DeviceInfo {

    private const val MB = 1024L * 1024L

    fun snapshot(context: Context): DeviceSnapshot {
        val gl = queryGl()
        val mode = defaultDisplay(context)?.mode
        val resolution = if (mode != null) {
            val w = maxOf(mode.physicalWidth, mode.physicalHeight)
            val h = minOf(mode.physicalWidth, mode.physicalHeight)
            "${w}×$h"
        } else {
            "-"
        }
        val gpu = when {
            gl.renderer.isBlank() -> "Tidak terdeteksi"
            gl.vendor.isBlank() || gl.renderer.contains(gl.vendor, ignoreCase = true) -> gl.renderer
            else -> "${gl.vendor} ${gl.renderer}"
        }
        return DeviceSnapshot(
            model = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            chipset = chipset(),
            gpu = gpu,
            glVersion = gl.version.split(" ").take(3).joinToString(" ").ifBlank { "OpenGL ES" },
            vulkan = vulkanVersion(context),
            resolution = resolution,
            maxRefreshRate = maxRefreshRate(context),
        )
    }

    fun live(context: Context): LiveStats {
        val am = context.getSystemService(ActivityManager::class.java)
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawTemp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val power = context.getSystemService(PowerManager::class.java)
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) power.currentThermalStatus else -1
        return LiveStats(
            availRamMb = mem.availMem / MB,
            totalRamMb = mem.totalMem / MB,
            batteryTempC = if (rawTemp == Int.MIN_VALUE) null else rawTemp / 10f,
            thermalLevel = thermal,
            currentRefreshRate = defaultDisplay(context)?.refreshRate ?: 60f,
            powerSave = power.isPowerSaveMode,
        )
    }

    fun availRamMb(context: Context): Long {
        val am = context.getSystemService(ActivityManager::class.java)
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return mem.availMem / MB
    }

    fun maxRefreshRate(context: Context): Float =
        defaultDisplay(context)?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 60f

    private fun defaultDisplay(context: Context): Display? =
        context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)

    private fun chipset(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val soc = listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL)
                .filter { it.isNotBlank() && it != Build.UNKNOWN }
                .joinToString(" ")
            if (soc.isNotBlank()) return soc
        }
        return Build.HARDWARE
    }

    private fun vulkanVersion(context: Context): String {
        val feature = context.packageManager.systemAvailableFeatures
            .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
        val v = feature?.version ?: 0
        return if (v == 0) "tanpa Vulkan" else "Vulkan ${v shr 22}.${(v shr 12) and 0x3FF}"
    }

    private class GlInfo(val renderer: String, val vendor: String, val version: String)

    /** Membuat konteks OpenGL ES kecil di luar layar hanya untuk membaca nama GPU. */
    private fun queryGl(): GlInfo {
        val empty = GlInfo("", "", "")
        var display = EGL14.EGL_NO_DISPLAY
        var eglContext = EGL14.EGL_NO_CONTEXT
        var surface = EGL14.EGL_NO_SURFACE
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return empty
            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, count, 0) || count[0] == 0) {
                return empty
            }
            val config = configs[0]
            eglContext = EGL14.eglCreateContext(
                display, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
            )
            surface = EGL14.eglCreatePbufferSurface(
                display, config,
                intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0
            )
            if (!EGL14.eglMakeCurrent(display, surface, surface, eglContext)) return empty
            return GlInfo(
                renderer = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty(),
                vendor = GLES20.glGetString(GLES20.GL_VENDOR).orEmpty(),
                version = GLES20.glGetString(GLES20.GL_VERSION).orEmpty(),
            )
        } catch (_: Throwable) {
            return empty
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
                EGL14.eglTerminate(display)
            }
        }
    }
}
