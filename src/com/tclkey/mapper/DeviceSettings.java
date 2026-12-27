package com.tclkey.mapper;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.List;

final class DeviceSettings {
    static final String BACKUP_PREFS = "tcl_key_backup_v1";
    static final BootPolicy BOOT = new BootPolicy();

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

    static Boolean isAutoWirelessAdbOnBoot(Context ctx) {
        try {
            return ctx.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE)
                    .getBoolean("auto_adb_wifi_on_boot", true);
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    static boolean bootAllowed(Context ctx) {
        return Boolean.TRUE.equals(isAutoWirelessAdbOnBoot(ctx)) && hasWriteSecureSettings(ctx);
    }

    static boolean setAutoWirelessAdbOnBoot(Context ctx, boolean enabled) {
        synchronized (BOOT) {
            BOOT.cancel();
            try {
                Boolean current = isAutoWirelessAdbOnBoot(ctx);
                if (current == null || current == enabled) return false;
                return ctx.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE).edit()
                        .putBoolean("auto_adb_wifi_on_boot", enabled).commit();
            } catch (RuntimeException unavailable) {
                return false;
            }
        }
    }

    static Boolean isWirelessAdbEnabled(Context ctx) {
        try {
            return WirelessSetting.state(Settings.Global.getString(ctx.getContentResolver(), WirelessSetting.WIFI));
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    static boolean setWirelessAdbEnabled(Context ctx, boolean enabled) {
        synchronized (BOOT) {
            BOOT.cancel();
            return changeWirelessSetting(ctx, enabled);
        }
    }

    static boolean restoreWirelessSetting(Context ctx) {
        return bootAllowed(ctx) && changeWirelessSetting(ctx, true);
    }

    private static boolean changeWirelessSetting(Context ctx, boolean enabled) {
        if (!hasWriteSecureSettings(ctx)) return false;
        try {
            return WirelessSetting.change(BindingStore.system(ctx), Settings.Global.ADB_ENABLED, enabled)
                    == KeyConfiguration.Result.OK;
        } catch (Exception e) {
            return false;
        }
    }

}
