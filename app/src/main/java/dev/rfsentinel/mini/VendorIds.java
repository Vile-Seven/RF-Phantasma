package dev.rfsentinel.mini;

/**
 * Compact vendor table generated from the Bluetooth SIG "Company Identifiers"
 * assigned-numbers list (https://www.bluetooth.com/specifications/assigned-numbers/
 * via a public CSV mirror, ~1136 entries) filtered to consumer/detection-relevant
 * makers. Resolving company IDs into vendor names is what turns "0x012D" into
 * "SONY" for devices that never broadcast a human-readable name.
 */
final class VendorIds {
    // package-private table; android.util.SparseArray is available on all API levels
    private static final android.util.SparseArray<String> NAMES = new android.util.SparseArray<>();
    static {
put(0x0000, "ERICSSON");
put(0x0001, "NOKIA");
put(0x0002, "INTEL");
put(0x0006, "MICROSOFT");
put(0x0008, "MOTOROLA");
put(0x000D, "TEXAS");
put(0x000F, "BROADCOM");
put(0x001C, "CONEXANT");
put(0x001D, "QUALCOMM");
put(0x0025, "NXP");
put(0x002A, "SYMBOL");
put(0x0030, "ST M");
put(0x0046, "MEDIATEK");
put(0x0048, "MARVELL");
put(0x004C, "APPLE");
put(0x0055, "PLANTRONIC");
put(0x0056, "SONY");
put(0x0057, "HARMAN");
put(0x0059, "NORDIC");
put(0x005D, "REALTEK");
put(0x0065, "HEWLETT-PA");
put(0x0067, "GN NETCOM");
put(0x0069, "A&D E");
put(0x006B, "POLAR");
put(0x0075, "SAMSUNG");
put(0x0082, "SENNHEISER");
put(0x0087, "GARMIN");
put(0x008A, "JAWBONE");
put(0x008C, "GIMBAL");
put(0x009E, "BOSE");
put(0x009F, "SUUNTO");
put(0x00B8, "QUALCOMM");
put(0x00C4, "LG");
put(0x00CC, "BEATS");
put(0x00D1, "POLAR");
put(0x00D2, "DIALOG");
put(0x00D6, "TIMEX");
put(0x00D7, "QUALCOMM");
put(0x00D8, "QUALCOMM");
put(0x00E0, "GOOGLE");
put(0x0100, "TOMTOM BV");
put(0x011A, "QUALCOMM");
put(0x011B, "ARUBA");
put(0x012D, "SONY");
put(0x0131, "CYPRESS");
put(0x013C, "MURATA");
put(0x013F, "B&B M");
put(0x0154, "PEBBLE");
put(0x0157, "ANHUI");
put(0x016B, "QBLINKS");
put(0x0178, "CASIO");
put(0x018E, "FITBIT");
put(0x0190, "INTELLETTO");
put(0x019B, "CUBETECH");
put(0x01D7, "SQUADRONE");
put(0x01F1, "ZEBRA");
put(0x01FC, "WAHOO");
put(0x0218, "HIOTECH");
put(0x021B, "CISCO");
put(0x022F, "HUAMI");
put(0x0244, "IOTERA INC");
put(0x024E, "MICROTRONI");
put(0x0258, "DEVIALET");
put(0x027D, "HUAWEI");
put(0x029F, "AREUS");
put(0x02A6, "ROBERT");
put(0x02BF, "REDBIRD");
put(0x02C5, "LENOVO");
put(0x02DE, "SAMSUNG");
put(0x02E5, "ESPRESSIF");
put(0x0330, "NORTH POLE");
put(0x0353, "ALPHA");
put(0x038F, "XIAOMI");
put(0x03D2, "IOT POT");
put(0x03E3, "QUALCOMM");
put(0x03E6, "IOT I");
put(0x03EE, "CUBE");
put(0x03FF, "WITHINGS");
put(0x041E, "DELL");
put(0x0437, "EBEST IOT");
put(0x0446, "NETGEAR");
put(0x0450, "TEENAGE");
put(0x0451, "TUNSTALL");
    }

    /** Vendor label for a manufacturer company ID, or null if unknown. */
    private static void put(int id, String label) { NAMES.put(id, label); }

    static String name(int companyId) {
        return NAMES.get(companyId);
    }
}
