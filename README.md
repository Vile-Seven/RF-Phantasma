# RF Sentinel Mini — Wear OS starter project

A small, standalone Wear OS BLE advertisement viewer with a round radar-style RSSI plot, basic manufacturer company-ID display, service UUID preview, compass heading and barometric pressure.

## Important scope and limitations

- This is an original lightweight companion implementation, not a port of RF Sentinel's full detection/signature database. The upstream RF Sentinel project is GPL-3.0; this starter does not copy its source or signature database.
- BLE advertisements are received passively through Android's Bluetooth LE scanner. It does not connect to devices, transmit probes, jam, spoof, or identify a person's role.
- Radar position is a stable visual layout based on RSSI only. It is **not** bearing, direction finding, or a reliable distance estimate.
- Wi-Fi scanning, UWB ranging, channel sounding, GPS logging, and threat classification are not implemented in this first build. Hardware feature flags alone do not prove app-level API access or compatible peers.
- Scanning is foreground-only and stops when the activity pauses. A 10-minute cap is included to avoid an unattended continuous scan.

## UI: LIST / RADAR / MAP

Default tab is **LIST**: header line (`RF SENTINEL · SCANNING` plus `● N PRIORITY · M TOTAL`), then compact single-line rows — priority-flagged devices first in orange, ordinary devices dimmed green and sorted by RSSI within each group; overflow collapses into `··· +N more`. RADAR tab keeps the RSSI plot (blips warm-colored for priority devices). MAP tab exists but shows a "not implemented" placeholder — positioning/mapping is out of scope for this build.

Priority is a keyword heuristic over the advertised name + manufacturer ID + service-UUID text (bodycam/police/ALPR/DJI Remote ID/Tile/tracker/etc.), not a signature database. It is heuristic only — false positives and misses are expected.

## Build

Requirements: JDK 17+, Android SDK Platform 36, Android Gradle Plugin 8.9.1, Gradle 8.11.1 or compatible wrapper.

```bash
gradle assembleDebug
```

APK output:
`app/build/outputs/apk/debug/app-debug.apk`

## Install over wireless ADB

```bash
adb connect WATCH_IP:ADB_PORT
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open **RF Sentinel Mini** on the watch and grant Nearby devices permission. If scanning reports no results, check Bluetooth is enabled and that the permission was granted.

## Next hardware validation

Run `adb shell dumpsys sensorservice` on the watch to inventory actual sensors and sampling modes. This app uses the Android accelerometer, magnetometer, and pressure sensor when exposed to third-party apps.
