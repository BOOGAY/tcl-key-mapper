package com.tclkey.mapper;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.List;

final class DeviceSettings {
    static final String BACKUP_PREFS = "tcl_key_backup_v1";

    public static boolean hasWriteSecureSettings(Context ctx) {
        return ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Remove our obsolete component without changing the global accessibility switch. */
    static void cleanupLegacyService(Context ctx) {
        if (!hasWriteSecureSettings(ctx)) return;
        try {
            ContentResolver cr = ctx.getContentResolver();
            String a11y = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (a11y != null && a11y.contains("com.tclkey.mapper/")) {
                List<String> kept = new ArrayList<>();
                for (String part : a11y.split(":", -1)) {
                    if (!part.trim().startsWith("com.tclkey.mapper/")) kept.add(part);
                }
                String joined = android.text.TextUtils.join(":", kept);
                if (!joined.equals(a11y) && a11y.equals(Settings.Secure.getString(cr,
                        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES))) {
                    Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                            joined.isEmpty() ? null : joined);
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

}
