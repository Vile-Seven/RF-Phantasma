# RF Sentinel Mini — UI handoff brief

Target device: Pixel Watch 5, Wear OS (API 37), **round 426×426 px @320dpi**, armeabi-v7a-only.
Build: Gradle 8.11.1 + AGP 8.9.1, no androidx dependencies, no XML layouts — **all UI is built in Java code**.

## What to edit

- `app/src/main/java/dev/rfsentinel/mini/MainActivity.java` — the entire UI and behavior:
  - `buildUi()` — constructs root FrameLayout: RadarView (full-bleed), LIST tab (listTab), MAP placeholder (mapTab), center readouts (centerTop/Mid/Bot), bottom strip (tabs + SCAN/CLEAR).
  - `renderList()` — LIST tab content, built as one monospace TextView (`listHeader`, `listBody`). Compact single-line rows sorted priority-first then RSSI. Overflow caps at `MAX_ROWS = 14` then `··· +N more`.
  - `mkText(float sp, int color)`, `mkButton(...)`, `mkTab(...)` — widget factories (monospace, colors).
  - `applyRoundInsets(...)` — BoxInsetLayout math without androidx: inset = 0.14646 × width per edge on round screens; bottom strip gets extra ~1.6× bottom padding so buttons clear the bezel. `Configuration.isScreenRound()` is the gate.
  - `RadarView.onDraw(...)` — rings/crosshair/sweep/blips canvas drawing. Blips are RSSI→radius only (not direction finding).
  - `detectPriority(...)` — keyword heuristic (name + company ID + UUID text) marks surveillance-ish gear for the orange "■" rows.
  - `setTab(int)` / `refreshTabState()` — LIST/RADAR/MAP tab switching and highlight colors.
- `app/src/main/res/values/styles.xml` — theme: black background, monospace font, accent #55FF99.
- `app/src/main/AndroidManifest.xml` — app label, theme, `.MainActivity`, `BLUETOOTH_SCAN` with `usesPermissionFlags="neverForLocation"` (**do not remove that flag — without it Android 12+ silently drops all scan results**).

## Color palette (hardcoded ARGB ints in MainActivity)

| role | value |
|---|---|
| background | `0xFF000000` |
| primary green (text/blips) | `0xFF69FFAA` |
| dim green (ordinary rows) | `0xFF57A97F` ~ `0xFF4E8A66` |
| priority orange (flagged rows/blips) | `0xFFFF6B35` |
| ring/crosshair lines | `0xFF123A26` / `0xFF174B32` |
| muted header text | `0xFF3F8F63` |
| button bg | `0xFF123526` |
| inactive tab text | `0xFF2E5A42` |

Sizes: body text 9sp, header 9sp, tab labels 9sp, buttons 10sp, radar center readout 11sp — all monospace.

## Constraints that shape the design

- Round screen: anything wider than ~0.707 × screen width at the very top/bottom clips. Keep bottom controls inside the inset padding that `applyRoundInsets` computes.
- Density: LIST rows are intentionally single-line (name + right-aligned dBm); use truncation (`…`) rather than wrapping.
- Scanner behavior must stay: re-resolve `getBluetoothLeScanner()` per start, `SCAN_MODE_LOW_POWER` (this watch's location deny list silently skips LOW_LATENCY scans — 0.2.0 worked with the default low-power mode; keep LOW_POWER), guard ≤5 unfiltered starts per 30s, 10-minute cap, resume-on-resume via `wantScanning`.
- Layout (0.5.2, superseded): bottom bar = tabs row (36dp) + SCAN/CLEAR row (48dp). It ate the lower ~60% of the face.
- Layout (0.7.0, current — bottom dot trio + pop-out menu): MAP tab REMOVED (honest placeholder dropped; radar is the map-ish view). Permanent controls are three ROUND dots (48dp touch frame, 40dp circle visual via InsetDrawable) on the 0.375·w circle at the BOTTOM: **SCAN 7:30 (215°), MENU 6:00 (180°, bottom pole), CLR 4:30 (145°)** — clock angle 0° = 12:00, x = cx + r·sin, y = cy − r·cos. Circular visuals do NOT clip at the pole (only squares do: r + visualRadius < faceRadius), so the MENU dot lives on the pole and the whole upper/mid face is free. MENU pops two pills — **LIST 11:00 (330°), RADAR 1:00 (30°)** — along the top arc only while choosing (BACK also closes). LIST/MAP panel padding is fully SYMMETRIC: padTop 0.30·w (clears popped pills), padBottom clears the dot trio, padLeft = padRight = bezel chord at padTop — text centers on the face, rows ~200dp wide (≈27 chars, sparkline back at 8 bars). Radar center readouts get the same side padding and wrap (they're `centerBox`, GONE off the RADAR tab — stale readouts used to ghost over the list).
- 0.7.0 list fit: header compacted ("RF SENTINEL · SCANNING" / "● N PRI·M TOT·S STR") and truncated to measured width; device rows get a **measured row cap** (`maxRows`, from `listBody` height ÷ lineHeight, capped by MAX_ROWS=14) so font scaling cannot push rows under rim dots; the "··· +N more" line stays honest.
- Honest labels only: radar shows RSSI plot (no bearing claims); the MAP tab was removed in 0.7.0 — do not reintroduce a fake map.
- Priority detection is a heuristic, not a signature database (upstream RF Sentinel is GPL-3.0; this starter ships no signature data).

## v0.4.0 additions

- RSSI sparkline per LIST row (▁–█ over the last 12 samples, −100..−20 dBm window), so signal drift/stability is visible per device.
- Header includes a STRONG count (RSSI ≥ −70 dBm): `● N PRIORITY · M TOTAL · S STRONG`.
- Re-render optimization: LIST rebuilds only when data or scan state changes (`listDirtySeq`/`renderedSeq`), not on every sensor tick.
- `purgeStale()` also runs on stop so dropped devices leave the list.
## v0.5.0 additions

- Readable type per Wear OS quality guideline WO-V14 (≥12sp essential, ≥10sp non-essential): list rows 12sp, header/radar labels 11sp, radar center 12sp, buttons 12sp, tabs 11sp. Row length is computed from the real width/font size and the name truncates to fit, so user font-scaling can't overflow the round screen.
- Button touch targets are 48dp min height / 72dp min width with 16dp horizontal padding and 8dp margins (WO-V2 48x48dp); tabs are 36dp with 6dp margins. LIST/MAP panels now end above the bottom bar (inset math: bar 0.40w + bottom margin 0.20w) so nothing hides under it.
- Tradeoff: at 12sp on a ~213dp round screen there is no room for the per-row RSSI sparkline — it lives in the HTML prototype instead.
- `ui-dashboard.html` prototype carries the sparkline and the larger fonts; its test suite also asserts button/tab separation gaps (16px) and circle clipping via text bounding boxes.

## Build & install

```bash
# from project root
C:/Gradle/gradle-8.11.1/bin/gradle assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n dev.rfsentinel.mini/.MainActivity
```

`local.properties` must contain `sdk.dir=C:/Android` on this machine.
