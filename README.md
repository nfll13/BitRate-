# BitRate

Aplikasi benchmark kecepatan penyimpanan (Storage Benchmark) modern untuk Android, dibangun dengan Kotlin, Jetpack Compose, dan Material Design 3 Expressive.

**Developer:** [s0me1](https://github.com/s0me1) (Telegram: [@AndroidManifestXML](https://t.me/AndroidManifestXML))  
**Package ID:** `app.s0me1.bitrate`  
**Versi:** `1.0.0-HotFix`  
**Lisensi:** GPL-3.0-or-later

## Fitur Utama
- **Tes Sekuensial Baca & Tulis** (blok 1 MB, data acak non-kompresibel, diakhiri `fsync`)
- **Tes Acak 4K Baca & Tulis** (IOPS, latensi rata-rata µs/ms, throughput MB/s atau KB/s)
- **Preset Profil Tes** (Cepat, Standar, Akurat / Anti-Cache hingga 4 GB)
- **Deteksi Estimasi Kelas Storage** (eMMC 5.1, UFS 2.x, UFS 3.x, UFS 4.0) & **Kecepatan Puncak (Peak)**
- **Grafik Kecepatan Real-Time**, riwayat tes tersimpan lokal, salin & bagikan hasil
- **Info Penyimpanan, RAM & Swap (ZRAM)** lengkap dengan pembacaan Kernel Page Cache
- **Animasi AOSP Predictive Back** saat menggunakan navigasi gestur Android 13+
- **Multi-Bahasa:** Indonesia, English, 简体中文 (Chinese), Русский (Russian), dan Basa Jawa (Javanese)
- **Privasi Penuh:** Tanpa izin khusus, tanpa akses internet, tanpa iklan, tanpa pelacak

## Build APK lewat GitHub Actions (Tanpa Android Studio)
1. Buat repositori baru di GitHub.
2. Upload semua isi folder ini ke repositori (pastikan `.github/workflows/build.yml` ikut ter-upload).
3. Buka tab **Actions** → workflow **Build Android APK** berjalan otomatis.
4. Setelah centang hijau (`✅`), buka run tersebut → bagian **Artifacts** → unduh **`BitRate-1.0.0-HotFix-APK`**.

## Lisensi
Copyright (C) 2026 s0me1

Program ini adalah perangkat lunak bebas di bawah lisensi **GNU General Public License v3.0 atau yang lebih baru (GPL-3.0-or-later)**.
