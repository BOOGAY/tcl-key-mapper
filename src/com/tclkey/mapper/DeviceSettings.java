package com.tclkey.mapper;

import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;

final class DeviceSettings {
    static final String BACKUP_PREFS = "tcl_key_backup_v1";
    static final BootPolicy BOOT = new BootPolicy();

    public static boolean hasWriteSecureSettings(Context ctx) {
        return ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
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

    static WirelessSetting.Status wirelessStatus(Context ctx) {
        try {
            return WirelessSetting.status(BindingStore.system(ctx), Settings.Global.ADB_ENABLED);
        } catch (RuntimeException unavailable) {
            return WirelessSetting.Status.UNAVAILABLE;
        }
    }

    static KeyConfiguration.Result setWirelessAdbEnabled(Context ctx, boolean enabled) {
        synchronized (BOOT) {
            BOOT.cancel();
            return changeWirelessSetting(ctx, enabled);
        }
    }

    static boolean restoreWirelessSetting(Context ctx) {
        return bootAllowed(ctx) && changeWirelessSetting(ctx, true) == KeyConfiguration.Result.OK;
    }

    private static KeyConfiguration.Result changeWirelessSetting(Context ctx, boolean enabled) {
        if (!hasWriteSecureSettings(ctx)) return KeyConfiguration.Result.FAILED;
        try {
            return WirelessSetting.change(BindingStore.system(ctx), Settings.Global.ADB_ENABLED, enabled);
        } catch (Exception e) {
            return KeyConfiguration.Result.FAILED;
        }
    }

}
