package id.turbo.gameturbo.shell

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import id.turbo.gameturbo.BuildConfig
import id.turbo.gameturbo.IShellService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

data class ShellResult(val code: Int, val output: String) {
    val ok: Boolean get() = code == 0
}

/** Jembatan ke Shizuku: cek status, minta izin, dan jalankan perintah shell. */
object ShizukuShell {

    const val SHIZUKU_APP = "moe.shizuku.privileged.api"
    private const val PERMISSION_REQUEST_CODE = 7301

    @Volatile
    private var service: IShellService? = null
    private var connection: ServiceConnection? = null

    private val serviceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("turbo_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    fun isRunning(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun hasPermission(): Boolean = try {
        isRunning() && !Shizuku.isPreV11() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun requestPermission() {
        try {
            Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
        } catch (_: Throwable) {
        }
    }

    /** Menjalankan satu perintah shell. Aman dipanggil dari coroutine mana pun. */
    suspend fun exec(command: String): ShellResult {
        val s = withContext(Dispatchers.Main) { obtainService() }
            ?: return ShellResult(-1, "Shizuku belum aktif atau izin belum diberikan")
        return withContext(Dispatchers.IO) {
            try {
                val raw = s.exec(command) ?: "-1\n"
                val code = raw.substringBefore('\n').trim().toIntOrNull() ?: -1
                ShellResult(code, raw.substringAfter('\n', "").trim())
            } catch (t: Throwable) {
                service = null
                ShellResult(-1, t.message ?: "Koneksi ke Shizuku terputus")
            }
        }
    }

    fun unbind() {
        try {
            connection?.let { Shizuku.unbindUserService(serviceArgs, it, true) }
        } catch (_: Throwable) {
        }
        connection = null
        service = null
    }

    private suspend fun obtainService(): IShellService? {
        val current = service
        if (current != null && current.asBinder().pingBinder()) return current
        if (!hasPermission()) return null
        return withTimeoutOrNull(8_000) {
            suspendCancellableCoroutine<IShellService?> { cont ->
                val conn = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        val s = if (binder != null && binder.pingBinder()) {
                            IShellService.Stub.asInterface(binder)
                        } else {
                            null
                        }
                        service = s
                        if (cont.isActive) cont.resume(s)
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        service = null
                    }
                }
                connection = conn
                try {
                    Shizuku.bindUserService(serviceArgs, conn)
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }
}
