package com.tclkey.mapper;

import android.app.Activity;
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

public class MainActivity extends Activity {

    private RemoteCanvasView remoteView;
    private LinearLayout slotListBox;
    private TextView permBadge;
    private Boolean displayedPermission;
    private TextView wirelessAdbBtn;
    private TextView backupBtn;
    private KeySlot lastFocusedSlot = KeySlot.RED;
    private String savedFooter;
    private MapperDialogs dialogs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        if (savedInstanceState != null) {
            savedFooter = savedInstanceState.getString("focusedFooter");
            String savedKey = savedInstanceState.getString("focusedKey");
            for (KeySlot slot : KeySlot.ALL) {
                if (slot.settingKey.equals(savedKey)) lastFocusedSlot = slot;
            }
        }
        dialogs = new MapperDialogs(this);
        setContentView(buildRootView());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (DeviceSettings.hasWriteSecureSettings(this)) {
            if (BindingStore.ensureInitialBackup(this)) {
                if (BindingStore.cleanupLegacy(this) != KeyConfiguration.Result.OK) {
                    Toast.makeText(this, "旧按键清理未完成，请检查当前按键配置", Toast.LENGTH_LONG).show();
                }
            } else {
                Toast.makeText(this, "备份不可用，已暂停改键。请检查备份管理", Toast.LENGTH_LONG).show();
            }
        }
        updatePermBadge();
        updateWirelessAdbBtn();
        dialogs.dismissStaleDialog();
        renderSlotList();
    }

    private String focusedFooter() {
        if (backupBtn.hasFocus()) return "backup";
        if (wirelessAdbBtn.hasFocus()) return "wireless";
        return null;
    }

    @Override
    protected void onPause() {
        savedFooter = focusedFooter();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putString("focusedKey", lastFocusedSlot.settingKey);
        state.putString("focusedFooter", savedFooter != null ? savedFooter : focusedFooter());
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onStop() {
        // A picker or confirmation refers to the state before we left the app.
        dialogs.dismiss();
        super.onStop();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU
                && event.getRepeatCount() == 0
                && !dialogs.isShowing()) {
            View row = slotListBox.getFocusedChild();
            if (row == null || row.getParent() != slotListBox || !(row.getTag() instanceof BindingStore.BoundInfo)) {
                return super.onKeyDown(keyCode, event);
            }
            BindingStore.BoundInfo info = BindingStore.readBound(this, lastFocusedSlot);
            if (!((BindingStore.BoundInfo) row.getTag()).matches(info)) {
                Toast.makeText(this, "绑定已改变，请核对后再测试", Toast.LENGTH_SHORT).show();
                renderSlotList();
                return true;
            }
            if (info.intentUri != null && !info.intentUri.isEmpty()) {
                Toast.makeText(this, "正在测试：" + info.label, Toast.LENGTH_SHORT).show();
                String err = TargetCatalog.launchIntentUri(this, info.intentUri);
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

    int dp(int v) {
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
        scroll.setFocusable(false);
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
                dialogs.openWirelessAdbDialog();
            }
        });
        footer.addView(wirelessAdbBtn);
        updateWirelessAdbBtn();

        backupBtn = makeActionButton("备份管理", 0xFF18202E, 0xFF4DA3FF);
        backupBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialogs.openBackupDialog();
            }
        });
        footer.addView(backupBtn);

        rightCol.addView(footer);
        root.addView(rightCol);
        return root;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // ADB permission changes do not always pause the activity. Refresh
        // only the indicator, without moving focus or running startup writes.
        if (hasFocus && permBadge != null) updatePermBadge();
    }

    void updatePermBadge() {
        boolean ok = DeviceSettings.hasWriteSecureSettings(this);
        if (displayedPermission != null && displayedPermission == ok) return;
        displayedPermission = ok;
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

    void renderSlotList() {
        renderSlotList(false);
    }

    void renderSlotList(boolean returnToBackup) {
        String footer = savedFooter != null ? savedFooter : focusedFooter();
        savedFooter = null;
        slotListBox.removeAllViews();
        PackageManager pm = getPackageManager();
        View toFocus = null;

        boolean first = true;
        boolean appGroup = false;
        for (KeySlot slot : KeySlot.ALL) {
            BindingStore.BoundInfo info = BindingStore.readBound(this, slot);
            if (first || appGroup != slot.inCustomKeyList) {
                appGroup = slot.inCustomKeyList;
                slotListBox.addView(makeMiniGroupHeader(appGroup ? "应用直达键" : "三色自定义键", first ? 0 : dp(10)));
                first = false;
            }
            View row = makeSlotRow(slot, info, pm);
            slotListBox.addView(row);
            if (slot == lastFocusedSlot) {
                toFocus = row;
                remoteView.setActiveSlot(slot, info.label);
            }
        }

        if (returnToBackup || "backup".equals(footer)) toFocus = backupBtn;
        else if ("wireless".equals(footer)) toFocus = wirelessAdbBtn;
        if (toFocus == null) return;
        final View target = toFocus;
        if (target.isAttachedToWindow()) {
            target.requestFocusFromTouch();
        } else {
            // Android can restore focus to the scroll container after onResume.
            target.post(() -> {
                if (!isFinishing() && !isDestroyed() && target.isAttachedToWindow() && !dialogs.isShowing()) {
                    target.requestFocusFromTouch();
                }
            });
        }
    }

    TextView makeMiniGroupHeader(String text, int topMargin) {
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

    private View makeSlotRow(final KeySlot slot,
                             final BindingStore.BoundInfo info, PackageManager pm) {
        LinearLayout row = new LinearLayout(this);
        row.setTag(info);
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
        Drawable d = TargetCatalog.resolveBoundIcon(pm, info);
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
                    lastFocusedSlot = slot;
                    remoteView.setActiveSlot(slot, info.label);
                }
            }
        });

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lastFocusedSlot = slot;
                dialogs.openPickerDialog(slot, info);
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

    void updateWirelessAdbBtn() {
        if (wirelessAdbBtn == null) return;
        WirelessSetting.Status status = DeviceSettings.wirelessStatus(this);
        Boolean autoBoot = DeviceSettings.isAutoWirelessAdbOnBoot(this);
        if (status == WirelessSetting.Status.UNAVAILABLE || autoBoot == null) {
            wirelessAdbBtn.setText("无线调试: 无法读取");
            wirelessAdbBtn.setTextColor(0xFFFFC56E);
        } else if (status == WirelessSetting.Status.MASTER_OFF || status == WirelessSetting.Status.MASTER_UNKNOWN) {
            wirelessAdbBtn.setText(status == WirelessSetting.Status.MASTER_OFF
                    ? "无线调试: 总开关关闭" : "无线调试: 总开关未知");
            wirelessAdbBtn.setTextColor(0xFFFFC56E);
        } else if (status == WirelessSetting.Status.ON && autoBoot) {
            wirelessAdbBtn.setText("无线调试: 开机常开");
            wirelessAdbBtn.setTextColor(0xFF5CE086);
        } else if (status == WirelessSetting.Status.ON) {
            wirelessAdbBtn.setText("无线调试: 已开启");
            wirelessAdbBtn.setTextColor(0xFF5CE086);
        } else {
            wirelessAdbBtn.setText(autoBoot ? "无线调试: 待开机自启" : "无线调试: 已关闭");
            wirelessAdbBtn.setTextColor(0xFFE6EDF3);
        }
    }
}
