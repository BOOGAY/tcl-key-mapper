package com.tclkey.mapper;

import java.util.LinkedHashMap;
import java.util.Map;

/** Roll back a partial change without touching independent settings on disable. */
final class WirelessSetting {
    static final String WIFI = "adb_wifi_enabled";

    enum Status { OFF, ON, MASTER_OFF, MASTER_UNKNOWN, UNAVAILABLE }

    static Status status(KeyConfiguration.Settings settings, String master) {
        Boolean wifi = state(settings.get(WIFI));
        if (wifi == null) return Status.UNAVAILABLE;
        if (!wifi) return Status.OFF;
        // Keep the off action available even if only the wireless flag is readable.
        String raw;
        try {
            raw = settings.get(master);
        } catch (RuntimeException unreadable) {
            return Status.MASTER_UNKNOWN;
        }
        if ("1".equals(raw)) return Status.ON;
        return "0".equals(raw) ? Status.MASTER_OFF : Status.MASTER_UNKNOWN;
    }

    static Boolean state(String raw) {
        if (raw == null || "0".equals(raw)) return false;
        if ("1".equals(raw)) return true;
        return null;
    }

    static KeyConfiguration.Result change(KeyConfiguration.Settings settings, String master, boolean enabled) {
        Map<String, String> original = new LinkedHashMap<>();
        Map<String, String> desired = new LinkedHashMap<>();
        String raw = settings.get(WIFI);
        Boolean current = state(raw);
        if (current == null) return KeyConfiguration.Result.FAILED;
        // A retained wireless flag does not mean the master switch is enabled.
        // Do not override an independently disabled master during boot.
        if (current && enabled) return "1".equals(settings.get(master))
                ? KeyConfiguration.Result.OK : KeyConfiguration.Result.FAILED;
        if (!current && !enabled) return KeyConfiguration.Result.OK;
        if (enabled) {
            String before = settings.get(master);
            if (state(before) == null) return KeyConfiguration.Result.FAILED;
            original.put(master, before);
            desired.put(master, "1");
        }
        original.put(WIFI, raw);
        desired.put(WIFI, enabled ? "1" : "0");
        return KeyConfiguration.applyChecked(settings, desired, original);
    }
}
