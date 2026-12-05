<div align="center">

<img src="logo.png" width="128" alt="MaterialDisk logo"/>

# MaterialDisk

**A modern, non-synthetic Android storage & memory benchmark utility — Sequential, Random 4K, Sustained Stress Write, RAM Bandwidth, IOPS & Latency.** Built with Kotlin, Jetpack Compose, and Material Design 3 Expressive.

---

</div>

## Features

- **Real-File Testing (No Simulation)**: All storage benchmarks operate on real physical files filled with incompressible random data inside app storage, automatically cleaned up upon completion
- **Sequential Read & Write**: Benchmarks using 1 MB direct native buffers (`ByteBuffer.allocateDirect`), measuring average throughput (`MB/s` or `KB/s`) and peak speed
- **Random 4K Read & Write**: Performs `pread`/`pwrite` operations at 4 KB aligned random offsets, reporting **IOPS**, average latency (`µs`/`ms`), and throughput across 1–8 configurable threads
- **Sustained Write (Stress Test)**: Continuous 15–120s+ write benchmark to detect SLC cache exhaustion and thermal throttling
- **RAM / Memory Bandwidth Test**: Multi-threaded off-heap direct DRAM read/write transfer benchmark (`GB/s` or `MB/s`)
- **RAM Buffer / Cache Toggle (ON / OFF)**: Switch between **OFF** (pure physical NAND speed via `fdatasync`, `posix_fadvise(POSIX_FADV_DONTNEED)`, and kernel page-cache eviction) and **ON** (OS RAM page cache enabled)
- **Quick Presets & Custom Configuration**: Choose from quick presets (`Quick`, `Standard`, `Anti-Cache (2GB)`) or enter custom file sizes, durations, and thread counts
- **Automatic Storage Class Estimation**: Detects estimated storage interface tiers (**eMMC 5.1**, **UFS 2.1/2.2**, **UFS 3.0**, **UFS 3.1**, **UFS 4.0**) directly from sequential results
- **Detailed Storage Detection**: Identifies Internal Storage, Shared External Storage, SD Cards, USB Flash Drives, External SSDs, and External HDDs along with volume descriptions, filesystem types, and writable status
- **Side-by-Side History Comparison & Backup**: Compare any two test results side-by-side with percentage deltas, and export/import history via JSON or CSV
- **Multi-Language Support**: Available in English, Indonesian, Javanese (*Basa Jawa*), Simplified Chinese (简体中文), and Russian (Русский)
- **Zero Permissions & Complete Privacy**: Requires zero special permissions, makes no network connections, contains no ads, and collects no telemetry
- **Free and Open Source**: Licensed under GPL-3.0-or-later

## Build from Source

The project is configured with **JDK 17**, **Android Gradle Plugin 8.10.1**, **Kotlin 2.1.0**, and **Android SDK 36**.

```bash
git clone https://github.com/s0meone-dev/BitRate.git
cd BitRate
./gradlew assembleRelease
```

## Changelog

### 1.1.1
- Rebrand menjadi **MaterialDisk** (`app.s0me1.bench.materialdisk`). ID aplikasi baru, jadi pengguna 1.1.0 perlu install ulang (1.1.0 tidak tertimpa).
- Ikon baru: lingkaran storage terisi 75%.
- Fix: grafik Random Write 4K tidak lagi bergerigi (fdatasync per-thread diganti sinkronisasi global ~275 ms).
- Fix: file sementara `*.tmp` dibersihkan di semua volume (internal, SD Card, USB) saat aplikasi dibuka.
- Fix: tombol Stop langsung memutus eviksi page cache di fase Preparing, dan tes baru menunggu pembersihan sebelumnya selesai.
- Optimisasi: smoothing EMA pada grafik live (skor, IOPS, dan latensi tidak berubah).
- Build release memakai R8 (lebih ringan dan mulus). Minimum Android naik ke 8.1 (API 27).
