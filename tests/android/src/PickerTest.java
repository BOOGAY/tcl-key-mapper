package com.tclkey.mapper;

import android.app.AlertDialog;
import android.content.Intent;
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
                        + "package=test.player;component=test.player/.Mobile;end");
    }

    @Test public void mediaPresetTakesPrecedenceOverDuplicateLauncher() throws Exception {
        String media = TargetCatalog.buildPresets().stream()
                .filter(p -> p.packageName.equals("com.tcl.ui_mediaCenter")).findFirst().get().intentUri;
        checkApplicationBadge("com.tcl.ui_mediaCenter", "main.MainActivity", Intent.CATEGORY_LAUNCHER, media);
    }

    private void checkApplicationBadge(String pkg, String name, String category, String binding) throws Exception {
        TargetCatalogTest.launcher(pkg, name, category, true);
        try (ActivityController<MainActivity> activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity host = activity.get();
            Settings.Global.putString(host.getContentResolver(), KeySlot.GREEN.settingKey,
                    "{\"behavior\":[{\"intent\":\"" + binding + "\"}]}");
            assertTrue(slotRow(host, KeySlot.GREEN).performClick());
            ListView list = list();
            await(() -> list.getCount() > list.getHeaderViewsCount());
            int firstApp = list.getHeaderViewsCount();
            TargetCatalog.TargetOption app = (TargetCatalog.TargetOption) list.getItemAtPosition(firstApp);
            assertEquals(pkg, app.packageName);
            View row = list.getAdapter().getView(firstApp, null, list);
            View badge = find(row, "当前绑定");
            assertTrue(badge == null || badge.getVisibility() != View.VISIBLE);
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
                    return Collections.nCopies(100, TargetCatalog.buildPresets().get(0));
                }
                return Collections.singletonList(TargetCatalog.buildPresets().get(1));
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
            assertTrue(dialogs.isShowing());
            dialogs.dismiss();
            shadowOf(Looper.getMainLooper()).idle();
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
