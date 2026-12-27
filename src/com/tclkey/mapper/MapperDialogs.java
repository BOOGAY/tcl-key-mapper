package com.tclkey.mapper;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Short-lived dialogs share one host. The activity owns focus and the remote view. */
final class MapperDialogs {
    private final MainActivity host;
    private final List<TargetCatalog.TargetOption> cachedPresets = TargetCatalog.buildPresets();
    private List<TargetCatalog.TargetOption> cachedApps = java.util.Collections.emptyList();
    private AlertDialog activeDialog;

    MapperDialogs(MainActivity host) { this.host = host; }

    void refreshApps() { cachedApps = TargetCatalog.loadInstalledApps(host); }

    boolean isShowing() { return activeDialog != null && activeDialog.isShowing(); }

    void dismiss() {
        if (activeDialog != null) activeDialog.dismiss();
        activeDialog = null;
    }

    private int dp(int value) { return host.dp(value); }

    private AlertDialog track(AlertDialog dialog) {
        activeDialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) activeDialog = null;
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
            dialog.getWindow().setLayout(dp(width), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showWriteResult(KeyConfiguration.Result result, String success) {
        String message;
        switch (result) {
            case OK: message = success; break;
            case CONFLICT: message = "按键已被其他应用修改，请重新选择"; break;
            case BACKUP_FAILED: message = "备份不可用，未更改按键。请检查备份管理"; break;
            case ROLLBACK_INCOMPLETE: message = "部分设置未能回滚，请检查当前按键配置"; break;
            default: message = "写入失败，请检查授权和按键设置";
        }
        Toast.makeText(host, message, result == KeyConfiguration.Result.OK ?
                Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
        host.renderSlotList();
    }

    void openPickerDialog(final KeySlot slot) {
        BindingStore.BoundInfo current = BindingStore.readBound(host, slot);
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
        curLine.setPadding(0, dp(4), 0, dp(14));
        container.addView(curLine);

        ScrollView scroll = new ScrollView(host);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360));
        scroll.setLayoutParams(sLp);

        LinearLayout listBox = new LinearLayout(host);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox);
        container.addView(scroll);

        final AlertDialog dialog = createDialog(container);

        if (current.intentUri != null && !current.intentUri.isEmpty()) {
            View testRow = makePickerRow("▶ 立即测试当前绑定", "直接试启：" + current.label, null, 0xFF3FD070, false);
            testRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    BindingStore.BoundInfo latest = BindingStore.readBound(host, slot);
                    if (!current.intentUri.equals(latest.intentUri)) {
                        Toast.makeText(host, "绑定已改变，请重新选择按键", Toast.LENGTH_SHORT).show();
                        host.renderSlotList();
                        return;
                    }
                    String err = TargetCatalog.launchIntentUri(host, latest.intentUri);
                    if (err != null) {
                        Toast.makeText(host, err, Toast.LENGTH_LONG).show();
                    }
                }
            });
            listBox.addView(testRow);
        }

        addOptions(listBox, "常用系统功能（直启）", 12, cachedPresets, slot, current, dialog);
        addOptions(listBox, "本机已安装应用（" + cachedApps.size() + " 个）", 14, cachedApps, slot, current, dialog);
        show(dialog, 640);
    }

    private void addOptions(LinearLayout listBox, String title, int margin,
                            List<TargetCatalog.TargetOption> options, KeySlot slot,
                            BindingStore.BoundInfo current, AlertDialog dialog) {
        listBox.addView(host.makeMiniGroupHeader(title, dp(margin)));
        for (TargetCatalog.TargetOption opt : options) {
            View row = makePickerRow(opt.label, opt.subtitle, opt.icon, slot.accentColor, isTargetBound(opt, current));
            row.setOnClickListener(v -> applySelection(slot, opt, current, dialog));
            listBox.addView(row);
        }
    }

    private boolean isTargetBound(TargetCatalog.TargetOption opt, BindingStore.BoundInfo current) {
        if (current == null || current.intentUri == null || current.intentUri.isEmpty()) return false;
        if (current.intentUri.equals(opt.intentUri)) return true;
        if (!opt.isPreset && opt.packageName != null && opt.packageName.equals(current.packageName)) {
            for (TargetCatalog.TargetOption p : cachedPresets) {
                if (current.intentUri.equals(p.intentUri)) return false;
            }
            return true;
        }
        return false;
    }

    private View makePickerRow(String title, String subtitle, Drawable icon, int focusColor, boolean isCurrent) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.setFocusable(true);
        row.setClickable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        row.setLayoutParams(lp);

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(isCurrent ? 0xFF102030 : 0xFF0B101B);
        normal.setCornerRadius(dp(11));
        normal.setStroke(dp(1), isCurrent ? focusColor : 0xFF1F2A3C);

        GradientDrawable focused = new GradientDrawable();
        focused.setColor(0xFF1E293D);
        focused.setCornerRadius(dp(11));
        focused.setStroke(dp(2), focusColor);

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_focused}, focused);
        sld.addState(new int[]{android.R.attr.state_pressed}, focused);
        sld.addState(new int[]{}, normal);
        row.setBackground(sld);

        if (icon != null) {
            ImageView iv = new ImageView(host);
            LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(34), dp(34));
            ivLp.rightMargin = dp(12);
            iv.setLayoutParams(ivLp);
            iv.setImageDrawable(icon);
            row.addView(iv);
        }

        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView t1 = new TextView(host);
        t1.setText(title);
        t1.setTextColor(0xFFF0F6FC);
        t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t1.setSingleLine(true);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t1);

        TextView t2 = new TextView(host);
        t2.setText(subtitle);
        t2.setTextColor(0xFF8B99AE);
        t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        t2.setSingleLine(true);
        t2.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t2);

        row.addView(col);

        if (isCurrent) {
            TextView tag = new TextView(host);
            tag.setText("当前绑定");
            tag.setTextColor(focusColor);
            tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tag.setTypeface(Typeface.DEFAULT_BOLD);
            tag.setPadding(dp(9), dp(4), dp(9), dp(4));
            GradientDrawable tagBg = new GradientDrawable();
            tagBg.setCornerRadius(dp(9));
            tagBg.setColor((focusColor & 0x00FFFFFF) | 0x2A000000);
            tagBg.setStroke(dp(1), focusColor);
            tag.setBackground(tagBg);
            LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tagLp.leftMargin = dp(10);
            tag.setLayoutParams(tagLp);
            row.addView(tag);
        }
        return row;
    }

    private void applySelection(KeySlot slot, TargetCatalog.TargetOption opt,
                                BindingStore.BoundInfo displayed, AlertDialog dialog) {
        if (!DeviceSettings.hasWriteSecureSettings(host)) {
            Toast.makeText(host, "缺少 WRITE_SECURE_SETTINGS 权限，请通过 ADB 授权", Toast.LENGTH_LONG).show();
            return;
        }
        KeyConfiguration.Result result = BindingStore.writeBound(host, slot, opt, displayed);
        dialog.dismiss();
        showWriteResult(result, "已更新：" + slot.title + " → " + opt.label);
    }

    void openWirelessAdbDialog() {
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

        final Boolean currentlyOn = DeviceSettings.isWirelessAdbEnabled(host);
        final Boolean autoBoot = DeviceSettings.isAutoWirelessAdbOnBoot(host);
        if (currentlyOn == null || autoBoot == null) {
            host.updateWirelessAdbBtn();
            Toast.makeText(host, "无线调试状态无法读取，请检查系统设置", Toast.LENGTH_LONG).show();
            return;
        }

        TextView sub = new TextView(host);
        sub.setText("当前状态：" + (currentlyOn ? "已开启" : "已关闭") + "  ·  开机自启：" + (autoBoot ? "已开启" : "已关闭"));
        sub.setTextColor(0xFF8B99AE);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(4), 0, dp(12));
        container.addView(sub);

        final AlertDialog dialog = createDialog(container);

        View toggleNowRow = makePickerRow(
                currentlyOn ? "关闭无线调试" : "立即开启无线调试",
                currentlyOn ? "关闭后将断开当前 ADB 连接" : "立即启用 ADB 无线调试端口",
                null,
                currentlyOn ? 0xFFFF6B6B : 0xFF3FD070,
                currentlyOn);
        toggleNowRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                toggleWirelessAdb(currentlyOn);
            }
        });
        container.addView(toggleNowRow);

        View bootRow = makePickerRow(
                autoBoot ? "开机自动保持无线调试：已开启" : "开机自动保持无线调试：已关闭",
                "电视重启联网后自动恢复无线调试，执行完即退出零后台",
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

    private void toggleWirelessAdb(boolean displayedOn) {
        if (!DeviceSettings.hasWriteSecureSettings(host)) {
            Toast.makeText(host, "缺少 WRITE_SECURE_SETTINGS 权限", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!Boolean.valueOf(displayedOn).equals(DeviceSettings.isWirelessAdbEnabled(host))) {
            host.updateWirelessAdbBtn();
            Toast.makeText(host, "无线调试状态已变更或无法读取，请重新确认", Toast.LENGTH_LONG).show();
            return;
        }
        if (!displayedOn) {
            if (DeviceSettings.setWirelessAdbEnabled(host, true)) {
                Toast.makeText(host, "无线调试已开启", Toast.LENGTH_SHORT).show();
                host.updateWirelessAdbBtn();
            } else {
                host.updateWirelessAdbBtn();
                Toast.makeText(host, "未能确认切换成功，请检查系统调试设置", Toast.LENGTH_LONG).show();
            }
            return;
        }
        AlertDialog confirm = new AlertDialog.Builder(host)
                .setTitle("确认关闭无线调试？")
                .setMessage("关闭后将断开当前 ADB 连接，后续如需再连需在本机或电视设置里重新开启。")
                .setPositiveButton("确认关闭", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (DeviceSettings.setWirelessAdbEnabled(host, false)) {
                            Toast.makeText(host, "无线调试已关闭", Toast.LENGTH_SHORT).show();
                            host.updateWirelessAdbBtn();
                        } else {
                            host.updateWirelessAdbBtn();
                            Toast.makeText(host, "未能确认关闭，请检查授权和系统调试设置", Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        track(confirm).show();
    }

    void openBackupDialog() {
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
            backup = BindingStore.readBackup(host);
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

        View saveRow = makePickerRow("💾 保存当前配置为备份", "将当前 5 颗按键绑定更新为备份快照", null, 0xFF3FD070, false);
        saveRow.setOnClickListener(v -> {
            dialog.dismiss();
            if (!DeviceSettings.hasWriteSecureSettings(host)) {
                Toast.makeText(host, "请先通过 ADB 授权", Toast.LENGTH_SHORT).show();
                return;
            }
            track(new AlertDialog.Builder(host)
                    .setTitle("保存当前按键配置？")
                    .setMessage("现有备份将被替换，当前未绑定的按键也会记录为空。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("保存", (d, which) -> {
                        boolean saved = BindingStore.saveCurrentAsBackup(host);
                        Toast.makeText(host, saved ? "已保存当前按键配置为备份" : "保存失败，原备份未替换",
                                Toast.LENGTH_LONG).show();
                    }).create()).show();
        });
        container.addView(saveRow);

        if (backup != null) {
            View restoreRow = makePickerRow("↺ 恢复已保存的备份", "回滚至上次保存的快捷键配置", null, 0xFF4DA3FF, false);
            restoreRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    confirmRestore();
                }
            });
            container.addView(restoreRow);
        }

        show(dialog, 560);
    }

    private void confirmRestore() {
        if (!DeviceSettings.hasWriteSecureSettings(host)) {
            Toast.makeText(host, "缺少 WRITE_SECURE_SETTINGS 权限", Toast.LENGTH_SHORT).show();
            return;
        }
        track(new AlertDialog.Builder(host)
                .setTitle("恢复按键配置？")
                .setMessage("备份时未绑定的按键也会恢复为空。")
                .setNegativeButton("取消", null)
                .setPositiveButton("恢复", (d, which) ->
                        showWriteResult(BindingStore.restoreBackup(host), "已恢复为保存的快捷键配置"))
                .create()).show();
    }
}
