package id.turbo.gameturbo.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class GameApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val detectedAsGame: Boolean,
    val inLibrary: Boolean,
)

/** Mendeteksi game yang terpasang + game yang ditambahkan manual oleh pengguna. */
class GameRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("game_library", Context.MODE_PRIVATE)

    fun loadAll(): List<GameApp> {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolved = pm.queryIntentActivities(launcher, 0)
        val added = prefs.getStringSet(K_ADDED, emptySet()).orEmpty()
        val hidden = prefs.getStringSet(K_HIDDEN, emptySet()).orEmpty()

        return resolved
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { ai ->
                val game = isGame(ai)
                GameApp(
                    packageName = ai.packageName,
                    label = ai.loadLabel(pm).toString(),
                    icon = runCatching { ai.loadIcon(pm).toBitmap(ICON_PX, ICON_PX).asImageBitmap() }.getOrNull(),
                    detectedAsGame = game,
                    inLibrary = (game && ai.packageName !in hidden) || ai.packageName in added,
                )
            }
            .sortedWith(compareByDescending<GameApp> { it.inLibrary }.thenBy { it.label.lowercase() })
    }

    fun setInLibrary(app: GameApp, include: Boolean) {
        val added = prefs.getStringSet(K_ADDED, emptySet()).orEmpty().toMutableSet()
        val hidden = prefs.getStringSet(K_HIDDEN, emptySet()).orEmpty().toMutableSet()
        if (include) {
            hidden.remove(app.packageName)
            if (!app.detectedAsGame) added.add(app.packageName)
        } else {
            added.remove(app.packageName)
            if (app.detectedAsGame) hidden.add(app.packageName)
        }
        prefs.edit().putStringSet(K_ADDED, added).putStringSet(K_HIDDEN, hidden).apply()
    }

    private fun isGame(ai: ApplicationInfo): Boolean {
        @Suppress("DEPRECATION")
        val legacyFlag = (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        return ai.category == ApplicationInfo.CATEGORY_GAME || legacyFlag || ai.packageName in KNOWN_GAMES
    }

    companion object {
        private const val K_ADDED = "added"
        private const val K_HIDDEN = "hidden"
        private const val ICON_PX = 96

        /** Cadangan untuk game populer, jika kategori game tidak terbaca. */
        private val KNOWN_GAMES = setOf(
            "com.mobile.legends",
            "com.dts.freefireth",
            "com.dts.freefiremax",
            "com.tencent.ig",
            "com.garena.game.codm",
            "com.activision.callofduty.shooter",
            "com.miHoYo.GenshinImpact",
            "com.HoYoverse.hkrpgoversea",
            "com.HoYoverse.Nap",
            "com.levelinfinite.sgameGlobal",
            "com.roblox.client",
            "com.ea.gp.fifamobile",
            "com.supercell.clashofclans",
        )
    }
}
