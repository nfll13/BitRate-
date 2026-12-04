<div align="center">

<img src="logo.png" width="128" alt="logo"/>

# BitRate

**A modern, non-synthetic Android storage & memory benchmark utility — Sequential, Random 4K, Sustained Stress Write, RAM Bandwidth, IOPS & Latency.** Built with Kotlin, Jetpack Compose, and Material Design 3 Expressive.

---

</div>

## Features

- **Real-File Testing (No Simulation)**: All storage benchmarks operate on real physical files filled with incompressible random data inside app storage, automatically cleaned up upon completion
- **Sequential Read & Write**: Benchmarks using 1 MB direct native buffers (`ByteBuffer.allocateDirect`), measuring average throughput (`MB/s` or `KB/s`) and peak speed
- **Random 4K Read & Write**: Performs `pread`/`pwrite` operations at 4 KB aligned random offsets, reporting **IOPS**, average latency (`µs`/`ms`), and throughput across 1–8 configurable threads
- **Sustained Write (Stress Test)**: Continuous 15–120s+ write benchmark to detect SLC cache exhaustion and thermal throttling
- **RAM / Memory Bandwidth Test**: Measures off-heap direct DRAM read/write transfer bandwidth (`GB/s` or `MB/s`)
- **RAM Buffer / Cache Toggle (ON / OFF)**: Switch between **OFF** (pure flash storage speed via `O_DSYNC` + `posix_fadvise(DONTNEED)`) and **ON** (OS RAM page cache enabled)
- **Custom File Sizes & Durations**: Choose from quick presets or enter custom MB/seconds values
- **Detailed Storage Detection**: Identifies Internal Storage, Shared External Storage, SD Cards, USB Flash Drives, External SSDs, and External HDDs along with volume descriptions and filesystems
- **Side-by-Side History Comparison & Backup**: Compare any two test results side-by-side with percentage deltas, and export/import history via JSON or CSV
- **Zero Permissions & Complete Privacy**: Requires zero special permissions, makes no network connections, contains no ads, and collects no telemetry
- **Free and Open Source**: Licensed under GPL-3.0-or-later

## Build from Source

The project is configured with **JDK 17**, **Android Gradle Plugin 8.10.1**, **Kotlin 2.1.0**, and **Android SDK 36**.

```bash
git clone https://github.com/s0meone-dev/BitRate.git
cd BitRate
./gradlew assembleDebug
```

## Links

- **Developer**: [s0meone-dev](https://github.com/s0meone-dev)
- **Telegram**: [@AndroidManifestXML](https://t.me/AndroidManifestXML)
- **Package ID**: `app.s0me1.bitrate`

## License

Copyright (C) 2026 s0meone-dev

BitRate is free and open-source software licensed under the **GNU General Public License v3.0 or later (GPL-3.0-or-later)**. See [LICENSE](LICENSE) for details.
