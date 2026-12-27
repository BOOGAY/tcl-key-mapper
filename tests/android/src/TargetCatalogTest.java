package com.tclkey.mapper;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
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
        return TargetCatalog.loadInstalledApps(RuntimeEnvironment.getApplication()).stream()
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
}
