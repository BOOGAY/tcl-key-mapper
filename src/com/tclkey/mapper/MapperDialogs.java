package com.tclkey.mapper;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

/** Short-lived dialogs share one host. The activity owns focus and the remote view. */
final class MapperDialogs {
    interface AppSource {
        TargetCatalog.AppList load(Context context);
    }

    private final MainActivity host;
    private final List<TargetCatalog.TargetOption> cachedPresets = TargetCatalog.buildPresets();
    private final AppSource source;
    private AlertDialog activeDialog;
    private Supplier<String> resumeWarning;

    MapperDialogs(MainActivity host) { this(host, TargetCatalog::loadInstalledApps); }

    MapperDialogs(MainActivity host, AppSource source) {
        this.host = host;
        this.source = source;
    }

    boolean isShowing() { return activeDialog != null && activeDialog.isShowing(); }

    void dismiss() {
        if (activeDialog != null) activeDialog.dismiss();
        activeDialog = null;
        resumeWarning = null;
    }

    void dismissStaleDialog() {
        if (!isShowing() || resumeWarning == null) return;
        String warning = resumeWarning.get();
        if (warning != null) {
            dismiss();
            Toast.makeText(host, warning, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) { return host.dp(value); }

    private AlertDialog track(AlertDialog dialog) {
        return track(dialog, null);
    }

    private AlertDialog track(AlertDialog dialog, Runnable cleanup) {
        activeDialog = dialog;
        resumeWarning = null;
        dialog.setOnDismissListener(d -> {
            if (cleanup != null) cleanup.run();
            if (activeDialog == dialog) {
                activeDialog = null;
                resumeWarning = null;
                if (!host.isFinishing() && !host.isDestroyed()) host.updatePermBadge();
            }
        });
        return dialog;
    }

    private AlertDialog createDialog(LinearLayout content) {
        return track(new AlertDialog.Builder(host, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
                .setView(content).create());
    }

    private void show(AlertDialog dialog, int width) {
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int screen = host.getResources().getConfiguration().screenWidthDp;
            int available = screen > 32 ? Math.min(width, screen - 32) : width;
            dialog.getWindow().setLayout(dp(available), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showWriteResult(KeyConfiguration.Result result, String success, boolean returnToBackup) {
        String message;
        switch (result) {
            case OK: message = success; break;
            case CONFLICT: message = "按键或备份已改变，请重新确认"; break;
            case BACKUP_FAILED: message = "备份不可用，未更改按键。请检查备份管理"; break;
            case ROLLBACK_INCOMPLETE: message = "部分设置未能回滚，请检查当前按键配置"; break;
            default: message = "写入失败，请检查授权和按键设置";
        }
        Toast.makeText(host, message, result == KeyConfiguration.Result.OK ?
                Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
        host.renderSlotList(returnToBackup);
    }

    void openPickerDialog(final KeySlot slot) {
        openPickerDialog(slot, null);
    }

    void openPickerDialog(final KeySlot slot, BindingStore.BoundInfo displayed) {
        if (isShowing()) return;
        BindingStore.BoundInfo current = BindingStore.readBound(host, slot);
        // Changes since the row was rendered also matter if the user leaves
        // via Back or the test action without committing a new binding.
        if (displayed != null && !displayed.matches(current)) {
            host.renderSlotList();
            // The first action changes between "test" and a preset when a
            // binding is enabled or removed. Don't reinterpret a second OK.
            if (!TextUtils.isEmpty(displayed.intentUri) || !TextUtils.isEmpty(current.intentUri)) {
                Toast.makeText(host, "绑定已改变，请重新选择按键", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        LinearLayout container = new LinearLayout(host);
        container.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable dlgBg = new GradientDrawable();
        dlgBg.setColor(0xFF111827);
        dlgBg.setCornerRadius(dp(18));
        dlgBg.setStroke(dp(1), 0xFF2B384F);
        container.setBackground(dlgBg);
        container.setPadding(dp(26), dp(22), dp(26), dp(22));

        TextView head = new TextView(host);
        head.setText(slot.title);
        head.setTextColor(0xFFFFFFFF);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        container.addView(head);

        TextView curLine = new TextView(host);
        curLine.setText("当前绑定：" + current.label + "  ·  " + current.detail);
        curLine.setTextColor(0xFF8B99AE);
        curLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        curLine.setMaxLines(2);
        curLine.setEllipsize(TextUtils.TruncateAt.END);
        curLine.setPadding(0, dp(4), 0, dp(14));
        container.addView(curLine);

        ListView list = new ListView(host) {
            @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
                boolean handled = super.onKeyDown(keyCode, event);
                if (handled && (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_UP)) {
                    // ListView caps a single arrow scroll to a fraction of its
                    // height. Large text can leave part of the new row clipped.
                    View selected = getSelectedView();
                    if (selected != null && selected.getHeight() <= getHeight()) {
                        int above = selected.getTop() - getListPaddingTop();
                        int below = selected.getBottom() - (getHeight() - getListPaddingBottom());
                        if (above < 0) scrollListBy(above);
                        else if (below > 0) scrollListBy(below);
                    }
                }
                return handled;
            }
        };
        list.setDivider(null);
        list.setDividerHeight(dp(6));
        list.setSelector(android.R.color.transparent);
        // A positive weight lets the list absorb a height deficit after the
        // title and current binding have been measured at the user's font size.
        container.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360), 1f));

        boolean canTest = current.intentUri != null && !current.intentUri.isEmpty();
        if (canTest) {
            PickerRow test = new PickerRow(0xFF3FD070, false, false);
            test.bind("▶ 立即测试当前绑定", "直接试启：" + current.label, null, false);
            list.addHeaderView(test, null, true);
        }
        list.addHeaderView(pickerHeader("常用系统功能（直启）"), null, false);
        for (TargetCatalog.TargetOption option : cachedPresets) {
            PickerRow row = new PickerRow(slot.accentColor, true, false);
            row.bind(option.label, option.subtitle, option.icon, isTargetBound(option, current));
            list.addHeaderView(row, option, true);
        }
        TextView header = pickerHeader("正在读取本机应用…");
        list.addHeaderView(header, null, false);

        AlertDialog dialog = new AlertDialog.Builder(host, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
                .setView(container).create();
        InstalledApps apps = new InstalledApps(dialog, slot, current);
        list.setAdapter(apps);
        track(dialog, apps::close);
        resumeWarning = () -> current.matches(BindingStore.readBound(host, slot))
                ? null : "绑定已改变，请重新选择按键";
        // Another key can change while this picker is open too.
        dialog.setOnCancelListener(d -> {
            if (activeDialog == dialog) host.renderSlotList();
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (activeDialog != dialog || !dialog.isShowing()) return;
            Object item = parent.getItemAtPosition(position);
            if (item instanceof TargetCatalog.TargetOption) {
                applySelection(slot, (TargetCatalog.TargetOption) item, current, dialog);
            } else if (canTest && position == 0) {
                dialog.dismiss();
                testCurrent(slot, current);
            }
        });
        show(dialog, 640);
        list.requestFocus();
        apps.load(header);
    }

    private TextView pickerHeader(String title) {
        TextView header = host.makeMiniGroupHeader(title, 0);
        header.setLayoutParams(new ListView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        header.setPadding(0, dp(10), 0, dp(4));
        return header;
    }

    private void testCurrent(KeySlot slot, BindingStore.BoundInfo current) {
        BindingStore.BoundInfo latest = BindingStore.readBound(host, slot);
        if (!current.matches(latest)) {
            Toast.makeText(host, "绑定已改变，请重新选择按键", Toast.LENGTH_SHORT).show();
            host.renderSlotList();
            return;
        }
        String err = TargetCatalog.launchIntentUri(host, latest.intentUri);
        if (err != null) Toast.makeText(host, err, Toast.LENGTH_LONG).show();
    }

    /** Each picker owns one cancellable queue. Only visible rows request an icon. */
    private final class InstalledApps extends BaseAdapter {
        private final ExecutorService worker = Executors.newSingleThreadExecutor();
        private final AlertDialog dialog;
        private final KeySlot slot;
        private final BindingStore.BoundInfo current;
        private List<TargetCatalog.TargetOption> options = Collections.emptyList();

        InstalledApps(AlertDialog dialog, KeySlot slot, BindingStore.BoundInfo current) {
            this.dialog = dialog;
            this.slot = slot;
            this.current = current;
        }

        private boolean active() { return activeDialog == dialog && dialog.isShowing(); }

        void load(TextView header) {
            Context app = host.getApplicationContext();
            worker.execute(() -> {
                try {
                    TargetCatalog.AppList result = source.load(app);
                    host.runOnUiThread(() -> {
                        if (!active()) return;
                        options = result.entries;
                        if (!result.incomplete) header.setText("本机已安装应用（" + options.size() + " 个）");
                        else if (options.isEmpty()) header.setText("无法读取本机应用，请关闭后重试");
                        else header.setText("已读取 " + options.size() + " 个应用，部分应用未能加载");
                        notifyDataSetChanged();
                    });
                } catch (RuntimeException unavailable) {
                    host.runOnUiThread(() -> {
                        if (active()) {
                            header.setText("无法读取本机应用，请关闭后重试");
                        }
                    });
                }
            });
        }

        void close() { worker.shutdownNow(); }

        @Override public int getCount() { return options.size(); }
        @Override public TargetCatalog.TargetOption getItem(int position) { return options.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View convert, ViewGroup parent) {
            PickerRow row = convert instanceof PickerRow ? (PickerRow) convert
                    : new PickerRow(slot.accentColor, true, false);
            TargetCatalog.TargetOption option = getItem(position);
            if (row.getTag() == option) return row;
            if (row.request != null) row.request.cancel(false);
            row.setTag(option);
            row.bind(option.label, option.subtitle, null, isTargetBound(option, current));
            if (active()) {
                row.request = worker.submit(() -> {
                    Drawable icon = TargetCatalog.loadPkgIcon(host.getPackageManager(), option.packageName);
                    host.runOnUiThread(() -> {
                        if (active() && row.getTag() == option) row.icon.setImageDrawable(icon);
                    });
                });
            }
            return row;
        }
    }

    private boolean isTargetBound(TargetCatalog.TargetOption opt, BindingStore.BoundInfo current) {
        if (current == null) return false;
        if (current.preset != null) return opt.isPreset && opt.intentUri.equals(current.preset.uri);
        return TargetCatalog.matchesLauncher(opt, current);
    }

    private View makePickerRow(String title, String subtitle, Drawable icon, int focusColor, boolean active) {
        PickerRow row = new PickerRow(focusColor, icon != null, true);
        row.bind(title, subtitle, icon, active);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        row.setLayoutParams(lp);
        return row;
    }

    private final class PickerRow extends LinearLayout {
        private final TextView title;
        private final TextView subtitle;
        private final TextView badge;
        private final ImageView icon;
        private final GradientDrawable normal = new GradientDrawable();
        private final int accent;
        private final boolean standalone;
        private Future<?> request;

        PickerRow(int accent, boolean withIcon, boolean standalone) {
            super(host);
            this.accent = accent;
            this.standalone = standalone;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(14), dp(10), dp(14), dp(10));
            setFocusable(standalone);
            setClickable(standalone);

            normal.setCornerRadius(dp(11));
            GradientDrawable focused = new GradientDrawable();
            focused.setColor(0xFF1E293D);
            focused.setCornerRadius(dp(11));
            focused.setStroke(dp(2), accent);
            StateListDrawable states = new StateListDrawable();
            states.addState(new int[]{android.R.attr.state_focused}, focused);
            states.addState(new int[]{android.R.attr.state_selected}, focused);
            states.addState(new int[]{android.R.attr.state_pressed}, focused);
            states.addState(new int[]{}, normal);
            setBackground(states);

            icon = new ImageView(host);
            if (withIcon) {
                LayoutParams iconParams = new LayoutParams(dp(34), dp(34));
                iconParams.rightMargin = dp(12);
                addView(icon, iconParams);
            }
            LinearLayout col = new LinearLayout(host);
            col.setOrientation(VERTICAL);
            title = line(15, 0xFFF0F6FC);
            subtitle = line(11, 0xFF8B99AE);
            col.addView(title);
            col.addView(subtitle);
            addView(col, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

            badge = line(11, accent);
            badge.setText("当前绑定");
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setPadding(dp(9), dp(4), dp(9), dp(4));
            GradientDrawable tagBg = new GradientDrawable();
            tagBg.setCornerRadius(dp(9));
            tagBg.setColor((accent & 0x00FFFFFF) | 0x2A000000);
            tagBg.setStroke(dp(1), accent);
            badge.setBackground(tagBg);
            LayoutParams badgeParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            badgeParams.leftMargin = dp(10);
            addView(badge, badgeParams);
        }

        private TextView line(int size, int color) {
            TextView text = new TextView(host);
            text.setTextColor(color);
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
            text.setSingleLine(true);
            text.setEllipsize(TextUtils.TruncateAt.END);
            return text;
        }

        void bind(String label, String detail, Drawable image, boolean active) {
            title.setText(label);
            subtitle.setText(detail);
            icon.setImageDrawable(image);
            normal.setColor(active ? 0xFF102030 : 0xFF0B101B);
            normal.setStroke(dp(1), active ? accent : 0xFF1F2A3C);
            badge.setVisibility(active && !standalone ? VISIBLE : GONE);
        }
    }

    private void applySelection(KeySlot slot, TargetCatalog.TargetOption opt,
                                BindingStore.BoundInfo displayed, AlertDialog dialog) {
        if (!DeviceSettings.hasWriteSecureSettings(host)) {
            host.updatePermBadge();
            Toast.makeText(host, "缺少 WRITE_SECURE_SETTINGS 权限，请通过 ADB 授权", Toast.LENGTH_LONG).show();
            return;
        }
        if (!TargetCatalog.stillAvailable(host.getPackageManager(), opt)) {
            dialog.dismiss();
            host.renderSlotList();
            Toast.makeText(host, "该应用已不可用，请重新选择", Toast.LENGTH_LONG).show();
            return;
        }
        KeyConfiguration.Result result = BindingStore.writeBound(host, slot, opt, displayed);
        dialog.dismiss();
        showWriteResult(result, "已更新：" + slot.title + " → " + opt.label, false);
    }

    void openWirelessAdbDialog() {
        if (isShowing()) return;
        LinearLayout container = new LinearLayout(host);
        container.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable dlgBg = new GradientDrawable();
        dlgBg.setColor(0xFF111827);
        dlgBg.setCornerRadius(dp(18));
        dlgBg.setStroke(dp(1), 0xFF2B384F);
        container.setBackground(dlgBg);
        container.setPadding(dp(26), dp(22), dp(26), dp(22));

        TextView head = new TextView(host);
        head.setText("无线调试设置");
        head.setTextColor(0xFFFFFFFF);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        container.addView(head);

        final WirelessSetting.Status status = DeviceSettings.wirelessStatus(host);
        final Boolean autoBoot = DeviceSettings.isAutoWirelessAdbOnBoot(host);
        if (status == WirelessSetting.Status.UNAVAILABLE || autoBoot == null) {
            host.updateWirelessAdbBtn();
            Toast.makeText(host, "无线调试状态无法读取，请检查系统设置", Toast.LENGTH_LONG).show();
            return;
        }

        final boolean currentlyOn = status != WirelessSetting.Status.OFF;
        String description = currentlyOn ? "已开启" : "已关闭";
        if (status == WirelessSetting.Status.MASTER_OFF) description = "无线开关已开，调试总开关已关闭";
        if (status == WirelessSetting.Status.MASTER_UNKNOWN) description = "无线开关已开，调试总开关无法读取";
        TextView sub = new TextView(host);
        sub.setText("当前状态：" + description + "  ·  开机自启：" + (autoBoot ? "已开启" : "已关闭"));
        sub.setTextColor(0xFF8B99AE);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(4), 0, dp(12));
        container.addView(sub);

        final AlertDialog dialog = createDialog(container);

        resumeWarning = () -> status == DeviceSettings.wirelessStatus(host)
                && autoBoot.equals(DeviceSettings.isAutoWirelessAdbOnBoot(host))
                ? null : "无线调试设置已变更，请重新确认";
        View toggleNowRow = makePickerRow(
                currentlyOn ? "关闭无线调试" : "立即开启无线调试",
                currentlyOn ? "断开无线 ADB 连接，保留调试总开关和开机自启设置" : "同时开启调试总开关，请仅在可信网络使用",
                null,
                currentlyOn ? 0xFFFF6B6B : 0xFF3FD070,
                currentlyOn);
        toggleNowRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                toggleWirelessAdb(status);
            }
        });
        container.addView(toggleNowRow);

        View bootRow = makePickerRow(
                autoBoot ? "开机自动保持无线调试：已开启" : "开机自动保持无线调试：已关闭",
                "启用后，开机联网时会尝试打开调试总开关和无线调试",
                null,
                0xFF4DA3FF,
                autoBoot);
        bootRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !autoBoot;
                boolean saved = DeviceSettings.setAutoWirelessAdbOnBoot(host, next);
                dialog.dismiss();
                host.updateWirelessAdbBtn();
                Toast.makeText(host,
                        !saved ? "未能确认自启设置已保存，请重新检查" :
                        next ? "已开启：每次开机自动恢复无线调试" : "已关闭开机自动开启无线调试",
                        Toast.LENGTH_SHORT).show();
            }
        });
        container.addView(bootRow);

        show(dialog, 580);
    }

    private boolean wirelessUnchanged(WirelessSetting.Status displayed) {
        if (displayed == DeviceSettings.wirelessStatus(host)) return true;
        host.updateWirelessAdbBtn();
        Toast.makeText(host, "无线调试状态已变更或无法读取，请重新确认", Toast.LENGTH_LONG).show();
        return false;
    }

    void reportWirelessChange(KeyConfiguration.Result result, boolean enabled) {
        host.updateWirelessAdbBtn();
        if (result == KeyConfiguration.Result.OK) {
            Toast.makeText(host, enabled ? "无线调试已开启" : "无线调试已关闭", Toast.LENGTH_SHORT).show();
        } else if (result == KeyConfiguration.Result.ROLLBACK_INCOMPLETE) {
            Toast.makeText(host, "未能完整恢复原设置，请检查调试总开关和无线调试", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(host, enabled ? "未能确认开启，请检查授权和系统调试设置" :
                    "未能确认关闭，请检查授权和系统调试设置", Toast.LENGTH_LONG).show();
        }
    }

    private void toggleWirelessAdb(WirelessSetting.Status displayed) {
        if (!DeviceSettings.hasWriteSecureSettings(host)) {
            Toast.makeText(host, "缺少 WRITE_SECURE_SETTINGS 权限", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!wirelessUnchanged(displayed)) return;
        if (displayed == WirelessSetting.Status.OFF) {
            reportWirelessChange(DeviceSettings.setWirelessAdbEnabled(host, true), true);
            return;
        }
        AlertDialog confirm = new AlertDialog.Builder(host)
                .setTitle("确认关闭无线调试？")
                .setMessage("无线 ADB 连接将断开。调试总开关和开机自启设置保持不变。若已开启自启，电视重启联网后会尝试恢复无线调试。")
                .setPositiveButton("确认关闭", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (!wirelessUnchanged(displayed)) return;
                        reportWirelessChange(DeviceSettings.setWirelessAdbEnabled(host, false), false);
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        showConfirmation(confirm);
    }

    private void showConfirmation(AlertDialog dialog) {
        track(dialog).show();
        // Declare the default before the first traversal. Stacked button
        // panels can place the positive action first in focus order.
        View cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        View apply = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        apply.setFocusedByDefault(false);
        cancel.setFocusedByDefault(true);
        cancel.requestFocus();
        // Some TV themes initially focus the panel itself. Retry after
        // layout without stealing a choice already made using the D-pad.
        cancel.post(() -> {
            if (dialog.isShowing() && !apply.hasFocus()) {
                cancel.requestFocus();
            }
        });
    }

    private void refreshOnBackupCancel(DialogInterface dialog) {
        if (activeDialog == dialog) host.renderSlotList(true);
    }

    private void showBackupConfirmation(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.setNegativeButton("取消", (d, which) -> refreshOnBackupCancel(d))
                .setOnCancelListener(this::refreshOnBackupCancel).create();
        showConfirmation(dialog);
        // Scroll the comparison without moving focus away from the buttons.
        View message = dialog.findViewById(android.R.id.message);
        if (message == null) return;
        for (android.view.ViewParent parent = message.getParent(); parent != null; parent = parent.getParent()) {
            if (!(parent instanceof ScrollView)) continue;
            ScrollView scroll = (ScrollView) parent;
            dialog.setOnKeyListener((d, key, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                int direction = key == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : key == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0;
                if (direction == 0 || !scroll.canScrollVertically(direction)) return false;
                scroll.scrollBy(0, direction * Math.max(1, scroll.getHeight() / 2));
                return true;
            });
            break;
        }
    }

    void openBackupDialog() {
        if (isShowing()) return;
        final BindingStore.BackupReview review;
        try {
            review = new BindingStore.BackupReview(host);
        } catch (java.io.IOException | RuntimeException unavailable) {
            Toast.makeText(host, "无法读取按键或备份，请检查设置后重试", Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout container = new LinearLayout(host);
        container.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable dlgBg = new GradientDrawable();
        dlgBg.setColor(0xFF111827);
        dlgBg.setCornerRadius(dp(18));
        dlgBg.setStroke(dp(1), 0xFF2B384F);
        container.setBackground(dlgBg);
        container.setPadding(dp(26), dp(22), dp(26), dp(22));

        TextView head = new TextView(host);
        head.setText("备份管理");
        head.setTextColor(0xFFFFFFFF);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        container.addView(head);

        BackupFile.Snapshot backup = null;
        String tsText;
        try {
            backup = review.snapshot();
            if (backup == null) tsText = "暂无备份快照";
            else if (backup.timestamp == 0) tsText = "已有初始默认备份";
            else tsText = "上次保存：" + new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    .format(new Date(backup.timestamp));
        } catch (Exception error) {
            tsText = "旧备份无法读取。请先检查当前按键，再决定是否替换。";
        }
        TextView sub = new TextView(host);
        sub.setText(tsText);
        sub.setTextColor(0xFF8B99AE);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(4), 0, dp(12));
        container.addView(sub);

        final AlertDialog dialog = createDialog(container);
        dialog.setOnCancelListener(this::refreshOnBackupCancel);

        View saveRow = makePickerRow("💾 保存当前配置为备份", "将当前 5 颗按键绑定更新为备份快照", null, 0xFF3FD070, false);
        saveRow.setOnClickListener(v -> {
            dialog.dismiss();
            if (!DeviceSettings.hasWriteSecureSettings(host)) {
                Toast.makeText(host, "请先通过 ADB 授权", Toast.LENGTH_SHORT).show();
                return;
            }
            showBackupConfirmation(new AlertDialog.Builder(host)
                    .setTitle("保存当前按键配置？")
                    .setMessage("现有备份将被替换，未绑定的按键也会记录为空。\n" + review.preview(null))
                    .setPositiveButton("保存", (d, which) ->
                            showWriteResult(review.save(host), "已保存当前按键配置为备份", true)));
        });
        container.addView(saveRow);

        if (backup != null) {
            final BackupFile.Snapshot destination = backup;
            View restoreRow = makePickerRow("↺ 恢复已保存的备份", "回滚至上次保存的快捷键配置", null, 0xFF4DA3FF, false);
            restoreRow.setOnClickListener(v -> {
                dialog.dismiss();
                confirmRestore(review, destination);
            });
            container.addView(restoreRow);
        }

        show(dialog, 560);
    }

    private void confirmRestore(BindingStore.BackupReview review, BackupFile.Snapshot destination) {
        if (!DeviceSettings.hasWriteSecureSettings(host)) {
            Toast.makeText(host, "缺少 WRITE_SECURE_SETTINGS 权限", Toast.LENGTH_SHORT).show();
            return;
        }
        showBackupConfirmation(new AlertDialog.Builder(host)
                .setTitle("恢复按键配置？")
                .setMessage("当前 → 备份。备份时未绑定的按键也会恢复为空。\n" + review.preview(destination))
                .setPositiveButton("恢复", (d, which) ->
                        showWriteResult(review.restore(host), "已恢复为保存的快捷键配置", true)));
    }
}
