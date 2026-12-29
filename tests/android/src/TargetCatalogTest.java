package com.tclkey.mapper;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPackageManager;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34}, manifest = Config.NONE)
public class TargetCatalogTest {
    static void launcher(String pkg, String name, String category, boolean exported) {
        Application app = RuntimeEnvironment.getApplication();
        ShadowPackageManager manager = shadowOf(app.getPackageManager());
        ComponentName component = new ComponentName(pkg, pkg + "." + name);
        ActivityInfo info = manager.addActivityIfNotPresent(component);
        info.nonLocalizedLabel = "Label " + name;
        info.exported = exported;
        info.enabled = true;
        manager.addOrUpdateActivity(info);
        IntentFilter filter = new IntentFilter(Intent.ACTION_MAIN);
        filter.addCategory(category);
        manager.addIntentFilterForActivity(component, filter);
    }

    private List<TargetCatalog.TargetOption> apps() {
        return TargetCatalog.loadInstalledApps(RuntimeEnvironment.getApplication()).entries.stream()
                .filter(option -> option.packageName.startsWith("test."))
                .collect(Collectors.toList());
    }

    @Test public void tvEntryIsPreferredAndKeepsItsDeclaredCategory() throws Exception {
        launcher("test.player", "Mobile", Intent.CATEGORY_LAUNCHER, true);
        launcher("test.player", "Tv", Intent.CATEGORY_LEANBACK_LAUNCHER, true);
        List<TargetCatalog.TargetOption> apps = apps();
        assertEquals(1, apps.size());
        Intent parsed = Intent.parseUri(apps.get(0).intentUri, 0);
        assertEquals("test.player.Tv", parsed.getComponent().getClassName());
        assertTrue(parsed.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER));
        assertFalse(parsed.hasCategory(Intent.CATEGORY_LAUNCHER));
    }

    @Test public void independentCategoryFailureKeepsWorkingLaunchersAndIsReported() {
        Application app = RuntimeEnvironment.getApplication();
        launcher("test.tv", "Tv", Intent.CATEGORY_LEANBACK_LAUNCHER, true);
        launcher("test.mobile", "Mobile", Intent.CATEGORY_LAUNCHER, true);
        for (String failed : new String[]{Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER}) {
            TargetCatalog.AppList result = TargetCatalog.loadInstalledApps(app, query -> {
                if (query.hasCategory(failed)) throw new SecurityException("category unavailable");
                return app.getPackageManager().queryIntentActivities(query, 0);
            });
            assertTrue(result.incomplete);
            String expected = failed.equals(Intent.CATEGORY_LAUNCHER) ? "test.tv" : "test.mobile";
            assertTrue(result.entries.stream().anyMatch(option -> expected.equals(option.packageName)));
        }
        TargetCatalog.AppList failure = TargetCatalog.loadInstalledApps(app, query -> { throw new IllegalStateException(); });
        assertTrue(failure.incomplete && failure.entries.isEmpty());
        assertFalse(TargetCatalog.loadInstalledApps(app).incomplete);
    }

    @Test public void unusableTvEntryDoesNotHideWorkingMobileActivity() throws Exception {
        launcher("test.player", "InternalTv", Intent.CATEGORY_LEANBACK_LAUNCHER, false);
        launcher("test.player", "Mobile", Intent.CATEGORY_LAUNCHER, true);
        launcher("test.hidden", "Internal", Intent.CATEGORY_LAUNCHER, false);
        List<TargetCatalog.TargetOption> apps = apps();
        assertEquals(1, apps.size());
        Intent parsed = Intent.parseUri(apps.get(0).intentUri, 0);
        assertEquals("test.player.Mobile", parsed.getComponent().getClassName());
        assertTrue(parsed.hasCategory(Intent.CATEGORY_LAUNCHER));
    }

    @Test public void catalogDoesNotDecodeOffscreenIcons() {
        for (int i = 0; i < 100; i++) launcher("test.p" + i, "App" + i, Intent.CATEGORY_LAUNCHER, true);
        List<TargetCatalog.TargetOption> installed = apps();
        assertEquals(100, installed.size());
        assertEquals(0, installed.stream().filter(option -> option.icon != null).count());
    }

    @Test public void runtimeEnabledTvAliasIsListedAndRecheckedBeforeBinding() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        PackageManager pm = app.getPackageManager();
        ComponentName component = new ComponentName("test.alias", "test.alias.Tv");
        launcher("test.alias", "Tv", Intent.CATEGORY_LEANBACK_LAUNCHER, true);
        ActivityInfo declared = pm.getActivityInfo(component, 0);
        declared.enabled = false;
        shadowOf(pm).addOrUpdateActivity(declared);
        pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP);
        // A runtime-enabled alias can retain the manifest flag on its ActivityInfo.
        ResolveInfo alias = new ResolveInfo();
        alias.activityInfo = declared;
        TargetCatalog.AppList result = TargetCatalog.loadInstalledApps(app,
                intent -> java.util.Collections.singletonList(alias));
        assertEquals(1, result.entries.size());
        TargetCatalog.TargetOption selected = result.entries.get(0);
        assertTrue(TargetCatalog.stillAvailable(pm, selected));
        pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP);
        assertFalse(TargetCatalog.stillAvailable(pm, selected));
        assertTrue(TargetCatalog.loadInstalledApps(app,
                intent -> java.util.Collections.singletonList(alias)).entries.isEmpty());
    }

    @Test public void enabledByDefaultButDisabledAfterSelectionCannotBeBound() {
        Application app = RuntimeEnvironment.getApplication();
        PackageManager pm = app.getPackageManager();
        launcher("test.normal", "Tv", Intent.CATEGORY_LEANBACK_LAUNCHER, true);
        TargetCatalog.TargetOption selected = apps().get(0);
        assertTrue(TargetCatalog.stillAvailable(pm, selected));
        ComponentName component = new ComponentName("test.normal", "test.normal.Tv");
        pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP);
        assertFalse(TargetCatalog.stillAvailable(pm, selected));
    }

    private BindingStore.BoundInfo readTarget(String uri) throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        String binding = new org.json.JSONObject().put("behavior", new org.json.JSONArray()
                .put(new org.json.JSONObject().put("intent", uri))).toString();
        assertTrue(Settings.Global.putString(app.getContentResolver(), KeySlot.GREEN.settingKey, binding));
        return BindingStore.readBound(app, KeySlot.GREEN);
    }

    @Test public void unrelatedActivitiesAndExtrasCannotImpersonatePresets() throws Exception {
        for (String name : new String[]{"AppsActivity", "HW15Player", "TaskManagerActivity", "WIFI_SETTINGS"}) {
            String uri = "#Intent;action=android.intent.action.MAIN;package=test.video;component=test.video/."
                    + name + ";S.label=com.tcl.guard;end";
            BindingStore.BoundInfo bound = readTarget(uri);
            assertEquals("test.video", bound.packageName);
            assertEquals("test.video", bound.detail);
            assertFalse(TargetCatalog.resolveBoundIcon(RuntimeEnvironment.getApplication().getPackageManager(),
                    bound) instanceof PresetBadgeDrawable);
        }
        BindingStore.BoundInfo withQuery = readTarget("https://example.invalid/?package=other&to=HW16"
                + "#Intent;action=android.intent.action.VIEW;component=test.video/.Open;end");
        assertEquals("test.video", withQuery.packageName);
        assertEquals("test.video", withQuery.detail);
    }

    @Test public void allPresetsKeepTheirOwnLabelsAndDistinctDrawableInstances() throws Exception {
        List<TargetCatalog.TargetOption> options = TargetCatalog.buildPresets();
        assertEquals(14, options.size());
        java.util.Set<String> details = new java.util.HashSet<>();
        for (TargetCatalog.TargetOption option : options) {
            BindingStore.BoundInfo bound = readTarget(option.intentUri.replace("launchFlags=0x10200000;", ""));
            assertEquals(option.packageName, bound.packageName);
            assertTrue(option.label, details.add(bound.detail));
            android.content.pm.PackageManager pm = RuntimeEnvironment.getApplication().getPackageManager();
            android.graphics.drawable.Drawable icon = TargetCatalog.resolveBoundIcon(pm, bound);
            assertTrue(option.label, icon instanceof PresetBadgeDrawable);
            assertNotSame(icon, TargetCatalog.resolveBoundIcon(pm, bound));
        }
    }
}
