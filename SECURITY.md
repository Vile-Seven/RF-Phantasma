# Security notes

RF Phantasma is a receive-only scanner that runs entirely on the watch. This file
records the threat model, what the code does and does not do, and the hardening
that is in place.

## Threat model

The untrusted input is **whatever nearby radios broadcast**: BLE advertisement
names, manufacturer data, service UUIDs, and WiFi SSIDs. Everything those fields
contain is attacker-controlled, so no field is rendered, compared or stored
without being treated as data.

The app is a *display* tool. It performs no detection guarantees: the flagging
heuristics (keyword match on name / company ID / UUID text / raw payload,
ASTM F3411 Remote ID UUID, BLE appearance codes) are trivially spoofable in both
directions. Treat a flag as a hint to look closer, never as evidence.

## What the app does not do

- **No network access.** The manifest declares no `INTERNET` permission, and there
  is no HTTP/socket/telemetry code. Scan data cannot leave the device.
- **No transmission.** BLE is passive (advertisement scan only); WiFi uses the
  system `startScan()` and reads results. Nothing is connected to, probed, joined,
  jammed or spoofed.
- **No scan history on disk.** Device tables are in-memory only and age out
  (LIST TIME). The only persisted state is `SharedPreferences`
  (`rfsentinel`): filter/threshold settings, the buzz settings, and the
  per-device ignore list (kept by MAC so a muted device stays muted).
- **No third-party runtime dependencies** — no library whose update could change
  behaviour, no WebView, no dynamic code loading.

## Permissions

| Permission | Why |
|---|---|
| `BLUETOOTH_SCAN` (`neverForLocation`) | BLE advertisement scan. The flag tells Android the scan is not used to derive location. |
| `BLUETOOTH` / `BLUETOOTH_ADMIN` (`maxSdkVersion 30`) | Legacy BLE scan on API ≤ 30. |
| `VIBRATE` | Wrist alert on first flag / tier escalation. |
| `CHANGE_WIFI_STATE`, `ACCESS_WIFI_STATE` | WiFi scan and result read (only when WIFI SCAN is enabled). |
| `ACCESS_FINE_LOCATION` | Android requires it for WiFi scan results and cell info. Requested only when the user turns WIFI SCAN on, never at launch. |

`ACCESS_FINE_LOCATION` makes the app location-capable on paper: BSSIDs and cell
IDs are location-correlated. That data is displayed and then dropped — it is not
stored or sent anywhere. The BLE side keeps `neverForLocation`, so BLE scanning
does not require or imply location.

## Hardening in the code

- Advertised names and SSIDs are sanitized before display: C0/C1 control
  characters, newlines, zero-width and bidi control characters (which can
  reorder or disguise a rendered row) are stripped, and text is capped at 48
  characters (`sanitizeText`).
- The in-memory device table is capped at `MAX_DEVICES` (512) with
  least-recently-seen eviction, so a random-address advertisement flood cannot
  grow it without bound (`evictOldest`).
- List re-rendering is coalesced (one rebuild per 300 ms) so a scan-result burst
  cannot stall the UI thread.
- BLE scan is foreground-only, capped at 10 minutes, and throttled to stay under
  Android's 5-starts-per-30-s suppression window.
- `android:allowBackup="false"`, no exported components other than the launcher
  activity, no `WAKE_LOCK` (nothing holds the device awake).
- Builds are pinned: `gradle-9.5.0-bin.zip` with `distributionSha256Sum` in
  `gradle/wrapper/gradle-wrapper.properties`.

## Known limitations

- The **ignore list** persists device MAC addresses in app-private storage. On a
  `debuggable` build (`adb run-as`) that file is readable; release builds signed
  with a private key are not debuggable.
- Debug builds are signed with the local debug keystore. Distribute only signed
  release builds.
- The barometer reading and cell-ID display can reveal altitude / coarse location
  to someone looking at the watch face.
- `android.util.Log` lines under the `RFS` tag record WiFi poll counts and poll
  errors only — no SSIDs, BSSIDs or device identifiers.

## Reporting

Open an issue at https://github.com/Vile-Seven/RF-Phantasma/issues with the
version (`versionName`), what you observed, and how to reproduce it.
