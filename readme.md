# CubeTime Android

Native Android port of customized **CubeTime** built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, and **DataStore**.

## Features
- **Timer** with high-precision `SystemClock.elapsedRealtimeNanos()` timing, WCA inspection (8s/12s audio alerts), and adaptive landscape layout.
- **Stackmat Mode (Landscape)**: multi-touch two-hand **L / R** pads — hold both sides to arm (green + haptic), release to start, tap both to stop.
- **Solves**: scrollable history with `+2`, `DNF`, `OK` penalty toggles, comment editing, and delete.
- **Stats**: Solve count, DNFs, Session Mean, Best Single, current/best `Ao5` / `Ao12` / `Ao100`, and a Canvas time trend chart.
- **Sessions & Data Compatibility**: pin/switch/create/delete sessions across all 15 puzzle types (`PUZZLE_TYPES` order matches iOS). Import & export:
  - CubeTime JSON (`formatVersion: 1`)
  - csTimer JSON
  - CSV (`Time,Penalty,Comment,Scramble,Date`)
- **Settings**: persisted via DataStore (`Stackmat Mode (Landscape)`, `Hold Down Time`, Inspection, Alerts, Haptics, Decimal Places, Theme override).

## Build APK via GitHub Actions
1. Push this folder to a GitHub repository.
2. Open the **Actions** tab and run **Android Build APK** (or push to `main`).
3. Download the artifact **`CubeTime-Android-debug-apk`** (`app-debug.apk`).

## Notes
- `applicationId` is `com.enderdev.cubetime` (Java/Kotlin package segments cannot start with a digit).
- `ScrambleGenerator.kt` is a dependency-free pure-Kotlin generator for all 15 puzzles so CI builds quickly without bundling external JARs. It can be swapped with TNoodle (`org.worldcubeassociation.tnoodle`) if official WCA random-state scrambles are needed later.
