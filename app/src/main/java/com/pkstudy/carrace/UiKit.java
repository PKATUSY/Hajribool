package com.pkstudy.carrace;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.Locale;

/** Shared Canvas look-and-feel for the menu, garage and in-race HUD. */
final class UiKit {

    static final int GOLD = 0xFFFFC107;
    static final int GOLD_LIGHT = 0xFFFFE082;
    static final int WHITE = 0xFFF5F7FA;
    static final int MUTED = 0xFF9AA8B8;
    static final int INK = 0xFF060A0F;
    static final int PANEL = 0xF20A1017;
    static final int GREEN = 0xFF23E37A;
    static final int RED = 0xFFFF5252;
    static final int CYAN = 0xFF00E5FF;
    static final int BLUE = 0xFF2F80ED;

    final float density;
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Typeface display;
    final Typeface condensed;
    final Typeface medium;
    final Typeface regular;

    UiKit(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        display = Typeface.create("sans-serif-black", Typeface.NORMAL);
        condensed = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        regular = Typeface.create("sans-serif", Typeface.NORMAL);
        paint.setStyle(Paint.Style.FILL);
    }

    float dp(float value) {
        return value * density;
    }

    // ------------------------------------------------------------ shapes

    void fill(Canvas canvas, RectF rect, float radiusDp, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(color);
        canvas.drawRoundRect(rect, dp(radiusDp), dp(radiusDp), paint);
    }

    void panel(Canvas canvas, RectF rect, float radiusDp, int fillColor, int strokeColor,
               float strokeDp) {
        fill(canvas, rect, radiusDp, fillColor);
        if (strokeColor != 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(strokeDp));
            paint.setColor(strokeColor);
            canvas.drawRoundRect(rect, dp(radiusDp), dp(radiusDp), paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    void gradientPanel(Canvas canvas, RectF rect, float radiusDp, int top, int bottom,
                       int strokeColor) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                top, bottom, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, dp(radiusDp), dp(radiusDp), paint);
        paint.setShader(null);
        if (strokeColor != 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1f));
            paint.setColor(strokeColor);
            canvas.drawRoundRect(rect, dp(radiusDp), dp(radiusDp), paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    // ------------------------------------------------------------ text

    void text(Canvas canvas, String value, float x, float y, float sizeDp,
              int color, Typeface typeface, Paint.Align align) {
        textPaint.setTypeface(typeface);
        textPaint.setTextSize(dp(sizeDp));
        textPaint.setColor(color);
        textPaint.setTextAlign(align);
        textPaint.setLetterSpacing(0f);
        canvas.drawText(value, x, y, textPaint);
    }

    void spaced(Canvas canvas, String value, float x, float y, float sizeDp,
                float spacing, int color, Typeface typeface, Paint.Align align) {
        textPaint.setTypeface(typeface);
        textPaint.setTextSize(dp(sizeDp));
        textPaint.setColor(color);
        textPaint.setTextAlign(align);
        textPaint.setLetterSpacing(spacing);
        canvas.drawText(value, x, y, textPaint);
        textPaint.setLetterSpacing(0f);
    }

    float measure(String value, float sizeDp, Typeface typeface) {
        textPaint.setTypeface(typeface);
        textPaint.setTextSize(dp(sizeDp));
        return textPaint.measureText(value);
    }

    void shadow(float radiusDp, int color) {
        textPaint.setShadowLayer(dp(radiusDp), 0f, dp(1.5f), color);
    }

    void clearShadow() {
        textPaint.clearShadowLayer();
    }

    // ------------------------------------------------------------ controls

    void primaryButton(Canvas canvas, RectF rect, String label) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                0xFFFFD54F, 0xFFFFA000, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, dp(15f), dp(15f), paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor(0x66FFFFFF);
        canvas.drawRoundRect(rect, dp(15f), dp(15f), paint);
        paint.setStyle(Paint.Style.FILL);
        text(canvas, label, rect.centerX(), rect.centerY() + dp(6f), 15f,
                0xFF16120A, display, Paint.Align.CENTER);
    }

    void ghostButton(Canvas canvas, RectF rect, String label, int accent) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                0xE6141D28, 0xE60A1017, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, dp(15f), dp(15f), paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor((accent & 0x00FFFFFF) | 0x55000000);
        canvas.drawRoundRect(rect, dp(15f), dp(15f), paint);
        paint.setStyle(Paint.Style.FILL);
        text(canvas, label, rect.centerX(), rect.centerY() + dp(5.5f), 13f,
                accent, display, Paint.Align.CENTER);
    }

    void dangerButton(Canvas canvas, RectF rect, String label) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                0xE62A1418, 0xE6180D10, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, dp(15f), dp(15f), paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor(0x66FF5252);
        canvas.drawRoundRect(rect, dp(15f), dp(15f), paint);
        paint.setStyle(Paint.Style.FILL);
        text(canvas, label, rect.centerX(), rect.centerY() + dp(5.5f), 13f,
                0xFFFF8A80, display, Paint.Align.CENTER);
    }

    void chip(Canvas canvas, RectF rect, String label, boolean selected, int accent) {
        fill(canvas, rect, 12f, selected ? (accent & 0x00FFFFFF) | 0x33000000 : 0xB30B1119);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(selected ? 1.4f : 1f));
        paint.setColor(selected ? accent : 0x33FFFFFF);
        canvas.drawRoundRect(rect, dp(12f), dp(12f), paint);
        paint.setStyle(Paint.Style.FILL);
        text(canvas, label, rect.centerX(), rect.centerY() + dp(5f), 11.5f,
                selected ? accent : 0xFFD7DFE8, medium, Paint.Align.CENTER);
    }

    void toggle(Canvas canvas, RectF rect, boolean on, float anim) {
        float radius = rect.height() / 2f;
        fill(canvas, rect, radius / density, on ? 0xFF1B5E3B : 0xFF141B24);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor(on ? 0x8823E37A : 0x33FFFFFF);
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setStyle(Paint.Style.FILL);
        float knobRadius = radius - dp(3f);
        float x = on ? rect.right - radius : rect.left + radius;
        paint.setColor(on ? GREEN : 0xFF6D7B8C);
        canvas.drawCircle(x, rect.centerY(), knobRadius, paint);
        if (on) {
            paint.setColor(0x3323E37A);
            canvas.drawCircle(x, rect.centerY(), knobRadius * 1.55f, paint);
        }
    }

    void statBar(Canvas canvas, float x, float y, float width, float heightDp,
                 String label, float value, int color) {
        text(canvas, label, x, y - dp(5f), 8f, MUTED, medium, Paint.Align.LEFT);
        float barH = dp(heightDp);
        RectF back = new RectF(x, y, x + width, y + barH);
        fill(canvas, back, heightDp * 0.5f, 0x3DFFFFFF);
        float fillWidth = Math.max(barH, width * Math.min(1f, Math.max(0.02f, value)));
        RectF front = new RectF(x, y, x + fillWidth, y + barH);
        fill(canvas, front, heightDp * 0.5f, color);
    }

    void chevron(Canvas canvas, float x, float y, float sizeDp, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color);
        float s = dp(sizeDp);
        canvas.drawLine(x - s * 0.5f, y - s, x, y, paint);
        canvas.drawLine(x, y, x - s * 0.5f, y + s, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    // ------------------------------------------------------------ helpers

    static int withAlpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255f)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    static int blend(int from, int to, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int ar = (from >> 16) & 0xFF;
        int ag = (from >> 8) & 0xFF;
        int ab = from & 0xFF;
        int br = (to >> 16) & 0xFF;
        int bg = (to >> 8) & 0xFF;
        int bb = to & 0xFF;
        int r = (int) (ar + (br - ar) * t);
        int g = (int) (ag + (bg - ag) * t);
        int b = (int) (ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static String time(float seconds) {
        if (seconds < 0f) {
            seconds = 0f;
        }
        int minutes = (int) (seconds / 60f);
        float rest = seconds - minutes * 60f;
        return String.format(Locale.US, "%d:%04.1f", minutes, rest);
    }

    static String timePrecise(float seconds) {
        if (seconds < 0f) {
            seconds = 0f;
        }
        int minutes = (int) (seconds / 60f);
        float rest = seconds - minutes * 60f;
        return String.format(Locale.US, "%d:%05.2f", minutes, rest);
    }
}
