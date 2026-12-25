package id.turbo.gameturbo

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import id.turbo.gameturbo.ui.GameTurboTheme
import id.turbo.gameturbo.ui.TurboScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val vm: TurboViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            GameTurboTheme {
                TurboScreen(vm)
            }
        }

        // Perbarui suhu/RAM tiap 3 detik HANYA saat aplikasi terlihat,
        // supaya tidak membebani HP ketika game sedang dimainkan.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.refreshShizuku()
                while (isActive) {
                    vm.refreshLive()
                    delay(3_000)
                }
            }
        }
    }
}
