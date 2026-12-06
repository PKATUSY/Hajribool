package com.pkstudy.carrace;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import java.util.Locale;

/**
 * Canvas HUD drawn above the 3D surface. Phase 1 includes the live speed gauge,
 * timer, distance, pause button and a fully working pause / restart / exit menu.
 */
final class HudView extends View {

    private static final int GOLD = 0xFFFFC107;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int MUTED = 0xFFAAB6C6;
    private static final float MAX_GAUGE_SPEED = 180f;

    private final GameWorld world;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface fontBlack = Typeface.create("sans-serif-black", Typeface.BOLD);
    private final Typeface fontMedium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final RectF pauseRect = new RectF();
    private final RectF resumeRect = new RectF();
    private final RectF restartRect = new RectF();
    private final RectF exitRect = new RectF();

    private float density;
    private float safeLeft;
    private float safeTop;
    private float safeRight;
    private float safeBottom;

    HudView(Context context, GameWorld world) {
        super(context);
        this.world = world;
        density = context.getResources().getDisplayMetrics().density;
        setClickable(true);
        setFocusable(true);
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            DisplayCutout cutout = insets.getDisplayCutout();
            if (cutout != null) {
                safeLeft = Math.min(cutout.getSafeInsetLeft(), dp(40f));
                safeTop = Math.min(cutout.getSafeInsetTop(), dp(40f));
                safeRight = Math.min(cutout.getSafeInsetRight(), dp(40f));
                safeBottom = Math.min(cutout.getSafeInsetBottom(), dp(20f));
            }
        }
        return super.onApplyWindowInsets(insets);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (density == 0f) {
            density = getResources().getDisplayMetrics().density;
        }

        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            postInvalidateOnAnimation();
            return;
        }

        drawHud(canvas, w, h);
        if (world.isPaused()) {
            drawPauseOverlay(canvas, w, h);
        }

        // Keep the HUD values and animations fresh while the 3D surface runs.
        postInvalidateOnAnimation();
    }

    // ------------------------------------------------------------ HUD

    private void drawHud(Canvas canvas, float w, float h) {
        float left = dp(18f) + safeLeft;
        float top = dp(14f) + safeTop;
        float right = w - dp(18f) - safeRight;

        // pause button
        float pauseSize = dp(46f);
        pauseRect.set(left, top, left + pauseSize, top + pauseSize);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x99070B11);
        canvas.drawRoundRect(pauseRect, dp(14f), dp(14f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor(0x33FFFFFF);
        canvas.drawRoundRect(pauseRect, dp(14f), dp(14f), paint);
        paint.setStyle(Paint.Style.FILL);

        float barW = dp(4.5f);
        float barH = dp(16f);
        float gap = dp(5f);
        float cx = pauseRect.centerX();
        float cy = pauseRect.centerY();
        paint.setColor(WHITE);
        canvas.drawRoundRect(cx - gap - barW, cy - barH / 2f,
                cx - gap, cy + barH / 2f, barW / 2f, barW / 2f, paint);
        canvas.drawRoundRect(cx + gap, cy - barH / 2f,
                cx + gap + barW, cy + barH / 2f, barW / 2f, barW / 2f, paint);

        // branding
        float brandX = pauseRect.right + dp(12f);
        float brandBaseline = top + dp(19f);
        textPaint.setShadowLayer(dp(5f), 0f, dp(1f), 0x99000000);
        textPaint.setTypeface(fontBlack);
        textPaint.setTextSize(dp(16f));
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(WHITE);
        canvas.drawText("CAR RACE", brandX, brandBaseline, textPaint);
        float brandWidth = textPaint.measureText("CAR RACE");
        textPaint.setColor(GOLD);
        canvas.drawText(" 3D", brandX + brandWidth, brandBaseline, textPaint);
        textPaint.setShadowLayer(0f, 0f, 0f, 0);

        textPaint.setLetterSpacing(0.16f);
        text(canvas, "PK STUDY", brandX, brandBaseline + dp(13f), dp(8.5f),
                0xB3FFC107, fontMedium, Paint.Align.LEFT);
        textPaint.setLetterSpacing(0f);

        // time + distance pill
        RectF statsRect = new RectF(left, pauseRect.bottom + dp(9f),
                left + dp(200f), pauseRect.bottom + dp(36f));
        paint.setColor(0x73070B11);
        canvas.drawRoundRect(statsRect, dp(13f), dp(13f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor(0x1AFFFFFF);
        canvas.drawRoundRect(statsRect, dp(13f), dp(13f), paint);
        paint.setStyle(Paint.Style.FILL);

        String stats = "TIME " + formatTime(world.getElapsedSeconds())
                + "    •    " + String.format(Locale.US, "%.2f km",
                world.getDistanceMeters() / 1000f);
        text(canvas, stats, statsRect.left + dp(13f), statsRect.centerY() + dp(3.6f),
                dp(10f), 0xFFE8EEF6, fontMedium, Paint.Align.LEFT);

        // top right drive-status pill
        float pillW = dp(124f);
        float pillH = dp(28f);
        RectF pill = new RectF(right - pillW, top, right, top + pillH);
        paint.setColor(0x8C070B11);
        canvas.drawRoundRect(pill, dp(14f), dp(14f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor(0x22FFFFFF);
        canvas.drawRoundRect(pill, dp(14f), dp(14f), paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF23E37A);
        canvas.drawCircle(pill.left + dp(14f), pill.centerY(), dp(3.5f), paint);
        text(canvas, "AUTO DRIVE", pill.left + dp(24f), pill.centerY() + dp(3.5f),
                dp(10f), 0xFFE8EEF6, fontMedium, Paint.Align.LEFT);

        drawSpeedGauge(canvas, right - dp(64f), top);

        text(canvas, "PHASE 1  •  3D FOUNDATION", right, h - dp(10f) - safeBottom,
                dp(8.5f), 0x59FFFFFF, fontMedium, Paint.Align.RIGHT);
    }

    private void drawSpeedGauge(Canvas canvas, float centerX, float top) {
        float radius = dp(52f);
        float centerY = top + dp(96f);
        RectF arcRect = new RectF(centerX - radius, centerY - radius,
                centerX + radius, centerY + radius);

        // subtle glass panel so the gauge stays readable against the sky
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x59070B11);
        canvas.drawCircle(centerX, centerY, radius + dp(12f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor(0x26FFFFFF);
        canvas.drawCircle(centerX, centerY, radius + dp(12f), paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(7f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0x40000000);
        canvas.drawArc(arcRect, 198f, 144f, false, paint);

        float speed = Math.abs(world.getSpeedKmh());
        float fraction = Math.min(1f, speed / MAX_GAUGE_SPEED);
        int segments = 28;
        float step = 144f / segments;
        for (int i = 0; i < segments; i++) {
            float t = (i + 0.5f) / segments;
            if (t <= fraction) {
                paint.setColor(gaugeColor(t));
            } else {
                paint.setColor(0x2E000000);
            }
            float start = 198f + step * i;
            canvas.drawArc(arcRect, start, step - 1.5f, false, paint);
        }
        paint.setStrokeCap(Paint.Cap.BUTT);

        textPaint.setShadowLayer(dp(6f), 0f, dp(2f), 0xAA000000);
        text(canvas, String.valueOf(Math.round(speed)), centerX, centerY + dp(14f),
                dp(38f), WHITE, fontBlack, Paint.Align.CENTER);
        textPaint.setShadowLayer(0f, 0f, 0f, 0);
        text(canvas, "km/h", centerX, centerY + dp(29f), dp(10f),
                0xCCE8EEF6, fontMedium, Paint.Align.CENTER);
    }

    // ------------------------------------------------------------ pause menu

    private void drawPauseOverlay(Canvas canvas, float w, float h) {
        paint.setColor(0xC70A0E14);
        canvas.drawRect(0f, 0f, w, h, paint);

        float cardW = Math.min(dp(470f), w * 0.66f);
        float cardH = Math.min(dp(250f), h * 0.76f);
        float left = (w - cardW) / 2f;
        float top = (h - cardH) / 2f;
        RectF card = new RectF(left, top, left + cardW, top + cardH);

        paint.setColor(0xF20B1018);
        canvas.drawRoundRect(card, dp(22f), dp(22f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.2f));
        paint.setColor(0x59FFC107);
        canvas.drawRoundRect(card, dp(22f), dp(22f), paint);
        paint.setStyle(Paint.Style.FILL);

        textPaint.setShadowLayer(dp(8f), 0f, dp(2f), 0xCC000000);
        text(canvas, "PAUSED", w / 2f, top + dp(50f), dp(30f), WHITE,
                fontBlack, Paint.Align.CENTER);
        textPaint.setShadowLayer(0f, 0f, 0f, 0);

        textPaint.setLetterSpacing(0.16f);
        text(canvas, "CAR RACE 3D  •  PK STUDY", w / 2f, top + dp(70f), dp(9f),
                0xCCFFC107, fontMedium, Paint.Align.CENTER);
        textPaint.setLetterSpacing(0f);

        String stats = "TIME " + formatTime(world.getElapsedSeconds())
                + "     DIST " + String.format(Locale.US, "%.2f km",
                world.getDistanceMeters() / 1000f)
                + "     SPEED " + Math.round(world.getSpeedKmh()) + " km/h";
        text(canvas, stats, w / 2f, top + dp(97f), dp(10.5f), MUTED,
                fontMedium, Paint.Align.CENTER);

        float buttonTop = card.bottom - dp(68f);
        float buttonH = dp(46f);
        float side = dp(18f);
        float gap = dp(10f);
        float buttonW = (cardW - side * 2f - gap * 2f) / 3f;

        resumeRect.set(left + side, buttonTop, left + side + buttonW, buttonTop + buttonH);
        restartRect.set(resumeRect.right + gap, buttonTop,
                resumeRect.right + gap + buttonW, buttonTop + buttonH);
        exitRect.set(restartRect.right + gap, buttonTop,
                restartRect.right + gap + buttonW, buttonTop + buttonH);

        drawButton(canvas, resumeRect, "RESUME", GOLD, 0xFF11151C, 0x00FFFFFF);
        drawButton(canvas, restartRect, "RESTART", 0xFF1B2635, 0xFFE8EEF6, 0x33FFFFFF);
        drawButton(canvas, exitRect, "EXIT", 0xFF1B2635, 0xFFFF8A80, 0x33FF8A80);
    }

    private void drawButton(Canvas canvas, RectF rect, String label, int fill,
                            int labelColor, int border) {
        paint.setColor(fill);
        canvas.drawRoundRect(rect, dp(23f), dp(23f), paint);
        if (border != 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1f));
            paint.setColor(border);
            canvas.drawRoundRect(rect, dp(23f), dp(23f), paint);
            paint.setStyle(Paint.Style.FILL);
        }
        text(canvas, label, rect.centerX(), rect.centerY() + dp(4.5f), dp(12.5f),
                labelColor, fontBlack, Paint.Align.CENTER);
    }

    // ------------------------------------------------------------ input

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            float x = event.getX();
            float y = event.getY();

            if (world.isPaused()) {
                if (resumeRect.contains(x, y)) {
                    world.setPaused(false);
                    tapFeedback();
                } else if (restartRect.contains(x, y)) {
                    world.reset();
                    tapFeedback();
                } else if (exitRect.contains(x, y)) {
                    tapFeedback();
                    if (getContext() instanceof Activity) {
                        ((Activity) getContext()).finish();
                    }
                }
            } else if (pauseRect.contains(x, y)) {
                world.setPaused(true);
                tapFeedback();
            }
        }
        return true;
    }

    private void tapFeedback() {
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    // ------------------------------------------------------------ helpers

    private void text(Canvas canvas, String value, float x, float y, float sizePx,
                      int color, Typeface typeface, Paint.Align align) {
        textPaint.setTypeface(typeface);
        textPaint.setTextSize(sizePx);
        textPaint.setColor(color);
        textPaint.setTextAlign(align);
        canvas.drawText(value, x, y, textPaint);
    }

    private String formatTime(float seconds) {
        int minutes = (int) (seconds / 60f);
        float rest = seconds - minutes * 60f;
        return String.format(Locale.US, "%02d:%04.1f", minutes, rest);
    }

    private static int gaugeColor(float t) {
        if (t < 0.5f) {
            return lerpColor(0x00E5FF, 0x76FF03, t / 0.5f);
        }
        if (t < 0.8f) {
            return lerpColor(0x76FF03, 0xFFEB3B, (t - 0.5f) / 0.3f);
        }
        return lerpColor(0xFFEB3B, 0xFF1744, (t - 0.8f) / 0.2f);
    }

    private static int lerpColor(int from, int to, float t) {
        int fr = (from >> 16) & 0xFF;
        int fg = (from >> 8) & 0xFF;
        int fb = from & 0xFF;
        int tr = (to >> 16) & 0xFF;
        int tg = (to >> 8) & 0xFF;
        int tb = to & 0xFF;
        int r = (int) (fr + (tr - fr) * t);
        int g = (int) (fg + (tg - fg) * t);
        int b = (int) (fb + (tb - fb) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private float dp(float value) {
        return value * density;
    }
}
