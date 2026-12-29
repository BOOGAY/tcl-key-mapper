package com.tclkey.mapper;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Map;

final class BindingStore {
    public static final class BoundInfo {
        public final String label;
        public final String intentUri;
        public final String packageName;
        public final String detail;
        final TargetCatalog.Preset preset;
        private final KeyConfiguration.SlotReview original;

        private BoundInfo(String label, String intentUri, String packageName, String detail,
                          KeyConfiguration.SlotReview original) {
            this(label, intentUri, packageName, detail, original, null);
        }

        private BoundInfo(String label, String intentUri, String packageName, String detail,
                          KeyConfiguration.SlotReview original, TargetCatalog.Preset preset) {
            this.preset = preset;
            this.label = label;
            this.intentUri = intentUri;
            this.packageName = packageName;
            this.detail = detail;
            this.original = original;
        }

        boolean matches(BoundInfo other) {
            return original != null && other != null && original.matches(other.original);
        }
    }

    static KeyConfiguration.Settings system(Context context) {
        ContentResolver resolver = context.getContentResolver();
        return new KeyConfiguration.Settings() {
            public String get(String key) { return Settings.Global.getString(resolver, key); }
            public boolean put(String key, String value) {
                return Settings.Global.putString(resolver, key, value);
            }
        };
    }

    private static BackupFile backups(Context context) {
        return new BackupFile(context.getFilesDir().toPath(), () ->
                context.getSharedPreferences(DeviceSettings.BACKUP_PREFS, Context.MODE_PRIVATE).getAll());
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

    static final class BackupReview {
        private final BackupFile.Revision revision;
        private final Map<String, String> expected;

        BackupReview(Context context) throws IOException {
            revision = backups(context).inspect();
            expected = KeyConfiguration.snapshot(system(context));
        }

        BackupFile.Snapshot snapshot() throws IOException, JSONException {
            return revision.decode();
        }

        // Preview the very same values checked at commit time, never a newer
        // live reading or the possibly stale labels behind the dialog.
        String preview(BackupFile.Snapshot destination) {
            StringBuilder text = new StringBuilder();
            for (KeySlot slot : KeySlot.ALL) {
                BoundInfo current = readBound(expected::get, slot);
                String before = previewLabel(current);
                text.append('\n').append(slot.title).append("  ").append(before);
                if (destination == null) continue;
                BoundInfo saved = readBound(destination, slot);
                String after = previewLabel(saved);
                text.append(" → ").append(after);
                if (before.equals(after) && !current.matches(saved)) text.append("（配置不同）");
            }
            return text.toString();
        }

        private static String previewLabel(BoundInfo info) {
            String label = info.label.replaceAll("[\\p{Cc}\\p{Zl}\\p{Zp}]", " ").trim();
            if (label.isEmpty()) return "未命名";
            return label.codePointCount(0, label.length()) <= 24
                    ? label : label.substring(0, label.offsetByCodePoints(0, 24)) + "…";
        }

        KeyConfiguration.Result save(Context context) {
            if (!DeviceSettings.hasWriteSecureSettings(context)) return KeyConfiguration.Result.FAILED;
            try {
                return backups(context).saveChecked(system(context), expected, revision);
            } catch (RuntimeException failure) {
                return KeyConfiguration.Result.BACKUP_FAILED;
            }
        }

        KeyConfiguration.Result restore(Context context) {
            if (!DeviceSettings.hasWriteSecureSettings(context)) return KeyConfiguration.Result.FAILED;
            try {
                if (!revision.matches(backups(context).inspect())) return KeyConfiguration.Result.CONFLICT;
                BackupFile.Snapshot saved = snapshot();
                return saved == null ? KeyConfiguration.Result.BACKUP_FAILED
                        : KeyConfiguration.restore(system(context), saved, expected);
            } catch (IOException | JSONException | RuntimeException failure) {
                return KeyConfiguration.Result.BACKUP_FAILED;
            }
        }
    }

    public static BoundInfo readBound(Context ctx, KeySlot slot) {
        return readBound(system(ctx), slot);
    }

    private static BoundInfo readBound(KeyConfiguration.Reader reader, KeySlot slot) {
        KeyConfiguration.SlotReview reviewed;
        try {
            reviewed = new KeyConfiguration.SlotReview(reader, slot);
        } catch (JSONException | RuntimeException unavailable) {
            return new BoundInfo("无法读取", "", "", "请检查授权后重试", null);
        }
        String raw = reviewed.raw;
        if (raw == null || raw.trim().isEmpty()) {
            return new BoundInfo("未设置", "", "", "点击选择绑定应用或功能", reviewed);
        }
        if (!reviewed.enabled) {
            return new BoundInfo("未启用", "", "", "已有配置但不在系统按键列表中", reviewed);
        }
        try {
            JSONObject obj = new JSONObject(raw);
            String name = obj.optString("keycodename", "未命名");
            String intentUri = "";
            JSONArray arr = obj.optJSONArray("behavior");
            if (arr != null && arr.length() > 0) {
                intentUri = arr.getJSONObject(0).optString("intent", "");
            }
            if (intentUri.isEmpty()) return new BoundInfo(name, "", "", "默认系统行为", reviewed);
            Intent target = Intent.parseUri(intentUri, 0);
            String pkg = target.getComponent() != null ? target.getComponent().getPackageName() : target.getPackage();
            if (pkg == null) pkg = "";
            TargetCatalog.Preset preset = TargetCatalog.findPreset(target);
            String detail = preset != null ? preset.detail : "com.tcl.walleve".equals(pkg) ? "小T快捷指令"
                    : pkg.isEmpty() ? "自定义直启" : pkg;
            return new BoundInfo(name, intentUri, pkg, detail, reviewed, preset);
        } catch (Exception e) {
            return new BoundInfo("解析异常", "", "", "原始配置无法识别，改键前请确认备份", reviewed);
        }
    }

    static KeyConfiguration.Result writeBound(Context ctx, KeySlot slot, TargetCatalog.TargetOption opt,
                                              BoundInfo displayed) {
        if (displayed.original == null || !DeviceSettings.hasWriteSecureSettings(ctx)) return KeyConfiguration.Result.FAILED;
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
