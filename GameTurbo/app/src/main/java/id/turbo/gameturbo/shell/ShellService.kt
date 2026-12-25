package id.turbo.gameturbo.shell

import id.turbo.gameturbo.IShellService
import kotlin.system.exitProcess

/**
 * Berjalan di proses terpisah yang dibuat Shizuku dengan hak user "shell"
 * (sama seperti `adb shell`). Ini BUKAN root: hanya bisa melakukan hal
 * yang memang diizinkan untuk ADB, sehingga aman untuk sistem.
 */
class ShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String?): String {
        if (command.isNullOrBlank()) return "-1\nperintah kosong"
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val code = process.waitFor()
            "$code\n${output.trim()}"
        } catch (t: Throwable) {
            "-1\n${t.message ?: t.javaClass.simpleName}"
        }
    }
}
