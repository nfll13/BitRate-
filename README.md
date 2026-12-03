<div align="center">

<img src="logo.png" width="128" alt="logo"/>

# BitRate

**A modern, non-synthetic Android storage benchmark utility — Sequential, Random 4K, IOPS & Latency.** Built with Kotlin, Jetpack Compose, and Material Design 3 Expressive.

---

</div>

## Features

- **Real-File Testing (No Simulation)**: All benchmarks operate on real physical files filled with incompressible random data inside app-private storage, automatically cleaned up upon completion
- **Sequential Read & Write**: Benchmarks using 1 MB blocks, measuring average throughput (`MB/s` or `KB/s`) and peak speed, ending write tests with `fsync` to ensure data is flushed to flash storage
- **Random 4K Read & Write**: Performs `pread`/`pwrite` operations at 4 KB aligned random offsets, reporting **IOPS**, average latency (`µs`/`ms`), and throughput (`KB/s` or `MB/s`) across 1–8 configurable threads (queue depth)
- **Synchronous Write Mode (`O_DSYNC`)**: Forces every 4 KB write directly to storage, bypassing RAM buffers for accurate real-world IOPS
- **Anti-Cache & Page Cache Flushing**: Invokes `fsync` and `posix_fadvise(DONTNEED)` prior to read tests and supports file sizes up to **4 GB** to bypass RAM page cache
- **Quick Test Presets**: Built-in **Quick**, **Standard**, and **Anti-Cache (2GB)** profiles for one-tap benchmarking
- **Storage Tier Estimation**: Automatically estimates internal storage hardware class (**eMMC 5.1**, **UFS 2.1/2.2**, **UFS 3.0/3.1**, **UFS 4.0**) based on measured throughput
- **Storage, RAM & Swap (ZRAM) Monitor**: Displays capacity and free space for internal storage and mounted SD Cards/USB drives, alongside physical RAM, *Kernel Page Cache*, and *Swap / ZRAM* usage
- **Real-Time Live Graph & Local History**: Plots live throughput curves during tests, stores up to 100 test results locally, and supports copying or sharing formatted reports
- **Material 3 Expressive & Predictive Back**: Supports Light/Dark themes, *Dynamic Color* (Material You), and AOSP *Predictive Back* gesture animations
- **Multi-Language**: Available in 5 languages — English, Indonesia, 简体中文 (Chinese), Русский (Russian), and Basa Jawa (Javanese)
- **Zero Permissions & Complete Privacy**: Requires zero special permissions, makes no network connections, contains no ads, and collects no telemetry
- **Free and Open Source**: Licensed under GPL-3.0-or-later

## Quick Start

1. Download the APK from the **Releases** page or **Actions** tab and install it on your device.
2. Open **BitRate**, select the desired test types (*Seq Read*, *Seq Write*, *Rand Read*, *Rand Write*), and pick a preset profile.
3. Press **Start test** and wait for the benchmark to finish (close background apps beforehand for the most accurate results).
4. Tap the **⚙️** button in the top-right corner to configure test file sizes (128 MB – 4 GB), 4K test duration, thread count, storage location (Internal / SD Card / USB), speed unit, and language.

## Requirements

- **Android 8.0 (API 26)** or later
- Free storage space equal to the selected test file size + 64 MB buffer

## Build from Source

The project is configured with **JDK 17**, **Android Gradle Plugin 8.10.1**, **Kotlin 2.1.0**, and **Android SDK 36**.

```bash
git clone [https://github.com/s0meone-dev/BitRate.git](https://github.com/s0meone-dev/BitRate.git)
cd BitRate
./gradlew assembleDebug
