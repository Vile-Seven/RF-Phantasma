# RF Phantasma — Wear OS BLE + WiFi device scanner

A small, standalone Wear OS app that lists nearby Bluetooth LE and WiFi devices
on a round face: color-coded single-line rows with signal sparklines, a radar
with tappable blips, per-device detail pages, and a full filters/settings page.

## Features

- **Passive discovery** — BLE advertisements plus WiFi access points (SSID,
  security, signal). Receive-only; the app never connects to or transmits to
  anything it finds.
- **Flagging heuristics** — keyword matching over device name, manufacturer
  company ID, service UUID text and raw advert payload (bodycam / police /
  ALPR / tracker / drone names), with **confidence tiers** (WEAK / PROBABLE /
  STRONG) that fuse name and evidence matches.
- **Drone Remote ID** — detects the ASTM F3411 Remote ID service UUID (0xFFFA)
  and escalates those devices as probable drones.
- **Cell-tower change alert** — tracks the serving LTE cell and buzzes on a
  change (a change while parked is a classic fake-tower sign).
- **CLOSING indicator** — rows show ▲ when a device's signal is rising fast.
- **Vendor resolution** — Bluetooth SIG Company Identifiers subset (83 makers)
  plus BLE appearance codes, so unnamed gear still gets a class (EARB, WATCH,
  SPKR, TAG, PHONE…).
- **Wrist alerts** — vibration on first flag or tier escalation, with an
  ALL / PROB / STRONG alert threshold.
- **Per-device ignore** — mute a noisy neighbor from its detail page
  (persisted by MAC).
- **Settings** — RSSI floor, hide unnamed, priority-only, sort by name,
  buzz toggle + level, list time (30s–5m), scan mode (LP / BAL / LOWLAT),
  WiFi scan toggle.
- **Responsive UI** — coalesced re-rendering keeps the UI thread smooth even
  with 60+ live devices; content band auto-adjusts to the popped-out menu.

## Screenshots

| List (BLE + WiFi) | Radar | Filters & display |
|---|---|---|
| ![List](docs/screenshots/list.png) | ![Radar](docs/screenshots/radar.png) | ![Settings](docs/screenshots/settings.png) |

## Design notes

- `ui-dashboard.html` — the original in-browser UI prototype the watch layout was built from.
- `UI_HANDOFF.md` — layout/geometry handoff for the round-face UI (band insets, rim placement).
- `SECURITY.md` — threat model, permission justifications and known limitations.
- `CHANGELOG.md` — release history.

## Important scope and limitations

- This is an original lightweight implementation, not a port of RF Sentinel's
  full detection/signature database. The upstream RF Sentinel project is
  GPL-3.0; this project does not copy its source or signature database.
- Flagging is a heuristic, not a signature database — false positives and
  misses are expected. A detection says "a device advertising this text is
  nearby", nothing more.
- Radar position is a stable visual layout based on RSSI only. It is **not**
  bearing, direction finding, or a reliable distance estimate.
- WiFi scanning is system-throttled (~4 scans / 2 min) and requires location
  permission + location services on, per Android policy.
- Scanning is foreground-only and stops when the activity pauses. A 10-minute
  cap avoids an unattended continuous scan.

## Build

Requirements: JDK 17+, Android SDK Platform 36, Android Gradle Plugin 8.x,
Gradle 9.x wrapper.

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Install over wireless ADB

```bash
adb connect WATCH_IP:ADB_PORT
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open **RF Phantasma** on the watch and grant Nearby devices (and Location,
for WiFi scan) permission. If scanning reports no results, check Bluetooth is
enabled, Location services are on, and the permissions were granted.

## Credits

Built as a stripped-down Wear OS companion inspired by
[CIS-C0/RFSentinel](https://github.com/CIS-C0/RFSentinel) (GPL-3.0) — no
upstream source or signature data is included. Vendor names from the
Bluetooth SIG assigned-numbers list.
