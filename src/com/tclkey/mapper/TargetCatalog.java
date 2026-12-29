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
import java.util.function.Function;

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

    // Keep the URI, picker text, bound-row description and artwork together.
    // Drawables are view-specific, so never reuse a preset's icon across rows.
    static final class Preset {
        final String label, subtitle, detail, badge, uri;
        private final Intent target;

        Preset(String label, String subtitle, String detail, String badge, String uri) {
            this.label = label;
            this.subtitle = subtitle;
            this.detail = detail;
            this.badge = badge;
            this.uri = uri;
            try {
                this.target = Intent.parseUri(uri, 0);
            } catch (java.net.URISyntaxException invalid) {
                throw new IllegalArgumentException("Invalid preset " + label, invalid);
            }
        }

        TargetOption option() {
            return new TargetOption(label, subtitle, uri, target.getPackage(), new PresetBadgeDrawable(badge), true);
        }
    }

    private static final Preset[] PRESETS = {
        new Preset("我的应用", "TCL 灵控应用列表（直启）", "TCL 灵控我的应用", "APPS",
                "#Intent;action=android.intent.action.MAIN;launchFlags=0x10200000;package=com.tcl.cyberui;component=com.tcl.cyberui/com.tcl.mlauncher.apps.AppsActivity;end"),
        new Preset("信号源", "打开信号源选择列表", "TCL 信号源选择面板", "SRC",
                "#Intent;action=com.tcl.cyberui.custom_source;launchFlags=0x10200000;package=com.tcl.cyberui;component=com.tcl.cyberui/com.tcl.mllauncher.mlscene.tvSource.base.CustomTVSourceWidgetActivity;end"),
        new Preset("一键加速", "TCL 电视卫士内存清理加速", "TCL 电视卫士一键加速", "BOOST",
                "#Intent;action=com.tcl.guard.intent.action.CleaningSpeedingUp;launchFlags=0x10200000;package=com.tcl.guard;component=com.tcl.guard/.mainmenu.main.activity.MainMenuActivity;end"),
        new Preset("历史收藏", "打开最近观看历史与收藏", "TCL 观看历史与收藏", "HIST",
                "#Intent;action=com.tcl.cyberui.second.RECENTS;launchFlags=0x10200000;package=com.tcl.cyberui;component=com.tcl.cyberui/.recents.ui.all.AllRecordActivity;end"),
        new Preset("近期任务", "打开后台任务管理器", "TCL 近期后台任务", "TASK",
                "#Intent;action=com.tcl.cyberui.taskmanager.mainpage;launchFlags=0x10200000;package=com.tcl.cyberui;component=com.tcl.cyberui/.taskmanager.view.TaskManagerActivity;end"),
        new Preset("HDMI1(ARC/eARC)", "直切 HDMI 1 信号源", "HDMI 1 信号源直切", "H1",
                "content://android.media.tv/passthrough/com.tcl.tvinput%2F.TvPassThroughService%2FHW15#Intent;action=android.intent.action.VIEW;launchFlags=0x10200000;package=com.tcl.tv;component=com.tcl.tv/com.tcl.player.TVActivity;end"),
        new Preset("HDMI2", "直切 HDMI 2 信号源", "HDMI 2 信号源直切", "H2",
                "content://android.media.tv/passthrough/com.tcl.tvinput%2F.TvPassThroughService%2FHW16#Intent;action=android.intent.action.VIEW;launchFlags=0x10200000;package=com.tcl.tv;component=com.tcl.tv/com.tcl.player.TVActivity;end"),
        new Preset("HDMI3", "直切 HDMI 3 信号源", "HDMI 3 信号源直切", "H3",
                "content://android.media.tv/passthrough/com.tcl.tvinput%2F.TvPassThroughService%2FHW17#Intent;action=android.intent.action.VIEW;launchFlags=0x10200000;package=com.tcl.tv;component=com.tcl.tv/com.tcl.player.TVActivity;end"),
        new Preset("HDMI4", "直切 HDMI 4 信号源", "HDMI 4 信号源直切", "H4",
                "content://android.media.tv/passthrough/com.tcl.tvinput%2F.TvPassThroughService%2FHW18#Intent;action=android.intent.action.VIEW;launchFlags=0x10200000;package=com.tcl.tv;component=com.tcl.tv/com.tcl.player.TVActivity;end"),
        new Preset("媒体中心", "TCL 本地文件与局域网播放器", "TCL 本地媒体中心", "MEDIA",
                "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;launchFlags=0x10200000;package=com.tcl.ui_mediaCenter;component=com.tcl.ui_mediaCenter/.main.MainActivity;end"),
        new Preset("图像设置", "打开 TCL 图像与亮度模式浮窗", "TCL 图像设置浮窗", "PIC",
                "settings://com.tcl.settings?Type=Settings&Catagory=picture#Intent;action=android.intent.action.VIEW;launchFlags=0x10200000;package=com.tcl.settings;component=com.tcl.settings/.ui.SchemeActivity;end"),
        new Preset("系统设置", "打开 TCL 系统设置", "TCL 系统设置", "GEAR",
                "#Intent;action=android.settings.SETTINGS;launchFlags=0x10200000;package=com.tcl.settings;component=com.tcl.settings/.ui.MainActivity;end"),
        new Preset("网络设置", "打开 Wi-Fi 与有线网络设置", "TCL 网络与 Wi-Fi 设置", "WIFI",
                "#Intent;action=android.settings.WIFI_SETTINGS;launchFlags=0x10200000;package=com.tcl.settings;component=com.tcl.settings/.ui.MainActivity;end"),
        new Preset("声音设置", "打开音频与输出设置", "TCL 声音设置", "SOUND",
                "#Intent;action=android.settings.SOUND_SETTINGS;launchFlags=0x10200000;package=com.tcl.settings;component=com.tcl.settings/.ui.MainActivity;end")
    };

    static Preset findPreset(Intent target) {
        // Launch flags and extras can vary. The activity, action, data and
        // categories must match, including the input port on HDMI shortcuts.
        for (Preset preset : PRESETS) {
            if (preset.target.filterEquals(target)) return preset;
        }
        return null;
    }

    public static Drawable resolveBoundIcon(PackageManager pm, BindingStore.BoundInfo info) {
        if (info == null) return null;
        return info.preset == null ? loadPkgIcon(pm, info.packageName) : new PresetBadgeDrawable(info.preset.badge);
    }

    public static List<TargetOption> buildPresets() {
        List<TargetOption> options = new ArrayList<>(PRESETS.length);
        for (Preset preset : PRESETS) options.add(preset.option());
        return options;
    }

    static final class AppList {
        final List<TargetOption> entries;
        final boolean incomplete;

        AppList(List<TargetOption> entries, boolean incomplete) {
            this.entries = entries;
            this.incomplete = incomplete;
        }
    }

    static AppList loadInstalledApps(Context ctx) {
        return loadInstalledApps(ctx, intent -> ctx.getPackageManager().queryIntentActivities(intent, 0));
    }

    static AppList loadInstalledApps(Context ctx, Function<Intent, List<ResolveInfo>> resolve) {
        PackageManager pm = ctx.getPackageManager();
        String selfPkg = ctx.getPackageName();
        Map<String, TargetOption> map = new LinkedHashMap<>();
        boolean incomplete = false;

        String[] categories = new String[] {
            Intent.CATEGORY_LEANBACK_LAUNCHER,
            Intent.CATEGORY_LAUNCHER
        };
        for (String cat : categories) {
            if (Thread.currentThread().isInterrupted()) return new AppList(Collections.emptyList(), true);
            Intent query = new Intent(Intent.ACTION_MAIN);
            query.addCategory(cat);
            List<ResolveInfo> res;
            try {
                res = resolve.apply(query);
            } catch (RuntimeException unavailable) {
                // A failed mobile query must not discard the TV launchers, or vice versa.
                incomplete = true;
                continue;
            }
            for (ResolveInfo ri : res) {
                if (Thread.currentThread().isInterrupted()) return new AppList(Collections.emptyList(), true);
                if (ri == null || !usable(pm, ri.activityInfo)) continue;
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
        return new AppList(apps, incomplete);
    }

    private static boolean usable(PackageManager pm, ActivityInfo info) {
        if (info == null || !info.exported || info.packageName == null || info.packageName.isEmpty()
                || info.name == null || info.name.isEmpty()) return false;
        // Queries with flags=0 already exclude disabled entries. A launcher alias
        // enabled at runtime can still carry enabled=false from its manifest.
        if (info.enabled) return true;
        try {
            return pm.getComponentEnabledSetting(new ComponentName(info.packageName, info.name))
                    == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean matchesLauncher(TargetOption option, BindingStore.BoundInfo current) {
        if (option.isPreset || current.preset != null || !option.packageName.equals(current.packageName)) {
            return false;
        }
        if (option.intentUri.equals(current.intentUri)) return true;
        try {
            Intent stored = Intent.parseUri(current.intentUri, 0);
            Intent listed = Intent.parseUri(option.intentUri, 0);
            // Version 2 used LAUNCHER even for an explicit TV component.
            // Only normalize plain launcher shortcuts, never app-specific actions.
            return stored.getComponent() != null && stored.getComponent().equals(listed.getComponent())
                    && (stored.getPackage() == null || option.packageName.equals(stored.getPackage()))
                    && Intent.ACTION_MAIN.equals(stored.getAction())
                    && stored.getData() == null && stored.getType() == null && stored.getSelector() == null
                    && stored.getExtras() == null
                    && stored.getCategories() != null && stored.getCategories().size() == 1
                    && (stored.getCategories().equals(listed.getCategories())
                        || (stored.hasCategory(Intent.CATEGORY_LAUNCHER)
                            && listed.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)));
        } catch (java.net.URISyntaxException malformed) {
            return false;
        }
    }

    static boolean stillAvailable(PackageManager pm, TargetOption option) {
        if (option.isPreset) return true; // Some built-in shortcuts run only via TCL's remote.
        try {
            Intent launcher = Intent.parseUri(option.intentUri, 0);
            ComponentName component = launcher.getComponent();
            if (component == null || !option.packageName.equals(component.getPackageName())) return false;
            // An update may keep the old activity exported but move its launcher
            // filter. An explicit intent would bypass that filter entirely.
            launcher.setComponent(null).setPackage(option.packageName);
            for (ResolveInfo match : pm.queryIntentActivities(launcher, 0)) {
                if (match == null || !usable(pm, match.activityInfo)) continue;
                ActivityInfo info = match.activityInfo;
                if (component.getPackageName().equals(info.packageName)
                        && component.getClassName().equals(info.name)) return true;
            }
            return false;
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
