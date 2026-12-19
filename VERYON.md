# Veryon Launcher

Veryon Launcher is a fork of [ZalithLauncher](https://github.com/ZalithLauncher/ZalithLauncher)
(GPL-3.0, itself based on PojavLauncher). The original license and credits are kept; see `LICENSE` and `README.md`.

## What was changed
- App name: **Veryon Launcher** (`launcher_app_name` / `launcher_name` in `ZalithLauncher/gradle.properties`).
  The Android `applicationId` / Kotlin package (`com.movtery.zalithlauncher`) is intentionally unchanged.
- New settings card **Settings > Experimental > Veryon Performance** (all switches default to OFF).

## Features
| Feature | Where | How it works |
|---|---|---|
| Dynamic Resolution Scaling | `feature/performance/VeryonPerformance.kt` | Polls the smoothed frame time once per second. Below 90% of the target FPS for 2 s -> -10% resolution; at 97%+ for 8 s -> +5%. Min 50%. Your *Resolution ratio* is the maximum. Runtime only, never saved. |
| Frame Pacing Controller | `jni/veryon_perf.c` | Holds each frame until an even deadline (max of display interval and the game's average frame work time). Never holds a frame longer than 40 ms; re-syncs after a hitch. |
| Memory Pre-warming | `feature/performance/MemoryPrewarm.kt` | Adds `-XX:+AlwaysPreTouch` (heap is already `Xms == Xmx`). Skipped if the heap is > 60% of currently free RAM. |
| GL Call Overhead Optimizer | `utils/JREUtils.java` | Sets `LIBGL_NOERROR` and `LIBGL_FASTMATH` for GL4ES renderers unless the renderer defines them. **Not** a real command buffer (see below). |
| CPU Core Affinity | `jni/bigcoreaffinity.c`, `jni/jre_launcher.c` | Existing "big core" switch, reworked: pins the JVM launch thread (and every thread it spawns) to all cores with >= 70% of the max frequency. The original code was never called and pinned a single core. |
| Thermal Throttle Detector | `feature/performance/ThermalMonitor.kt` | Android 11+: thermal headroom forecast; Android 10+: thermal status; otherwise battery temperature. Caps the resolution at 100/85/70/55% (levels 0-3); recovers after 15 s of cooler readings. |

## Building
```
./gradlew :ZalithLauncher:assembleDebug
```
(Requires JDK 17 and the Android SDK/NDK, same as upstream.)
