package dev.rfsentinel.mini;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity implements SensorEventListener {
    private static final int REQ = 41;
    private static final long SCAN_CAP_MS = 10 * 60 * 1000L;
    private static final long DROP_AGE_MS = 120000L;
    /** Android silently suppresses results from more than 5 unfiltered scans started within 30s. */
    private static final int THROTTLE_STARTS = 5;
    private static final long THROTTLE_WINDOW_MS = 30_000L;
    /** Hard cap on rendered rows (list scrolls now; this is a perf guard only). */
    private static final int MAX_ROWS = 60;
    /** Hard cap on the in-memory device table. BLE advertisements and SSIDs are
     *  attacker controlled: a random-address flood must not grow the map forever. */
    private static final int MAX_DEVICES = 512;
    /** Longest advertised name / SSID kept for display. */
    private static final int MAX_NAME_CHARS = 48;
    /** RSSI at or above this counts as "STRONG" in the header. */
    private static final int STRONG_THRESHOLD = -70;
    /** Selectable list times (device drop after last-heard), seconds. */
    private static final int[] DROP_TIMES = {30, 60, 120, 300};
    private static final String[] DROP_LABELS = {"30s", "1m", "2m", "5m"};
    /** Scan duty modes: index into ScanSettings modes. */
    private static final int[] SCAN_MODES = {
            ScanSettings.SCAN_MODE_LOW_POWER, ScanSettings.SCAN_MODE_BALANCED,
            ScanSettings.SCAN_MODE_LOW_LATENCY};
    private static final String[] SCAN_LABELS = {"LP", "BAL", "LOWLAT"};
    /** BLE Appearance assigned numbers (Bluetooth SIG) → class tag for unnamed
     *  devices — the advert's appearance field identifies gear with no name. */
    private static final android.util.SparseArray<String> APPEARANCE = new android.util.SparseArray<>();
    static {
        APPEARANCE.put(0x0040, "PHONE");
        APPEARANCE.put(0x0080, "PC");
        APPEARANCE.put(0x00C0, "WATCH");
        APPEARANCE.put(0x00C1, "WR");
        APPEARANCE.put(0x00E0, "CLOCK");
        APPEARANCE.put(0x0140, "DISPL");
        APPEARANCE.put(0x0141, "REMOTE");
        APPEARANCE.put(0x01C0, "TAG");
        APPEARANCE.put(0x0200, "KEY");
        APPEARANCE.put(0x03C0, "HID");
        APPEARANCE.put(0x03C1, "KBD");
        APPEARANCE.put(0x03C2, "MOUSE");
        APPEARANCE.put(0x0840, "SPKR");
        APPEARANCE.put(0x0841, "SPKR");
        APPEARANCE.put(0x0842, "SPKR");
        APPEARANCE.put(0x0880, "AUDIO");
        APPEARANCE.put(0x0940, "AUD");
        APPEARANCE.put(0x0941, "EARB");
        APPEARANCE.put(0x0942, "HDST");
        APPEARANCE.put(0x0943, "AUD");
        APPEARANCE.put(0x0944, "AUD");
        APPEARANCE.put(0x0980, "AIRC");
    }
    /** Wear OS quality guideline WO-V14: essential text ≥ 12sp, non-essential ≥ 10sp.
     *  This watch is ~213dp round, so list rows use 12sp and the header 11sp. */
    private static final float TEXT_ROW = 12f;
    private static final float TEXT_SMALL = 11f;
    /** Sparkline history length and character set (matches HTML prototype). */
    private static final int HISTORY_LEN = 12;
    private static final char[] SPARK_BARS = {'▁','▂','▃','▄','▅','▆','▇','█'};
    private static final int SPARK_LO = -100;
    private static final int SPARK_HI = -20;

    // ---- category palette (v0.8.0 color coding) ----
    private static final int COLOR_BG      = 0xFF000000;
    private static final int COLOR_PRI     = 0xFFFF5A3C; // flagged / surveillance
    private static final int COLOR_APPLE   = 0xFF53D6FF; // apple gear
    private static final int COLOR_AUDIO   = 0xFFC79BFF; // headphones / speakers
    private static final int COLOR_TRACK   = 0xFFFF4D6D; // trackers / tags
    private static final int COLOR_TV      = 0xFFFFC94D; // tv / streamers
    private static final int COLOR_WEAR    = 0xFF8CFF7A; // wearables
    private static final int COLOR_DEFAULT = 0xFF5FD98A; // everything else
    private static final int COLOR_DIM     = 0xFF3F8F63; // headers, muted
    private static final int COLOR_TEXT    = 0xFFE8FFF2; // near-white body
    private static final int COLOR_RSSI_HI = 0xFF7CFFB0; // strong signal
    private static final int COLOR_RSSI_LO = 0xFF3F8F63; // weak signal
    private static final int COLOR_WIFI = 0xFF7EB6FF;    // wifi-only devices
    private static final int COLOR_BTN_BG  = 0xFF123526;
    private static final int COLOR_BTN_STROKE = 0xFF1E5A3C;

    private BluetoothAdapter adapter;
    private android.os.Vibrator vibe;
    private boolean scanning = false;
    private boolean wantScanning = false;
    private int tab = TAB_LIST;
    private static final int TAB_LIST = 0, TAB_RADAR = 1, TAB_SETTINGS = 2;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Device> devices = new LinkedHashMap<>();
    private final ArrayDeque<Long> scanStarts = new ArrayDeque<>();
    private RadarView radar;
    private TextView listHeader;
    private LinearLayout rowsContainer;
    private TextView centerTop, centerMid, centerBot;
    private LinearLayout detailPanel, settingsPanel;
    private TextView detailTitle, detailBody;
    private LinearLayout detailTrend;
    private SparkView trendSpark;
    private Button ignoreBtn;
    private Button scanBtn, clearBtn, menuBtn, pillList, pillRadar, pillSetup;
    /** True while the mode pills are popped out over the top arc. */
    private boolean menuOpen = false;
    /** Content-band geometry (set in applyRoundInsets). The band only reserves
     *  room for the popped pills while the menu is open; closed, the list starts
     *  much higher so more rows fit on the round face. */
    private int padTopList, padTopMenu, padSide, padBottom;
    /** Detail drill-down: key of the device shown, null when closed. */
    private String detailKey = null;
    private LinearLayout listTab, centerBox;
    private SensorManager sensors;
    private float heading = Float.NaN, pressure = Float.NaN;
    private Sensor accelerometer, magnetometer, barometer;
    private float[] gravity, magnetic;
    private String stickyStatus;
    private boolean roundScreen;
    /** Bumped whenever LIST data/scan-state/filter changes; re-render only when it differs. */
    private int listDirtySeq = 0;
    private int renderedSeq = -1;
    private boolean lastScanShown = true;

    // ---- user filters / settings (persisted) ----
    private SharedPreferences prefs;
    private int minRssi = -100;
    private boolean hideUnnamed = false;
    private boolean priorityOnly = false;
    private boolean sortByName = false;
    private boolean buzzOn = true;
    /** Index into DROP_TIMES / SCAN_MODES (settings page). */
    private int dropIdx = 2, scanIdx = 0;
    /** WiFi device discovery (settings toggle; needs fine location + location on). */
    private boolean wifiOn = false;
    private android.net.wifi.WifiManager wifi;
    private static final int REQ_WIFI = 42;
    /** Buzz threshold: 1 = any flag, 2 = probable+, 3 = strong only (upstream's
     *  adjustable alert threshold across confidence tiers). */
    private int buzzLevel = 1;
    private static final String[] BUZZ_LEVELS = {"ALL", "PROB", "STRONG"};
    /** Serving-cell tracking (upstream cell-tower change alert — a change while
     *  parked is a classic fake-tower sign). */
    private long lastCellCi = Long.MIN_VALUE;
    private android.telephony.TelephonyManager tm;
    /** Per-device ignore (upstream whitelist): persisted by MAC, survives restarts. */
    private final java.util.Set<String> ignored = new java.util.HashSet<>();

    private final Runnable stopScan = () -> { wantScanning = false; stopBle("10 MIN CAP REACHED"); };
    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (radar != null && tab == TAB_RADAR) radar.invalidate();
            if (scanning) handler.postDelayed(this, 80);
        }
    };

    static class Device {
        String key, name = "Unnamed BLE device", address;
        int rssi;
        long seen, firstSeen;
        int samples;
        String company = "—", uuids = "—", payload = "";
        String radio = "BLE"; // BLE or WIF
        int appearance; // BLE appearance code, 0 when absent
        boolean priority;
        /** Evidence level: 1 = id/uuid/payload only (WEAK), 2 = name keyword (PROB),
         *  3 = both name AND evidence (STRONG). Mirrors upstream's confidence tiers. */
        int tier;
        /** True when the signal is rising fast (upstream's CLOSING status). */
        boolean closing;
        String match = ""; // which keyword triggered the flag, for the detail view
        /** Last up to 12 RSSI samples for the per-row sparkline (matches HTML prototype). */
        final ArrayDeque<Integer> history = new ArrayDeque<>();
    }

    /**
     * Heuristic flag, NOT a signature database: surveillance/police/remote-ID gear
     * advertises name or UUID text matching these terms. Kept separate from upstream
     * (GPL-3.0) RF Sentinel — this starter deliberately ships no signature data.
     */
    private static final String[] PRIORITY_KEYWORDS = {
        "bodycam", "watchcam", "police", "alpr", "camera", "dji", "remote id",
        "tile", "tracker", "sweep", "antenna", "detection", "authority", "fleet"
    };

    private static boolean detectPriority(Device d) {
        return detectMatch(d) != null;
    }

    /** First priority keyword that matched anywhere, or null. */
    private static String detectMatch(Device d) {
        String hay = (d.name + " " + d.company + " " + d.uuids + " " + d.payload)
                .toLowerCase(Locale.US);
        for (String k : PRIORITY_KEYWORDS) if (hay.contains(k)) return k;
        return null;
    }

    /** Evidence-fusion-lite: name keyword = PROBABLE(2), company-id/uuid/payload
     *  keyword = WEAK(1), both = STRONG(3). Nothing matched = 0. */
    private static int detectTier(Device d) {
        String name = d.name.toLowerCase(Locale.US);
        boolean nameHit = false;
        for (String k : PRIORITY_KEYWORDS) if (name.contains(k)) { nameHit = true; break; }
        String ids = (d.company + " " + d.uuids + " " + d.payload).toLowerCase(Locale.US);
        boolean idHit = false;
        for (String k : PRIORITY_KEYWORDS) if (ids.contains(k)) { idHit = true; break; }
        if (nameHit && idHit) return 3;
        if (nameHit) return 2;
        if (idHit) return 1;
        return 0;
    }

    private static String tierLabel(int tier) {
        switch (tier) {
            case 3: return "STRONG";
            case 2: return "PROBABLE";
            case 1: return "WEAK";
            default: return "";
        }
    }

    /** One short double-pulse buzz when a device is first flagged (or escalates a tier). */
    /** Upstream's CLOSING: signal rose ≥5 dB over the last 4 samples. */
    private static boolean isClosing(Device d) {
        if (d.history.size() < 4) return false;
        Integer now = null, then = null;
        int i = 0;
        for (int r : d.history) {
            if (i == d.history.size() - 1) now = r;
            if (i == d.history.size() - 4) then = r;
            i++;
        }
        return now != null && then != null && now - then >= 5;
    }

    private void buzz() {
        if (vibe == null || !buzzOn) return;
        try {
            if (Build.VERSION.SDK_INT >= 31) vibe.vibrate(VibrationEffect.createWaveform(
                    new long[]{0, 40, 90, 60}, new int[]{0, 180, 0, 220}, -1));
            else vibe.vibrate(60);
        } catch (Exception ignored) {}
    }

    // ---- category classification (heuristic, honest: keyword + known vendor IDs) ----

    /** {tag, color} for a device. Priority wins; then name keywords; then known vendor IDs. */
    private static String[] classify(Device d) {
        String n = d.name.toLowerCase(Locale.US);
        String c = d.company;
        if (d.priority) return new String[]{"FLAG", String.valueOf(COLOR_PRI)};
        if ("WIF".equals(d.radio)) return new String[]{"WIF", String.valueOf(COLOR_WIFI)};
        if ("CEL".equals(d.radio)) return new String[]{"CELL", String.valueOf(COLOR_DIM)};
        if (n.contains("iphone") || n.contains("ipad") || n.contains("ipod")
                || n.contains("macbook") || n.contains("airpod") || n.contains("imac")
                || c.contains("0x004C")) return new String[]{"APPL", String.valueOf(COLOR_APPLE)};
        if (n.contains("buds") || n.contains("headphone") || n.contains("earbud")
                || n.contains("speaker") || n.contains("beats") || n.contains("jbl")
                || n.contains("soundcore") || n.contains("wh-") || n.contains("wf-"))
            return new String[]{"AUD", String.valueOf(COLOR_AUDIO)};
        if (n.contains("tile") || n.contains("smarttag") || n.contains("atag") || n.contains("fob"))
            return new String[]{"TRK", String.valueOf(COLOR_TRACK)};
        if (n.contains("roku") || n.contains("fire tv") || n.contains("chromecast")
                || n.contains("shield") || n.contains(" smart tv"))
            return new String[]{"TV", String.valueOf(COLOR_TV)};
        if (n.contains("watch") || n.contains("band") || n.contains("fitbit") || n.contains("garmin"))
            return new String[]{"WR", String.valueOf(COLOR_WEAR)};
        if (n.contains("galaxy") || n.contains("pixel") || n.contains("samsung")
                || n.contains("android") || c.contains("0x0006") || c.contains("0x0075")
                || c.contains("0x00E0")) return new String[]{"PHN", String.valueOf(COLOR_DEFAULT)};
        // Appearance field: identifies unnamed gear (earbuds, watches, tags, PCs…).
        String ap = APPEARANCE.get(d.appearance);
        if (ap != null) {
            int ac;
            switch (ap) {
                case "EARB": case "HDST": case "AUD": case "SPKR": case "AUDIO":
                    ac = COLOR_AUDIO; break;
                case "WATCH": case "WR":
                    ac = COLOR_WEAR; break;
                case "TAG": case "KEY":
                    ac = COLOR_TRACK; break;
                default: ac = COLOR_DEFAULT;
            }
            return new String[]{ap, String.valueOf(ac)};
        }
        return new String[]{"BLE", String.valueOf(COLOR_DEFAULT)};
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static String padRight(String s, int width) {
        StringBuilder sb = new StringBuilder(s);
        while (sb.length() < width) sb.append(' ');
        return sb.toString();
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        roundScreen = getResources().getConfiguration().isScreenRound();
        prefs = getSharedPreferences("rfsentinel", MODE_PRIVATE);
        vibe = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
        minRssi = prefs.getInt("minRssi", -100);
        hideUnnamed = prefs.getBoolean("hideUnnamed", false);
        priorityOnly = prefs.getBoolean("priorityOnly", false);
        sortByName = prefs.getBoolean("sortByName", false);
        ignored.clear();
        ignored.addAll(prefs.getStringSet("ignored", java.util.Collections.emptySet()));
        buzzOn = prefs.getBoolean("buzzOn", true);
        dropIdx = Math.min(prefs.getInt("dropIdx", 2), DROP_TIMES.length - 1);
        scanIdx = Math.min(prefs.getInt("scanIdx", 0), SCAN_MODES.length - 1);
        wifiOn = prefs.getBoolean("wifiOn", false);
        buzzLevel = Math.max(1, Math.min(prefs.getInt("buzzLevel", 1), 3));
        buildUi();
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magnetometer = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        barometer = sensors.getDefaultSensor(Sensor.TYPE_PRESSURE);
        if (hasScanPermission()) { wantScanning = true; } else {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN}, REQ);
        }
        renderList();
    }

    private void savePrefs() {
        prefs.edit().putInt("minRssi", minRssi)
                .putBoolean("hideUnnamed", hideUnnamed)
                .putBoolean("priorityOnly", priorityOnly)
                .putBoolean("sortByName", sortByName)
                .putStringSet("ignored", ignored)
                .putBoolean("buzzOn", buzzOn)
                .putInt("dropIdx", dropIdx)
                .putInt("scanIdx", scanIdx)
                .putBoolean("wifiOn", wifiOn)
                .putInt("buzzLevel", buzzLevel)
                .apply();
    }

    /** The visible device set after the user's filters (list rows, radar blips, counts). */
    private List<Device> filtered() {
        List<Device> out = new ArrayList<>();
        for (Device d : devices.values()) {
            if (ignored.contains(d.address)) continue;
            if (d.rssi < minRssi) continue;
            if (hideUnnamed && "Unnamed BLE device".equals(d.name)) continue;
            if (priorityOnly && !d.priority) continue;
            out.add(d);
        }
        return out;
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(COLOR_BG);

        // Radar (RADAR tab only; full-bleed on round displays, blips tappable).
        radar = new RadarView(this);
        root.addView(radar, new FrameLayout.LayoutParams(-1, -1));

        // LIST tab: fixed header + scrollable, tappable rows.
        listTab = new LinearLayout(this);
        listTab.setOrientation(LinearLayout.VERTICAL);
        listTab.setBackgroundColor(COLOR_BG);
        listHeader = mkText(TEXT_SMALL, COLOR_DIM);
        listHeader.setGravity(Gravity.START);
        listHeader.setPadding(0, 1, 0, 3);
        listTab.addView(listHeader);
        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        scroller.setVerticalScrollBarEnabled(false);
        rowsContainer = new LinearLayout(this);
        rowsContainer.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(rowsContainer, new LinearLayout.LayoutParams(-1, -2));
        listTab.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(listTab, new FrameLayout.LayoutParams(-1, -1));

        // Center readouts (RADAR tab).
        centerBox = new LinearLayout(this);
        centerBox.setOrientation(LinearLayout.VERTICAL);
        centerBox.setGravity(Gravity.CENTER_HORIZONTAL);
        centerTop = mkText(TEXT_SMALL, COLOR_DIM);
        centerMid = mkText(12f, COLOR_DEFAULT);
        centerBot = mkText(TEXT_SMALL, 0xFFB9FFD4);
        centerBox.addView(centerTop); centerBox.addView(centerMid); centerBox.addView(centerBot);
        root.addView(centerBox, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        // DETAIL panel (tapping a list row or radar blip drills into this).
        detailPanel = new LinearLayout(this);
        detailPanel.setOrientation(LinearLayout.VERTICAL);
        detailPanel.setBackgroundColor(COLOR_BG);
        detailTitle = mkText(13f, COLOR_TEXT);
        detailTitle.setGravity(Gravity.START);
        detailTitle.setPadding(0, 2, 0, 2);
        detailBody = mkText(TEXT_ROW, COLOR_TEXT);
        detailBody.setGravity(Gravity.START);
        detailTrend = new LinearLayout(this);
        detailTrend.setOrientation(LinearLayout.HORIZONTAL);
        detailTrend.setGravity(Gravity.CENTER_VERTICAL);
        TextView trendLabel = mkText(TEXT_SMALL, COLOR_DIM);
        trendLabel.setGravity(Gravity.START);
        trendLabel.setText("TREND ");
        trendSpark = new SparkView(null, COLOR_RSSI_HI, 16);
        detailTrend.addView(trendLabel);
        detailTrend.addView(trendSpark, new LinearLayout.LayoutParams(dp(48), dp(14)));
        LinearLayout detailBtns = new LinearLayout(this);
        detailBtns.setOrientation(LinearLayout.HORIZONTAL);
        detailBtns.setGravity(Gravity.CENTER);
        ignoreBtn = mkRimPill("IGNORE", v -> {
            if (detailKey == null) return;
            if (!ignored.remove(detailKey)) ignored.add(detailKey);
            savePrefs();
            listDirtySeq++;
            renderDetail();
            renderList();
        });
        Button backBtn = mkRimPill("◄ BACK", v -> closeDetail());
        detailBtns.addView(ignoreBtn);
        detailBtns.addView(backBtn);
        detailPanel.addView(detailTitle);
        detailPanel.addView(detailBody);
        detailPanel.addView(detailTrend);
        detailPanel.addView(detailBtns);
        detailPanel.setVisibility(View.GONE);
        root.addView(detailPanel, new FrameLayout.LayoutParams(-1, -1));

        // SETTINGS panel (filters, persisted) — scrollable like the list.
        settingsPanel = new LinearLayout(this);
        settingsPanel.setOrientation(LinearLayout.VERTICAL);
        settingsPanel.setBackgroundColor(COLOR_BG);
        ScrollView setScroll = new ScrollView(this);
        setScroll.setFillViewport(true);
        setScroll.setVerticalScrollBarEnabled(false);
        LinearLayout setContent = buildSettingsPanel();
        setScroll.addView(setContent, new LinearLayout.LayoutParams(-1, -2));
        settingsPanel.addView(setScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        settingsPanel.setVisibility(View.GONE);
        root.addView(settingsPanel, new FrameLayout.LayoutParams(-1, -1));

        // Rim controls (v0.8.0): round dots at the bottom; MENU pops LIST/RADAR/SETUP.
        menuBtn  = mkRimDot("≡", 16f, v -> toggleMenu());
        scanBtn  = mkRimDot("SCAN", 11f, v -> toggleScan());
        clearBtn = mkRimDot("CLR", 11f, v -> {
            devices.clear(); detailKey = null; closeDetail();
            listDirtySeq++; radar.invalidate(); renderList(); updateStatus();
        });
        pillList  = mkRimPill("LIST",  v -> setTab(TAB_LIST));
        pillRadar = mkRimPill("RADAR", v -> setTab(TAB_RADAR));
        pillSetup = mkRimPill("SETUP", v -> setTab(TAB_SETTINGS));
        Button[] rim = {menuBtn, scanBtn, clearBtn, pillList, pillRadar, pillSetup};
        for (Button b : rim) { b.setVisibility(View.INVISIBLE); root.addView(b); }
        refreshTabState();

        applyRoundInsets(root);
        setContentView(root);
    }

    private LinearLayout buildSettingsPanel() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackgroundColor(COLOR_BG);
        TextView title = mkText(13f, COLOR_TEXT);
        title.setText("FILTERS & DISPLAY");
        title.setGravity(Gravity.START);
        title.setPadding(0, 2, 0, dp(4));
        p.addView(title);
        p.addView(settingStepper("RSSI ≥", () -> String.valueOf(minRssi) + " dBm",
                () -> { if (minRssi < -40) { minRssi += 5; onFilterChanged(); } },
                () -> { if (minRssi > -100) { minRssi -= 5; onFilterChanged(); } }));
        p.addView(settingToggle("HIDE UNNAMED", () -> hideUnnamed,
                v -> { hideUnnamed = v; onFilterChanged(); }));
        p.addView(settingToggle("PRIORITY ONLY", () -> priorityOnly,
                v -> { priorityOnly = v; onFilterChanged(); }));
        p.addView(settingToggle("SORT BY NAME", () -> sortByName,
                v -> { sortByName = v; onFilterChanged(); }));
        p.addView(settingToggle("BUZZ ON FLAG", () -> buzzOn,
                v -> { buzzOn = v; onFilterChanged(); }));
        p.addView(settingCycle("BUZZ LEVEL", BUZZ_LEVELS, () -> buzzLevel - 1,
                i -> { buzzLevel = i + 1; onFilterChanged(); }));
        p.addView(settingCycle("LIST TIME", DROP_LABELS, () -> dropIdx,
                i -> { dropIdx = i; onFilterChanged(); }));
        p.addView(settingCycle("SCAN MODE", SCAN_LABELS, () -> scanIdx,
                i -> { scanIdx = i; if (scanning) { stopBle(null); startBle(); } onFilterChanged(); }));
        p.addView(settingToggle("WIFI SCAN", () -> wifiOn, v -> {
            if (v) {
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED) {
                    wifiOn = true;
                    if (scanning) startWifi();
                } else {
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_WIFI);
                }
            } else {
                wifiOn = false;
                stopWifi();
            }
            onFilterChanged();
        }));
        TextView note = mkText(10f, COLOR_DIM);
        note.setGravity(Gravity.START);
        note.setPadding(0, dp(6), 0, 0);
        note.setText("Filters apply to the list, the radar and the header counts."
                + "\nLIST TIME drops silent devices; LOWLAT scans hardest, LP saves battery."
                + "\nWIFI SCAN finds access points (needs location permission; Android caps it at ~4 scans/2min)."
                + "\nIgnored devices can be muted from their detail page."
                + "\nSettings are saved.");
        p.addView(note);
        return p;
    }

    /** One settings row: label + live value; the whole row is the button. */
    private LinearLayout settingToggle(String label, java.util.concurrent.Callable<Boolean> get,
                                       java.util.function.Consumer<Boolean> set) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), dp(10), dp(6));
        row.setBackground(toggleBg());
        TextView l = mkText(TEXT_ROW, COLOR_TEXT);
        l.setGravity(Gravity.START);
        l.setText(label);
        TextView v = mkText(TEXT_ROW, COLOR_DEFAULT);
        v.setGravity(Gravity.END);
        Runnable refresh = () -> {
            try { v.setText(get.call() ? "ON" : "OFF"); } catch (Exception ignored) {}
        };
        refresh.run();
        row.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(v, new LinearLayout.LayoutParams(-2, -2));
        row.setOnClickListener(clicked -> {
            try { set.accept(!get.call()); } catch (Exception ignored) {}
            refresh.run();
        });
        row.setTag(refresh);
        return row;
    }

    /** Stepper row: label, − , live value, + all on one dense line. */
    private LinearLayout settingStepper(String label, java.util.concurrent.Callable<String> get,
                                        Runnable minus, Runnable plus) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        TextView l = mkText(TEXT_SMALL, COLOR_TEXT);
        l.setGravity(Gravity.START);
        l.setText(label);
        TextView v = mkText(TEXT_ROW, COLOR_DEFAULT);
        v.setGravity(Gravity.END);
        Runnable refresh = () -> { try { v.setText(get.call()); } catch (Exception ignored) {} };
        refresh.run();
        Button minusB = mkRimPill("−", clicked -> { minus.run(); refresh.run(); });
        Button plusB  = mkRimPill("+", clicked -> { plus.run(); refresh.run(); });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(44), dp(40));
        bp.setMargins(dp(4), 0, 0, 0);
        row.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(minusB, bp);
        row.addView(v, new LinearLayout.LayoutParams(-2, -2));
        row.addView(plusB, bp);
        return row;
    }

    /** Cycle row: label + − / + stepping through an indexed list of options. */
    private LinearLayout settingCycle(String label, String[] options,
                                      java.util.concurrent.Callable<Integer> get,
                                      java.util.function.Consumer<Integer> set) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), dp(10), dp(4));
        row.setBackground(toggleBg());
        TextView l = mkText(TEXT_SMALL, COLOR_TEXT);
        l.setGravity(Gravity.START);
        l.setText(label);
        TextView v = mkText(TEXT_ROW, COLOR_DEFAULT);
        v.setGravity(Gravity.END);
        Runnable refresh = () -> {
            try { v.setText(options[get.call()]); } catch (Exception ignored) {}
        };
        refresh.run();
        Button minusB = mkRimPill("−", clicked -> {
            try { set.accept((get.call() - 1 + options.length) % options.length); } catch (Exception ignored) {}
            refresh.run();
        });
        Button plusB = mkRimPill("+", clicked -> {
            try { set.accept((get.call() + 1) % options.length); } catch (Exception ignored) {}
            refresh.run();
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(44), dp(40));
        bp.setMargins(dp(4), 0, 0, 0);
        row.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(minusB, bp);
        row.addView(v, new LinearLayout.LayoutParams(-2, -2));
        row.addView(plusB, bp);
        return row;
    }

    private GradientDrawable toggleBg() {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(8));
        g.setColor(0xFF06140D);
        g.setStroke(dp(1), COLOR_BTN_STROKE);
        return g;
    }

    /** Filters changed: persist, re-render everything that shows devices. */
    private void onFilterChanged() {
        savePrefs();
        listDirtySeq++;
        renderList();
        radar.invalidate();
        updateStatus();
    }

    private TextView mkText(float sp, int color) {
        TextView t = new TextView(this);
        t.setTextColor(color); t.setTextSize(sp); t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.MONOSPACE);
        t.setPadding(2, 0, 2, 0);
        return t;
    }

    /** Round rim dot: fixed 48dp frame (WO-V2 minimum touch) with a 40dp circle
     *  visual (4dp inset). The Material theme's 88dip minWidth otherwise inflates
     *  the box and the bezel chord-cuts it on the rim. */
    private Button mkRimDot(String label, float sp, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label); b.setTextSize(sp); b.setAllCaps(true); b.setSingleLine(true);
        b.setTypeface(Typeface.MONOSPACE);
        b.setTextColor(0xFF69FFAA);
        b.setPadding(0, 0, 0, 0);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(COLOR_BTN_BG);
        circle.setStroke(dp(1), COLOR_BTN_STROKE);
        b.setBackground(new InsetDrawable(circle, dp(4)));
        b.setOnClickListener(l);
        b.setLayoutParams(new FrameLayout.LayoutParams(dp(48), dp(48)));
        return b;
    }

    /** Rounded pill for the popped-out mode menu: slimmer 48×36dp pill visual in
     *  a 54×42dp touch frame, so the three pills sit farther apart on the arc. */
    private Button mkRimPill(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label); b.setTextSize(10f); b.setAllCaps(true); b.setSingleLine(true);
        b.setTypeface(Typeface.MONOSPACE);
        b.setTextColor(0xFF69FFAA);
        b.setPadding(dp(4), 0, dp(4), 0);
        GradientDrawable pill = new GradientDrawable();
        pill.setShape(GradientDrawable.RECTANGLE);
        pill.setCornerRadius(dp(14));
        pill.setColor(COLOR_BTN_BG);
        pill.setStroke(dp(1), COLOR_BTN_STROKE);
        b.setBackground(new InsetDrawable(pill, dp(3)));
        b.setOnClickListener(l);
        b.setLayoutParams(new FrameLayout.LayoutParams(dp(54), dp(42)));
        return b;
    }

    /** Applies the content-band padding to the three full panels; the top inset
     *  grows to clear the popped pills only while the menu is open. */
    private void applyBand() {
        int pt = menuOpen ? padTopMenu : padTopList;
        if (listTab == null || detailPanel == null || settingsPanel == null) return;
        listTab.setPadding(padSide, pt, padSide, padBottom);
        detailPanel.setPadding(padSide, pt, padSide, padBottom);
        settingsPanel.setPadding(padSide, pt, padSide, padBottom);
        listTab.requestLayout();
    }

    /** Pops the mode pills along the top arc (11:00 / 12:00 / 1:00) or retracts
     *  them. Pills are placed from the measured root, same rim math as the dots. */
    private void toggleMenu() {
        menuOpen = !menuOpen;
        int w = menuBtn.getRootView().getWidth();
        if (menuOpen && w > 0) {
            float c = w / 2f, r = 0.375f * w;
            int gap = dp(4);
            placeOnRim(pillList,  c, c, r, 322, gap);
            placeOnRim(pillRadar, c, c, r,   0, gap);
            placeOnRim(pillSetup, c, c, r,  38, gap);
        }
        int vis = menuOpen ? View.VISIBLE : View.INVISIBLE;
        pillList.setVisibility(vis); pillRadar.setVisibility(vis); pillSetup.setVisibility(vis);
        applyBand(); // push the content band below the pills while open
        listDirtySeq++;
        if (tab == TAB_LIST && detailKey == null) renderList();
    }

    private void setTab(int t) {
        tab = t;
        if (menuOpen) toggleMenu();
        closeDetail();
        listTab.setVisibility(t == TAB_LIST ? View.VISIBLE : View.GONE);
        radar.setVisibility(t == TAB_RADAR ? View.VISIBLE : View.GONE);
        settingsPanel.setVisibility(t == TAB_SETTINGS ? View.VISIBLE : View.GONE);
        // The center readouts sit above the panels in z-order; hiding them off the
        // RADAR tab keeps stale radar text from drawing over the list.
        centerBox.setVisibility(t == TAB_RADAR ? View.VISIBLE : View.GONE);
        refreshTabState();
        if (t == TAB_LIST) renderList(); else updateStatus();
    }

    private void refreshTabState() {
        Button[] btns = {pillList, pillRadar, pillSetup};
        int[] tabs = {TAB_LIST, TAB_RADAR, TAB_SETTINGS};
        for (int i = 0; i < btns.length; i++) {
            boolean on = tabs[i] == tab;
            btns[i].setTextColor(on ? 0xFF69FFAA : 0xFF57A97F);
        }
        menuBtn.setTextColor(menuOpen ? 0xFF69FFAA : 0xFF3F8F63);
    }

    // ---------- detail drill-down ----------

    private void showDetail(String key) {
        Device d = devices.get(key);
        if (d == null) return;
        detailKey = key;
        if (tab != TAB_LIST && tab != TAB_RADAR) setTab(TAB_LIST);
        renderDetail();
        detailPanel.setVisibility(View.VISIBLE);
    }

    private void closeDetail() {
        detailKey = null;
        detailPanel.setVisibility(View.GONE);
        if (tab == TAB_LIST && listDirtySeq != renderedSeq) renderList(); // catch up on missed updates
    }

    private void renderDetail() {
        Device d = devices.get(detailKey);
        if (d == null) { closeDetail(); return; }
        String[] cat = classify(d);
        int color = Integer.parseInt(cat[1]);
        detailTitle.setTextColor(color);
        detailTitle.setText("■ " + d.name + "\n" + cat[0] + (d.radio.equals("WIF") ? " · WIFI" : "")
                + (d.closing ? " · CLOSING ▲" : "")
                + (d.priority ? " · " + tierLabel(d.tier) + " («" + d.match + "»)" : ""));
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder();
        sb.append("RADIO  ").append(d.radio).append('\n');
        sb.append("RSSI   ").append(d.rssi).append(" dBm")
          .append(d.rssi >= STRONG_THRESHOLD ? "  · STRONG" : "").append('\n');
        sb.append("ADDR   ").append(d.address).append('\n');
        sb.append("VENDOR ").append(d.company).append('\n');
        if (d.appearance > 0)
            sb.append("APPEAR ").append(String.format(Locale.US, "0x%04X", d.appearance)).append('\n');
        sb.append("UUID   ").append(truncate(d.uuids, 24)).append('\n');
        if (!d.payload.isEmpty()) sb.append("PAYLD  ").append(truncate(d.payload, 24)).append('\n');
        sb.append("SEEN   ").append((now - d.seen) / 1000).append("s ago · ")
          .append(d.samples).append(" samples\n");
        sb.append("FIRST  ").append((now - d.firstSeen) / 1000).append("s ago\n");
        if (d.priority) sb.append("MATCH  ").append(d.match).append('\n');
        detailBody.setText(sb);
        trendSpark.setDevice(d);
        trendSpark.invalidate();
        boolean isIgnored = ignored.contains(d.address);
        ignoreBtn.setText(isIgnored ? "UNMUTE" : "IGNORE");
        ignoreBtn.setTextColor(isIgnored ? 0xFFFFC94D : 0xFF69FFAA);
    }

    /**
     * Rebuilds the LIST: compact header + one tappable row per filtered device,
     * priority-flagged first, then by the chosen sort. Each row is a single line:
     * class flag + tag + name + RSSI + sparkline, color-coded by device class.
     */
    private void renderList() {
        if (rowsContainer == null || tab != TAB_LIST || detailKey != null) return;
        renderedSeq = listDirtySeq;
        lastScanShown = scanning;

        List<Device> all = filtered();
        int prio = 0, strong = 0;
        for (Device d : all) {
            if (d.priority) prio++;
            if (d.rssi >= STRONG_THRESHOLD) strong++;
        }
        int total = devices.size();

        int headerChars = 21;
        if (listHeader.getWidth() > 0 && listHeader.getTextSize() > 0) {
            float hcW = listHeader.getTextSize() * 0.60f; // monospace approx
            headerChars = Math.max(12, (int)((listHeader.getWidth() - 4) / hcW));
        }
        String filterBadge = (minRssi > -100 || hideUnnamed || priorityOnly)
                ? "  [" + (minRssi > -100 ? "≥" + minRssi : "") + (hideUnnamed ? " N?" : "")
                + (priorityOnly ? " P" : "") + "]" : "";
        listHeader.setText(
                truncate("PHANTASMA · " + (scanning ? "SCAN" : "STOP") + filterBadge, headerChars)
                + "\n" + truncate("● " + prio + " PRI·" + all.size() + "/" + total + "·" + strong + " STR", headerChars));

        // Row budget from the measured width (≈27 chars): tag(3)+sp+name+rssi(4).
        int maxChars = 27;
        if (listHeader.getWidth() > 0 && listHeader.getTextSize() > 0) {
            float charW = TEXT_ROW * getResources().getDisplayMetrics().density * 0.60f;
            maxChars = Math.max(16, (int)((listHeader.getWidth() - 4) / charW));
        }
        int sparkBudget = Math.min(8, Math.max(4, maxChars - 14));
        int nameBudget = Math.max(5, maxChars - 11);

        if (sortByName) {
            Collections.sort(all, (a, b) -> a.priority != b.priority
                    ? (a.priority ? -1 : 1) : a.name.compareToIgnoreCase(b.name));
        } else {
            Collections.sort(all, (a, b) -> a.priority != b.priority
                    ? (a.priority ? -1 : 1) : Integer.compare(b.rssi, a.rssi));
        }

        rowsContainer.removeAllViews();
        int shown = 0;
        for (Device d : all) {
            if (shown >= MAX_ROWS) break;
            rowsContainer.addView(mkRow(d, nameBudget, sparkBudget));
            shown++;
        }
        if (all.isEmpty()) {
            TextView empty = mkText(TEXT_ROW, COLOR_DIM);
            empty.setGravity(Gravity.START);
            empty.setText(devices.isEmpty()
                    ? "NO ADS · PRESS SCAN"
                    : "NO MATCHES · ADJUST FILTERS");
            rowsContainer.addView(empty);
        } else if (all.size() > shown) {
            TextView more = mkText(TEXT_SMALL, COLOR_DIM);
            more.setGravity(Gravity.START);
            more.setText("··· +" + (all.size() - shown) + " more · scroll for all");
            rowsContainer.addView(more);
        }
    }

    /** One tappable, color-coded list row: tag+name+RSSI text plus a drawn
     *  sparkline (a custom View, not ▁▂▃ glyphs — those render as huge blocks
     *  on some watch fonts). */
    private View mkRow(Device d, int nameBudget, int sparkBudget) {
        String[] cat = classify(d);
        int catColor = Integer.parseInt(cat[1]);
        String name = truncate(d.name, nameBudget);

        SpannableStringBuilder sb = new SpannableStringBuilder();
        int c0 = sb.length();
        sb.append(d.priority ? "■ " : "· ").append(cat[0]).append(' ');
        int c1 = sb.length();
        sb.append(name);
        if (d.closing) sb.append(" ▲");
        int c2 = sb.length();
        int rssiColor = d.rssi >= STRONG_THRESHOLD ? COLOR_RSSI_HI
                : d.rssi >= -85 ? COLOR_DEFAULT : COLOR_RSSI_LO;
        sb.setSpan(new ForegroundColorSpan(catColor), c0, c1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(COLOR_TEXT), c1, c2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(3), 0, dp(3));
        TextView text = new TextView(this);
        text.setText(sb);
        text.setTextSize(TEXT_ROW);
        text.setTypeface(Typeface.MONOSPACE);
        text.setGravity(Gravity.START);
        text.setSingleLine(true); // watch fonts are wider than the estimate — never wrap
        text.setEllipsize(null);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView rssi = mkText(TEXT_ROW, rssiColor);
        rssi.setGravity(Gravity.END);
        rssi.setText(String.format(Locale.US, "%4d", d.rssi));
        row.addView(rssi, new LinearLayout.LayoutParams(-2, -2));
        if (sparkBudget > 0 && !d.history.isEmpty()) {
            row.addView(new SparkView(d, catColor, sparkBudget),
                    new LinearLayout.LayoutParams(sparkBudget * dp(3), dp(12)));
        }
        row.setOnClickListener(v -> showDetail(d.key));
        return row;
    }

    /** Tiny inline bar chart of the device's recent RSSI history. */
    private class SparkView extends View {
        Device d;
        final int color;
        final int bars;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        SparkView(Device d, int color, int bars) { super(MainActivity.this); this.d = d; this.color = color; this.bars = bars; }
        void setDevice(Device dev) { this.d = dev; }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            if (d == null || d.history.isEmpty()) return;
            float w = getWidth(), h = getHeight();
            int n = Math.min(bars, d.history.size());
            float bw = w / HISTORY_LEN;
            int i = HISTORY_LEN - n; // right-align the newest samples
            int skip = d.history.size() - n;
            int idx = 0;
            for (int r : d.history) {
                if (idx++ < skip) continue;
                float t = (r - SPARK_LO) * (h - 2f) / (SPARK_HI - SPARK_LO);
                float bh = Math.max(2f, Math.min(h - 2f, t));
                p.setColor(color);
                c.drawRect((i) * bw, h - bh, (i + 1) * bw - 1, h, p);
                i++;
            }
        }
    }

    /** Build a compact ▁–█ sparkline from the device's recent RSSI history. */
    private static String sparkline(Device d, int maxBars) {
        if (d.history.isEmpty() || maxBars <= 0) return "";
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (int r : d.history) {
            if (count >= maxBars) break;
            float t = (r - SPARK_LO) * 7f / (SPARK_HI - SPARK_LO);
            int idx = Math.round(t);
            if (idx < 0) idx = 0;
            if (idx > 7) idx = 7;
            sb.append(SPARK_BARS[idx]);
            count++;
        }
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        if (max <= 0) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    /**
     * Rim layout (v0.7.0), no androidx. All three permanent controls are round
     * dots at the bottom of the face on the 0.375·w circle: SCAN at 7:30, MENU at
     * 6:00, CLR at 4:30 (clock angles, 0° = 12:00). Circular visuals do not clip
     * at the pole (only squares do — r + visualRadius < faceRadius), so the MENU
     * dot sits on the bottom pole and the entire upper/mid face is free. The mode
     * pills pop out along the top arc (11:00 / 12:00 / 1:00) only while choosing.
     * The content band is fully symmetric: left/right edges ride the bezel chord
     * at the content top, so text centers on the face with maximum row width.
     */
    private void applyRoundInsets(FrameLayout root) {
        root.post(() -> {
            int w = root.getWidth();
            if (w <= 0) return;
            float cx = w / 2f, cy = w / 2f, r = 0.375f * w;
            int gap = dp(4);
            int[] menuBox = placeOnRim(menuBtn,  cx, cy, r, 180, gap);
            int[] scanBox = placeOnRim(scanBtn,  cx, cy, r, 215, gap);
            int[] clearBox = placeOnRim(clearBtn, cx, cy, r, 145, gap);

            // Content band: closed-menu top is low on the bezel chord (more rows
            // visible); with the menu open the top drops below the popped pills
            // (~0.30·w). Bottom clears the dot trio; left/right ride the bezel
            // chord at the closed-menu content top — symmetric, wider rows.
            padTopMenu = Math.round(w * 0.30f);
            padTopList = Math.round(w * 0.15f);
            padBottom = w - Math.min(Math.min(scanBox[1], clearBox[1]), menuBox[1]) + gap;
            int topForChord = padTopList;
            float dy = cy - topForChord;
            float half = (float) Math.sqrt(Math.max(0f, cy * cy - dy * dy));
            padSide = roundScreen
                    ? Math.max(dp(4), (int) (cx - half) + gap)
                    : dp(8);
            applyBand();
            // Radar center readouts stay inside the same band — long lines wrap
            // instead of running under a rim dot or off the chord.
            centerBox.setPadding(padSide, 0, padSide, 0);
            listTab.requestLayout();
            centerBox.requestLayout();
            for (Button b : new Button[]{menuBtn, scanBtn, clearBtn}) {
                b.setVisibility(View.VISIBLE);
            }
            if (tab == TAB_LIST) renderList(); // re-fit rows to the final panel size
        });
    }

    /** Centers a rim control at the given clock angle (0° = 12:00, clockwise) on
     *  the r-circle, and returns its box {x, y, w, h} in root coordinates. */
    private int[] placeOnRim(Button b, float cx, float cy, float r, int angleDeg, int gap) {
        double a = Math.toRadians(angleDeg);
        int bw = Math.max(b.getMeasuredWidth(), dp(48));
        int bh = Math.max(b.getMeasuredHeight(), dp(48));
        int x = Math.round((float) (cx + r * Math.sin(a))) - bw / 2;
        int y = Math.round((float) (cy - r * Math.cos(a))) - bh / 2;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) b.getLayoutParams();
        lp.width = bw; lp.height = bh;
        lp.leftMargin = x; lp.topMargin = y;
        lp.gravity = Gravity.NO_GRAVITY;
        b.setLayoutParams(lp);
        return new int[]{x, y, bw, bh};
    }

    // ---------- permissions ----------

    private boolean hasScanPermission() {
        return Build.VERSION.SDK_INT < 31
                || checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, int0(g));
        if (r == REQ && hasScanPermission()) { wantScanning = true; startBle(); }
        else if (r == REQ_WIFI) {
            if (g != null && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) {
                wifiOn = true; savePrefs();
                if (scanning) startWifi();
                setStatus(null);
            } else { wifiOn = false; savePrefs(); setStatus("LOCATION DENIED · WIFI OFF"); }
            listDirtySeq++; renderList(); updateStatus();
        }
        else setStatus("SCAN PERMISSION DENIED");
    }

    private static int[] int0(int[] g) { return g; }

    // ---------- scanning ----------

    private void toggleScan() {
        if (scanning) { wantScanning = false; stopBle("STOPPED"); }
        else { wantScanning = true; startBle(); }
    }

    /** Always re-resolve the scanner: getBluetoothLeScanner() returns null while BT is off. */
    private BluetoothLeScanner obtainScanner() {
        BluetoothManager bm = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        adapter = bm == null ? null : bm.getAdapter();
        if (adapter == null || !adapter.isEnabled()) return null;
        try { return adapter.getBluetoothLeScanner(); } catch (Exception e) { return null; }
    }

    private void startBle() {
        if (scanning) return;
        if (!hasScanPermission()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN}, REQ);
            return;
        }
        // Throttle guard: Android suppresses results from a 6th unfiltered scan within 30s.
        long now = System.currentTimeMillis();
        while (!scanStarts.isEmpty() && now - scanStarts.peekFirst() > THROTTLE_WINDOW_MS) scanStarts.pollFirst();
        if (scanStarts.size() >= THROTTLE_STARTS) {
            setStatus("SCAN THROTTLED · WAIT " + ((THROTTLE_WINDOW_MS - (now - scanStarts.peekFirst())) / 1000 + 1) + "s");
            updateStatus();
            return;
        }
        BluetoothLeScanner scanner = obtainScanner();
        if (scanner == null) {
            setStatus(adapter == null ? "NO BLUETOOTH HARDWARE" : "BLUETOOTH OFF · ENABLE IT");
            updateStatus();
            return;
        }
        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(SCAN_MODES[scanIdx])
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .setReportDelay(0L)
                .build();
        try {
            scanner.startScan(null, settings, callback);
            scanStarts.addLast(now);
            scanning = true;
            handler.removeCallbacks(stopScan);
            handler.postDelayed(stopScan, SCAN_CAP_MS);
            handler.removeCallbacks(frame);
            handler.post(frame);
            setStatus(null);
        } catch (SecurityException e) {
            setStatus("SCAN PERMISSION DENIED");
        } catch (IllegalStateException e) {
            setStatus("ALREADY SCANNING");
        }
        if (scanning) startWifi();
        updateStatus();
    }

    private void stopBle(String why) {
        scanning = false;
        stopWifi();
        handler.removeCallbacks(stopScan);
        handler.removeCallbacks(frame);
        BluetoothLeScanner scanner = obtainScanner();
        if (scanner != null && hasScanPermission()) {
            try { scanner.stopScan(callback); } catch (Exception ignored) {}
        }
        purgeStale();
        if (why != null) setStatus(why);
        updateStatus();
    }

    private final ScanCallback callback = new ScanCallback() {
        @Override public void onScanResult(int callbackType, ScanResult result) { accept(result); }
        @Override public void onBatchScanResults(List<ScanResult> results) { for (ScanResult r : results) accept(r); }
        @Override public void onScanFailed(int errorCode) {
            scanning = false; wantScanning = false;
            switch (errorCode) {
                case 1:  setStatus("SCAN FAIL: ALREADY STARTED"); break;
                case 2:  setStatus("SCAN FAIL: REGISTRATION"); break;
                case 3:  setStatus("SCAN FAIL: INTERNAL ERROR"); break;
                case 4:  setStatus("SCAN FAIL: FEATURE UNSUPPORTED"); break;
                case 5:  setStatus("SCAN FAIL: OUT OF HW RESOURCES"); break;
                case 6:  setStatus("SCAN FAIL: TOO FREQUENT · WAIT 30s"); break;
                default: setStatus("SCAN FAIL: " + errorCode);
            }
            updateStatus();
        }
    };

    private void accept(ScanResult r) {
        if (r == null || r.getDevice() == null) return;
        String address;
        try { address = r.getDevice().getAddress(); } catch (SecurityException e) { address = "hidden"; }
        Device d = devices.get(address);
        if (d == null) {
            d = new Device();
            d.key = address; d.address = address;
            d.firstSeen = System.currentTimeMillis();
            devices.put(address, d);
            if (devices.size() > MAX_DEVICES) evictOldest();
        }
        d.rssi = r.getRssi();
        d.seen = System.currentTimeMillis();
        d.samples++;
        // Keep last HISTORY_LEN samples for the sparkline (same window as HTML prototype).
        d.history.addLast(d.rssi);
        while (d.history.size() > HISTORY_LEN) d.history.removeFirst();
        try {
            String n = r.getScanRecord() == null ? null : r.getScanRecord().getDeviceName();
            if (n != null && !n.isEmpty()) d.name = sanitizeText(n);
        } catch (Exception ignored) {}
        try {
            if (r.getScanRecord() != null) {
                SparseArray<byte[]> data = r.getScanRecord().getManufacturerSpecificData();
                if (data != null && data.size() > 0) {
                    int cid = data.keyAt(0);
                    String vn = VendorIds.name(cid);
                    d.company = String.format(Locale.US, "0x%04X", cid) + (vn != null ? " " + vn : "");
                }
                // getAppearance() exists on many builds but is @hide in parts of
                // the SDK — resolve it reflectively and ignore if absent.
                try {
                    java.lang.reflect.Method m = r.getScanRecord().getClass().getMethod("getAppearance");
                    Object ap = m.invoke(r.getScanRecord());
                    if (ap instanceof Integer && (Integer) ap > 0) d.appearance = (Integer) ap;
                } catch (Throwable ignoredT) {}
                List<android.os.ParcelUuid> service = r.getScanRecord().getServiceUuids();
                if (service != null && !service.isEmpty())
                    d.uuids = service.get(0).toString() + (service.size() > 1 ? " +" + (service.size() - 1) : "");
            }
        } catch (Exception ignored) {}
        // Raw payload scan (upstream keys on payload tags like BWCDEVICE inside the
        // advert bytes): printable ASCII over the whole record, API 33+ only.
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                byte[] raw = r.getScanRecord().getBytes();
                if (raw != null) {
                    StringBuilder pb = new StringBuilder();
                    for (byte b : raw) {
                        char ch = (char) (b & 0xFF);
                        if (ch >= 32 && ch < 127) pb.append(ch);
                        else if (pb.length() > 0 && pb.charAt(pb.length() - 1) != ' ') pb.append(' ');
                    }
                    if (pb.length() > 0) d.payload = pb.toString().trim();
                }
            } catch (Throwable ignoredT) {}
        }
        int oldTier = d.tier;
        d.tier = detectTier(d);
        // ASTM F3411 Remote ID: drones broadcast under service UUID 0xFFFA. Its
        // presence alone is strong drone evidence (upstream decodes position).
        try {
            if (r.getScanRecord() != null) {
                boolean rid = false;
                List<android.os.ParcelUuid> su = r.getScanRecord().getServiceUuids();
                if (su != null) for (android.os.ParcelUuid u : su)
                    if (u.toString().endsWith("-fffa")) { rid = true; break; }
                if (!rid) {
                    Map<android.os.ParcelUuid, byte[]> sd = r.getScanRecord().getServiceData();
                    if (sd != null) for (android.os.ParcelUuid u : sd.keySet())
                        if (u.toString().endsWith("-fffa")) { rid = true; break; }
                }
                if (rid) { d.payload = "REMOTE ID"; d.tier = Math.max(d.tier, 2); }
            }
        } catch (Throwable ignoredT) {}
        d.closing = isClosing(d);
        d.priority = d.tier > 0;
        d.match = d.priority ? detectMatch(d) : "";
        if (d.priority && d.tier > oldTier && d.tier >= buzzLevel) buzz();
        purgeStale();
        listDirtySeq++;
        if (radar != null) radar.invalidate();
        scheduleRender();
        updateStatus();
    }

    // ---------- wifi scanning ----------

    private final Runnable wifiPoll = new Runnable() {
        @Override public void run() {
            if (!scanning) return;
            if (wifiOn) {
            try {
                if (wifi == null) wifi = (android.net.wifi.WifiManager)
                        getApplicationContext().getSystemService(WIFI_SERVICE);
                if (wifi != null && wifi.isWifiEnabled()) {
                    wifi.startScan(); // system-throttled to ~4/2min; results below
                    java.util.List<android.net.wifi.ScanResult> res = wifi.getScanResults();
                    android.util.Log.d("RFS", "wifi poll: " + (res == null ? -1 : res.size()) + " results");
                    if (res != null) for (android.net.wifi.ScanResult r : res) acceptWifi(r);
                } else {
                    android.util.Log.d("RFS", "wifi poll: disabled, mgr=" + wifi);
                }
            } catch (Exception e) {
                android.util.Log.d("RFS", "wifi poll error", e);
            }
            }
            pollCells();
            handler.postDelayed(this, 8000);
        }
    };

    /** Serving-cell tracking (upstream: a cell change while parked is a classic
     *  fake-tower sign). Needs the fine location already granted for WiFi. */
    private void pollCells() {
        try {
            if (tm == null) tm = (android.telephony.TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            if (tm == null || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) return;
            List<android.telephony.CellInfo> cells = tm.getAllCellInfo();
            if (cells == null) return;
            for (android.telephony.CellInfo ci : cells) {
                if (!ci.isRegistered()) continue;
                long id;
                int dbm;
                if (ci instanceof android.telephony.CellInfoLte) {
                    android.telephony.CellInfoLte l = (android.telephony.CellInfoLte) ci;
                    id = l.getCellIdentity().getCi();
                    dbm = l.getCellSignalStrength().getDbm();
                } else continue;
                String key = "C:" + id;
                Device d = devices.get(key);
                if (d == null) {
                    d = new Device();
                    d.key = key; d.address = "cell " + id; d.radio = "CEL";
                    d.name = "Tower " + id;
                    d.firstSeen = System.currentTimeMillis();
                    devices.put(key, d);
                    if (devices.size() > MAX_DEVICES) evictOldest();
                }
                d.rssi = dbm;
                d.seen = System.currentTimeMillis();
                d.samples++;
                d.history.addLast(d.rssi);
                while (d.history.size() > HISTORY_LEN) d.history.removeFirst();
                d.company = "SERVING";
                d.priority = false;
                d.tier = 0;
                if (lastCellCi != Long.MIN_VALUE && lastCellCi != id) {
                    buzz(); // upstream: change alert — fake-tower sign when parked
                    setStatus("CELL CHANGE · " + id);
                }
                lastCellCi = id;
                break; // one serving cell is enough
            }
            purgeStale();
            listDirtySeq++;
            scheduleRender();
        } catch (Exception e) {
            android.util.Log.d("RFS", "cell poll error", e);
        }
    }

    private void startWifi() {
        if (!scanning) return;
        handler.removeCallbacks(wifiPoll);
        handler.post(wifiPoll);
    }

    private void stopWifi() { handler.removeCallbacks(wifiPoll); }

    /** Merges a WiFi scan result (an access point / hotspot) into the device map,
     *  keyed by BSSID so APs coexist with BLE devices. */
    private void acceptWifi(android.net.wifi.ScanResult r) {
        if (r == null || r.BSSID == null) return;
        String key = "W:" + r.BSSID;
        Device d = devices.get(key);
        if (d == null) {
            d = new Device();
            d.key = key; d.address = r.BSSID; d.radio = "WIF";
            d.firstSeen = System.currentTimeMillis();
            devices.put(key, d);
            if (devices.size() > MAX_DEVICES) evictOldest();
        }
        d.rssi = r.level;
        d.seen = System.currentTimeMillis();
        d.samples++;
        d.history.addLast(d.rssi);
        while (d.history.size() > HISTORY_LEN) d.history.removeFirst();
        String ssid = r.SSID == null ? "" : sanitizeText(r.SSID.trim());
        d.name = ssid.isEmpty() ? "Hidden network" : ssid;
        d.company = r.capabilities != null && r.capabilities.contains("WPA") ? "SECURED"
                : r.capabilities != null && r.capabilities.contains("WEP") ? "WEP" : "OPEN";
        d.uuids = "—";
        int oldTier = d.tier;
        d.tier = detectTier(d);
        d.priority = d.tier > 0;
        d.match = d.priority ? detectMatch(d) : "";
        if (d.priority && d.tier > oldTier) buzz();
        purgeStale();
        listDirtySeq++;
        if (radar != null) radar.invalidate();
        scheduleRender();
        updateStatus();
    }

    /** Rebuilds rows are expensive (~40 rows); scan callbacks can fire dozens of
     *  times per second. Coalesce re-renders to at most one per 300ms so the UI
     *  thread never stalls (the jam showed up as a black window at app open). */
    private boolean renderQueued = false;
    private final Runnable doRender = () -> {
        renderQueued = false;
        renderList();
        if (detailKey != null && detailPanel.getVisibility() == View.VISIBLE) renderDetail();
    };
    private void scheduleRender() {
        if (renderQueued) return;
        renderQueued = true;
        handler.postDelayed(doRender, 300);
    }

    private void purgeStale() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Device>> it = devices.entrySet().iterator();
        long dropAge = DROP_TIMES[dropIdx] * 1000L;
        while (it.hasNext()) if (now - it.next().getValue().seen > dropAge) it.remove();
    }

    /** Drops the least-recently-seen entry once the table is over MAX_DEVICES. */
    private void evictOldest() {
        String oldestKey = null;
        long oldest = Long.MAX_VALUE;
        for (Map.Entry<String, Device> e : devices.entrySet()) {
            if (e.getValue().seen < oldest) { oldest = e.getValue().seen; oldestKey = e.getKey(); }
        }
        if (oldestKey != null && !oldestKey.equals(detailKey)) devices.remove(oldestKey);
    }

    /**
     * Advertised names and WiFi SSIDs come from whoever is broadcasting, so they are
     * untrusted input: drop C0/C1 controls, newlines and the bidi control block (which
     * can reorder or disguise the rendered row), then cap the length.
     */
    static String sanitizeText(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(Math.min(s.length(), MAX_NAME_CHARS));
        for (int i = 0; i < s.length() && out.length() < MAX_NAME_CHARS; i++) {
            char ch = s.charAt(i);
            if (ch < 0x20 || (ch >= 0x7F && ch <= 0x9F)) continue;   // C0 / C1 controls
            if (ch >= 0x200B && ch <= 0x200F) continue;              // ZWSP..RLM
            if (ch >= 0x202A && ch <= 0x202E) continue;              // LRE..RLO
            if (ch >= 0x2066 && ch <= 0x2069) continue;              // LRI..PDI
            out.append(ch);
        }
        return out.toString().trim();
    }

    // ---------- status ----------

    private void setStatus(String s) { stickyStatus = s; }

    private void updateStatus() {
        boolean radarTab = tab == TAB_RADAR;
        if (radarTab) {
            List<Device> vis = filtered();
            centerTop.setText(scanning ? "● SCANNING" : "○ STOPPED");
            int fresh = 0;
            long now = System.currentTimeMillis();
            for (Device d : vis) if (now - d.seen <= 10000) fresh++;
            centerMid.setText("BLE " + vis.size() + "/" + devices.size() + " LIVE " + fresh
                    + (Float.isNaN(heading) ? "" : "  " + String.format(Locale.US, "%.0f°", heading))
                    + (Float.isNaN(pressure) ? "" : " " + String.format(Locale.US, "%.0fhPa", pressure)));
            centerBot.setText(stickyStatus != null ? stickyStatus
                    : (vis.isEmpty() ? (devices.isEmpty() ? "NO ADVERTISEMENTS · PASSIVE BLE" : "ALL FILTERED OUT · SETUP")
                    : deviceLine(vis)));
        } else if (tab == TAB_LIST) {
            // Re-render only when the data/scan state actually changed (was rebuilding
            // on every sensor tick, ~5×/sec); coalesced like scan-callback renders.
            if (listDirtySeq != renderedSeq || scanning != lastScanShown) scheduleRender();
        }
        scanBtn.setText(scanning ? "STOP" : "SCAN");
    }

    private String deviceLine(List<Device> vis) {
        if (vis.isEmpty()) return "";
        Device strongest = Collections.max(vis, Comparator.comparingInt(x -> x.rssi));
        String flag = strongest.priority ? " [PRIORITY]" : "";
        return truncate(strongest.name, 14) + " " + strongest.rssi + "dBm" + flag + "\n"
                + strongest.company + " " + strongest.address;
    }

    // ---------- sensors ----------

    @Override public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_PRESSURE) pressure = e.values[0];
        if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) gravity = e.values.clone();
        if (e.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) magnetic = e.values.clone();
        if (gravity != null && magnetic != null) {
            float[] R = new float[9], I = new float[9];
            if (SensorManager.getRotationMatrix(R, I, gravity, magnetic)) {
                float[] o = new float[3];
                SensorManager.getOrientation(R, o);
                heading = (float) Math.toDegrees(o[0]);
                if (heading < 0) heading += 360;
            }
        }
        updateStatus();
    }

    @Override public void onAccuracyChanged(Sensor s, int a) {}

    @Override public void onBackPressed() {
        if (detailKey != null) { closeDetail(); return; }     // BACK closes the drill-down first
        if (menuOpen) { toggleMenu(); return; }               // then the pill menu
        if (tab == TAB_SETTINGS) { setTab(TAB_LIST); return; } // then settings returns to the list
        super.onBackPressed();
    }

    @Override protected void onResume() {
        super.onResume();
        if (sensors != null) {
            if (accelerometer != null) sensors.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
            if (magnetometer != null) sensors.registerListener(this, magnetometer, SensorManager.SENSOR_DELAY_UI);
            if (barometer != null) sensors.registerListener(this, barometer, SensorManager.SENSOR_DELAY_NORMAL);
        }
        if (wantScanning && hasScanPermission()) startBle();
    }

    @Override protected void onPause() {
        super.onPause();
        if (scanning) stopBle(null);
        if (sensors != null) sensors.unregisterListener(this);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (scanning) stopBle(null);
    }

    // ---------- radar ----------

    private class RadarView extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float sweep;
        /** Blip centers from the last draw, for tap-to-detail (parallel arrays). */
        final List<float[]> blipXY = new ArrayList<>();
        final List<String> blipKeys = new ArrayList<>();

        RadarView(Context c) {
            super(c);
            setOnTouchListener((v, ev) -> {
                if (ev.getAction() != MotionEvent.ACTION_UP) return true;
                float tx = ev.getX(), ty = ev.getY(), best = dp(24);
                String hit = null;
                for (int i = 0; i < blipXY.size(); i++) {
                    float[] xy = blipXY.get(i);
                    float dist = (float) Math.hypot(xy[0] - tx, xy[1] - ty);
                    if (dist < best) { best = dist; hit = blipKeys.get(i); }
                }
                if (hit != null) showDetail(hit);
                return true;
            });
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2;
            float rad = Math.min(w, h) * 0.5f;
            c.drawColor(COLOR_BG);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1f);
            p.setColor(0xFF1B5A38);
            for (int i = 1; i <= 4; i++) c.drawCircle(cx, cy, rad * i / 4f, p);
            p.setColor(0xFF22774B);
            c.drawLine(cx - rad, cy, cx + rad, cy, p);
            c.drawLine(cx, cy - rad, cx, cy + rad, p);
            if (!Float.isNaN(heading)) {
                p.setColor(0xFF2E8B57);
                double a = Math.toRadians(heading - 90);
                c.drawLine(cx + (float) Math.cos(a) * rad * 0.86f, cy + (float) Math.sin(a) * rad * 0.86f,
                        cx + (float) Math.cos(a) * rad, cy + (float) Math.sin(a) * rad, p);
            }
            if (scanning) {
                sweep += 0.12f;
                p.setColor(0xFF2F9E63);
                p.setStrokeWidth(1.5f);
                c.drawLine(cx, cy, cx + (float) Math.cos(sweep) * rad, cy + (float) Math.sin(sweep) * rad, p);
            }

            long now = System.currentTimeMillis();
            int i = 0;
            blipXY.clear(); blipKeys.clear();
            p.setStyle(Paint.Style.FILL);
            List<Device> vis = filtered();
            for (Device d : vis) {
                long age = now - d.seen;
                float strength = Math.max(0.08f, Math.min(1f, (d.rssi + 100f) / 65f));
                float rr = rad * (1f - strength) * 0.92f;
                double a = i * 2.399963229728653 + (d.key.hashCode() % 31) * 0.08;
                float x = cx + (float) Math.cos(a) * rr, y = cy + (float) Math.sin(a) * rr;
                // Class color, dimmed by staleness so fresh gear pops.
                int catColor = Integer.parseInt(classify(d)[1]);
                int color;
                if (age < 10000) color = catColor;
                else if (age < 45000) color = (catColor & 0x00FFFFFF) | 0x88000000;
                else color = (catColor & 0x00FFFFFF) | 0x44000000;
                p.setColor(color);
                float br = Math.max(5f, rad * 0.035f);
                c.drawCircle(x, y, br, p);
                blipXY.add(new float[]{x, y});
                blipKeys.add(d.key);
                i++;
            }
        }
    }
}
