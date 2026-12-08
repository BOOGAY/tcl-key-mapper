package com.tclkey.mapper;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * 1:1 vector illustration of the real TCL Q10L brushed-metal backlit remote
 * with vertically aligned 6-tooth gear, interactive bottom Voice/Mic button,
 * and unified font sizing for bilibili / 奇异果TV.
 */
public class RemoteCanvasView extends View {

    private int activeSlot = 0; // 0..5 matching KeyStore.SLOTS
    private String activeLabel = "";
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private static final int[] SLOT_COLORS = new int[] {
        0xFFFF4D42, // 0: 红键
        0xFF39D353, // 1: 绿键
        0xFF4C9BFF, // 2: 蓝键
        0xFFFB7299, // 3: bilibili
        0xFF2ED573, // 4: 奇异果TV
        0xFF38BDF8, // 5: 语音键（话筒）
    };

    public RemoteCanvasView(Context context) {
        super(context);
        strokePaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setActiveSlot(int index, String label) {
        this.activeSlot = Math.max(0, Math.min(SLOT_COLORS.length - 1, index));
        this.activeLabel = (label != null) ? label : "";
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        int accent = SLOT_COLORS[activeSlot];

        // 1. Ambient backlight halo behind remote
        float cx = w * 0.46f;
        float cy = h * 0.49f;
        float glowR = Math.min(w, h) * 0.56f;
        paint.setShader(new RadialGradient(
                cx, cy, glowR,
                new int[]{withAlpha(accent, 46), withAlpha(accent, 12), Color.TRANSPARENT},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, glowR, paint);
        paint.setShader(null);

        // 2. Real Q10L slim brushed-metal proportions
        float bodyH = h * 0.87f;
        float bodyW = Math.min(bodyH * 0.255f, w * 0.48f);
        float left = cx - bodyW / 2f;
        float top = (h - bodyH) / 2f - h * 0.01f;
        float right = left + bodyW;
        float bottom = top + bodyH;
        float radius = bodyW * 0.095f;

        // Right-side physical rockers
        float sideW = Math.max(4f, bodyW * 0.042f);
        drawSideKey(c, right - 1f, top + bodyH * 0.265f, right + sideW, top + bodyH * 0.405f);
        drawSideKey(c, right - 1f, top + bodyH * 0.455f, right + sideW * 0.85f, top + bodyH * 0.505f);

        // Drop shadow
        rect.set(left + bodyW * 0.06f, top + bodyH * 0.018f, right + bodyW * 0.08f, bottom + bodyH * 0.025f);
        paint.setColor(0x78000000);
        c.drawRoundRect(rect, radius, radius, paint);

        // Brushed titanium-silver metallic faceplate
        rect.set(left, top, right, bottom);
        paint.setShader(new LinearGradient(
                left, top, right, bottom,
                new int[]{0xFF63605E, 0xFF474443, 0xFF333131, 0xFF413E3D},
                new float[]{0f, 0.32f, 0.72f, 1f},
                Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, radius, radius, paint);
        paint.setShader(null);

        strokePaint.setStrokeWidth(Math.max(1.8f, bodyW * 0.015f));
        strokePaint.setColor(0x99E0DAD6);
        c.drawRoundRect(rect, radius, radius, strokePaint);

        float colL = left + bodyW * 0.22f;
        float colR = right - bodyW * 0.22f;
        float btnR = bodyW * 0.115f;
        float iconStroke = Math.max(1.8f, btnR * 0.115f);
        iconPaint.setStrokeWidth(iconStroke);
        iconPaint.setColor(0xFFF5F7FA);

        // 3. ROW 1: Single centered Power button
        float r1Y = top + bodyH * 0.052f;
        drawDarkCircleBase(c, cx, r1Y, btnR * 0.84f);
        drawPowerIcon(c, cx, r1Y, btnR * 0.44f);

        // 4. ROW 2: Mute (left) | LED slot (center) | Source (right)
        float r2Y = top + bodyH * 0.105f;
        drawDarkCircleBase(c, colL, r2Y, btnR);
        drawMuteIcon(c, colL, r2Y, btnR * 0.46f);

        rect.set(cx - bodyW * 0.042f, r2Y - 2.2f, cx + bodyW * 0.042f, r2Y + 2.2f);
        paint.setColor(0xFF1A1B1E);
        c.drawRoundRect(rect, 3f, 3f, paint);

        drawDarkCircleBase(c, colR, r2Y, btnR);
        drawSourceIcon(c, colR, r2Y, btnR * 0.46f);

        // 5. ROW 3: 3 ROUND COLOR-DOT CUSTOM KEYS (红 / 绿 / 蓝)
        float r3Y = top + bodyH * 0.180f;
        float[] colorXs = new float[] { colL, cx, colR };
        float activeBtnX = right;
        float activeBtnY = r3Y;

        for (int i = 0; i < 3; i++) {
            boolean isSel = (activeSlot == i);
            drawColorDotKey(c, colorXs[i], r3Y, btnR, SLOT_COLORS[i], isSel);
            if (isSel) {
                activeBtnX = colorXs[i] + btnR;
                activeBtnY = r3Y;
            }
        }

        // 6. ROW 4: Clean circular D-pad ring + center OK circle
        float dpadY = top + bodyH * 0.335f;
        float dpadOuterR = bodyW * 0.395f;
        float dpadInnerR = bodyW * 0.165f;

        paint.setShader(new LinearGradient(
                cx - dpadOuterR, dpadY - dpadOuterR, cx + dpadOuterR, dpadY + dpadOuterR,
                0xFF565352, 0xFF343232, Shader.TileMode.CLAMP));
        c.drawCircle(cx, dpadY, dpadOuterR, paint);
        paint.setShader(null);
        strokePaint.setStrokeWidth(1.5f);
        strokePaint.setColor(0x66FFFFFF);
        c.drawCircle(cx, dpadY, dpadOuterR, strokePaint);

        paint.setColor(0xFF423F3E);
        c.drawCircle(cx, dpadY, dpadInnerR, paint);
        strokePaint.setStrokeWidth(1.3f);
        strokePaint.setColor(0x77FFFFFF);
        c.drawCircle(cx, dpadY, dpadInnerR, strokePaint);

        // 7. ROW 5 & 6: Back/Menu (left), Vertical Vol +/- pill (center), Home/Settings (right)
        float r5Y = top + bodyH * 0.480f;
        float r6Y = top + bodyH * 0.550f;
        float navR = btnR * 0.94f;

        drawDarkCircleBase(c, colL, r5Y, navR);
        drawBackIcon(c, colL, r5Y, navR * 0.44f);

        drawDarkCircleBase(c, colL, r6Y, navR);
        drawMenuIcon(c, colL, r6Y, navR * 0.44f);

        drawDarkCircleBase(c, colR, r5Y, navR);
        drawHomeIcon(c, colR, r5Y, navR * 0.44f);

        drawDarkCircleBase(c, colR, r6Y, navR);
        drawSixToothGear(c, colR, r6Y, navR * 0.48f, iconPaint, path);

        // Center vertical Volume +/- pill
        float volW = btnR * 1.88f;
        float volTop = r5Y - navR * 1.0f;
        float volBot = r6Y + navR * 1.0f;
        rect.set(cx - volW / 2f, volTop, cx + volW / 2f, volBot);
        paint.setColor(0xFF282626);
        c.drawRoundRect(rect, volW / 2f, volW / 2f, paint);
        strokePaint.setStrokeWidth(1.2f);
        strokePaint.setColor(0x4CFFFFFF);
        c.drawRoundRect(rect, volW / 2f, volW / 2f, strokePaint);

        float pmR = navR * 0.36f;
        iconPaint.setColor(0xFFF5F7FA);
        c.drawLine(cx - pmR, r5Y, cx + pmR, r5Y, iconPaint);
        c.drawLine(cx, r5Y - pmR, cx, r5Y + pmR, iconPaint);
        c.drawLine(cx - pmR, r6Y, cx + pmR, r6Y, iconPaint);
        paint.setColor(0xBBFFFFFF);
        c.drawCircle(cx, (r5Y + r6Y) / 2f, 2.3f, paint);

        // 8. ROW 7: bilibili & 奇异果TV horizontal pills with UNIFIED exact font size
        float r7Y = top + bodyH * 0.625f;
        float pillW = bodyW * 0.405f;
        float pillH = bodyH * 0.044f;
        float pillGap = bodyW * 0.055f;
        float p1L = cx - pillGap / 2f - pillW;
        float p2L = cx + pillGap / 2f;

        float sharedTextSize = pillH * 0.44f;
        textPaint.setFakeBoldText(true);
        textPaint.setTextSize(sharedTextSize);
        float maxW = pillW * 0.82f;
        float widest = Math.max(textPaint.measureText("bilibili"), textPaint.measureText("奇异果TV"));
        if (widest > maxW && widest > 0f) {
            sharedTextSize = sharedTextSize * (maxW / widest);
        }

        boolean selBili = (activeSlot == 3);
        boolean selIqiyi = (activeSlot == 4);
        drawAppPillKey(c, p1L, r7Y - pillH / 2f, p1L + pillW, r7Y + pillH / 2f, "bilibili", sharedTextSize, SLOT_COLORS[3], selBili);
        drawAppPillKey(c, p2L, r7Y - pillH / 2f, p2L + pillW, r7Y + pillH / 2f, "奇异果TV", sharedTextSize, SLOT_COLORS[4], selIqiyi);
        if (selBili) {
            activeBtnX = p1L + pillW;
            activeBtnY = r7Y;
        } else if (selIqiyi) {
            activeBtnX = p2L + pillW;
            activeBtnY = r7Y;
        }

        // 9. ROW 8: Centered Voice/Mic button (now interactive slot #5!)
        float r8Y = top + bodyH * 0.692f;
        float micR = btnR * 0.92f;
        boolean selMic = (activeSlot == 5);
        if (selMic) {
            paint.setColor(withAlpha(SLOT_COLORS[5], 95));
            c.drawCircle(cx, r8Y, micR + 7f, paint);

            paint.setColor(SLOT_COLORS[5]);
            c.drawCircle(cx, r8Y, micR, paint);

            strokePaint.setStrokeWidth(2.6f);
            strokePaint.setColor(0xFFFFFFFF);
            c.drawCircle(cx, r8Y, micR + 1f, strokePaint);

            iconPaint.setColor(0xFF0A0D12);
            drawMicIcon(c, cx, r8Y, micR * 0.48f);
            iconPaint.setColor(0xFFF5F7FA);

            activeBtnX = cx + micR;
            activeBtnY = r8Y;
        } else {
            drawDarkCircleBase(c, cx, r8Y, micR);
            drawMicIcon(c, cx, r8Y, micR * 0.48f);
        }

        // 10. TCL wordmark near bottom
        textPaint.setColor(0xBBE2DDD9);
        textPaint.setTextSize(bodyW * 0.135f);
        textPaint.setFakeBoldText(true);
        c.drawText("TCL", cx, bottom - bodyH * 0.048f, textPaint);

        // 11. Glowing leader line from selected button toward right configuration list
        float lineEndX = w - bodyW * 0.04f;
        if (lineEndX > activeBtnX + 16f) {
            strokePaint.setStrokeWidth(2.4f);
            strokePaint.setColor(withAlpha(accent, 225));
            c.drawLine(activeBtnX + 6f, activeBtnY, lineEndX, activeBtnY, strokePaint);
            paint.setColor(accent);
            c.drawCircle(lineEndX, activeBtnY, 4.5f, paint);
        }

        if (!activeLabel.isEmpty()) {
            textPaint.setColor(0xFFDCE6F2);
            textPaint.setTextSize(Math.max(16f, bodyW * 0.115f));
            textPaint.setFakeBoldText(false);
            c.drawText("当前选中 · " + activeLabel, cx, bottom + Math.min(h * 0.052f, 30f), textPaint);
        }
    }

    /**
     * Smooth vertically-aligned 6-tooth gear matching IMG_4458.HEIC:
     * teeth centered at -90, -30, 30, 90, 150, 210 degrees (top & bottom teeth vertical).
     */
    public static void drawSixToothGear(Canvas c, float cx, float cy, float r, Paint p, Path path) {
        path.reset();
        float rOuter = r * 1.04f;
        float rInner = r * 0.72f;
        int steps = 24; // 6 teeth * 4 corners per tooth
        for (int i = 0; i < steps; i++) {
            int toothIdx = i / 4;
            int phase = i % 4;
            // Center of tooth at -90 + toothIdx * 60
            double centerDeg = -90.0 + toothIdx * 60.0;
            double angDeg;
            float rad;
            if (phase == 0) { angDeg = centerDeg - 11.0; rad = rOuter; }
            else if (phase == 1) { angDeg = centerDeg + 11.0; rad = rOuter; }
            else if (phase == 2) { angDeg = centerDeg + 19.0; rad = rInner; }
            else { angDeg = centerDeg + 41.0; rad = rInner; }
            double radAng = Math.toRadians(angDeg);
            float x = cx + (float) Math.cos(radAng) * rad;
            float y = cy + (float) Math.sin(radAng) * rad;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        c.drawPath(path, p);
        c.drawCircle(cx, cy, r * 0.34f, p);
    }

    private void drawPowerIcon(Canvas c, float cx, float cy, float r) {
        rect.set(cx - r, cy - r, cx + r, cy + r);
        c.drawArc(rect, -55f, 290f, false, iconPaint);
        c.drawLine(cx, cy - r * 1.15f, cx, cy - r * 0.10f, iconPaint);
    }

    private void drawMuteIcon(Canvas c, float cx, float cy, float r) {
        path.reset();
        path.moveTo(cx - r * 0.85f, cy - r * 0.35f);
        path.lineTo(cx - r * 0.35f, cy - r * 0.35f);
        path.lineTo(cx + r * 0.25f, cy - r * 0.82f);
        path.lineTo(cx + r * 0.25f, cy + r * 0.82f);
        path.lineTo(cx - r * 0.35f, cy + r * 0.35f);
        path.lineTo(cx - r * 0.85f, cy + r * 0.35f);
        path.close();
        c.drawPath(path, iconPaint);
        c.drawLine(cx - r * 0.78f, cy - r * 0.78f, cx + r * 0.82f, cy + r * 0.82f, iconPaint);
    }

    private void drawSourceIcon(Canvas c, float cx, float cy, float r) {
        path.reset();
        path.moveTo(cx - r * 0.65f, cy - r * 0.45f);
        path.lineTo(cx - r * 0.65f, cy - r * 0.72f);
        path.lineTo(cx + r * 0.85f, cy - r * 0.72f);
        path.lineTo(cx + r * 0.85f, cy + r * 0.72f);
        path.lineTo(cx - r * 0.65f, cy + r * 0.72f);
        path.lineTo(cx - r * 0.65f, cy + r * 0.45f);
        c.drawPath(path, iconPaint);
        c.drawLine(cx - r * 0.92f, cy, cx + r * 0.28f, cy, iconPaint);
        c.drawLine(cx - r * 0.05f, cy - r * 0.34f, cx + r * 0.28f, cy, iconPaint);
        c.drawLine(cx - r * 0.05f, cy + r * 0.34f, cx + r * 0.28f, cy, iconPaint);
    }

    private void drawBackIcon(Canvas c, float cx, float cy, float r) {
        float topY = cy - r * 0.32f;
        float botY = cy + r * 0.56f;
        float arcR = (botY - topY) / 2f;
        float rightX = cx + r * 0.40f;
        c.drawLine(cx - r * 0.68f, topY, rightX, topY, iconPaint);
        rect.set(rightX - arcR, topY, rightX + arcR, botY);
        c.drawArc(rect, -90f, 180f, false, iconPaint);
        c.drawLine(rightX, botY, cx - r * 0.55f, botY, iconPaint);
        c.drawLine(cx - r * 0.30f, topY - r * 0.36f, cx - r * 0.68f, topY, iconPaint);
        c.drawLine(cx - r * 0.30f, topY + r * 0.36f, cx - r * 0.68f, topY, iconPaint);
    }

    private void drawMenuIcon(Canvas c, float cx, float cy, float r) {
        float w = r * 0.82f;
        float dy = r * 0.55f;
        c.drawLine(cx - w, cy - dy, cx + w, cy - dy, iconPaint);
        c.drawLine(cx - w, cy, cx + w, cy, iconPaint);
        c.drawLine(cx - w, cy + dy, cx + w, cy + dy, iconPaint);
    }

    private void drawHomeIcon(Canvas c, float cx, float cy, float r) {
        path.reset();
        path.moveTo(cx, cy - r * 0.88f);
        path.lineTo(cx + r * 0.84f, cy - r * 0.14f);
        path.lineTo(cx + r * 0.84f, cy + r * 0.78f);
        path.lineTo(cx - r * 0.84f, cy + r * 0.78f);
        path.lineTo(cx - r * 0.84f, cy - r * 0.14f);
        path.close();
        c.drawPath(path, iconPaint);
        c.drawLine(cx - r * 0.22f, cy + r * 0.78f, cx - r * 0.22f, cy + r * 0.24f, iconPaint);
        c.drawLine(cx - r * 0.22f, cy + r * 0.24f, cx + r * 0.22f, cy + r * 0.24f, iconPaint);
        c.drawLine(cx + r * 0.22f, cy + r * 0.24f, cx + r * 0.22f, cy + r * 0.78f, iconPaint);
    }

    private void drawMicIcon(Canvas c, float cx, float cy, float r) {
        float cw = r * 0.34f;
        rect.set(cx - cw, cy - r * 0.88f, cx + cw, cy + r * 0.12f);
        c.drawRoundRect(rect, cw, cw, iconPaint);
        float ur = r * 0.62f;
        rect.set(cx - ur, cy - r * 0.56f, cx + ur, cy + r * 0.44f);
        c.drawArc(rect, 0f, 180f, false, iconPaint);
        c.drawLine(cx, cy + r * 0.44f, cx, cy + r * 0.88f, iconPaint);
        c.drawLine(cx - r * 0.38f, cy + r * 0.88f, cx + r * 0.38f, cy + r * 0.88f, iconPaint);
    }

    private void drawSideKey(Canvas c, float l, float t, float r, float b) {
        rect.set(l, t, r, b);
        paint.setColor(0xFF7D7875);
        c.drawRoundRect(rect, 3f, 3f, paint);
    }

    private void drawDarkCircleBase(Canvas c, float cx, float cy, float r) {
        paint.setColor(0xFF282626);
        c.drawCircle(cx, cy, r, paint);
        strokePaint.setStrokeWidth(1.2f);
        strokePaint.setColor(0x4CFFFFFF);
        c.drawCircle(cx, cy, r, strokePaint);
    }

    private void drawColorDotKey(Canvas c, float cx, float cy, float r, int dotColor, boolean selected) {
        if (selected) {
            paint.setColor(withAlpha(dotColor, 95));
            c.drawCircle(cx, cy, r + 7f, paint);

            paint.setColor(0xFF2E2C2C);
            c.drawCircle(cx, cy, r, paint);

            strokePaint.setStrokeWidth(2.8f);
            strokePaint.setColor(0xFFFFFFFF);
            c.drawCircle(cx, cy, r + 1f, strokePaint);

            paint.setColor(dotColor);
            c.drawCircle(cx, cy, r * 0.46f, paint);
        } else {
            drawDarkCircleBase(c, cx, cy, r);
            paint.setColor(dotColor);
            c.drawCircle(cx, cy, r * 0.36f, paint);
        }
    }

    private void drawAppPillKey(Canvas c, float l, float t, float r, float b, String text, float textSize, int accent, boolean selected) {
        float rad = (b - t) * 0.5f;
        float cx = (l + r) / 2f;
        float cy = (t + b) / 2f;

        if (selected) {
            paint.setColor(withAlpha(accent, 90));
            rect.set(l - 6f, t - 6f, r + 6f, b + 6f);
            c.drawRoundRect(rect, rad + 5f, rad + 5f, paint);

            paint.setColor(accent);
            rect.set(l, t, r, b);
            c.drawRoundRect(rect, rad, rad, paint);

            strokePaint.setStrokeWidth(2.4f);
            strokePaint.setColor(0xFFFFFFFF);
            c.drawRoundRect(rect, rad, rad, strokePaint);

            textPaint.setColor(0xFF0A0D12);
        } else {
            paint.setColor(0xFF282626);
            rect.set(l, t, r, b);
            c.drawRoundRect(rect, rad, rad, paint);

            strokePaint.setStrokeWidth(1.2f);
            strokePaint.setColor(0x4CFFFFFF);
            c.drawRoundRect(rect, rad, rad, strokePaint);

            textPaint.setColor(0xFFF5F7FA);
        }

        textPaint.setTextSize(textSize);
        textPaint.setFakeBoldText(true);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        c.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
