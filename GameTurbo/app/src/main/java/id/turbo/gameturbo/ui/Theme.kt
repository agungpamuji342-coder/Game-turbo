package id.turbo.gameturbo.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF0A0E14)
val Surface1 = Color(0xFF121922)
val Surface2 = Color(0xFF1C2530)
val Stroke = Color(0xFF243041)
val TextMain = Color(0xFFE9EEF5)
val TextDim = Color(0xFF8B98AA)
val Neon = Color(0xFF00E0A4)
val TurboOrange = Color(0xFFFF6A2B)
val TurboRed = Color(0xFFFF2E63)
val Warn = Color(0xFFFFC233)
val Bad = Color(0xFFFF5470)
val Info = Color(0xFF4CC3FF)

@Composable
fun GameTurboTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Neon,
            onPrimary = Color.Black,
            secondary = TurboOrange,
            background = Bg,
            onBackground = TextMain,
            surface = Surface1,
            onSurface = TextMain,
            surfaceVariant = Surface2,
            onSurfaceVariant = TextDim,
        ),
        content = content,
    )
}
