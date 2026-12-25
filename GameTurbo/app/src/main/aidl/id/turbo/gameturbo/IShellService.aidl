package id.turbo.gameturbo;

interface IShellService {
    // Kode transaksi khusus yang dipakai Shizuku untuk menghentikan service.
    void destroy() = 16777114;

    // Menjalankan perintah sebagai user "shell" (setara adb shell, BUKAN root).
    // Baris pertama hasil = exit code, sisanya = output stdout+stderr.
    String exec(String command) = 1;
}
