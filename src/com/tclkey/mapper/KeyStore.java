package com.tclkey.mapper;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class KeyStore {

    public static final class KeySlot {
        public final String settingKey;
        public final int keycode;
        public final String title;
        public final String badge;
        public final int accentColor;
        public final boolean inCustomKeyList;

        public KeySlot(String settingKey, int keycode, String title, String badge, int accentColor,
                       boolean inCustomKeyList) {
            this.settingKey = settingKey;
            this.keycode = keycode;
            this.title = title;
            this.badge = badge;
            this.accentColor = accentColor;
            this.inCustomKeyList = inCustomKeyList;
        }
    }

    public static final class BoundInfo {
        public final String label;
        public final String intentUri;
        public final String packageName;
        public final String detail;

        public BoundInfo(String label, String intentUri, String packageName, String detail) {
            this.label = label;
            this.intentUri = intentUri;
            this.packageName = packageName;
            this.detail = detail;
        }
    }

    public static final class TargetOption {
        public final String label;
        public final String subtitle;
        public final String intentUri;
        public final String packageName;
        public final Drawable icon;
        public final boolean isPreset;

        public TargetOption(String label, String subtitle, String intentUri, String packageName, Drawable icon, boolean isPreset) {
            this.label = label;
            this.subtitle = subtitle;
            this.intentUri = intentUri;
            this.packageName = packageName;
            this.icon = icon;
            this.isPreset = isPreset;
        }
    }

    public static final KeySlot[] SLOTS = new KeySlot[] {
        new KeySlot("custom_key1", 4149, "红键", "红键", 0xFFFF4D42, false),
        new KeySlot("custom_key2", 4150, "绿键", "绿键", 0xFF39D353, false),
        new KeySlot("custom_key3", 4151, "蓝键", "蓝键", 0xFF4C9BFF, false),
        new KeySlot("CustomKey_4171", 4171, "bilibili 键", "bilibili", 0xFFFB7299, true),
        new KeySlot("CustomKey_4176", 4176, "奇异果TV 键", "奇异果TV", 0xFF2ED573, true),
    };

    private static final String BACKUP_PREFS = "tcl_key_backup_v1";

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

    public static void ensureInitialBackup(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE);
        if (sp.getBoolean("has_backup", false)) return;
        saveCurrentAsBackup(ctx);
    }

    public static boolean hasBackup(Context ctx) {
        return ctx.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE).getBoolean("has_backup", false);
    }

    public static long getBackupTimestamp(Context ctx) {
        return ctx.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE).getLong("backup_time", 0L);
    }

    public static boolean saveCurrentAsBackup(Context ctx) {
        ContentResolver cr = ctx.getContentResolver();
        SharedPreferences sp = ctx.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = sp.edit();
        for (KeySlot slot : SLOTS) {
            String v = Settings.Global.getString(cr, slot.settingKey);
            if (v != null) {
                ed.putString(slot.settingKey, v);
            } else {
                ed.remove(slot.settingKey);
            }
        }
        String list = sanitizeCustomKeyList(Settings.Global.getString(cr, "CustomKeyList"));
        if (list != null) {
            ed.putString("CustomKeyList", list);
        }
        ed.putBoolean("has_backup", true);
        ed.putLong("backup_time", System.currentTimeMillis());
        ed.apply();
        return true;
    }

    public static boolean restoreBackup(Context ctx) {
        if (!hasWriteSecureSettings(ctx)) return false;
        SharedPreferences sp = ctx.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean("has_backup", false)) return false;
        ContentResolver cr = ctx.getContentResolver();
        for (KeySlot slot : SLOTS) {
            String v = sp.getString(slot.settingKey, null);
            if (v != null) {
                Settings.Global.putString(cr, slot.settingKey, v);
            }
        }
        String list = sanitizeCustomKeyList(sp.getString("CustomKeyList", null));
        if (list != null) {
            Settings.Global.putString(cr, "CustomKeyList", list);
        }
        return true;
    }

    private static String sanitizeCustomKeyList(String raw) {
        if (raw == null || !raw.trim().startsWith("[")) return raw;
        try {
            JSONArray oldArr = new JSONArray(raw);
            JSONArray newArr = new JSONArray();
            for (int i = 0; i < oldArr.length(); i++) {
                String v = oldArr.optString(i);
                if (!"0".equals(v) && !"231".equals(v)) {
                    newArr.put(v);
                }
            }
            return newArr.toString();
        } catch (Exception e) {
            return raw;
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

    public static BoundInfo readBound(Context ctx, KeySlot slot) {
        String raw = Settings.Global.getString(ctx.getContentResolver(), slot.settingKey);
        if (raw == null || raw.trim().isEmpty()) {
            return new BoundInfo("未设置", "", "", "点击选择绑定应用或功能");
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
            return new BoundInfo(name, intentUri, pkg, detail);
        } catch (Exception e) {
            return new BoundInfo("解析异常", "", "", raw.substring(0, Math.min(40, raw.length())));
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

    public static boolean writeBound(Context ctx, KeySlot slot, TargetOption opt) {
        if (!hasWriteSecureSettings(ctx)) return false;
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

            ContentResolver cr = ctx.getContentResolver();
            boolean ok = Settings.Global.putString(cr, slot.settingKey, root.toString());
            if (ok && slot.inCustomKeyList) {
                ensureInCustomKeyList(cr, String.valueOf(slot.keycode));
            }
            return ok;
        } catch (Exception e) {
            return false;
        }
    }

    private static void ensureInCustomKeyList(ContentResolver cr, String codeStr) {
        try {
            String raw = Settings.Global.getString(cr, "CustomKeyList");
            JSONArray arr = (raw != null && raw.trim().startsWith("[")) ? new JSONArray(raw) : new JSONArray();
            boolean exists = false;
            for (int i = 0; i < arr.length(); i++) {
                if (codeStr.equals(arr.optString(i))) {
                    exists = true;
                    break;
                }
            }
            if (!exists) arr.put(codeStr);
            Settings.Global.putString(cr, "CustomKeyList", arr.toString());
        } catch (Exception ignored) {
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

    /** Returns a clean custom icon for built-in presets, or real app icon for installed apps. */
    public static Drawable resolveBoundIcon(PackageManager pm, BoundInfo info) {
        if (info == null) return null;
        String uri = info.intentUri != null ? info.intentUri : "";
        if (uri.contains("AppsActivity")) return new PresetBadgeDrawable("APPS");
        if (uri.contains("CustomTVSourceWidgetActivity")) return new PresetBadgeDrawable("SRC");
        if (uri.contains("CleaningSpeedingUp") || uri.contains("com.tcl.guard")) return new PresetBadgeDrawable("BOOST");
        if (uri.contains("AllRecordActivity")) return new PresetBadgeDrawable("HIST");
        if (uri.contains("TaskManagerActivity")) return new PresetBadgeDrawable("TASK");
        if (uri.contains("HW15")) return new PresetBadgeDrawable("H1");
        if (uri.contains("HW16")) return new PresetBadgeDrawable("H2");
        if (uri.contains("HW17")) return new PresetBadgeDrawable("H3");
        if (uri.contains("HW18")) return new PresetBadgeDrawable("H4");
        if (uri.contains("com.tcl.ui_mediaCenter")) return new PresetBadgeDrawable("MEDIA");
        if (uri.contains("Catagory=picture")) return new PresetBadgeDrawable("PIC");
        if (uri.contains("WIFI_SETTINGS")) return new PresetBadgeDrawable("WIFI");
        if (uri.contains("SOUND_SETTINGS")) return new PresetBadgeDrawable("SOUND");
        if (uri.contains("android.settings.SETTINGS")) return new PresetBadgeDrawable("GEAR");
        return loadPkgIcon(pm, info.packageName);
    }

    public static List<TargetOption> buildPresets(Context ctx) {
        List<TargetOption> list = new ArrayList<>();
        list.add(new TargetOption(
                "我的应用",
                "TCL 灵控应用列表（直启）",
                "#Intent;action=android.intent.action.MAIN;launchFlags=0x10200000;package=com.tcl.cyberui;component=com.tcl.cyberui/com.tcl.mlauncher.apps.AppsActivity;end",
                "com.tcl.cyberui",
                new PresetBadgeDrawable("APPS"),
                true
        ));
        list.add(new TargetOption(
                "信号源",
                "打开信号源选择列表",
                "#Intent;action=com.tcl.cyberui.custom_source;launchFlags=0x10200000;package=com.tcl.cyberui;component=com.tcl.cyberui/com.tcl.mllauncher.mlscene.tvSource.base.CustomTVSourceWidgetActivity;end",
                "com.tcl.cyberui",
                new PresetBadgeDrawable("SRC"),
                true
        ));
        list.add(new TargetOption(
                "一键加速",
                "TCL 电视卫士内存清理加速",
                "#Intent;action=com.tcl.guard.intent.action.CleaningSpeedingUp;launchFlags=0x10200000;package=com.tcl.guard;component=com.tcl.guard/.mainmenu.main.activity.MainMenuActivity;end",
                "com.tcl.guard",
                new PresetBadgeDrawable("BOOST"),
                true
        ));
        list.add(new TargetOption(
                "历史收藏",
                "打开最近观看历史与收藏",
                "#Intent;action=com.tcl.cyberui.second.RECENTS;launchFlags=0x10200000;package=com.tcl.cyberui;component=com.tcl.cyberui/.recents.ui.all.AllRecordActivity;end",
                "com.tcl.cyberui",
                new PresetBadgeDrawable("HIST"),
                true
        ));
        list.add(new TargetOption(
                "近期任务",
                "打开后台任务管理器",
                "#Intent;action=com.tcl.cyberui.taskmanager.mainpage;launchFlags=0x10200000;package=com.tcl.cyberui;component=com.tcl.cyberui/.taskmanager.view.TaskManagerActivity;end",
                "com.tcl.cyberui",
                new PresetBadgeDrawable("TASK"),
                true
        ));
        list.add(new TargetOption(
                "HDMI1(ARC/eARC)",
                "直切 HDMI 1 信号源",
                "content://android.media.tv/passthrough/com.tcl.tvinput%2F.TvPassThroughService%2FHW15#Intent;action=android.intent.action.VIEW;launchFlags=0x10200000;package=com.tcl.tv;component=com.tcl.tv/com.tcl.player.TVActivity;end",
                "com.tcl.tv",
                new PresetBadgeDrawable("H1"),
                true
        ));
        list.add(new TargetOption(
                "HDMI2",
                "直切 HDMI 2 信号源",
                "content://android.media.tv/passthrough/com.tcl.tvinput%2F.TvPassThroughService%2FHW16#Intent;action=android.intent.action.VIEW;launchFlags=0x10200000;package=com.tcl.tv;component=com.tcl.tv/com.tcl.player.TVActivity;end",
                "com.tcl.tv",
                new PresetBadgeDrawable("H2"),
                true
        ));
        list.add(new TargetOption(
                "HDMI3",
                "直切 HDMI 3 信号源",
                "content://android.media.tv/passthrough/com.tcl.tvinput%2F.TvPassThroughService%2FHW17#Intent;action=android.intent.action.VIEW;launchFlags=0x10200000;package=com.tcl.tv;component=com.tcl.tv/com.tcl.player.TVActivity;end",
                "com.tcl.tv",
                new PresetBadgeDrawable("H3"),
                true
        ));
        list.add(new TargetOption(
                "HDMI4",
                "直切 HDMI 4 信号源",
                "content://android.media.tv/passthrough/com.tcl.tvinput%2F.TvPassThroughService%2FHW18#Intent;action=android.intent.action.VIEW;launchFlags=0x10200000;package=com.tcl.tv;component=com.tcl.tv/com.tcl.player.TVActivity;end",
                "com.tcl.tv",
                new PresetBadgeDrawable("H4"),
                true
        ));
        list.add(new TargetOption(
                "媒体中心",
                "TCL 本地文件与局域网播放器",
                "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;launchFlags=0x10200000;package=com.tcl.ui_mediaCenter;component=com.tcl.ui_mediaCenter/.main.MainActivity;end",
                "com.tcl.ui_mediaCenter",
                new PresetBadgeDrawable("MEDIA"),
                true
        ));
        list.add(new TargetOption(
                "图像设置",
                "打开 TCL 图像与亮度模式浮窗",
                "settings://com.tcl.settings?Type=Settings&Catagory=picture#Intent;action=android.intent.action.VIEW;launchFlags=0x10200000;package=com.tcl.settings;component=com.tcl.settings/.ui.SchemeActivity;end",
                "com.tcl.settings",
                new PresetBadgeDrawable("PIC"),
                true
        ));
        list.add(new TargetOption(
                "系统设置",
                "打开 TCL 系统设置",
                "#Intent;action=android.settings.SETTINGS;launchFlags=0x10200000;package=com.tcl.settings;component=com.tcl.settings/.ui.MainActivity;end",
                "com.tcl.settings",
                new PresetBadgeDrawable("GEAR"),
                true
        ));
        list.add(new TargetOption(
                "网络设置",
                "打开 Wi-Fi 与有线网络设置",
                "#Intent;action=android.settings.WIFI_SETTINGS;launchFlags=0x10200000;package=com.tcl.settings;component=com.tcl.settings/.ui.MainActivity;end",
                "com.tcl.settings",
                new PresetBadgeDrawable("WIFI"),
                true
        ));
        list.add(new TargetOption(
                "声音设置",
                "打开音频与输出设置",
                "#Intent;action=android.settings.SOUND_SETTINGS;launchFlags=0x10200000;package=com.tcl.settings;component=com.tcl.settings/.ui.MainActivity;end",
                "com.tcl.settings",
                new PresetBadgeDrawable("SOUND"),
                true
        ));
        return list;
    }

    public static List<TargetOption> loadInstalledApps(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        String selfPkg = ctx.getPackageName();
        Map<String, ResolveInfo> map = new LinkedHashMap<>();

        String[] categories = new String[] {
            Intent.CATEGORY_LEANBACK_LAUNCHER,
            Intent.CATEGORY_LAUNCHER
        };
        for (String cat : categories) {
            Intent query = new Intent(Intent.ACTION_MAIN);
            query.addCategory(cat);
            List<ResolveInfo> res = pm.queryIntentActivities(query, 0);
            for (ResolveInfo ri : res) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (selfPkg.equals(pkg) || "com.tcl.walleve".equals(pkg)) continue;
                if (!map.containsKey(pkg)) {
                    map.put(pkg, ri);
                }
            }
        }

        List<TargetOption> apps = new ArrayList<>();
        for (ResolveInfo ri : map.values()) {
            String pkg = ri.activityInfo.packageName;
            String cls = ri.activityInfo.name;
            String comp = cls.startsWith(pkg) ? (pkg + "/" + cls.substring(pkg.length())) : (pkg + "/" + cls);
            CharSequence cs = ri.loadLabel(pm);
            String label = (cs != null && cs.length() > 0) ? cs.toString() : pkg;
            String uri = "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;launchFlags=0x10200000;package="
                    + pkg + ";component=" + comp + ";end";
            Drawable icon = null;
            try {
                icon = ri.loadIcon(pm);
            } catch (Exception ignored) {
            }
            apps.add(new TargetOption(label, pkg, uri, pkg, icon, false));
        }

        Collections.sort(apps, new Comparator<TargetOption>() {
            @Override
            public int compare(TargetOption a, TargetOption b) {
                boolean aSys = a.packageName.startsWith("com.tcl.") || a.packageName.startsWith("com.android.");
                boolean bSys = b.packageName.startsWith("com.tcl.") || b.packageName.startsWith("com.android.");
                if (aSys != bSys) return aSys ? 1 : -1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return apps;
    }

    public static Drawable loadPkgIcon(PackageManager pm, String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        try {
            return pm.getApplicationIcon(pkg);
        } catch (Exception e) {
            return null;
        }
    }

    public static String launchIntentUri(Context ctx, String uri) {
        if (uri == null || uri.isEmpty()) return "未配置有效目标";
        try {
            Intent intent = Intent.parseUri(uri, 0);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
            return null;
        } catch (SecurityException se) {
            return "系统受保护页面，请直接按遥控器实体键触发";
        } catch (Exception e) {
            return "启动失败：" + e.getClass().getSimpleName();
        }
    }

    /** Clean, cohesive vector badge icons for system presets (replaces ugly internal system icons). */
    public static final class PresetBadgeDrawable extends Drawable {
        private final String kind;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final Path path = new Path();

        public PresetBadgeDrawable(String kind) {
            this.kind = kind;
            fgPaint.setColor(0xFFFFFFFF);
            fgPaint.setTextAlign(Paint.Align.CENTER);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setColor(0xFFFFFFFF);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            if (w <= 0 || h <= 0) return;

            int c1 = 0xFF2563EB, c2 = 0xFF1D4ED8;
            if (kind.startsWith("H") && kind.length() == 2) { c1 = 0xFF0EA5E9; c2 = 0xFF0369A1; }
            else if ("SRC".equals(kind)) { c1 = 0xFF06B6D4; c2 = 0xFF0E7490; }
            else if ("BOOST".equals(kind)) { c1 = 0xFF10B981; c2 = 0xFF047857; }
            else if ("HIST".equals(kind)) { c1 = 0xFF8B5CF6; c2 = 0xFF6D28D9; }
            else if ("TASK".equals(kind)) { c1 = 0xFF3B82F6; c2 = 0xFF1E40AF; }
            else if ("MEDIA".equals(kind)) { c1 = 0xFFF97316; c2 = 0xFFC2410C; }
            else if ("PIC".equals(kind)) { c1 = 0xFFF59E0B; c2 = 0xFFD97706; }
            else if ("GEAR".equals(kind)) { c1 = 0xFF64748B; c2 = 0xFF334155; }
            else if ("WIFI".equals(kind)) { c1 = 0xFF0284C7; c2 = 0xFF0369A1; }
            else if ("SOUND".equals(kind)) { c1 = 0xFFEC4899; c2 = 0xFFBE185D; }

            rf.set(b.left, b.top, b.right, b.bottom);
            bgPaint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, c1, c2, Shader.TileMode.CLAMP));
            c.drawRoundRect(rf, w * 0.24f, h * 0.24f, bgPaint);

            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            strokePaint.setStrokeWidth(Math.max(2f, w * 0.065f));

            if ("APPS".equals(kind)) {
                float s = w * 0.20f;
                float g = w * 0.08f;
                float r = s * 0.28f;
                rf.set(cx - g / 2f - s, cy - g / 2f - s, cx - g / 2f, cy - g / 2f);
                c.drawRoundRect(rf, r, r, fgPaint);
                rf.set(cx + g / 2f, cy - g / 2f - s, cx + g / 2f + s, cy - g / 2f);
                c.drawRoundRect(rf, r, r, fgPaint);
                rf.set(cx - g / 2f - s, cy + g / 2f, cx - g / 2f, cy + g / 2f + s);
                c.drawRoundRect(rf, r, r, fgPaint);
                rf.set(cx + g / 2f, cy + g / 2f, cx + g / 2f + s, cy + g / 2f + s);
                c.drawRoundRect(rf, r, r, fgPaint);
            } else if ("SRC".equals(kind)) {
                float r = w * 0.26f;
                path.reset();
                path.moveTo(cx - r * 0.65f, cy - r * 0.45f);
                path.lineTo(cx - r * 0.65f, cy - r * 0.72f);
                path.lineTo(cx + r * 0.85f, cy - r * 0.72f);
                path.lineTo(cx + r * 0.85f, cy + r * 0.72f);
                path.lineTo(cx - r * 0.65f, cy + r * 0.72f);
                path.lineTo(cx - r * 0.65f, cy + r * 0.45f);
                c.drawPath(path, strokePaint);
                c.drawLine(cx - r * 0.92f, cy, cx + r * 0.28f, cy, strokePaint);
                c.drawLine(cx - r * 0.05f, cy - r * 0.34f, cx + r * 0.28f, cy, strokePaint);
                c.drawLine(cx - r * 0.05f, cy + r * 0.34f, cx + r * 0.28f, cy, strokePaint);
            } else if ("BOOST".equals(kind)) {
                // Crisp lightning bolt
                float r = w * 0.28f;
                path.reset();
                path.moveTo(cx + r * 0.15f, cy - r * 0.95f);
                path.lineTo(cx - r * 0.65f, cy + r * 0.10f);
                path.lineTo(cx - r * 0.05f, cy + r * 0.10f);
                path.lineTo(cx - r * 0.20f, cy + r * 0.95f);
                path.lineTo(cx + r * 0.65f, cy - r * 0.12f);
                path.lineTo(cx + r * 0.05f, cy - r * 0.12f);
                path.close();
                c.drawPath(path, fgPaint);
            } else if ("HIST".equals(kind)) {
                // Crisp clock icon
                float r = w * 0.27f;
                c.drawCircle(cx, cy, r, strokePaint);
                c.drawLine(cx, cy, cx, cy - r * 0.52f, strokePaint);
                c.drawLine(cx, cy, cx + r * 0.42f, cy + r * 0.26f, strokePaint);
            } else if ("TASK".equals(kind)) {
                // Crisp stacked task cards
                float s = w * 0.22f;
                rf.set(cx - s * 1.15f, cy - s * 0.75f, cx + s * 0.55f, cy + s * 0.95f);
                c.drawRoundRect(rf, s * 0.25f, s * 0.25f, strokePaint);
                rf.set(cx - s * 0.45f, cy - s * 1.15f, cx + s * 1.15f, cy + s * 0.45f);
                c.drawRoundRect(rf, s * 0.25f, s * 0.25f, strokePaint);
            } else if ("WIFI".equals(kind)) {
                float r = w * 0.30f;
                rf.set(cx - r, cy - r * 0.5f, cx + r, cy + r * 1.5f);
                c.drawArc(rf, -135f, 90f, false, strokePaint);
                rf.set(cx - r * 0.62f, cy - r * 0.12f, cx + r * 0.62f, cy + r * 1.12f);
                c.drawArc(rf, -135f, 90f, false, strokePaint);
                c.drawCircle(cx, cy + r * 0.52f, w * 0.05f, fgPaint);
            } else if ("SOUND".equals(kind)) {
                float r = w * 0.24f;
                path.reset();
                path.moveTo(cx - r * 0.85f, cy - r * 0.35f);
                path.lineTo(cx - r * 0.35f, cy - r * 0.35f);
                path.lineTo(cx + r * 0.25f, cy - r * 0.82f);
                path.lineTo(cx + r * 0.25f, cy + r * 0.82f);
                path.lineTo(cx - r * 0.35f, cy + r * 0.35f);
                path.lineTo(cx - r * 0.85f, cy + r * 0.35f);
                path.close();
                c.drawPath(path, strokePaint);
                rf.set(cx + r * 0.15f, cy - r * 0.55f, cx + r * 0.95f, cy + r * 0.55f);
                c.drawArc(rf, -50f, 100f, false, strokePaint);
            } else if (kind.startsWith("H")) {
                fgPaint.setFakeBoldText(true);
                fgPaint.setTextSize(w * 0.26f);
                c.drawText("HDMI", cx, cy - h * 0.04f, fgPaint);
                fgPaint.setTextSize(w * 0.34f);
                c.drawText(kind.substring(1), cx, cy + h * 0.30f, fgPaint);
            } else if ("MEDIA".equals(kind)) {
                path.reset();
                float r = w * 0.24f;
                path.moveTo(cx - r * 0.65f, cy - r * 0.85f);
                path.lineTo(cx + r * 0.95f, cy);
                path.lineTo(cx - r * 0.65f, cy + r * 0.85f);
                path.close();
                c.drawPath(path, fgPaint);
            } else if ("GEAR".equals(kind)) {
                RemoteCanvasView.drawSixToothGear(c, cx, cy, w * 0.28f, strokePaint, path);
            } else if ("PIC".equals(kind)) {
                float r = w * 0.27f;
                rf.set(cx - r, cy - r * 0.78f, cx + r, cy + r * 0.78f);
                c.drawRoundRect(rf, w * 0.08f, w * 0.08f, strokePaint);
                c.drawCircle(cx - r * 0.42f, cy - r * 0.28f, w * 0.055f, fgPaint);
                path.reset();
                path.moveTo(cx - r * 0.72f, cy + r * 0.48f);
                path.lineTo(cx - r * 0.16f, cy - r * 0.05f);
                path.lineTo(cx + r * 0.14f, cy + r * 0.24f);
                path.lineTo(cx + r * 0.42f, cy - r * 0.14f);
                path.lineTo(cx + r * 0.75f, cy + r * 0.48f);
                c.drawPath(path, strokePaint);
            }
        }

        @Override public void setAlpha(int alpha) { bgPaint.setAlpha(alpha); fgPaint.setAlpha(alpha); strokePaint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { bgPaint.setColorFilter(cf); fgPaint.setColorFilter(cf); strokePaint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
