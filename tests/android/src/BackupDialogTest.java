package com.tclkey.mapper;

import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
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
public class BackupDialogTest {
    private ActivityController<MainActivity> activity;
    private MainActivity host;
    private ContentResolver resolver;
    private Path file;

    @Before public void setUp() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        resolver = RuntimeEnvironment.getApplication().getContentResolver();
        put(KeySlot.RED.settingKey, "original");
        put(KeyConfiguration.LIST, "[4171,123]");
        activity = Robolectric.buildActivity(MainActivity.class).setup();
        host = activity.get();
        file = host.getFilesDir().toPath().resolve("tcl-key-backup-v2.json");
        assertTrue(Files.isRegularFile(file));
    }

    @After public void close() {
        if (activity != null) activity.close();
    }

    private void put(String key, String value) {
        assertTrue(Settings.Global.putString(resolver, key, value));
    }

    private Map<String, String> keys() {
        return KeyConfiguration.snapshot(BindingStore.system(host));
    }

    @Test public void damagedNumbersCannotClearOtherKeyCodesOnBind() {
        for (String raw : new String[]{"[123,1e999]", "[123,NaN]", "[123,Infinity]", "[123,[1e999]]"}) {
            put(KeyConfiguration.LIST, raw);
            put(KeySlot.BILI.settingKey, "before");
            KeyConfiguration.Result result = KeyConfiguration.bind(BindingStore.system(host), KeySlot.BILI, "after");
            assertEquals(raw, raw, Settings.Global.getString(resolver, KeyConfiguration.LIST));
            assertEquals(raw, "before", Settings.Global.getString(resolver, KeySlot.BILI.settingKey));
            assertEquals(raw, KeyConfiguration.Result.FAILED, result);
        }
    }

    @Test public void damagedNumbersCannotEnterBackupOrBeApplied() {
        Map<String, String> backup = keys();
        backup.put(KeyConfiguration.LIST, "[4176,1e999]");
        backup.put(KeySlot.RED.settingKey, "after");
        assertEquals(KeyConfiguration.Result.FAILED, KeyConfiguration.restore(BindingStore.system(host), backup::get));
        assertEquals("original", Settings.Global.getString(resolver, KeySlot.RED.settingKey));
        put(KeyConfiguration.LIST, "[123,1e999]");
        assertThrows(IllegalArgumentException.class, () -> keys());
    }

    @Test public void damagedNumbersCannotClearOtherKeysDuringLegacyCleanup() {
        put(KeyConfiguration.LIST, "[123,231,1e999]");
        put("CustomKey_231", "legacy");
        put("tclkey_voice_slot", "legacy");
        KeyConfiguration.Result result = KeyConfiguration.cleanupLegacy(BindingStore.system(host));
        assertEquals("[123,231,1e999]", Settings.Global.getString(resolver, KeyConfiguration.LIST));
        assertEquals("legacy", Settings.Global.getString(resolver, "CustomKey_231"));
        assertEquals("legacy", Settings.Global.getString(resolver, "tclkey_voice_slot"));
        assertEquals(KeyConfiguration.Result.FAILED, result);
    }

    @Test public void damagedNumbersInCurrentListPreventRestoreAndPreserveOriginalValues() {
        Map<String, String> saved = keys();
        saved.put(KeySlot.RED.settingKey, "changed");
        put(KeyConfiguration.LIST, "[123,1e999]");
        KeyConfiguration.Result result = KeyConfiguration.restore(BindingStore.system(host), saved::get);
        assertEquals("[123,1e999]", Settings.Global.getString(resolver, KeyConfiguration.LIST));
        assertEquals("original", Settings.Global.getString(resolver, KeySlot.RED.settingKey));
        assertEquals(KeyConfiguration.Result.FAILED, result);
    }

    private static View find(View view, String text) {
        if (view instanceof TextView && ((TextView) view).getText().toString().contains(text)) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View row = find(group.getChildAt(i), text);
                if (row != null) return row;
            }
        }
        return null;
    }

    private static void click(View root, String label) {
        View view = find(root, label);
        assertNotNull(label, view);
        while (!view.isClickable() && view.getParent() instanceof View) view = (View) view.getParent();
        assertTrue(label, view.performClick());
        idle();
    }

    private static void idle() { shadowOf(Looper.getMainLooper()).idle(); }

    private AlertDialog confirm(boolean save) {
        click(host.getWindow().getDecorView(), "备份管理");
        AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
        click(menu.getWindow().getDecorView(), save ? "保存当前配置为备份" : "恢复已保存的备份");
        AlertDialog confirm = ShadowAlertDialog.getLatestAlertDialog();
        assertNotSame(menu, confirm);
        assertTrue(confirm.isShowing());
        return confirm;
    }

    private static void accept(AlertDialog dialog) {
        assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        idle();
    }

    private String message(AlertDialog dialog) {
        TextView message = dialog.findViewById(android.R.id.message);
        assertNotNull(message);
        return message.getText().toString();
    }

    @Test public void savePreviewUsesTheReviewedSnapshotRatherThanStaleRowsOrLiveSettings() throws Exception {
        byte[] before = Files.readAllBytes(file);
        put(KeySlot.RED.settingKey, "{\"keycodename\":\"窗口前更新\"}");
        put(KeySlot.IQIYI.settingKey, "{\"keycodename\":\"尚未启用的目标\"}");
        click(host.getWindow().getDecorView(), "备份管理");
        AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
        put(KeySlot.RED.settingKey, "{\"keycodename\":\"窗口后修改\"}");
        click(menu.getWindow().getDecorView(), "保存当前配置为备份");
        AlertDialog save = ShadowAlertDialog.getLatestAlertDialog();
        String preview = message(save);
        for (KeySlot slot : KeySlot.ALL) assertTrue(slot.title, preview.contains(slot.title));
        assertTrue(preview.contains("窗口前更新"));
        assertFalse(preview.contains("窗口后修改"));
        assertTrue(preview.contains("未启用"));
        assertTrue(preview.contains("未设置"));
        accept(save);
        assertArrayEquals(before, Files.readAllBytes(file));
        assertNotNull(find(host.getWindow().getDecorView(), "窗口后修改"));
    }

    @Test public void restoreConfirmationShowsSourceAndDestinationAndCancelRefreshesTheFooterView() {
        put(KeySlot.GREEN.settingKey, "{\"keycodename\":\"备份目标\"}");
        accept(confirm(true));
        put(KeySlot.GREEN.settingKey, "{\"keycodename\":\"当前目标\"}");
        AlertDialog restore = confirm(false);
        String preview = message(restore);
        assertTrue(preview.contains("绿键"));
        assertTrue(preview.contains("当前目标 → 备份目标"));
        put(KeySlot.BLUE.settingKey, "{\"keycodename\":\"外部更新\"}");
        assertTrue(restore.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
        idle();
        assertNotNull(find(host.getWindow().getDecorView(), "外部更新"));
        assertTrue(keys().get(KeySlot.GREEN.settingKey).contains("当前目标"));
        assertTrue(find(host.getWindow().getDecorView(), "备份管理").hasFocus());
    }

    @Test public void closingBackupMenuReconcilesUnrelatedExternalEdits() {
        click(host.getWindow().getDecorView(), "备份管理");
        AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
        put(KeySlot.BLUE.settingKey, "{\"keycodename\":\"蓝键更新\"}");
        menu.cancel();
        idle();
        assertNotNull(find(host.getWindow().getDecorView(), "蓝键更新"));
    }

    @Test public void restoreDistinguishesHiddenChangesEvenForIdenticalNames() {
        put(KeySlot.GREEN.settingKey, "{\"keycodename\":\"视频\",\"behavior\":[{\"intent\":\"#Intent;component=test.one/.A;end\"}]}");
        put(KeySlot.IQIYI.settingKey, "{\"keycodename\":\"未启用甲\"}");
        accept(confirm(true));
        put(KeySlot.GREEN.settingKey, "{\"keycodename\":\"视频\",\"behavior\":[{\"intent\":\"#Intent;component=test.two/.B;end\"}]}");
        put(KeySlot.IQIYI.settingKey, "{\"keycodename\":\"未启用乙\"}");
        String preview = message(confirm(false));
        assertTrue(preview.contains("视频 → 视频（配置不同）"));
        assertTrue(preview.contains("未启用 → 未启用（配置不同）"));
        assertFalse(preview.contains("未设置 → 未设置（配置不同）"));
    }

    private View menuRow(View root, String label) {
        View view = find(root, label);
        assertNotNull(label, view);
        while (!view.isClickable() && view.getParent() instanceof View) view = (View) view.getParent();
        assertTrue(label, view.isFocusable());
        return view;
    }

    @Test @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    public void compactMenuExposesBothRowsAtLargeFontScale() {
        RuntimeEnvironment.setFontScale(2f);
        click(host.getWindow().getDecorView(), "备份管理");
        AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
        View root = menu.getWindow().getDecorView();
        View save = menuRow(root, "保存当前配置为备份");
        View restore = menuRow(root, "恢复已保存的备份");
        assertTrue(save.requestFocusFromTouch());
        assertSame(restore, save.focusSearch(View.FOCUS_DOWN));
        assertTrue(restore.requestFocus());
        shadowOf(Looper.getMainLooper()).idleFor(350, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertTrue(restore.hasFocus());
        View hint = find(root, "回滚至上次保存的快捷键配置");
        android.graphics.Rect visible = new android.graphics.Rect();
        assertNotNull(hint);
        assertTrue("Restore hint collapsed", hint.getHeight() > 0);
        assertTrue("Restore hint is clipped", hint.getLocalVisibleRect(visible));
        assertEquals("Restore hint is only partially visible", hint.getHeight(), visible.height());
        assertSame(save, restore.focusSearch(View.FOCUS_UP));
    }

    private static void cancelByDefault(AlertDialog dialog) {
        View cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        View apply = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        assertTrue("Expected Cancel, focus=" + dialog.getCurrentFocus(), cancel.hasFocus());
        assertSame(apply, cancel.focusSearch(View.FOCUS_RIGHT));
        dialog.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER));
        dialog.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER));
        idle();
        assertFalse(dialog.isShowing());
    }

    @Test public void deferredCancelFocusDoesNotStealAnExplicitChoiceOrWriteAfterDismissal() throws Exception {
        byte[] saved = Files.readAllBytes(file);
        put(KeySlot.RED.settingKey, "different");
        click(host.getWindow().getDecorView(), "备份管理");
        View menu = ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();
        assertTrue(menuRow(menu, "恢复已保存的备份").performClick());
        AlertDialog preview = ShadowAlertDialog.getLatestAlertDialog();
        View apply = preview.getButton(AlertDialog.BUTTON_POSITIVE);
        // On API 34 a button cannot receive focus until its first layout.
        if (apply.isLaidOut()) {
            assertTrue(apply.requestFocusFromTouch());
        } else {
            apply.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    v.removeOnLayoutChangeListener(this);
                    assertTrue(v.requestFocusFromTouch());
                }
            });
        }
        idle();
        assertTrue(apply.hasFocus());
        preview.cancel();
        idle();
        assertEquals("different", keys().get(KeySlot.RED.settingKey));

        click(host.getWindow().getDecorView(), "备份管理");
        menu = ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();
        assertTrue(menuRow(menu, "保存当前配置为备份").performClick());
        AlertDialog abandoned = ShadowAlertDialog.getLatestAlertDialog();
        abandoned.dismiss();
        idle();
        assertFalse(abandoned.isShowing());
        assertArrayEquals(saved, Files.readAllBytes(file));
    }

    @Test public void defaultFocusSurvivesReversedButtonOrder() {
        put(KeySlot.RED.settingKey, "different");
        AlertDialog preview = confirm(false);
        View cancel = preview.getButton(AlertDialog.BUTTON_NEGATIVE);
        View apply = preview.getButton(AlertDialog.BUTTON_POSITIVE);
        android.view.ViewGroup buttons = (android.view.ViewGroup) cancel.getParent();
        assertSame(buttons, apply.getParent());
        // Simulate a theme that puts the positive button first during layout.
        buttons.bringChildToFront(cancel);
        assertTrue(apply.requestFocusFromTouch());
        assertTrue(buttons.restoreDefaultFocus());
        assertTrue("The default must not depend on child order", cancel.hasFocus());
        preview.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER));
        preview.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER));
        idle();
        assertFalse(preview.isShowing());
        assertEquals("different", keys().get(KeySlot.RED.settingKey));
    }

    @Test public void selectingRestoreByTouchStillAppliesTheReviewedBackup() {
        put(KeySlot.RED.settingKey, "different");
        AlertDialog preview = confirm(false);
        View apply = preview.getButton(AlertDialog.BUTTON_POSITIVE);
        long now = android.os.SystemClock.uptimeMillis();
        for (int action : new int[]{android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP}) {
            android.view.MotionEvent tap = android.view.MotionEvent.obtain(now, now, action,
                    apply.getWidth() / 2f, apply.getHeight() / 2f, 0);
            try {
                assertTrue(apply.dispatchTouchEvent(tap));
            } finally {
                tap.recycle();
            }
        }
        shadowOf(Looper.getMainLooper()).idleFor(350, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertFalse(preview.isShowing());
        assertEquals("original", keys().get(KeySlot.RED.settingKey));
    }

    @Test public void firstConfirmationOnSaveCancelsWithoutReplacingTheBackup() throws Exception {
        byte[] before = Files.readAllBytes(file);
        put(KeySlot.RED.settingKey, "different");
        cancelByDefault(confirm(true));
        assertArrayEquals(before, Files.readAllBytes(file));
        assertEquals("different", keys().get(KeySlot.RED.settingKey));
    }

    @Test public void firstConfirmationOnWirelessDisableLeavesBothSettingsAlone() {
        put(WirelessSetting.WIFI, "1");
        put(Settings.Global.ADB_ENABLED, "1");
        click(wirelessMenu().getWindow().getDecorView(), "关闭无线调试");
        cancelByDefault(ShadowAlertDialog.getLatestAlertDialog());
        assertEquals("1", Settings.Global.getString(resolver, WirelessSetting.WIFI));
        assertEquals("1", Settings.Global.getString(resolver, Settings.Global.ADB_ENABLED));
    }

    @Test public void recreateDuringLegacyPreviewPreservesFocusAndNeverRestoresImplicitly() throws Exception {
        SharedPreferences prefs = legacy();
        assertTrue(prefs.edit().putBoolean("has_backup", true)
                .putString(KeySlot.RED.settingKey, "legacy")
                .putString(KeyConfiguration.LIST, "[4171]").commit());
        Map<String, String> before = keys();
        View footer = find(host.getWindow().getDecorView(), "备份管理");
        assertTrue(footer.requestFocusFromTouch());
        AlertDialog previous = confirm(false);
        assertTrue(previous.isShowing());
        activity.recreate();
        idle();
        host = activity.get();
        assertFalse(previous.isShowing());
        assertEquals(before, keys());
        assertTrue(find(host.getWindow().getDecorView(), "备份管理").hasFocus());
        AlertDialog reopened = confirm(false);
        assertNotSame(previous, reopened);
        cancelByDefault(reopened);
        assertEquals(before, keys());
        assertEquals("legacy", BindingStore.readBackup(host).get(KeySlot.RED.settingKey));
    }

    @Test @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    public void compactRestoreCanReachLastLongLabelAndCancelWithoutMutating() {
        RuntimeEnvironment.setFontScale(1.3f);
        String longName = String.join("", java.util.Collections.nCopies(36, "影"));
        for (KeySlot slot : KeySlot.ALL) {
            put(slot.settingKey, "{\"keycodename\":\"影\\n视" + longName + "\"}");
        }
        put(KeyConfiguration.LIST, "[4171,4176]");
        accept(confirm(true));
        for (KeySlot slot : KeySlot.ALL) {
            put(slot.settingKey, "{\"keycodename\":\"当前" + longName + "\"}");
        }
        Map<String, String> unchanged = keys();
        AlertDialog restore = confirm(false);
        String preview = message(restore);
        assertTrue(preview.contains("影 视"));
        assertFalse(preview.contains(longName));
        assertTrue(preview.contains("奇异果TV 键"));
        TextView text = restore.findViewById(android.R.id.message);
        android.graphics.Rect visible = new android.graphics.Rect();
        assertTrue(text.getLocalVisibleRect(visible));
        assertTrue("long preview should need scrolling", visible.bottom < text.getHeight());
        for (int i = 0; i < 35 && visible.bottom < text.getHeight(); i++) {
            restore.dispatchKeyEvent(new android.view.KeyEvent(0, android.view.KeyEvent.KEYCODE_DPAD_DOWN));
            restore.dispatchKeyEvent(new android.view.KeyEvent(1, android.view.KeyEvent.KEYCODE_DPAD_DOWN));
            shadowOf(Looper.getMainLooper()).idleFor(300, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertTrue(text.getLocalVisibleRect(visible));
        }
        assertEquals(text.getHeight(), visible.bottom);
        for (int i = 0; i < 35 && visible.top > 0; i++) {
            restore.dispatchKeyEvent(new android.view.KeyEvent(0, android.view.KeyEvent.KEYCODE_DPAD_UP));
            restore.dispatchKeyEvent(new android.view.KeyEvent(1, android.view.KeyEvent.KEYCODE_DPAD_UP));
            shadowOf(Looper.getMainLooper()).idleFor(300, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertTrue(text.getLocalVisibleRect(visible));
        }
        assertEquals(0, visible.top);
        View cancel = restore.getButton(AlertDialog.BUTTON_NEGATIVE);
        View apply = restore.getButton(AlertDialog.BUTTON_POSITIVE);
        assertTrue(cancel.getGlobalVisibleRect(visible));
        assertTrue(cancel.hasFocus());
        // Robolectric does not run ViewRootImpl's fallback navigation on a
        // direct Dialog dispatch. Check unconsumed arrows and focus search.
        assertFalse(restore.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)));
        assertSame(apply, cancel.focusSearch(View.FOCUS_RIGHT));
        assertTrue(apply.requestFocus());
        restore.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT));
        assertFalse(restore.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT)));
        assertSame(cancel, apply.focusSearch(View.FOCUS_LEFT));
        assertTrue(cancel.requestFocus());
        restore.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT));
        restore.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER));
        restore.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER));
        idle();
        assertFalse(restore.isShowing());
        assertEquals(unchanged, keys());
        assertTrue(find(host.getWindow().getDecorView(), "备份管理").hasFocus());
    }

    @Test public void resumeDoesNotEditAccessibilityServicesOutsideTheBackup() {
        String list = "reader/.Voice:com.tclkey.mapper/.Unknown:another/.Service";
        assertTrue(Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list));
        assertTrue(Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1));
        activity.pause().resume();
        idle();
        assertEquals(list, Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES));
        assertEquals(1, Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0));
    }

    private AlertDialog wirelessMenu() {
        host.updateWirelessAdbBtn();
        click(host.getWindow().getDecorView(), "无线调试:");
        AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(menu.isShowing());
        return menu;
    }

    @Test public void wirelessMenuSurvivesOnlyUnchangedBriefPauses() {
        put(WirelessSetting.WIFI, "0");
        assertTrue(DeviceSettings.setAutoWirelessAdbOnBoot(host, false));
        AlertDialog menu = wirelessMenu();
        activity.pause().resume().visible();
        idle();
        assertTrue(menu.isShowing());
        activity.pause();
        assertTrue(DeviceSettings.setAutoWirelessAdbOnBoot(host, true));
        activity.resume().visible();
        idle();
        assertFalse(menu.isShowing());
        assertNotNull(find(wirelessMenu().getWindow().getDecorView(), "开机自动保持无线调试：已开启"));
        activity.pause();
        put(WirelessSetting.WIFI, "1");
        activity.resume().visible();
        idle();
        assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }

    @Test public void wirelessFlagAloneDoesNotClaimBothSwitchesAreOn() {
        put(WirelessSetting.WIFI, "1");
        put(Settings.Global.ADB_ENABLED, "0");
        host.updateWirelessAdbBtn();
        assertNotNull(find(host.getWindow().getDecorView(), "无线调试: 总开关关闭"));
        assertFalse(DeviceSettings.restoreWirelessSetting(host));
        assertEquals("0", Settings.Global.getString(resolver, Settings.Global.ADB_ENABLED));
        View menu = wirelessMenu().getWindow().getDecorView();
        assertNotNull(find(menu, "调试总开关已关闭"));
        click(menu, "关闭无线调试");
        accept(ShadowAlertDialog.getLatestAlertDialog());
        assertEquals("0", Settings.Global.getString(resolver, WirelessSetting.WIFI));
        assertEquals("0", Settings.Global.getString(resolver, Settings.Global.ADB_ENABLED));
    }

    @Test public void changedWirelessStateCancelsStaleConfirmation() {
        put(WirelessSetting.WIFI, "1");
        put(Settings.Global.ADB_ENABLED, "1");
        click(wirelessMenu().getWindow().getDecorView(), "关闭无线调试");
        put(Settings.Global.ADB_ENABLED, "0");
        accept(ShadowAlertDialog.getLatestAlertDialog());
        assertEquals("1", Settings.Global.getString(resolver, WirelessSetting.WIFI));
        assertTrue(ShadowToast.getTextOfLatestToast().contains("已变更"));
    }

    @Test public void ambiguousMasterStillAllowsDisableAndRollbackFailureNamesBothSettings() {
        put(WirelessSetting.WIFI, "1");
        put(Settings.Global.ADB_ENABLED, "unknown");
        View menu = wirelessMenu().getWindow().getDecorView();
        assertNotNull(find(menu, "调试总开关无法读取"));
        click(menu, "关闭无线调试");
        accept(ShadowAlertDialog.getLatestAlertDialog());
        assertEquals("0", Settings.Global.getString(resolver, WirelessSetting.WIFI));
        assertEquals("unknown", Settings.Global.getString(resolver, Settings.Global.ADB_ENABLED));
        new MapperDialogs(host).reportWirelessChange(KeyConfiguration.Result.ROLLBACK_INCOMPLETE, true);
        assertTrue(ShadowToast.getTextOfLatestToast().contains("调试总开关和无线调试"));
    }

    @Test public void repeatedWirelessShortcutCannotOrphanAMenuOrConfirmation() {
        put(WirelessSetting.WIFI, "1");
        AlertDialog menu = wirelessMenu();
        assertSame(menu, wirelessMenu());
        click(menu.getWindow().getDecorView(), "关闭无线调试");
        AlertDialog confirm = ShadowAlertDialog.getLatestAlertDialog();
        assertNotSame(menu, confirm);
        assertSame(confirm, wirelessMenu());
        activity.pause().stop();
        idle();
        assertFalse(confirm.isShowing());
        assertFalse(menu.isShowing());
        assertEquals("1", Settings.Global.getString(resolver, WirelessSetting.WIFI));
    }

    @Test public void wirelessToggleExplainsAndPreservesMasterAndStartupPreferenceOnDisable() {
        put(WirelessSetting.WIFI, "0");
        put(Settings.Global.ADB_ENABLED, "0");
        View menu = wirelessMenu().getWindow().getDecorView();
        assertNotNull(find(menu, "调试总开关"));
        click(menu, "立即开启无线调试");
        assertEquals("1", Settings.Global.getString(resolver, Settings.Global.ADB_ENABLED));
        assertEquals("1", Settings.Global.getString(resolver, WirelessSetting.WIFI));
        click(wirelessMenu().getWindow().getDecorView(), "关闭无线调试");
        AlertDialog confirm = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(find(confirm.getWindow().getDecorView(), "开机自启"));
        accept(confirm);
        assertEquals("0", Settings.Global.getString(resolver, WirelessSetting.WIFI));
        assertEquals("1", Settings.Global.getString(resolver, Settings.Global.ADB_ENABLED));
        assertEquals(Boolean.TRUE, DeviceSettings.isAutoWirelessAdbOnBoot(host));
    }

    @Test public void revokedPermissionWhileConfirmingWirelessDisableDoesNotWrite() {
        put(WirelessSetting.WIFI, "1");
        click(wirelessMenu().getWindow().getDecorView(), "关闭无线调试");
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        accept(ShadowAlertDialog.getLatestAlertDialog());
        assertEquals("1", Settings.Global.getString(resolver, WirelessSetting.WIFI));
        assertTrue(ShadowToast.getTextOfLatestToast().contains("未能确认关闭"));
        assertNotNull(find(host.getWindow().getDecorView(), "● 需 ADB 授权"));
    }

    @Test public void saveAndRestoreAllFiveSlotsAndPreserveUnmanagedChanges() {
        for (KeySlot slot : KeySlot.ALL) put(slot.settingKey, slot == KeySlot.GREEN ? null : slot.title);
        Map<String, String> saved = keys();
        accept(confirm(true));
        for (KeySlot slot : KeySlot.ALL) put(slot.settingKey, "other");
        put(KeyConfiguration.LIST, "[4176,123]");
        AlertDialog restore = confirm(false);
        put(KeyConfiguration.LIST, "[4176,123,456]");
        put("CustomKey_456", "external");
        accept(restore);
        saved.put(KeyConfiguration.LIST, "[123,456,4171]");
        assertEquals(saved, keys());
        assertEquals("external", Settings.Global.getString(resolver, "CustomKey_456"));
    }

    @Test public void restoreDoesNotClobberAnotherWriterDuringConfirmation() {
        put(KeySlot.RED.settingKey, "before dialog");
        AlertDialog restore = confirm(false);
        put(KeySlot.BLUE.settingKey, "external");
        Map<String, String> latest = keys();
        accept(restore);
        assertEquals(latest, keys());
        assertTrue(ShadowToast.getTextOfLatestToast().toString().contains("重新"));
    }

    @Test public void restoreRejectsChangedManagedMembershipEvenIfSlotValuesAreStable() {
        put(KeySlot.RED.settingKey, "before dialog");
        AlertDialog restore = confirm(false);
        put(KeyConfiguration.LIST, "[123]");
        Map<String, String> latest = keys();
        accept(restore);
        assertEquals(latest, keys());
    }

    @Test public void restoreRefusesReplacementWithTheSameTimestamp() throws Exception {
        put(KeySlot.RED.settingKey, "before dialog");
        AlertDialog restore = confirm(false);
        long timestamp = BindingStore.readBackup(host).timestamp;
        BackupFile.Snapshot different = new BackupFile.Snapshot(timestamp, key -> KeySlot.RED.settingKey.equals(key) ? "later" : null);
        Files.write(file, different.encode());
        Map<String, String> latest = keys();
        accept(restore);
        assertEquals(latest, keys());
    }

    @Test public void saveDoesNotOverwriteAfterExternalEdit() throws Exception {
        byte[] original = Files.readAllBytes(file);
        put(KeySlot.GREEN.settingKey, "visible");
        AlertDialog save = confirm(true);
        put(KeySlot.GREEN.settingKey, null);
        accept(save);
        assertArrayEquals(original, Files.readAllBytes(file));
    }

    @Test public void saveDoesNotReplaceANewerBackup() throws Exception {
        AlertDialog save = confirm(true);
        byte[] other = new BackupFile.Snapshot(123, key -> null).encode();
        Files.write(file, other);
        accept(save);
        assertArrayEquals(other, Files.readAllBytes(file));
    }

    @Test public void conflictKeepsFocusOnBackupManagement() {
        View footer = find(host.getWindow().getDecorView(), "备份管理");
        assertTrue(footer.requestFocusFromTouch());
        AlertDialog restore = confirm(false);
        put(KeySlot.RED.settingKey, "external");
        accept(restore);
        assertTrue(footer.hasFocus());
    }

    private SharedPreferences legacy() throws Exception {
        Files.delete(file);
        Files.delete(file.resolveSibling("tcl-key-backup-v2.initialized"));
        return host.getSharedPreferences(DeviceSettings.BACKUP_PREFS, Context.MODE_PRIVATE);
    }

    @Test public void escapedNulCannotHidePartOfTheKeyListInAStoredBackup() throws Exception {
        org.json.JSONObject data = new org.json.JSONObject(new String(Files.readAllBytes(file),
                java.nio.charset.StandardCharsets.UTF_8));
        data.getJSONObject("bindings").put(KeyConfiguration.LIST, "[123]\0[4171]");
        byte[] damaged = data.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(file, damaged);
        Map<String, String> before = keys();
        assertFalse(BindingStore.ensureInitialBackup(host));
        click(host.getWindow().getDecorView(), "备份管理");
        View menu = ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();
        assertNotNull(find(menu, "无法读取"));
        assertNull(find(menu, "恢复已保存的备份"));
        assertEquals(before, keys());
        assertArrayEquals(damaged, Files.readAllBytes(file));
    }

    @Test public void brokenV1CanOnlyBeReplacedByExplicitConfirmation() throws Exception {
        SharedPreferences prefs = legacy();
        assertTrue(prefs.edit().putBoolean("has_backup", true)
                .putString(KeyConfiguration.LIST, "broken").putBoolean("auto_adb_wifi_on_boot", false).commit());
        assertFalse(BindingStore.ensureInitialBackup(host));
        click(host.getWindow().getDecorView(), "备份管理");
        AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(menu);
        View root = menu.getWindow().getDecorView();
        assertNotNull(find(root, "无法读取"));
        assertNull(find(root, "恢复已保存的备份"));
        click(root, "保存当前配置为备份");
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        idle();
        assertFalse(Files.exists(file));
        accept(confirm(true));
        assertEquals("original", BindingStore.readBackup(host).get(KeySlot.RED.settingKey));
        assertFalse(prefs.getBoolean("auto_adb_wifi_on_boot", true));
    }

    @Test public void brokenV1TypeChangeWhileConfirmingIsAConflict() throws Exception {
        SharedPreferences prefs = legacy();
        assertTrue(prefs.edit().putBoolean("has_backup", true).putString("backup_time", "bad").commit());
        assertFalse(BindingStore.ensureInitialBackup(host));
        AlertDialog save = confirm(true);
        assertTrue(prefs.edit().putString("backup_time", "another bad value").commit());
        accept(save);
        assertFalse(Files.exists(file));
        assertTrue(ShadowToast.getTextOfLatestToast().toString().contains("重新"));
    }

    @Test public void legacyListOnlyDifferenceIsVisibleAndNeverRecreatesARemovedAction() throws Exception {
        SharedPreferences prefs = legacy();
        assertTrue(prefs.edit().putBoolean("has_backup", true)
                .putString(KeySlot.BILI.settingKey, "previous action")
                .putString(KeyConfiguration.LIST, "[\"4171\"]").commit());
        // A second v1 save removed absent bindings but could leave the first
        // list intact. It is indistinguishable from an intentional empty slot.
        assertTrue(prefs.edit().remove(KeySlot.BILI.settingKey).commit());
        put(KeyConfiguration.LIST, "[123]");
        AlertDialog restore = confirm(false);
        assertTrue(message(restore).contains("未设置 → 未设置（配置不同）"));
        assertEquals("[123]", keys().get(KeyConfiguration.LIST));
        accept(restore);
        assertNull(keys().get(KeySlot.BILI.settingKey));
        assertEquals("[123,\"4171\"]", keys().get(KeyConfiguration.LIST));
        assertFalse(prefs.contains(KeySlot.BILI.settingKey));
    }

    @Test public void secondSnapshotWithNoListOrBindingDoesNotReuseThePreviousValues() throws Exception {
        put(KeySlot.BILI.settingKey, "first action");
        accept(confirm(true));
        assertEquals("first action", BindingStore.readBackup(host).get(KeySlot.BILI.settingKey));
        put(KeySlot.BILI.settingKey, null);
        put(KeyConfiguration.LIST, null);
        accept(confirm(true));
        BackupFile.Snapshot updated = BindingStore.readBackup(host);
        assertNull(updated.get(KeySlot.BILI.settingKey));
        assertNull(updated.get(KeyConfiguration.LIST));
        put(KeySlot.BILI.settingKey, "later action");
        put(KeyConfiguration.LIST, "[123,4171]");
        accept(confirm(false));
        assertNull(keys().get(KeySlot.BILI.settingKey));
        assertEquals("[123]", keys().get(KeyConfiguration.LIST));
    }

    @Test public void unrelatedPreferenceDoesNotInvalidateLegacyRestore() throws Exception {
        SharedPreferences prefs = legacy();
        assertTrue(prefs.edit().putBoolean("has_backup", true)
                .putString(KeySlot.RED.settingKey, "legacy").commit());
        AlertDialog restore = confirm(false);
        assertTrue(prefs.edit().putBoolean("auto_adb_wifi_on_boot", false).commit());
        accept(restore);
        assertEquals("legacy", keys().get(KeySlot.RED.settingKey));
        assertFalse(prefs.getBoolean("auto_adb_wifi_on_boot", true));
    }

    @Test public void revokingPermissionWhileConfirmingPreventsRestore() throws Exception {
        put(KeySlot.BLUE.settingKey, "keep");
        Map<String, String> before = keys();
        byte[] backup = Files.readAllBytes(file);
        AlertDialog restore = confirm(false);
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        accept(restore);
        assertEquals(before, keys());
        assertArrayEquals(backup, Files.readAllBytes(file));
        assertNotNull(find(host.getWindow().getDecorView(), "● 需 ADB 授权"));
    }

    @Test public void regainingWindowFocusRefreshesOnlyThePermissionDisplay() throws Exception {
        byte[] backup = Files.readAllBytes(file);
        Map<String, String> before = keys();
        View root = host.getWindow().getDecorView();
        View footer = find(root, "备份管理");
        assertTrue(footer.requestFocusFromTouch());
        host.onWindowFocusChanged(false);
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        host.onWindowFocusChanged(true);
        assertNotNull(find(root, "● 需 ADB 授权"));
        host.onWindowFocusChanged(false);
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        host.onWindowFocusChanged(true);
        assertNotNull(find(root, "● 已授权"));
        assertTrue(footer.hasFocus());
        assertEquals(before, keys());
        assertArrayEquals(backup, Files.readAllBytes(file));
    }

    @Test public void leavingTheActivityCancelsAPendingSave() throws Exception {
        put(KeySlot.RED.settingKey, "unsaved");
        byte[] backup = Files.readAllBytes(file);
        AlertDialog save = confirm(true);
        activity.pause().stop();
        idle();
        assertFalse(save.isShowing());
        activity.restart().start().resume().visible();
        idle();
        assertArrayEquals(backup, Files.readAllBytes(file));
        assertEquals("unsaved", keys().get(KeySlot.RED.settingKey));
    }
}
