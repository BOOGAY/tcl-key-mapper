package com.tclkey.mapper;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class TargetCatalog {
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

    /** Returns a clean custom icon for built-in presets, or real app icon for installed apps. */
    public static Drawable resolveBoundIcon(PackageManager pm, BindingStore.BoundInfo info) {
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

    public static List<TargetOption> buildPresets() {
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
        Map<String, TargetOption> map = new LinkedHashMap<>();

        String[] categories = new String[] {
            Intent.CATEGORY_LEANBACK_LAUNCHER,
            Intent.CATEGORY_LAUNCHER
        };
        for (String cat : categories) {
            if (Thread.currentThread().isInterrupted()) return Collections.emptyList();
            Intent query = new Intent(Intent.ACTION_MAIN);
            query.addCategory(cat);
            List<ResolveInfo> res = pm.queryIntentActivities(query, 0);
            for (ResolveInfo ri : res) {
                if (Thread.currentThread().isInterrupted()) return Collections.emptyList();
                if (ri == null || !usable(ri.activityInfo)) continue;
                String pkg = ri.activityInfo.packageName;
                if (selfPkg.equals(pkg) || "com.tcl.walleve".equals(pkg) || map.containsKey(pkg)) continue;
                String label = pkg;
                try {
                    CharSequence cs = ri.loadLabel(pm);
                    if (cs != null && cs.length() > 0) label = cs.toString();
                } catch (RuntimeException missingResources) {
                    // An update may replace a package between the query and label lookup.
                }
                String comp = new ComponentName(pkg, ri.activityInfo.name).flattenToShortString();
                String uri = "#Intent;action=android.intent.action.MAIN;category=" + cat
                        + ";launchFlags=0x10200000;package=" + pkg + ";component=" + comp + ";end";
                map.put(pkg, new TargetOption(label, pkg, uri, pkg, null, false));
            }
        }

        List<TargetOption> apps = new ArrayList<>(map.values());

        Collections.sort(apps, new Comparator<TargetOption>() {
            @Override
            public int compare(TargetOption a, TargetOption b) {
                boolean aSys = a.packageName.startsWith("com.tcl.") || a.packageName.startsWith("com.android.");
                boolean bSys = b.packageName.startsWith("com.tcl.") || b.packageName.startsWith("com.android.");
                if (aSys != bSys) return aSys ? 1 : -1;
                int order = a.label.compareToIgnoreCase(b.label);
                return order != 0 ? order : a.packageName.compareTo(b.packageName);
            }
        });
        return apps;
    }

    private static boolean usable(ActivityInfo info) {
        return info != null && info.exported && info.enabled
                && info.packageName != null && !info.packageName.isEmpty()
                && info.name != null && !info.name.isEmpty();
    }

    static boolean stillAvailable(PackageManager pm, TargetOption option) {
        if (option.isPreset) return true; // Some built-in shortcuts run only via TCL's remote.
        try {
            ComponentName component = Intent.parseUri(option.intentUri, 0).getComponent();
            return component != null && usable(pm.getActivityInfo(component, 0));
        } catch (Exception missing) {
            return false;
        }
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
}
