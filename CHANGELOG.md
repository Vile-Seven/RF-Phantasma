# Changelog

All notable changes to RF Phantasma (package `dev.rfsentinel.mini`).
Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/);
versions follow the `versionName` / `versionCode` in `app/build.gradle`.

## [0.12.2] — 2026-12-22 — versionCode 20

Security-hardening pass. No feature changes; the scanner, UI and flagging
behaviour are identical to 0.12.1.

### Security

- **Capped the in-memory device table** (`MAX_DEVICES = 512`, least-recently-seen
  eviction via `evictOldest()`), applied to all three ingest paths — BLE
  advertisements, WiFi access points and the serving cell. A stream of
  advertisements from random addresses could previously grow the map without
  bound on a 512 MB watch.
- **Sanitized untrusted strings before display** (`sanitizeText()`), now applied
  to advertised BLE names *and* WiFi SSIDs: C0/C1 control characters, newlines,
  zero-width characters and the bidi control block (`U+200B–200F`,
  `U+202A–202E`, `U+2066–2069`) are stripped and text is capped at 48
  characters. Either field is set by whoever is broadcasting, and bidi/control
  characters can reorder or disguise a rendered row.
- **Dropped the unused `WAKE_LOCK` permission** — nothing in the app acquires a
  wake lock; scanning is foreground-only and capped at 10 minutes.

### Fixed

- **Build was broken with the checked-in wrapper.** `gradle-wrapper.properties`
  pointed at Gradle 9.6.0, which cannot run Android Gradle Plugin 8.13.2
  (`InternalProblems ... was removed in Gradle 9.6.0`), so `./gradlew` builds
  failed. The wrapper is pinned to `gradle-9.5.0-bin.zip` and now also carries
  `distributionSha256Sum`, so the distribution can't be substituted in transit.

### Added

- **`SECURITY.md`** — threat model, per-permission justification, what the app
  never does (no `INTERNET` permission, no transmission, no scan history on
  disk), and the known limitations.
- **`CHANGELOG.md`** (this file).

### Notes

- Debug builds remain debug-signed and `debuggable`; sideload-only. A release
  keystore is not part of this repository.
- The per-device ignore list still persists MAC addresses in app-private
  `SharedPreferences` — required for the feature, and it is not readable from a
  non-debuggable build.

## [0.12.1] — 2026-12-22 — versionCode 19

First public release: **RF Phantasma**, a passive BLE + WiFi device scanner for
Wear OS, renamed and extended from the RF Sentinel Mini development line.

### Added

- **BLE advertisement scanning** (`BLUETOOTH_SCAN` with `neverForLocation`) —
  receive-only; the app never connects to, probes or transmits to a device.
- **WiFi access-point discovery** (SSID, security, signal) behind a WIFI SCAN
  setting; Android reports scan results only with fine location granted, so the
  permission is requested at that moment, never at launch.
- **Serving-cell tracking** with a vibration alert on cell change while the app
  is running.
- **Flagging heuristics with confidence tiers** (WEAK / PROBABLE / STRONG) over
  device name, manufacturer company ID, service-UUID text and the raw advert
  payload, plus **ASTM F3411 Remote ID** detection (service UUID `0xFFFA`) for
  drones.
- **Vendor resolution** — Bluetooth SIG company identifiers (83 makers) and BLE
  appearance codes, so unnamed devices still get a class
  (EARB / WATCH / SPKR / TAG / PHONE …).
- **Per-device detail page** — RSSI and sample count, address, vendor, UUID,
  first/last seen, RSSI trend sparkline, and an IGNORE toggle that mutes a
  device (persisted by MAC).
- **Radar view** with tappable blips, class colours and staleness dimming;
  RSSI → radius only, not direction finding.
- **Wrist alerts** — vibration on first flag or tier escalation, with an
  ALL / PROB / STRONG threshold and three intensity levels.
- **Filters and settings** — RSSI floor, hide unnamed, priority-only, sort by
  name, buzz on/off and level, list time (30 s–5 m), scan mode
  (LP / BAL / LOWLAT), WiFi scan toggle; all persisted.
- **Round-face UI** on a 454×454 watch face: rim dot trio (SCAN / MENU / CLR)
  on the 0.375·w circle, a pop-out LIST / RADAR / SETUP menu along the top arc,
  measured row truncation and a scrollable list, with coalesced re-rendering
  (one rebuild per 300 ms) so scan bursts can't stall the UI thread.
- Design docs: `UI_HANDOFF.md` (round-face geometry) and `ui-dashboard.html`
  (the original browser prototype the layout was derived from).

### Documented scope

- Flagging is a heuristic, not a signature database — false positives and
  misses are expected, and the text is set by the broadcaster, so flags are
  spoofable in both directions.
- No positioning: the radar shows signal strength, not bearing or distance.
- Foreground-only scanning with a 10-minute cap; WiFi scanning is
  system-throttled by Android (~4 scans / 2 min).

## Earlier development — 0.1.0 to 0.12.0

This line predates the public repository (the initial public commit squashed
it), so these entries are reconstructed from `UI_HANDOFF.md` and the notes in
the source; they are summaries, not release-by-release records.

- **0.2.0** — scan reliability: `SCAN_MODE_LOW_POWER` from the start (this
  watch's location deny list silently skips low-latency scans), re-resolve
  `getBluetoothLeScanner()` per start, 5-starts-per-30-s throttle guard,
  10-minute cap, resume-on-resume.
- **0.4.0** — per-row RSSI sparkline (12 samples), STRONG count in the header,
  re-render only when data or scan state changes, purge stale entries on stop.
- **0.5.0** — Wear OS typography and touch-target pass (WO-V14: rows 12sp,
  labels 11sp; WO-V2: 48×48dp controls), row width measured so font scaling
  can't overflow.
- **0.5.2** — bottom-bar layout (tabs row + SCAN/CLEAR row) that kept controls
  clear of the bezel; superseded in 0.7.0 as it consumed too much of the face.
- **0.7.0** — rim dot trio plus pop-out mode menu; MAP tab removed rather than
  shipping a fake map; symmetric content band derived from the bezel chord.
- **0.8.0** — device-class colour coding, scrollable list, per-device detail
  page, persisted filters, STRONG/threshold readouts.
- **0.9.0** — vibration alerts on first flag / tier escalation; per-device
  ignore list persisted by MAC; app renamed to RF Phantasma.
- **0.11.0** — WiFi discovery and serving-cell change tracking, with the
  corresponding location-permission flow.

[0.12.2]: https://github.com/Vile-Seven/RF-Phantasma/compare/v0.12.1...v0.12.2
[0.12.1]: https://github.com/Vile-Seven/RF-Phantasma/releases/tag/v0.12.1
