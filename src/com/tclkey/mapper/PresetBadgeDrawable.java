package com.tclkey.mapper;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Clean, cohesive vector badge icons for system presets (replaces ugly internal system icons). */
final class PresetBadgeDrawable extends Drawable {
    private final String kind;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();

    public PresetBadgeDrawable(String kind) {
        this.kind = kind;
        fgPaint.setColor(0xFFFFFFFF);
        fgPaint.setTextAlign(Paint.Align.CENTER);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setColor(0xFFFFFFFF);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) return;

        int c1 = 0xFF2563EB, c2 = 0xFF1D4ED8;
        if (kind.startsWith("H") && kind.length() == 2) { c1 = 0xFF0EA5E9; c2 = 0xFF0369A1; }
        else if ("SRC".equals(kind)) { c1 = 0xFF06B6D4; c2 = 0xFF0E7490; }
        else if ("BOOST".equals(kind)) { c1 = 0xFF10B981; c2 = 0xFF047857; }
        else if ("HIST".equals(kind)) { c1 = 0xFF8B5CF6; c2 = 0xFF6D28D9; }
        else if ("TASK".equals(kind)) { c1 = 0xFF3B82F6; c2 = 0xFF1E40AF; }
        else if ("MEDIA".equals(kind)) { c1 = 0xFFF97316; c2 = 0xFFC2410C; }
        else if ("PIC".equals(kind)) { c1 = 0xFFF59E0B; c2 = 0xFFD97706; }
        else if ("GEAR".equals(kind)) { c1 = 0xFF64748B; c2 = 0xFF334155; }
        else if ("WIFI".equals(kind)) { c1 = 0xFF0284C7; c2 = 0xFF0369A1; }
        else if ("SOUND".equals(kind)) { c1 = 0xFFEC4899; c2 = 0xFFBE185D; }

        rf.set(b.left, b.top, b.right, b.bottom);
        bgPaint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, c1, c2, Shader.TileMode.CLAMP));
        c.drawRoundRect(rf, w * 0.24f, h * 0.24f, bgPaint);

        float cx = b.exactCenterX();
        float cy = b.exactCenterY();
        strokePaint.setStrokeWidth(Math.max(2f, w * 0.065f));

        if ("APPS".equals(kind)) {
            float s = w * 0.20f;
            float g = w * 0.08f;
            float r = s * 0.28f;
            rf.set(cx - g / 2f - s, cy - g / 2f - s, cx - g / 2f, cy - g / 2f);
            c.drawRoundRect(rf, r, r, fgPaint);
            rf.set(cx + g / 2f, cy - g / 2f - s, cx + g / 2f + s, cy - g / 2f);
            c.drawRoundRect(rf, r, r, fgPaint);
            rf.set(cx - g / 2f - s, cy + g / 2f, cx - g / 2f, cy + g / 2f + s);
            c.drawRoundRect(rf, r, r, fgPaint);
            rf.set(cx + g / 2f, cy + g / 2f, cx + g / 2f + s, cy + g / 2f + s);
            c.drawRoundRect(rf, r, r, fgPaint);
        } else if ("SRC".equals(kind)) {
            float r = w * 0.26f;
            path.reset();
            path.moveTo(cx - r * 0.65f, cy - r * 0.45f);
            path.lineTo(cx - r * 0.65f, cy - r * 0.72f);
            path.lineTo(cx + r * 0.85f, cy - r * 0.72f);
            path.lineTo(cx + r * 0.85f, cy + r * 0.72f);
            path.lineTo(cx - r * 0.65f, cy + r * 0.72f);
            path.lineTo(cx - r * 0.65f, cy + r * 0.45f);
            c.drawPath(path, strokePaint);
            c.drawLine(cx - r * 0.92f, cy, cx + r * 0.28f, cy, strokePaint);
            c.drawLine(cx - r * 0.05f, cy - r * 0.34f, cx + r * 0.28f, cy, strokePaint);
            c.drawLine(cx - r * 0.05f, cy + r * 0.34f, cx + r * 0.28f, cy, strokePaint);
        } else if ("BOOST".equals(kind)) {
            // Crisp lightning bolt
            float r = w * 0.28f;
            path.reset();
            path.moveTo(cx + r * 0.15f, cy - r * 0.95f);
            path.lineTo(cx - r * 0.65f, cy + r * 0.10f);
            path.lineTo(cx - r * 0.05f, cy + r * 0.10f);
            path.lineTo(cx - r * 0.20f, cy + r * 0.95f);
            path.lineTo(cx + r * 0.65f, cy - r * 0.12f);
            path.lineTo(cx + r * 0.05f, cy - r * 0.12f);
            path.close();
            c.drawPath(path, fgPaint);
        } else if ("HIST".equals(kind)) {
            // Crisp clock icon
            float r = w * 0.27f;
            c.drawCircle(cx, cy, r, strokePaint);
            c.drawLine(cx, cy, cx, cy - r * 0.52f, strokePaint);
            c.drawLine(cx, cy, cx + r * 0.42f, cy + r * 0.26f, strokePaint);
        } else if ("TASK".equals(kind)) {
            // Crisp stacked task cards
            float s = w * 0.22f;
            rf.set(cx - s * 1.15f, cy - s * 0.75f, cx + s * 0.55f, cy + s * 0.95f);
            c.drawRoundRect(rf, s * 0.25f, s * 0.25f, strokePaint);
            rf.set(cx - s * 0.45f, cy - s * 1.15f, cx + s * 1.15f, cy + s * 0.45f);
            c.drawRoundRect(rf, s * 0.25f, s * 0.25f, strokePaint);
        } else if ("WIFI".equals(kind)) {
            float r = w * 0.30f;
            rf.set(cx - r, cy - r * 0.5f, cx + r, cy + r * 1.5f);
            c.drawArc(rf, -135f, 90f, false, strokePaint);
            rf.set(cx - r * 0.62f, cy - r * 0.12f, cx + r * 0.62f, cy + r * 1.12f);
            c.drawArc(rf, -135f, 90f, false, strokePaint);
            c.drawCircle(cx, cy + r * 0.52f, w * 0.05f, fgPaint);
        } else if ("SOUND".equals(kind)) {
            float r = w * 0.24f;
            path.reset();
            path.moveTo(cx - r * 0.85f, cy - r * 0.35f);
            path.lineTo(cx - r * 0.35f, cy - r * 0.35f);
            path.lineTo(cx + r * 0.25f, cy - r * 0.82f);
            path.lineTo(cx + r * 0.25f, cy + r * 0.82f);
            path.lineTo(cx - r * 0.35f, cy + r * 0.35f);
            path.lineTo(cx - r * 0.85f, cy + r * 0.35f);
            path.close();
            c.drawPath(path, strokePaint);
            rf.set(cx + r * 0.15f, cy - r * 0.55f, cx + r * 0.95f, cy + r * 0.55f);
            c.drawArc(rf, -50f, 100f, false, strokePaint);
        } else if (kind.startsWith("H")) {
            fgPaint.setFakeBoldText(true);
            fgPaint.setTextSize(w * 0.26f);
            c.drawText("HDMI", cx, cy - h * 0.04f, fgPaint);
            fgPaint.setTextSize(w * 0.34f);
            c.drawText(kind.substring(1), cx, cy + h * 0.30f, fgPaint);
        } else if ("MEDIA".equals(kind)) {
            path.reset();
            float r = w * 0.24f;
            path.moveTo(cx - r * 0.65f, cy - r * 0.85f);
            path.lineTo(cx + r * 0.95f, cy);
            path.lineTo(cx - r * 0.65f, cy + r * 0.85f);
            path.close();
            c.drawPath(path, fgPaint);
        } else if ("GEAR".equals(kind)) {
            RemoteCanvasView.drawSixToothGear(c, cx, cy, w * 0.28f, strokePaint, path);
        } else if ("PIC".equals(kind)) {
            float r = w * 0.27f;
            rf.set(cx - r, cy - r * 0.78f, cx + r, cy + r * 0.78f);
            c.drawRoundRect(rf, w * 0.08f, w * 0.08f, strokePaint);
            c.drawCircle(cx - r * 0.42f, cy - r * 0.28f, w * 0.055f, fgPaint);
            path.reset();
            path.moveTo(cx - r * 0.72f, cy + r * 0.48f);
            path.lineTo(cx - r * 0.16f, cy - r * 0.05f);
            path.lineTo(cx + r * 0.14f, cy + r * 0.24f);
            path.lineTo(cx + r * 0.42f, cy - r * 0.14f);
            path.lineTo(cx + r * 0.75f, cy + r * 0.48f);
            c.drawPath(path, strokePaint);
        }
    }

    @Override public void setAlpha(int alpha) { bgPaint.setAlpha(alpha); fgPaint.setAlpha(alpha); strokePaint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) { bgPaint.setColorFilter(cf); fgPaint.setColorFilter(cf); strokePaint.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
