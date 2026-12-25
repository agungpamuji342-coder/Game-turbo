package id.turbo.gameturbo.engine

import kotlin.math.roundToInt

/** Ukuran dan kepadatan layar menurut `wm size` / `wm density`. */
data class ScreenConfig(
    val width: Int,
    val height: Int,
    val density: Int,
    /** Override yang sudah ada sebelum Turbo, null jika layar memakai nilai bawaan. */
    val sizeOverride: String?,
    val densityOverride: String?,
) {
    /**
     * Mengecilkan layar ke [percent]% per sisi. Kepadatan ikut diturunkan dengan
     * rasio yang sama supaya ukuran tombol dan teks di layar tidak berubah.
     */
    fun scaled(percent: Int): ScaledScreen = ScaledScreen(
        width = even(width * percent / 100f),
        height = even(height * percent / 100f),
        density = (density * percent / 100f).roundToInt().coerceAtLeast(MIN_DENSITY),
    )

    companion object {
        /** Batas bawah yang diterima `wm density`. */
        private const val MIN_DENSITY = 72

        private fun even(v: Float) = (v / 2f).roundToInt() * 2

        fun parse(sizeOutput: String, densityOutput: String): ScreenConfig? {
            val sizeOverride = find(sizeOutput, "Override size", "\\d+x\\d+")
            val densityOverride = find(densityOutput, "Override density", "\\d+")
            val size = sizeOverride ?: find(sizeOutput, "Physical size", "\\d+x\\d+") ?: return null
            val density = densityOverride ?: find(densityOutput, "Physical density", "\\d+") ?: return null
            val (w, h) = size.split('x').map { it.toIntOrNull() ?: return null }
            return ScreenConfig(w, h, density.toIntOrNull() ?: return null, sizeOverride, densityOverride)
        }

        private fun find(text: String, label: String, value: String): String? =
            Regex("$label:\\s*($value)").find(text)?.groupValues?.get(1)
    }
}

data class ScaledScreen(val width: Int, val height: Int, val density: Int)
