package com.tclkey.mapper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private RemoteCanvasView remoteView;
    private LinearLayout slotListBox;
    private TextView permBadge;
    private TextView wirelessAdbBtn;
    private List<KeyStore.TargetOption> cachedPresets;
    private List<KeyStore.TargetOption> cachedApps;
    private int lastFocusedSlot = 0;
    private AlertDialog activeDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        KeyStore.cleanupLegacyVoiceState(this);
        KeyStore.ensureInitialBackup(this);
        cachedPresets = KeyStore.buildPresets(this);
        cachedApps = KeyStore.loadInstalledApps(this);

        setContentView(buildRootView());
        renderSlotList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        cachedApps = KeyStore.loadInstalledApps(this);
        updatePermBadge();
        updateWirelessAdbBtn();
        renderSlotList();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU
                && event.getRepeatCount() == 0
                && (activeDialog == null || !activeDialog.isShowing())) {
            int idx = Math.max(0, Math.min(lastFocusedSlot, KeyStore.SLOTS.length - 1));
            KeyStore.BoundInfo info = KeyStore.readBound(this, KeyStore.SLOTS[idx]);
            if (info.intentUri != null && !info.intentUri.isEmpty()) {
                Toast.makeText(this, "正在测试：" + info.label, Toast.LENGTH_SHORT).show();
                String err = KeyStore.launchIntentUri(this, info.intentUri);
                if (err != null) {
                    Toast.makeText(this, err, Toast.LENGTH_LONG).show();
                }
            } else {
                Toast.makeText(this, "当前按键暂未绑定目标", Toast.LENGTH_SHORT).show();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private View buildRootView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF0E1525, 0xFF090D16, 0xFF06080E});
        root.setBackground(bg);
        root.setPadding(dp(28), dp(24), dp(42), dp(24));

        // LEFT: Sleek TCL Remote Control Illustration
        remoteView = new RemoteCanvasView(this);
        LinearLayout.LayoutParams remLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.40f);
        remLp.rightMargin = dp(18);
        remoteView.setLayoutParams(remLp);
        root.addView(remoteView);

        // RIGHT: Header + Interactive Key Cards + Bottom Actions
        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.60f);
        rightCol.setLayoutParams(rLp);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("遥控器快捷按键");
        title.setTextColor(0xFFF5F8FC);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("上下选择按键 · 按确认键更改 · 按菜单键直接测试");
        subtitle.setTextColor(0xFF8B99AE);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subtitle.setPadding(0, dp(3), 0, 0);
        titleCol.addView(subtitle);

        header.addView(titleCol);

        permBadge = new TextView(this);
        permBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        permBadge.setPadding(dp(12), dp(5), dp(12), dp(5));
        header.addView(permBadge);
        updatePermBadge();

        rightCol.addView(header);

        // Scrollable slot list
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        sLp.topMargin = dp(16);
        scroll.setLayoutParams(sLp);

        slotListBox = new LinearLayout(this);
        slotListBox.setOrientation(LinearLayout.VERTICAL);
        slotListBox.setClipChildren(false);
        slotListBox.setClipToPadding(false);
        slotListBox.setPadding(dp(4), dp(4), dp(4), dp(4));
        scroll.addView(slotListBox);
        rightCol.addView(scroll);

        // Footer bar
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = dp(12);
        footer.setLayoutParams(fLp);

        TextView footHint = new TextView(this);
        footHint.setText("原生直启 · 无需小T · 改完退出零后台");
        footHint.setTextColor(0xFF6B788D);
        footHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        footHint.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        footer.addView(footHint);

        wirelessAdbBtn = makeActionButton("无线调试: 检测中", 0xFF18202E, 0xFF3FD070);
        LinearLayout.LayoutParams adbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        adbLp.rightMargin = dp(10);
        wirelessAdbBtn.setLayoutParams(adbLp);
        wirelessAdbBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openWirelessAdbDialog();
            }
        });
        footer.addView(wirelessAdbBtn);
        updateWirelessAdbBtn();

        TextView backupBtn = makeActionButton("备份管理", 0xFF18202E, 0xFF4DA3FF);
        backupBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openBackupDialog();
            }
        });
        footer.addView(backupBtn);

        rightCol.addView(footer);
        root.addView(rightCol);
        return root;
    }

    private void updatePermBadge() {
        boolean ok = KeyStore.hasWriteSecureSettings(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        if (ok) {
            bg.setColor(0xFF11291D);
            bg.setStroke(dp(1), 0xFF3FD070);
            permBadge.setText("● 已授权");
            permBadge.setTextColor(0xFF5CE086);
        } else {
            bg.setColor(0xFF311E0B);
            bg.setStroke(dp(1), 0xFFF5B83D);
            permBadge.setText("● 需 ADB 授权");
            permBadge.setTextColor(0xFFF5B83D);
        }
        permBadge.setBackground(bg);
    }

    private void renderSlotList() {
        slotListBox.removeAllViews();
        PackageManager pm = getPackageManager();
        View toFocus = null;

        lastFocusedSlot = Math.max(0, Math.min(lastFocusedSlot, KeyStore.SLOTS.length - 1));
        for (int i = 0; i < KeyStore.SLOTS.length; i++) {
            final int slotIndex = i;
            final KeyStore.KeySlot slot = KeyStore.SLOTS[i];
            final KeyStore.BoundInfo info = KeyStore.readBound(this, slot);

            if (i == 0) {
                slotListBox.addView(makeMiniGroupHeader("三色自定义键", 0));
            } else if (i == 3) {
                slotListBox.addView(makeMiniGroupHeader("应用直达键", dp(10)));
            }

            View row = makeSlotRow(slotIndex, slot, info, pm);
            slotListBox.addView(row);
            if (i == lastFocusedSlot) {
                toFocus = row;
            }
        }

        KeyStore.BoundInfo activeInfo = KeyStore.readBound(this, KeyStore.SLOTS[lastFocusedSlot]);
        remoteView.setActiveSlot(lastFocusedSlot, activeInfo.label);

        if (toFocus != null) {
            toFocus.requestFocus();
        }
    }

    private TextView makeMiniGroupHeader(String text, int topMargin) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFF7C8AA1);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMargin;
        lp.bottomMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private View makeSlotRow(final int index, final KeyStore.KeySlot slot,
                             final KeyStore.BoundInfo info, PackageManager pm) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(18), dp(12));
        row.setFocusable(true);
        row.setClickable(true);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        row.setLayoutParams(lp);
        row.setBackground(makeRowBackground(slot.accentColor));

        // Left colored key badge matching the remote button
        TextView keyPill = new TextView(this);
        keyPill.setText(slot.badge);
        keyPill.setTextColor(0xFFFFFFFF);
        keyPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        keyPill.setTypeface(Typeface.DEFAULT_BOLD);
        keyPill.setGravity(Gravity.CENTER);
        keyPill.setPadding(dp(10), dp(5), dp(10), dp(5));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(12));
        pillBg.setColor((slot.accentColor & 0x00FFFFFF) | 0x44000000);
        pillBg.setStroke(dp(1), slot.accentColor);
        keyPill.setBackground(pillBg);
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.rightMargin = dp(14);
        keyPill.setLayoutParams(pillLp);
        row.addView(keyPill);

        // App / preset icon (uses clean custom vector badges for system presets)
        ImageView iconView = new ImageView(this);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        icLp.rightMargin = dp(14);
        iconView.setLayoutParams(icLp);
        Drawable d = KeyStore.resolveBoundIcon(pm, info);
        if (d != null) {
            iconView.setImageDrawable(d);
        } else {
            GradientDrawable ph = new GradientDrawable();
            ph.setCornerRadius(dp(8));
            ph.setColor(0xFF1F2838);
            iconView.setBackground(ph);
        }
        row.addView(iconView);

        // Target name & detail
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView nameTv = new TextView(this);
        nameTv.setText(info.label);
        nameTv.setTextColor(0xFFFFFFFF);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        nameTv.setTypeface(Typeface.DEFAULT_BOLD);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(nameTv);

        TextView detailTv = new TextView(this);
        detailTv.setText(slot.title + "  ·  " + info.detail);
        detailTv.setTextColor(0xFF8B99AE);
        detailTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        detailTv.setSingleLine(true);
        detailTv.setEllipsize(TextUtils.TruncateAt.END);
        detailTv.setPadding(0, dp(2), 0, 0);
        col.addView(detailTv);

        row.addView(col);

        // Right chevron
        TextView arrow = new TextView(this);
        arrow.setText("更改 ›");
        arrow.setTextColor(slot.accentColor);
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        arrow.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(arrow);

        row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                v.animate().scaleX(hasFocus ? 1.02f : 1.0f).scaleY(hasFocus ? 1.02f : 1.0f).setDuration(110).start();
                if (hasFocus) {
                    lastFocusedSlot = index;
                    remoteView.setActiveSlot(index, info.label);
                }
            }
        });

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lastFocusedSlot = index;
                openPickerDialog(slot, info);
            }
        });
        return row;
    }

    private Drawable makeRowBackground(int accentColor) {
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(0xB8141B29);
        normal.setCornerRadius(dp(14));
        normal.setStroke(dp(1), 0xFF232E42);

        GradientDrawable focused = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF1F2B40, 0xFF172033});
        focused.setCornerRadius(dp(14));
        focused.setStroke(dp(2), accentColor);

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_focused}, focused);
        sld.addState(new int[]{android.R.attr.state_pressed}, focused);
        sld.addState(new int[]{}, normal);
        return sld;
    }

    private TextView makeActionButton(String text, int bgColor, int focusStroke) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setTextColor(0xFFE6EDF3);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setPadding(dp(14), dp(8), dp(14), dp(8));
        btn.setFocusable(true);
        btn.setClickable(true);

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(bgColor);
        normal.setCornerRadius(dp(10));
        normal.setStroke(dp(1), 0xFF283449);

        GradientDrawable focused = new GradientDrawable();
        focused.setColor(0xFF233047);
        focused.setCornerRadius(dp(10));
        focused.setStroke(dp(2), focusStroke);

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_focused}, focused);
        sld.addState(new int[]{android.R.attr.state_pressed}, focused);
        sld.addState(new int[]{}, normal);
        btn.setBackground(sld);
        return btn;
    }

    private void openPickerDialog(final KeyStore.KeySlot slot, final KeyStore.BoundInfo current) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable dlgBg = new GradientDrawable();
        dlgBg.setColor(0xFF111827);
        dlgBg.setCornerRadius(dp(18));
        dlgBg.setStroke(dp(1), 0xFF2B384F);
        container.setBackground(dlgBg);
        container.setPadding(dp(26), dp(22), dp(26), dp(22));

        TextView head = new TextView(this);
        head.setText(slot.title);
        head.setTextColor(0xFFFFFFFF);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        container.addView(head);

        TextView curLine = new TextView(this);
        curLine.setText("当前绑定：" + current.label + "  ·  " + current.detail);
        curLine.setTextColor(0xFF8B99AE);
        curLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        curLine.setPadding(0, dp(4), 0, dp(14));
        container.addView(curLine);

        ScrollView scroll = new ScrollView(this);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360));
        scroll.setLayoutParams(sLp);

        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox);
        container.addView(scroll);

        final AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
                .setView(container)
                .create();
        activeDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (activeDialog == dialog) activeDialog = null;
            }
        });

        if (current.intentUri != null && !current.intentUri.isEmpty()) {
            View testRow = makePickerRow("▶ 立即测试当前绑定", "直接试启：" + current.label, null, 0xFF3FD070, false);
            testRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    String err = KeyStore.launchIntentUri(MainActivity.this, current.intentUri);
                    if (err != null) {
                        Toast.makeText(MainActivity.this, err, Toast.LENGTH_LONG).show();
                    }
                }
            });
            listBox.addView(testRow);
        }

        listBox.addView(makeMiniGroupHeader("常用系统功能（直启）", dp(12)));
        for (final KeyStore.TargetOption opt : cachedPresets) {
            boolean isCurrent = isTargetBound(opt, current);
            View row = makePickerRow(opt.label, opt.subtitle, opt.icon, slot.accentColor, isCurrent);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applySelection(slot, opt, dialog);
                }
            });
            listBox.addView(row);
        }

        listBox.addView(makeMiniGroupHeader("本机已安装应用（" + cachedApps.size() + " 个）", dp(14)));
        for (final KeyStore.TargetOption opt : cachedApps) {
            boolean isCurrent = isTargetBound(opt, current);
            View row = makePickerRow(opt.label, opt.subtitle, opt.icon, slot.accentColor, isCurrent);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applySelection(slot, opt, dialog);
                }
            });
            listBox.addView(row);
        }

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(dp(640), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private boolean isTargetBound(KeyStore.TargetOption opt, KeyStore.BoundInfo current) {
        if (current == null || current.intentUri == null || current.intentUri.isEmpty()) return false;
        if (current.intentUri.equals(opt.intentUri)) return true;
        if (!opt.isPreset && opt.packageName != null && opt.packageName.equals(current.packageName)) {
            for (KeyStore.TargetOption p : cachedPresets) {
                if (current.intentUri.equals(p.intentUri)) return false;
            }
            return true;
        }
        return false;
    }

    private View makePickerRow(String title, String subtitle, Drawable icon, int focusColor, boolean isCurrent) {
        LinearLayout row = new LinearLayout(this);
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
            ImageView iv = new ImageView(this);
            LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(34), dp(34));
            ivLp.rightMargin = dp(12);
            iv.setLayoutParams(ivLp);
            iv.setImageDrawable(icon);
            row.addView(iv);
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView t1 = new TextView(this);
        t1.setText(title);
        t1.setTextColor(0xFFF0F6FC);
        t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t1.setSingleLine(true);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText(subtitle);
        t2.setTextColor(0xFF8B99AE);
        t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        t2.setSingleLine(true);
        t2.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t2);

        row.addView(col);

        if (isCurrent) {
            TextView tag = new TextView(this);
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

    private void applySelection(KeyStore.KeySlot slot, KeyStore.TargetOption opt, AlertDialog dialog) {
        if (!KeyStore.hasWriteSecureSettings(this)) {
            Toast.makeText(this, "缺少 WRITE_SECURE_SETTINGS 权限，请通过 ADB 授权", Toast.LENGTH_LONG).show();
            return;
        }
        boolean ok = KeyStore.writeBound(this, slot, opt);
        dialog.dismiss();
        if (ok) {
            Toast.makeText(this, "已更新：" + slot.title + " → " + opt.label, Toast.LENGTH_SHORT).show();
            renderSlotList();
        } else {
            Toast.makeText(this, "写入失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateWirelessAdbBtn() {
        if (wirelessAdbBtn == null) return;
        boolean on = KeyStore.isWirelessAdbEnabled(this);
        boolean autoBoot = KeyStore.isAutoWirelessAdbOnBoot(this);
        if (on && autoBoot) {
            wirelessAdbBtn.setText("无线调试: 开机常开");
            wirelessAdbBtn.setTextColor(0xFF5CE086);
        } else if (on) {
            wirelessAdbBtn.setText("无线调试: 已开启");
            wirelessAdbBtn.setTextColor(0xFF5CE086);
        } else {
            wirelessAdbBtn.setText(autoBoot ? "无线调试: 待开机自启" : "无线调试: 已关闭");
            wirelessAdbBtn.setTextColor(0xFFE6EDF3);
        }
    }

    private void openWirelessAdbDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable dlgBg = new GradientDrawable();
        dlgBg.setColor(0xFF111827);
        dlgBg.setCornerRadius(dp(18));
        dlgBg.setStroke(dp(1), 0xFF2B384F);
        container.setBackground(dlgBg);
        container.setPadding(dp(26), dp(22), dp(26), dp(22));

        TextView head = new TextView(this);
        head.setText("无线调试设置");
        head.setTextColor(0xFFFFFFFF);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        container.addView(head);

        final boolean currentlyOn = KeyStore.isWirelessAdbEnabled(this);
        final boolean autoBoot = KeyStore.isAutoWirelessAdbOnBoot(this);

        TextView sub = new TextView(this);
        sub.setText("当前状态：" + (currentlyOn ? "已开启" : "已关闭") + "  ·  开机自启：" + (autoBoot ? "已开启" : "已关闭"));
        sub.setTextColor(0xFF8B99AE);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(4), 0, dp(12));
        container.addView(sub);

        final AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
                .setView(container)
                .create();
        activeDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (activeDialog == dialog) activeDialog = null;
            }
        });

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
                toggleWirelessAdb();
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
                KeyStore.setAutoWirelessAdbOnBoot(MainActivity.this, next);
                dialog.dismiss();
                updateWirelessAdbBtn();
                Toast.makeText(MainActivity.this,
                        next ? "已开启：每次开机自动恢复无线调试" : "已关闭开机自动开启无线调试",
                        Toast.LENGTH_SHORT).show();
            }
        });
        container.addView(bootRow);

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(dp(580), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void toggleWirelessAdb() {
        if (!KeyStore.hasWriteSecureSettings(this)) {
            Toast.makeText(this, "缺少 WRITE_SECURE_SETTINGS 权限", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean currentlyOn = KeyStore.isWirelessAdbEnabled(this);
        if (!currentlyOn) {
            if (KeyStore.setWirelessAdbEnabled(this, true)) {
                Toast.makeText(this, "无线调试已开启", Toast.LENGTH_SHORT).show();
                updateWirelessAdbBtn();
            } else {
                Toast.makeText(this, "切换失败", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        AlertDialog confirm = new AlertDialog.Builder(this)
                .setTitle("确认关闭无线调试？")
                .setMessage("关闭后将断开当前 ADB 连接，后续如需再连需在本机或电视设置里重新开启。")
                .setPositiveButton("确认关闭", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (KeyStore.setWirelessAdbEnabled(MainActivity.this, false)) {
                            Toast.makeText(MainActivity.this, "无线调试已关闭", Toast.LENGTH_SHORT).show();
                            updateWirelessAdbBtn();
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        activeDialog = confirm;
        confirm.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (activeDialog == confirm) activeDialog = null;
            }
        });
        confirm.show();
    }

    private void openBackupDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable dlgBg = new GradientDrawable();
        dlgBg.setColor(0xFF111827);
        dlgBg.setCornerRadius(dp(18));
        dlgBg.setStroke(dp(1), 0xFF2B384F);
        container.setBackground(dlgBg);
        container.setPadding(dp(26), dp(22), dp(26), dp(22));

        TextView head = new TextView(this);
        head.setText("备份管理");
        head.setTextColor(0xFFFFFFFF);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        container.addView(head);

        long ts = KeyStore.getBackupTimestamp(this);
        String tsText = ts > 0
                ? ("上次保存：" + new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date(ts)))
                : (KeyStore.hasBackup(this) ? "已有初始默认备份" : "暂无备份快照");
        TextView sub = new TextView(this);
        sub.setText(tsText);
        sub.setTextColor(0xFF8B99AE);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(4), 0, dp(12));
        container.addView(sub);

        final AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
                .setView(container)
                .create();
        activeDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (activeDialog == dialog) activeDialog = null;
            }
        });

        View saveRow = makePickerRow("💾 保存当前配置为备份", "将当前 5 颗按键绑定更新为备份快照", null, 0xFF3FD070, false);
        saveRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                KeyStore.saveCurrentAsBackup(MainActivity.this);
                dialog.dismiss();
                Toast.makeText(MainActivity.this, "已保存当前 5 键配置为备份", Toast.LENGTH_SHORT).show();
            }
        });
        container.addView(saveRow);

        if (KeyStore.hasBackup(this)) {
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

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(dp(560), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void confirmRestore() {
        if (!KeyStore.hasWriteSecureSettings(this)) {
            Toast.makeText(this, "缺少 WRITE_SECURE_SETTINGS 权限", Toast.LENGTH_SHORT).show();
            return;
        }
        if (KeyStore.restoreBackup(this)) {
            Toast.makeText(this, "已恢复为保存的快捷键配置", Toast.LENGTH_SHORT).show();
            renderSlotList();
        } else {
            Toast.makeText(this, "没有找到可恢复的备份", Toast.LENGTH_SHORT).show();
        }
    }
}
