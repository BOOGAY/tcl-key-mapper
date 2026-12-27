package com.tclkey.mapper;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import org.json.JSONException;

final class BindingStore {
    public static final class BoundInfo {
        public final String label;
        public final String intentUri;
        public final String packageName;
        public final String detail;
        private final String original;

        private BoundInfo(String label, String intentUri, String packageName, String detail, String original) {
            this.label = label;
            this.intentUri = intentUri;
            this.packageName = packageName;
            this.detail = detail;
            this.original = original;
        }
    }

    private static KeyConfiguration.Settings system(Context context) {
        ContentResolver resolver = context.getContentResolver();
        return new KeyConfiguration.Settings() {
            public String get(String key) { return Settings.Global.getString(resolver, key); }
            public boolean put(String key, String value) {
                return Settings.Global.putString(resolver, key, value);
            }
        };
    }

    private static BackupFile backups(Context context) {
        return new BackupFile(context.getFilesDir().toPath(), () -> {
            SharedPreferences v1 = context.getSharedPreferences(DeviceSettings.BACKUP_PREFS, Context.MODE_PRIVATE);
            if (!v1.getBoolean("has_backup", false)) return null;
            return new BackupFile.Snapshot(v1.getLong("backup_time", 0L), key -> v1.getString(key, null));
        });
    }

    static boolean ensureInitialBackup(Context context) {
        if (!DeviceSettings.hasWriteSecureSettings(context)) return false;
        try {
            return backups(context).ensure(system(context));
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static KeyConfiguration.Result cleanupLegacy(Context context) {
        return KeyConfiguration.cleanupLegacy(system(context));
    }

    static BackupFile.Snapshot readBackup(Context context) throws IOException, JSONException {
        return backups(context).read();
    }

    static boolean saveCurrentAsBackup(Context context) {
        if (!DeviceSettings.hasWriteSecureSettings(context)) return false;
        try {
            return backups(context).save(system(context));
        } catch (RuntimeException error) {
            return false;
        }
    }

    static KeyConfiguration.Result restoreBackup(Context context) {
        if (!DeviceSettings.hasWriteSecureSettings(context)) return KeyConfiguration.Result.FAILED;
        try {
            BackupFile.Snapshot saved = readBackup(context);
            return saved == null ? KeyConfiguration.Result.BACKUP_FAILED
                    : KeyConfiguration.restore(system(context), saved);
        } catch (IOException | JSONException | RuntimeException failure) {
            return KeyConfiguration.Result.BACKUP_FAILED;
        }
    }

    public static BoundInfo readBound(Context ctx, KeySlot slot) {
        String raw;
        try {
            raw = Settings.Global.getString(ctx.getContentResolver(), slot.settingKey);
        } catch (RuntimeException unavailable) {
            return new BoundInfo("无法读取", "", "", "请检查授权后重试", null);
        }
        if (raw == null || raw.trim().isEmpty()) {
            return new BoundInfo("未设置", "", "", "点击选择绑定应用或功能", raw);
        }
        try {
            JSONObject obj = new JSONObject(raw);
            String name = obj.optString("keycodename", "未命名");
            String intentUri = "";
            JSONArray arr = obj.optJSONArray("behavior");
            if (arr != null && arr.length() > 0) {
                intentUri = arr.getJSONObject(0).optString("intent", "");
            }
            String pkg = extractPackageFromIntentUri(intentUri);
            String detail = buildDetailText(intentUri, pkg);
            return new BoundInfo(name, intentUri, pkg, detail, raw);
        } catch (Exception e) {
            return new BoundInfo("解析异常", "", "", "原始配置无法识别，改键前请确认备份", raw);
        }
    }

    private static String extractPackageFromIntentUri(String uri) {
        if (uri == null) return "";
        int idx = uri.indexOf("package=");
        if (idx >= 0) {
            int end = uri.indexOf(';', idx + 8);
            if (end > idx + 8) return uri.substring(idx + 8, end);
        }
        idx = uri.indexOf("component=");
        if (idx >= 0) {
            int slash = uri.indexOf('/', idx + 10);
            if (slash > idx + 10) return uri.substring(idx + 10, slash);
        }
        return "";
    }

    private static String buildDetailText(String uri, String pkg) {
        if (uri == null || uri.isEmpty()) return "默认系统行为";
        if (uri.contains("HW15")) return "HDMI 1 信号源直切";
        if (uri.contains("HW16")) return "HDMI 2 信号源直切";
        if (uri.contains("HW17")) return "HDMI 3 信号源直切";
        if (uri.contains("HW18")) return "HDMI 4 信号源直切";
        if (uri.contains("AppsActivity")) return "TCL 灵控我的应用";
        if (uri.contains("CustomTVSourceWidgetActivity")) return "TCL 信号源选择面板";
        if (uri.contains("CleaningSpeedingUp") || uri.contains("com.tcl.guard")) return "TCL 电视卫士一键加速";
        if (uri.contains("AllRecordActivity")) return "TCL 观看历史与收藏";
        if (uri.contains("TaskManagerActivity")) return "TCL 近期后台任务";
        if (uri.contains("com.tcl.ui_mediaCenter")) return "TCL 本地媒体中心";
        if (uri.contains("Catagory=picture")) return "TCL 图像设置浮窗";
        if (uri.contains("WIFI_SETTINGS")) return "TCL 网络与 Wi-Fi 设置";
        if (uri.contains("SOUND_SETTINGS")) return "TCL 声音设置";
        if (uri.contains("android.settings.SETTINGS")) return "TCL 系统设置";
        if (uri.contains("com.tcl.walleve")) return "小T快捷指令";
        return pkg.isEmpty() ? "自定义直启" : pkg;
    }

    static KeyConfiguration.Result writeBound(Context ctx, KeySlot slot, TargetCatalog.TargetOption opt,
                                              BoundInfo displayed) {
        if (!DeviceSettings.hasWriteSecureSettings(ctx)) return KeyConfiguration.Result.FAILED;
        if (!ensureInitialBackup(ctx)) return KeyConfiguration.Result.BACKUP_FAILED;
        try {
            JSONObject behavior = new JSONObject();
            behavior.put("keyaction", 1);
            behavior.put("type", 1);
            behavior.put("isGoogle", false);
            behavior.put("windowmutex", "");
            behavior.put("intent", opt.intentUri);

            JSONArray arr = new JSONArray();
            arr.put(behavior);

            JSONObject root = new JSONObject();
            root.put("keycode", slot.keycode);
            root.put("keycodename", opt.label);
            root.put("behavior", arr);

            return KeyConfiguration.bind(system(ctx), slot, root.toString(), displayed.original);
        } catch (Exception error) {
            return KeyConfiguration.Result.FAILED;
        }
    }
}
