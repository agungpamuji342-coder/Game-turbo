# Game Turbo (tanpa root)

Aplikasi Android "game booster" dengan profil khusus **Realme Pad Mini** (RMP2105 / RMP2106).
Tetap bisa dipakai di HP dan tablet Android lain (Android 8 ke atas).

Aplikasi ini tidak mengubah file game dan tidak menyuntik kode ke game. Semua perubahan
memakai perintah Android dan bisa dipulihkan dengan satu tombol.

## Realme Pad Mini

Tablet ini memakai Unisoc T616 dengan GPU Mali-G57 MP1, layar 1340×800 60 Hz, dan Android 11.
Artinya:

| Fitur | Di Pad Mini |
|---|---|
| **Resolusi render** | Fitur utama. Default 75% (1004×600), sekitar 44% lebih sedikit piksel untuk GPU |
| Bersihkan RAM | Berguna, RAM hanya 3-6 GB |
| Matikan penghemat baterai, Jangan Ganggu | Berfungsi |
| Kunci refresh rate | Tidak berpengaruh, panel hanya 60 Hz |
| Game Mode | Dilewati di Android 11 (butuh Android 12) |

Hasil tiap game berbeda. Game yang mengunci resolusinya sendiri mungkin tidak terpengaruh.

**Resolusi tidak kembali normal?** Resolusi berlaku untuk seluruh layar dan bertahan setelah restart.
Jalankan Shizuku lalu tekan **PULIHKAN**, atau dari PC:

```sh
adb shell wm size reset
adb shell wm density reset
```

---

## Fitur

| Fitur | Efek | Butuh |
|---|---|---|
| Resolusi render 100/85/75/60% | Mengurangi beban GPU supaya FPS lebih stabil | Shizuku |
| Kunci refresh rate maksimal | Layar dikunci di 90/120/144 Hz (sesuai HP), tidak turun ke 60 Hz | Shizuku |
| Game Mode Performa | Mode performa Android dan resolusi penuh tanpa *downscale* dari sistem | Shizuku, Android 12+ |
| Driver GPU terbaru | Game memakai driver grafis versi terbaru (jika HP menyediakannya) | Shizuku, Android 10+ |
| Paksa 4x MSAA | Tepi objek lebih halus di game OpenGL ES 2.0 (opsional, bisa menurunkan FPS) | Shizuku |
| Bersihkan RAM | Menutup aplikasi latar sebelum game dibuka | Shizuku (Android 14+) |
| Matikan penghemat baterai | Penghemat baterai membatasi CPU/GPU | Shizuku |
| Jangan Ganggu | Notifikasi diblokir selama main | Shizuku |
| Info perangkat | Nama GPU, versi OpenGL/Vulkan, chipset, refresh rate, RAM, suhu & status panas | — |
| Pustaka game | Deteksi game otomatis + tambah aplikasi manual | — |
| Salin perintah ADB | Perintah yang sama untuk dijalankan dari PC jika tidak memakai Shizuku | — |
| Pulihkan | Mengembalikan semua pengaturan ke nilai sebelum Turbo | Shizuku |

### Yang sengaja TIDAK dilakukan

- **Tidak mengubah setelan di dalam game.** Kualitas grafis dan batas FPS tetap dipilih di menu game.
- **Tidak mematikan pembatas suhu (thermal throttling).** Itu bisa merusak baterai dan chip.
- **Tidak mengedit file konfigurasi game** (seperti GFX Tool). Cara itu berisiko banned.

---

## Cara membuat APK

### A. Pakai PC/laptop (Android Studio)
1. Instal [Android Studio](https://developer.android.com/studio).
2. *File → Open*, pilih folder `GameTurbo`. Tunggu proses *Gradle sync* selesai.
3. *Build → Build App Bundle(s) / APK(s) → Build APK(s)*.
4. APK ada di `app/build/outputs/apk/debug/app-debug.apk`. Kirim ke HP dan instal.

### B. Tanpa PC (GitHub Actions)
Setiap push otomatis membuat APK. Buka tab **Actions** di repo, pilih build terbaru yang berhasil,
unduh **GameTurbo-APK**, ekstrak zip-nya, lalu instal `app-debug.apk`.

Jika muncul "Aplikasi tidak terinstal" saat memperbarui, tekan PULIHKAN dulu, hapus versi lama,
lalu instal lagi (kunci tanda tangan debug berbeda di setiap build).

---

## Mengaktifkan Shizuku (sekali saja, tanpa PC)

1. Instal **Shizuku** dari Play Store.
2. Aktifkan Opsi pengembang: *Setelan → Tentang ponsel → ketuk "Nomor bentukan / Versi MIUI / Versi OS" 7×*.
3. Buka Shizuku → *Mulai via Wireless debugging* → *Pairing*. Ikuti petunjuknya:
   buka *Opsi pengembang → Wireless debugging → Sambungkan dengan kode*, lalu masukkan
   kode itu di notifikasi Shizuku. Setelah berhasil, tekan **Start**.
4. Buka Game Turbo → tekan **BERI IZIN SHIZUKU** → Izinkan.

Catatan:
- Setelah HP restart, buka Shizuku dan tekan **Start** lagi.
- **Xiaomi / Redmi / POCO:** aktifkan juga *Opsi pengembang → USB debugging (Security settings)*.
  Tanpa ini, perubahan refresh rate dan pengaturan lain ditolak sistem.
  Di HyperOS/MIUI, pilih juga refresh rate tertinggi di *Setelan → Layar*.
- **Realme / OPPO:** jika perintah ditolak, aktifkan *Opsi pengembang → Nonaktifkan pemantauan izin* (jika ada).
- **Samsung:** Game Booster bawaan bisa menurunkan resolusi game. Matikan pembatasan
  resolusi/FPS di Game Booster agar Turbo bekerja penuh.

---

## Cara pakai

1. Atur pilihan Turbo (di Pad Mini, resolusi render sudah diset 75%).
2. Tutup game sepenuhnya, lalu tekan **TURBO** di samping game. Game langsung terbuka.
3. Di dalam game, pilih FPS tertinggi. Di Pad Mini pilih juga grafis Rendah/Lancar.
4. Selesai main, buka Game Turbo lalu tekan **PULIHKAN**.

---

## Struktur kode

```
app/src/main/
├── aidl/.../IShellService.aidl      Antarmuka ke proses shell Shizuku
└── java/id/turbo/gameturbo/
    ├── MainActivity.kt              Titik masuk aplikasi
    ├── TurboViewModel.kt            Status layar dan alur Turbo
    ├── engine/TurboEngine.kt        Perintah terapkan dan pulihkan (inti booster)
    ├── engine/TurboOptions.kt       Pilihan Turbo dan penyimpanannya
    ├── shell/ShizukuShell.kt        Koneksi ke Shizuku
    ├── shell/ShellService.kt        Menjalankan perintah sebagai user "shell"
    ├── data/DeviceInfo.kt           GPU, layar, RAM, suhu
    ├── data/GameRepository.kt       Deteksi dan pustaka game
    └── ui/                          Tampilan (Jetpack Compose)
```

Teknologi: Kotlin 2.0, Jetpack Compose (Material 3), Shizuku API 13, minSdk 26 (Android 8), targetSdk 35.
