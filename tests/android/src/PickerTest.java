package com.tclkey.mapper;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.TextView;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowToast;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34}, manifest = Config.NONE, qualifiers = "w960dp-h540dp-land")
public class PickerTest {
    private static View find(View root, String label) {
        if (label == null && root instanceof ListView) return root;
        if (root instanceof TextView && ((TextView) root).getText().toString().equals(label)) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = find(group.getChildAt(i), label);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static ListView list() {
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        shadowOf(Looper.getMainLooper()).idle();
        ListView result = (ListView) find(dialog.getWindow().getDecorView(), null);
        assertNotNull(result);
        return result;
    }

    private static void await(BooleanSupplier done) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!done.getAsBoolean() && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(5);
        }
        assertTrue(done.getAsBoolean());
    }

    private static void press(ListView list, int key) {
        list.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        list.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        shadowOf(Looper.getMainLooper()).idleFor(150, TimeUnit.MILLISECONDS);
    }

    private static View slotRow(MainActivity host, KeySlot slot) {
        View badge = find(host.getWindow().getDecorView(), slot.badge);
        assertNotNull(badge);
        return (View) badge.getParent();
    }

    private static String binding(String label) {
        return "{\"keycodename\":\"" + label + "\",\"behavior\":[{\"intent\":\""
                + "#Intent;action=android.settings.SETTINGS;end\"}]}";
    }

    @Test public void staleTestShortcutCannotBindAPresetAfterExternalRemoval() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            String original = binding("原目标");
            Settings.Global.putString(host.getContentResolver(), KeySlot.BILI.settingKey, original);
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[4171,999]");
            host.renderSlotList();
            shadowOf(Looper.getMainLooper()).idle();
            View row = slotRow(host, KeySlot.BILI);
            assertTrue(row.requestFocusFromTouch());
            assertNotNull(find(row, "原目标"));
            assertFalse(BindingStore.readBound(host, KeySlot.BILI).intentUri.isEmpty());
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[999]");
            assertTrue(row.performClick());
            shadowOf(Looper.getMainLooper()).idle();

            // Replay a second OK on whichever surface received focus.
            AlertDialog active = ShadowAlertDialog.getLatestAlertDialog();
            if (active != null && active.isShowing()) {
                ListView picker = list();
                assertTrue(picker.requestFocusFromTouch());
                press(picker, KeyEvent.KEYCODE_DPAD_CENTER);
            } else {
                assertTrue(ShadowToast.getTextOfLatestToast().toString().contains("已改变"));
                assertTrue(slotRow(host, KeySlot.BILI).hasFocus());
                assertTrue(slotRow(host, KeySlot.BILI).performClick());
            }
            assertEquals("[999]", Settings.Global.getString(host.getContentResolver(), KeyConfiguration.LIST));
            assertEquals(original, Settings.Global.getString(host.getContentResolver(), KeySlot.BILI.settingKey));
            assertNull(shadowOf(host).getNextStartedActivity());
            assertNotNull(find(slotRow(host, KeySlot.BILI), "未启用"));

            ListView picker = list();
            assertTrue(picker.requestFocusFromTouch());
            press(picker, KeyEvent.KEYCODE_DPAD_CENTER);
            assertFalse(BindingStore.readBound(host, KeySlot.BILI).intentUri.isEmpty());
        }
    }

    @Test public void newlyEnabledShortcutCannotLaunchOnSecondOk() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            String target = binding("刚启用的目标");
            Settings.Global.putString(host.getContentResolver(), KeySlot.BILI.settingKey, target);
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[999]");
            host.renderSlotList();
            shadowOf(Looper.getMainLooper()).idle();
            View row = slotRow(host, KeySlot.BILI);
            assertNotNull(find(row, "未启用"));
            assertTrue(row.requestFocusFromTouch());
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[4171,999]");
            assertTrue(row.performClick());
            shadowOf(Looper.getMainLooper()).idle();
            AlertDialog active = ShadowAlertDialog.getLatestAlertDialog();
            if (active != null && active.isShowing()) {
                ListView picker = list();
                assertTrue(picker.requestFocusFromTouch());
                press(picker, KeyEvent.KEYCODE_DPAD_CENTER);
            } else {
                assertTrue(ShadowToast.getTextOfLatestToast().toString().contains("已改变"));
                assertTrue(slotRow(host, KeySlot.BILI).hasFocus());
                assertTrue(slotRow(host, KeySlot.BILI).performClick());
            }
            assertNull(shadowOf(host).getNextStartedActivity());
            assertNotNull(find(slotRow(host, KeySlot.BILI), "刚启用的目标"));
            assertEquals(target, Settings.Global.getString(host.getContentResolver(), KeySlot.BILI.settingKey));
            ListView picker = list();
            assertTrue(picker.requestFocusFromTouch());
            press(picker, KeyEvent.KEYCODE_DPAD_CENTER);
            assertEquals(Settings.ACTION_SETTINGS, shadowOf(host).getNextStartedActivity().getAction());
        }
    }

    @Test public void staleTestShortcutDoesNotLaunchTheReplacementTarget() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            Settings.Global.putString(host.getContentResolver(), KeySlot.BILI.settingKey, binding("原目标"));
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[4171,999]");
            host.renderSlotList();
            shadowOf(Looper.getMainLooper()).idle();
            View row = slotRow(host, KeySlot.BILI);
            assertTrue(row.requestFocusFromTouch());
            String changed = binding("替换目标").replace(Settings.ACTION_SETTINGS, Settings.ACTION_DISPLAY_SETTINGS);
            Settings.Global.putString(host.getContentResolver(), KeySlot.BILI.settingKey, changed);
            assertTrue(row.performClick());
            shadowOf(Looper.getMainLooper()).idle();
            AlertDialog active = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(active == null || !active.isShowing());
            assertNotNull(find(slotRow(host, KeySlot.BILI), "替换目标"));
            assertTrue(slotRow(host, KeySlot.BILI).performClick());
            ListView picker = list();
            assertTrue(picker.requestFocusFromTouch());
            assertNull(shadowOf(host).getNextStartedActivity());
            press(picker, KeyEvent.KEYCODE_DPAD_CENTER);
            assertEquals(Settings.ACTION_DISPLAY_SETTINGS, shadowOf(host).getNextStartedActivity().getAction());
        }
    }

    @Test public void stableBindingStillTestsOnTheFirstPickerConfirmation() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            String original = binding("测试目标");
            Settings.Global.putString(host.getContentResolver(), KeySlot.BILI.settingKey, original);
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[4171,999]");
            host.renderSlotList();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(slotRow(host, KeySlot.BILI).performClick());
            ListView picker = list();
            assertTrue(picker.requestFocusFromTouch());
            press(picker, KeyEvent.KEYCODE_DPAD_CENTER);
            assertEquals(Settings.ACTION_SETTINGS, shadowOf(host).getNextStartedActivity().getAction());
            assertEquals(original, Settings.Global.getString(host.getContentResolver(), KeySlot.BILI.settingKey));
        }
    }

    @Test public void appListRemovalWhileChoosingDoesNotSilentlyReenableTheSlot() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            String original = binding("原目标");
            Settings.Global.putString(host.getContentResolver(), KeySlot.BILI.settingKey, original);
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[4171,999]");
            host.renderSlotList();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(slotRow(host, KeySlot.BILI).performClick());
            ListView list = list();
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[999]");
            assertTrue(list.performItemClick(list.getAdapter().getView(2, null, list), 2, 0));
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals("[999]", Settings.Global.getString(host.getContentResolver(), KeyConfiguration.LIST));
            assertEquals(original, Settings.Global.getString(host.getContentResolver(), KeySlot.BILI.settingKey));
            assertTrue(ShadowToast.getTextOfLatestToast().toString().contains("已改变"));
            assertEquals("", BindingStore.readBound(host, KeySlot.BILI).intentUri);
            assertNotNull(find(slotRow(host, KeySlot.BILI), "未启用"));
        }
    }

    @Test public void changesToOtherListEntriesAreKeptAndDoNotBlockAnIntentionalBinding() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            Settings.Global.putString(host.getContentResolver(), KeySlot.BILI.settingKey, binding("旧目标"));
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[999]");
            assertTrue(slotRow(host, KeySlot.BILI).performClick());
            ListView list = list();
            assertTrue(list.getItemAtPosition(1) instanceof TargetCatalog.TargetOption);
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[999,888]");
            assertTrue(list.performItemClick(list.getAdapter().getView(1, null, list), 1, 0));
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals("[999,888,\"4171\"]", Settings.Global.getString(host.getContentResolver(), KeyConfiguration.LIST));
            assertFalse(BindingStore.readBound(host, KeySlot.BILI).intentUri.isEmpty());
        }
    }

    @Test public void externalBindingOnAnEmptyRowRequiresReselectionBeforeCancel() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            shadowOf(Looper.getMainLooper()).idle();
            View green = slotRow(host, KeySlot.GREEN);
            assertTrue(green.requestFocusFromTouch());
            Settings.Global.putString(host.getContentResolver(), KeySlot.GREEN.settingKey, binding("打开前改键"));
            assertTrue(green.performClick());
            shadowOf(Looper.getMainLooper()).idle();
            AlertDialog stale = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(stale == null || !stale.isShowing());
            assertTrue(ShadowToast.getTextOfLatestToast().toString().contains("已改变"));
            assertNotNull(find(slotRow(host, KeySlot.GREEN), "打开前改键"));
            assertTrue(slotRow(host, KeySlot.GREEN).hasFocus());
            assertTrue(slotRow(host, KeySlot.GREEN).performClick());
            ShadowAlertDialog.getLatestAlertDialog().cancel();
            shadowOf(Looper.getMainLooper()).idle();
            assertNotNull(find(slotRow(host, KeySlot.GREEN), "打开前改键"));
            assertTrue(slotRow(host, KeySlot.GREEN).hasFocus());
        }
    }

    @Test public void cancellingPickerRefreshesTheLabelAfterAnExternalEdit() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            assertTrue(slotRow(host, KeySlot.GREEN).performClick());
            Settings.Global.putString(host.getContentResolver(), KeySlot.GREEN.settingKey, binding("其他目标"));
            ShadowAlertDialog.getLatestAlertDialog().cancel();
            shadowOf(Looper.getMainLooper()).idle();
            assertNotNull(find(slotRow(host, KeySlot.GREEN), "其他目标"));
        }
    }

    @Test public void cancellingPickerRefreshesOtherKeysAndKeepsSelection() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            View blue = slotRow(host, KeySlot.BLUE);
            assertTrue(blue.requestFocusFromTouch());
            assertTrue(blue.performClick());
            Settings.Global.putString(host.getContentResolver(), KeySlot.GREEN.settingKey, binding("外部同步"));
            ShadowAlertDialog.getLatestAlertDialog().cancel();
            shadowOf(Looper.getMainLooper()).idle();
            assertNotNull(find(slotRow(host, KeySlot.GREEN), "外部同步"));
            assertTrue(slotRow(host, KeySlot.BLUE).hasFocus());
        }
    }

    @Test public void stalePickerIsDroppedWhenAnOverlayOnlyPausesTheHost() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            assertTrue(slotRow(host, KeySlot.RED).performClick());
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            activity.pause();
            Settings.Global.putString(host.getContentResolver(), KeySlot.RED.settingKey, binding("外部修改"));
            activity.resume().visible();
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(dialog.isShowing());
            assertNotNull(find(slotRow(host, KeySlot.RED), "外部修改"));
        }
    }

    @Test public void footerFocusSurvivesResumeAndRecreation() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            View backup = find(activity.get().getWindow().getDecorView(), "备份管理");
            assertTrue(backup.requestFocusFromTouch());
            activity.pause().resume().visible();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(backup.hasFocus());
            activity.recreate();
            shadowOf(Looper.getMainLooper()).idle();
            View root = activity.get().getWindow().getDecorView();
            assertTrue("Expected backup after recreation, focus=" + root.findFocus(), find(root, "备份管理").hasFocus());
        }
    }

    @Test public void focusReturnsToTheExactKeyAfterRecreation() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(slotRow(activity.get(), KeySlot.RED).hasFocus());
            assertTrue(slotRow(activity.get(), KeySlot.IQIYI).requestFocusFromTouch());
            activity.recreate();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(slotRow(activity.get(), KeySlot.IQIYI).hasFocus());
        }
    }

    @Test public void menuTestsOnlyTheDisplayedFocusedRow() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            assertTrue(slotRow(host, KeySlot.RED).requestFocusFromTouch());
            assertTrue(slotRow(host, KeySlot.RED).hasFocus());
            Settings.Global.putString(host.getContentResolver(), KeySlot.RED.settingKey, binding("外部修改"));
            KeyEvent menu = new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU);
            assertTrue(host.onKeyDown(KeyEvent.KEYCODE_MENU, menu));
            assertNotNull(find(slotRow(host, KeySlot.RED), "外部修改"));
            assertNull(shadowOf(host).getNextStartedActivity());
            assertTrue(slotRow(host, KeySlot.RED).requestFocusFromTouch());
            host.onKeyDown(KeyEvent.KEYCODE_MENU, new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU, 1));
            assertNull(shadowOf(host).getNextStartedActivity());
            assertTrue(host.onKeyDown(KeyEvent.KEYCODE_MENU, menu));
            assertEquals(Settings.ACTION_SETTINGS, shadowOf(host).getNextStartedActivity().getAction());
            assertTrue(find(host.getWindow().getDecorView(), "备份管理").requestFocusFromTouch());
            ShadowToast.reset();
            host.onKeyDown(KeyEvent.KEYCODE_MENU, menu);
            assertNull(ShadowToast.getTextOfLatestToast());
            assertNull(shadowOf(host).getNextStartedActivity());
        }
    }

    @Test public void wirelessControlRetainsFocusAcrossRecreationEvenWhenLabelChanges() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            shadowOf(Looper.getMainLooper()).idle();
            MainActivity host = activity.get();
            Settings.Global.putString(host.getContentResolver(), WirelessSetting.WIFI, "0");
            host.updateWirelessAdbBtn();
            View button = find(host.getWindow().getDecorView(), "无线调试: 待开机自启");
            assertTrue(button.requestFocusFromTouch());
            Settings.Global.putString(host.getContentResolver(), WirelessSetting.WIFI, "1");
            Settings.Global.putString(host.getContentResolver(), Settings.Global.ADB_ENABLED, "1");
            activity.recreate();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(find(activity.get().getWindow().getDecorView(), "无线调试: 开机常开").hasFocus());
        }
    }

    @Test public void unchangedPickerSurvivesBriefPauseAndTracksOnlyItsOwnSlot() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            assertTrue(slotRow(host, KeySlot.BILI).requestFocusFromTouch());
            assertTrue(slotRow(host, KeySlot.BILI).performClick());
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            activity.pause();
            Settings.Global.putString(host.getContentResolver(), KeyConfiguration.LIST, "[999,4176]");
            activity.resume().visible();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(dialog.isShowing());
            dialog.cancel();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(slotRow(host, KeySlot.BILI).hasFocus());
        }
    }

    @Test public void stoppingHostClosesPickerAndRestoresRemoteFocus() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            View blue = slotRow(host, KeySlot.BLUE);
            assertTrue(blue.requestFocusFromTouch());
            assertTrue(blue.performClick());
            AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(picker.isShowing());
            activity.pause().stop();
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(picker.isShowing());
            activity.restart().start().resume().visible();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(slotRow(host, KeySlot.BLUE).hasFocus());
        }
    }

    @Test public void samePackageDifferentComponentIsNotTheCurrentBinding() throws Exception {
        checkApplicationBadge("test.player", "Tv", Intent.CATEGORY_LEANBACK_LAUNCHER,
                "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;"
                        + "package=test.player;component=test.player/.Mobile;end", false);
    }

    @Test public void oldLauncherCategoryAndLongClassNameStillIdentifyTheSameTvEntry() throws Exception {
        checkApplicationBadge("test.player", "Tv", Intent.CATEGORY_LEANBACK_LAUNCHER,
                "#Intent;component=test.player/test.player.Tv;package=test.player;"
                        + "category=android.intent.category.LAUNCHER;action=android.intent.action.MAIN;end", true);
    }

    @Test public void reorderedLauncherFieldsWithoutARedundantPackageStillMatch() throws Exception {
        checkApplicationBadge("test.player", "Mobile", Intent.CATEGORY_LAUNCHER,
                "#Intent;category=android.intent.category.LAUNCHER;component=test.player/.Mobile;"
                        + "action=android.intent.action.MAIN;end", true);
    }

    @Test public void tvBindingIsNotARegularLauncherIfTvEntryDisappears() throws Exception {
        checkApplicationBadge("test.player", "Main", Intent.CATEGORY_LAUNCHER,
                "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LEANBACK_LAUNCHER;"
                        + "component=test.player/.Main;end", false);
    }

    @Test public void differentActionOrDataOnTheSameActivityIsNotALauncherBinding() throws Exception {
        checkApplicationBadge("test.player", "Tv", Intent.CATEGORY_LEANBACK_LAUNCHER,
                "https://example.invalid/open#Intent;action=android.intent.action.VIEW;"
                        + "component=test.player/.Tv;end", false);
    }

    @Test public void customLauncherExtraDoesNotSelectThePlainApp() throws Exception {
        checkApplicationBadge("test.player", "Tv", Intent.CATEGORY_LEANBACK_LAUNCHER,
                "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LEANBACK_LAUNCHER;"
                        + "package=test.player;component=test.player/.Tv;S.channel=series;end", false);
    }

    @Test public void mediaPresetTakesPrecedenceOverDuplicateLauncher() throws Exception {
        String media = TargetCatalog.buildPresets().stream()
                .filter(p -> p.packageName.equals("com.tcl.ui_mediaCenter")).findFirst().get().intentUri;
        checkApplicationBadge("com.tcl.ui_mediaCenter", "main.MainActivity", Intent.CATEGORY_LAUNCHER, media, false);
    }

    private void checkApplicationBadge(String pkg, String name, String category, String binding,
                                       boolean expected) throws Exception {
        TargetCatalogTest.launcher(pkg, name, category, true);
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            Settings.Global.putString(host.getContentResolver(), KeySlot.GREEN.settingKey,
                    "{\"behavior\":[{\"intent\":\"" + binding + "\"}]}");
            host.renderSlotList();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(slotRow(host, KeySlot.GREEN).performClick());
            ListView list = list();
            await(() -> list.getCount() > list.getHeaderViewsCount());
            int firstApp = list.getHeaderViewsCount();
            TargetCatalog.TargetOption app = (TargetCatalog.TargetOption) list.getItemAtPosition(firstApp);
            assertEquals(pkg, app.packageName);
            View row = list.getAdapter().getView(firstApp, null, list);
            View badge = find(row, "当前绑定");
            assertEquals(expected, badge != null && badge.getVisibility() == View.VISIBLE);
        }
    }

    @Test @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    public void compactPickerKeepsEveryFocusedRowVisible() throws Exception {
        RuntimeEnvironment.setFontScale(1.3f);
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            MapperDialogs dialogs = new MapperDialogs(host, app ->
                    new TargetCatalog.AppList(Collections.nCopies(6, TargetCatalog.buildPresets().get(0)), false));
            dialogs.openPickerDialog(KeySlot.RED);
            ListView choices = list();
            await(() -> choices.getCount() > choices.getHeaderViewsCount());
            ViewGroup content = (ViewGroup) choices.getParent();
            TextView summary = (TextView) content.getChildAt(1);
            summary.setText("当前绑定：" + String.join("", Collections.nCopies(100, "超长应用名称和详细描述")));
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(choices.requestFocusFromTouch());
            Rect visible = new Rect();
            assertTrue(choices.getGlobalVisibleRect(visible));
            assertEquals("the entire list must be visible", choices.getHeight(), visible.height());
            assertTrue("leave room for the header and TV edge insets", choices.getHeight() < host.dp(320));
            assertTrue("reserve at least one row", choices.getHeight() >= host.dp(70));
            assertTrue(summary.getLineCount() <= 2);
            int first = choices.getSelectedItemPosition();
            for (int i = 0; i < choices.getCount() * 2; i++) {
                View selected = choices.getSelectedView();
                assertNotNull(selected);
                assertTrue(selected.getGlobalVisibleRect(visible));
                assertEquals("clipped selection at " + choices.getSelectedItemPosition(), selected.getHeight(), visible.height());
                if (choices.getSelectedItemPosition() == choices.getCount() - 1) break;
                press(choices, KeyEvent.KEYCODE_DPAD_DOWN);
            }
            assertEquals(choices.getCount() - 1, choices.getSelectedItemPosition());
            for (int i = 0; i < choices.getCount() * 2 && choices.getSelectedItemPosition() > first; i++) {
                press(choices, KeyEvent.KEYCODE_DPAD_UP);
                View selected = choices.getSelectedView();
                assertNotNull(selected);
                assertTrue(selected.getGlobalVisibleRect(visible));
                assertEquals("clipped return at " + choices.getSelectedItemPosition(), selected.getHeight(), visible.height());
            }
            assertEquals(first, choices.getSelectedItemPosition());
            dialogs.dismiss();
        } finally {
            RuntimeEnvironment.setFontScale(1f);
        }
    }

    @Test public void remoteCaptionFitsAndPreservesTheFullAccessibleName() {
        RemoteCanvasView remote = new RemoteCanvasView(RuntimeEnvironment.getApplication());
        String label = String.join("", Collections.nCopies(80, "非常长的应用名称"));
        remote.setActiveSlot(KeySlot.BLUE, label);
        remote.layout(0, 0, 200, 310);
        AtomicBoolean drawn = new AtomicBoolean();
        remote.draw(new Canvas() {
            @Override public void drawText(String text, float x, float y, Paint paint) {
                if (!text.startsWith("当前选中")) return;
                drawn.set(true);
                float half = paint.measureText(text) / 2f;
                assertTrue("label exceeds left edge", x - half >= 0);
                assertTrue("label exceeds right edge", x + half <= remote.getWidth());
                // Legacy Robolectric's ShadowTextUtils clips without drawing
                // the ellipsis glyph. Verify the width and retained prefix.
                assertTrue(text.length() < label.length());
            }
        });
        assertTrue(drawn.get());
        assertTrue(remote.getContentDescription().toString().contains(label));
    }

    @Test public void grantingPermissionInsideAnOpenPickerUpdatesTheHeaderAfterSelection() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            View root = host.getWindow().getDecorView();
            assertNotNull(find(root, "● 需 ADB 授权"));
            MapperDialogs dialogs = new MapperDialogs(host);
            dialogs.openPickerDialog(KeySlot.RED);
            ListView list = list();
            assertTrue(list.requestFocusFromTouch());
            shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
            press(list, KeyEvent.KEYCODE_DPAD_CENTER);
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(dialogs.isShowing());
            assertTrue(ShadowToast.getTextOfLatestToast().toString().contains("已更新"));
            assertNotNull(find(root, "● 已授权"));
        }
    }

    @Test public void losingPermissionWhileChoosingKeepsThePickerAndDoesNotChangeKeys() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            View root = host.getWindow().getDecorView();
            assertNotNull(find(root, "● 已授权"));
            java.util.Map<String, String> before = KeyConfiguration.snapshot(BindingStore.system(host));
            MapperDialogs dialogs = new MapperDialogs(host);
            dialogs.openPickerDialog(KeySlot.RED);
            ListView list = list();
            assertTrue(list.requestFocusFromTouch());
            shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
            press(list, KeyEvent.KEYCODE_DPAD_CENTER);
            assertTrue(dialogs.isShowing());
            assertTrue(list.hasFocus());
            assertNotNull(find(root, "● 需 ADB 授权"));
            assertEquals(before, KeyConfiguration.snapshot(BindingStore.system(host)));
            dialogs.dismiss();
        }
    }

    @Test public void pickerOpensWithNoWritePermission() {
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MapperDialogs dialogs = new MapperDialogs(activity.get());
            dialogs.openPickerDialog(KeySlot.RED);
            AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(picker.isShowing());
            ListView list = list();
            assertTrue(list.requestFocusFromTouch());
            assertEquals(1, list.getSelectedItemPosition());
            press(list, KeyEvent.KEYCODE_DPAD_DOWN);
            assertEquals(2, list.getSelectedItemPosition());
            press(list, KeyEvent.KEYCODE_DPAD_CENTER);
            assertTrue(ShadowToast.getTextOfLatestToast().toString().contains("WRITE_SECURE_SETTINGS"));
            assertTrue(picker.isShowing());
            dialogs.dismiss();
            assertFalse(picker.isShowing());
            shadowOf(Looper.getMainLooper()).idle();
        }
    }

    @Test public void lateCatalogCannotMoveFocusOrReplaceReopenedPicker() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch cancelled = new CountDownLatch(1);
        AtomicBoolean ranOnMain = new AtomicBoolean();
        AtomicInteger calls = new AtomicInteger();
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MapperDialogs dialogs = new MapperDialogs(activity.get(), app -> {
                if (Looper.myLooper() == Looper.getMainLooper()) ranOnMain.set(true);
                if (calls.incrementAndGet() == 1) {
                    started.countDown();
                    try {
                        cancelled.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException expected) {
                        cancelled.countDown();
                    }
                    return new TargetCatalog.AppList(Collections.nCopies(100, TargetCatalog.buildPresets().get(0)), false);
                }
                return new TargetCatalog.AppList(Collections.singletonList(TargetCatalog.buildPresets().get(1)), true);
            });
            dialogs.openPickerDialog(KeySlot.RED);
            assertTrue(started.await(5, TimeUnit.SECONDS));
            ListView old = list();
            assertEquals(0, old.getCount() - old.getHeaderViewsCount());
            dialogs.dismiss();
            dialogs.openPickerDialog(KeySlot.GREEN);
            ListView fresh = list();
            assertTrue(cancelled.await(5, TimeUnit.SECONDS));
            await(() -> fresh.getCount() > fresh.getHeaderViewsCount());
            assertFalse(ranOnMain.get());
            assertEquals(0, old.getCount() - old.getHeaderViewsCount());
            assertEquals(1, fresh.getCount() - fresh.getHeaderViewsCount());
            View header = fresh.getAdapter().getView(fresh.getHeaderViewsCount() - 1, null, fresh);
            assertNotNull(find(header, "已读取 1 个应用，部分应用未能加载"));
            assertTrue(dialogs.isShowing());
            dialogs.dismiss();
            shadowOf(Looper.getMainLooper()).idle();
        }
    }

    @Test public void pickerRejectsAnOldActivityThatIsNoLongerALauncher() throws Exception {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        TargetCatalogTest.launcher("test.updated", "Old", Intent.CATEGORY_LEANBACK_LAUNCHER, true);
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            MapperDialogs dialogs = new MapperDialogs(host);
            dialogs.openPickerDialog(KeySlot.BLUE);
            ListView list = list();
            int first = list.getHeaderViewsCount();
            await(() -> list.getCount() == first + 1);
            TargetCatalog.TargetOption stale = (TargetCatalog.TargetOption) list.getItemAtPosition(first);
            android.content.ComponentName old = Intent.parseUri(stale.intentUri, 0).getComponent();
            shadowOf(host.getPackageManager()).clearIntentFilterForActivity(old);
            TargetCatalogTest.launcher("test.updated", "New", Intent.CATEGORY_LEANBACK_LAUNCHER, true);
            assertTrue(host.getPackageManager().getActivityInfo(old, 0).exported);
            assertTrue(list.performItemClick(list.getAdapter().getView(first, null, list), first, 0));
            assertNull(Settings.Global.getString(host.getContentResolver(), KeySlot.BLUE.settingKey));
            assertEquals("该应用已不可用，请重新选择", ShadowToast.getTextOfLatestToast());
            assertFalse(dialogs.isShowing());

            dialogs.openPickerDialog(KeySlot.BLUE);
            ListView fresh = list();
            await(() -> fresh.getCount() == fresh.getHeaderViewsCount() + 1);
            int position = fresh.getHeaderViewsCount();
            TargetCatalog.TargetOption selected = (TargetCatalog.TargetOption) fresh.getItemAtPosition(position);
            assertEquals("test.updated.New", Intent.parseUri(selected.intentUri, 0).getComponent().getClassName());
            assertTrue(fresh.performItemClick(fresh.getAdapter().getView(position, null, fresh), position, 0));
            assertTrue(Settings.Global.getString(host.getContentResolver(), KeySlot.BLUE.settingKey).contains("New"));
        }
    }

    @Test public void largeCatalogKeepsSelectionAndDoesNotBindUninstalledApp() throws Exception {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        for (int i = 0; i < 100; i++) {
            TargetCatalogTest.launcher("test.p" + i, "App" + i, Intent.CATEGORY_LEANBACK_LAUNCHER, true);
        }
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            MapperDialogs dialogs = new MapperDialogs(host);
            dialogs.openPickerDialog(KeySlot.BLUE);
            ListView list = list();
            assertTrue(list.requestFocusFromTouch());
            await(() -> list.getCount() >= 100 + list.getHeaderViewsCount());
            assertEquals(1, list.getSelectedItemPosition());
            assertTrue(list.getChildCount() < 20);
            int firstApp = list.getHeaderViewsCount();
            list.setSelection(firstApp - 2);
            shadowOf(Looper.getMainLooper()).idle();
            press(list, KeyEvent.KEYCODE_DPAD_DOWN);
            assertEquals(firstApp, list.getSelectedItemPosition());
            TargetCatalog.TargetOption option = (TargetCatalog.TargetOption) list.getSelectedItem();
            assertTrue(TargetCatalog.stillAvailable(host.getPackageManager(), option));
            shadowOf(host.getPackageManager()).removePackage(option.packageName);
            assertFalse(TargetCatalog.stillAvailable(host.getPackageManager(), option));
            press(list, KeyEvent.KEYCODE_DPAD_CENTER);
            assertEquals("该应用已不可用，请重新选择", ShadowToast.getTextOfLatestToast());
            assertNull(Settings.Global.getString(host.getContentResolver(), KeySlot.BLUE.settingKey));
            assertFalse(dialogs.isShowing());
        }
    }

    @Test public void actualSlotClickWritesOneTargetAndRecycledRowsClearTheirBadge() throws Exception {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        TargetCatalogTest.launcher("test.video", "TV", Intent.CATEGORY_LEANBACK_LAUNCHER, true);
        TargetCatalogTest.launcher("test.radio", "Radio", Intent.CATEGORY_LAUNCHER, true);
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            assertTrue(slotRow(host, KeySlot.IQIYI).performClick());
            ListView list = list();
            await(() -> list.getCount() == list.getHeaderViewsCount() + 2);
            int position = list.getHeaderViewsCount();
            TargetCatalog.TargetOption target = (TargetCatalog.TargetOption) list.getItemAtPosition(position);
            assertTrue(list.performItemClick(list.getAdapter().getView(position, null, list), position, 0));
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(target.intentUri, BindingStore.readBound(host, KeySlot.IQIYI).intentUri);
            assertEquals("", BindingStore.readBound(host, KeySlot.RED).intentUri);

            assertTrue(slotRow(host, KeySlot.IQIYI).performClick());
            ListView again = list();
            await(() -> again.getCount() == again.getHeaderViewsCount() + 2);
            assertEquals(position + 1, again.getHeaderViewsCount()); // now includes the test action
            View bound = again.getAdapter().getView(position + 1, null, again);
            assertEquals(View.VISIBLE, find(bound, "当前绑定").getVisibility());
            View other = again.getAdapter().getView(position + 2, bound, again);
            assertSame(bound, other);
            assertEquals(View.GONE, find(other, "当前绑定").getVisibility());
        }
    }
}
