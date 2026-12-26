package com.tclkey.mapper;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.List;

final class DeviceSettings {
    static final String BACKUP_PREFS = "tcl_key_backup_v1";

    public static boolean hasWriteSecureSettings(Context ctx) {
        return ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Cleans up any leftover test voice keys or accessibility entry from older builds. */
    public static void cleanupLegacyVoiceState(Context ctx) {
        if (!hasWriteSecureSettings(ctx)) return;
        try {
            ContentResolver cr = ctx.getContentResolver();
            if (Settings.Global.getString(cr, "CustomKey_231") != null) {
                Settings.Global.putString(cr, "CustomKey_231", null);
            }
            if (Settings.Global.getString(cr, "CustomKey_0") != null) {
                Settings.Global.putString(cr, "CustomKey_0", null);
            }
            if (Settings.Global.getString(cr, "tclkey_voice_slot") != null) {
                Settings.Global.putString(cr, "tclkey_voice_slot", null);
            }
            removeFromCustomKeyList(cr, "0");
            removeFromCustomKeyList(cr, "231");

            String a11y = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (a11y != null && a11y.contains("com.tclkey.mapper")) {
                List<String> kept = new ArrayList<>();
                for (String part : a11y.split(":")) {
                    String p = part.trim();
                    if (!p.isEmpty() && !p.startsWith("com.tclkey.mapper/")) {
                        kept.add(p);
                    }
                }
                String joined = android.text.TextUtils.join(":", kept);
                Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, joined.isEmpty() ? null : joined);
                if (kept.isEmpty()) {
                    Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static boolean isAutoWirelessAdbOnBoot(Context ctx) {
        return ctx.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE)
                .getBoolean("auto_adb_wifi_on_boot", true);
    }

    public static void setAutoWirelessAdbOnBoot(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("auto_adb_wifi_on_boot", enabled)
                .apply();
    }

    public static boolean isWirelessAdbEnabled(Context ctx) {
        return Settings.Global.getInt(ctx.getContentResolver(), "adb_wifi_enabled", 0) == 1;
    }

    public static boolean setWirelessAdbEnabled(Context ctx, boolean enabled) {
        if (!hasWriteSecureSettings(ctx)) return false;
        try {
            ContentResolver cr = ctx.getContentResolver();
            if (enabled) {
                Settings.Global.putInt(cr, Settings.Global.ADB_ENABLED, 1);
            }
            return Settings.Global.putInt(cr, "adb_wifi_enabled", enabled ? 1 : 0);
        } catch (Exception e) {
            return false;
        }
    }

    private static void removeFromCustomKeyList(ContentResolver cr, String codeStr) {
        try {
            String raw = Settings.Global.getString(cr, "CustomKeyList");
            if (raw == null || !raw.trim().startsWith("[")) return;
            JSONArray oldArr = new JSONArray(raw);
            JSONArray newArr = new JSONArray();
            for (int i = 0; i < oldArr.length(); i++) {
                String v = oldArr.optString(i);
                if (!codeStr.equals(v)) newArr.put(v);
            }
            Settings.Global.putString(cr, "CustomKeyList", newArr.toString());
        } catch (Exception ignored) {
        }
    }
}
