package id.turbo.gameturbo.data

import android.os.Build

/** Penyesuaian bawaan untuk perangkat tertentu. */
object DeviceProfile {

    // RMP2105 = LTE, RMP2106 = Wi-Fi.
    private val PAD_MINI_MODELS = setOf("RMP2105", "RMP2106")

    /**
     * Realme Pad Mini: Unisoc T616, Mali-G57 MP1, 1340x800 60 Hz, Android 11.
     * Hambatannya GPU, dan Game Mode (Android 12+) serta refresh rate tinggi tidak tersedia,
     * jadi FPS dinaikkan dengan menurunkan resolusi render.
     */
    val isRealmePadMini: Boolean = Build.MODEL.trim().uppercase() in PAD_MINI_MODELS

    val defaultResolutionPercent: Int = if (isRealmePadMini) 75 else 100
}
