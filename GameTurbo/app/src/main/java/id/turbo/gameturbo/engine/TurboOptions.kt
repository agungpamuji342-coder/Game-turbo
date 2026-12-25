package id.turbo.gameturbo.engine

import android.content.Context
import id.turbo.gameturbo.data.DeviceProfile

/** Pilihan Turbo. Default diarahkan ke kualitas grafis maksimal. */
data class TurboOptions(
    val maxRefreshRate: Boolean = true,
    val gameModePerformance: Boolean = true,
    val gpuDriver: Boolean = true,
    val forceMsaa: Boolean = false,
    val killBackground: Boolean = true,
    val disableBatterySaver: Boolean = true,
    val dnd: Boolean = true,
    /** Resolusi render per sisi dalam persen, 100 = resolusi asli. */
    val resolutionPercent: Int = DeviceProfile.defaultResolutionPercent,
)

enum class LogStatus { OK, FAIL, SKIP, INFO }

data class LogLine(val status: LogStatus, val text: String)

class OptionStore(context: Context) {
    private val prefs = context.getSharedPreferences("turbo_options", Context.MODE_PRIVATE)
    private val d = TurboOptions()

    fun load() = TurboOptions(
        maxRefreshRate = prefs.getBoolean("maxRefreshRate", d.maxRefreshRate),
        gameModePerformance = prefs.getBoolean("gameModePerformance", d.gameModePerformance),
        gpuDriver = prefs.getBoolean("gpuDriver", d.gpuDriver),
        forceMsaa = prefs.getBoolean("forceMsaa", d.forceMsaa),
        killBackground = prefs.getBoolean("killBackground", d.killBackground),
        disableBatterySaver = prefs.getBoolean("disableBatterySaver", d.disableBatterySaver),
        dnd = prefs.getBoolean("dnd", d.dnd),
        resolutionPercent = prefs.getInt("resolutionPercent", d.resolutionPercent),
    )

    fun save(o: TurboOptions) {
        prefs.edit()
            .putBoolean("maxRefreshRate", o.maxRefreshRate)
            .putBoolean("gameModePerformance", o.gameModePerformance)
            .putBoolean("gpuDriver", o.gpuDriver)
            .putBoolean("forceMsaa", o.forceMsaa)
            .putBoolean("killBackground", o.killBackground)
            .putBoolean("disableBatterySaver", o.disableBatterySaver)
            .putBoolean("dnd", o.dnd)
            .putInt("resolutionPercent", o.resolutionPercent)
            .apply()
    }
}
