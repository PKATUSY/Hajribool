package com.pkstudy.bikerace;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.List;

/**
 * Renders the 2.5D highway, realistic sportbike & rider, traffic, coins, particles, HUD, and menus.
 */
public class GameRenderer {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    // Cached screen dimensions & shaders
    private int screenW = 0;
    private int screenH = 0;
    private LinearGradient skyGradient;
    private LinearGradient roadGradient;

    // Interactive button bounds (updated on layout)
    public final RectF btnLeft = new RectF();
    public final RectF btnRight = new RectF();
    public final RectF btnGas = new RectF();
    public final RectF btnBrake = new RectF();
    public final RectF btnNitro = new RectF();
    public final RectF btnHorn = new RectF();
    public final RectF btnPause = new RectF();
    public final RectF btnMute = new RectF();

    // Menu / Overlay button bounds
    public final RectF btnPlay = new RectF();
    public final RectF btnGarage = new RectF();
    public final RectF btnResume = new RectF();
    public final RectF btnRestart = new RectF();
    public final RectF btnMenu = new RectF();
    public final RectF[] btnGarageBikes = new RectF[]{new RectF(), new RectF(), new RectF()};

    public void updateLayout(int w, int h) {
        if (w == screenW && h == screenH) return;
        screenW = w;
        screenH = h;

        float horizonY = h * 0.40f;
        skyGradient = new LinearGradient(
                0, 0, 0, horizonY,
                new int[]{Color.rgb(15, 23, 42), Color.rgb(88, 28, 135), Color.rgb(234, 88, 12)},
                new float[]{0f, 0.58f, 1f},
                Shader.TileMode.CLAMP
        );
        roadGradient = new LinearGradient(
                0, horizonY, 0, h,
                Color.rgb(38, 42, 52), Color.rgb(24, 27, 34),
                Shader.TileMode.CLAMP
        );

        float pad = h * 0.04f;
        float steerSize = h * 0.19f;
        btnLeft.set(pad, h - pad - steerSize, pad + steerSize, h - pad);
        btnRight.set(pad + steerSize + pad * 0.7f, h - pad - steerSize, pad + steerSize * 2 + pad * 0.7f, h - pad);

        float pedalW = h * 0.17f;
        float pedalH = h * 0.23f;
        btnGas.set(w - pad - pedalW, h - pad - pedalH, w - pad, h - pad);
        btnBrake.set(w - pad * 1.6f - pedalW * 2, h - pad - pedalH * 0.85f, w - pad * 1.6f - pedalW, h - pad);
        btnNitro.set(w - pad - pedalW, h - pad * 1.7f - pedalH - pedalW * 0.75f, w - pad, h - pad * 1.7f - pedalH);
        btnHorn.set(w - pad * 1.6f - pedalW * 2, h - pad * 1.7f - pedalH * 0.85f - pedalW * 0.65f,
                w - pad * 1.6f - pedalW, h - pad * 1.7f - pedalH * 0.85f);

        float topBtn = h * 0.085f;
        btnPause.set(w - pad - topBtn, pad, w - pad, pad + topBtn);
        btnMute.set(w - pad * 1.5f - topBtn * 2, pad, w - pad * 1.5f - topBtn, pad + topBtn);

        // Menu buttons
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        btnPlay.set(cx - w * 0.16f, cy + h * 0.02f, cx + w * 0.16f, cy + h * 0.16f);
        btnGarage.set(cx - w * 0.16f, cy + h * 0.20f, cx + w * 0.16f, cy + h * 0.32f);

        btnResume.set(cx - w * 0.14f, cy - h * 0.06f, cx + w * 0.14f, cy + h * 0.06f);
        btnRestart.set(cx - w * 0.14f, cy + h * 0.10f, cx + w * 0.14f, cy + h * 0.22f);
        btnMenu.set(cx - w * 0.14f, cy + h * 0.26f, cx + w * 0.14f, cy + h * 0.38f);

        float cardW = w * 0.26f;
        float cardH = h * 0.52f;
        float gap = w * 0.03f;
        float startX = cx - (cardW * 1.5f + gap);
        float cardY = h * 0.24f;
        for (int i = 0; i < 3; i++) {
            float x = startX + i * (cardW + gap);
            btnGarageBikes[i].set(x, cardY, x + cardW, cardY + cardH);
        }
    }

    public static float depthScale(float z) {
        return 0.08f + 0.92f * (float) Math.pow(Math.max(0f, z), 1.45);
    }

    public float laneToScreenX(float laneX, float z, float cameraOffsetX) {
        float scale = depthScale(z);
        float halfRoadW = (screenW * 0.04f) + (screenW * 0.42f) * scale;
        float center = screenW * 0.5f - cameraOffsetX * scale * 0.25f;
        return center + laneX * halfRoadW;
    }

    public float zToScreenY(float z) {
        float horizonY = screenH * 0.40f;
        float scale = depthScale(z);
        return horizonY + (screenH - horizonY) * scale;
    }

    public void renderWorld(
            Canvas canvas,
            float roadOffset,
            float cameraOffsetX,
            BikeData.BikeSpec bike,
            float playerLaneX,
            float leanAngle,
            float speedKmh,
            float rpm,
            int gear,
            float nitroCharge,
            boolean nitroActive,
            boolean braking,
            float wheelBounce,
            List<GameModels.TrafficVehicle> traffic,
            List<GameModels.CoinItem> coins,
            List<GameModels.Particle> particles,
            List<GameModels.FloatingText> floatingTexts
    ) {
        if (screenW == 0 || screenH == 0) return;

        float horizonY = screenH * 0.40f;

        // 1. Sky
        paint.setShader(skyGradient);
        canvas.drawRect(0, 0, screenW, horizonY, paint);
        paint.setShader(null);

        // Sun glow
        paint.setColor(Color.argb(90, 253, 186, 116));
        canvas.drawCircle(screenW * 0.5f, horizonY - screenH * 0.06f, screenH * 0.12f, paint);
        paint.setColor(Color.rgb(254, 215, 170));
        canvas.drawCircle(screenW * 0.5f, horizonY - screenH * 0.06f, screenH * 0.065f, paint);

        // Distant Mountains
        drawMountains(canvas, horizonY, cameraOffsetX);

        // Ground / Grass
        paint.setColor(Color.rgb(22, 48, 32));
        canvas.drawRect(0, horizonY, screenW, screenH, paint);

        // 2. Perspective Road
        drawRoad(canvas, horizonY, roadOffset, cameraOffsetX);

        // 3. Roadside Trees & Poles
        drawScenery(canvas, roadOffset, cameraOffsetX);

        // 4. Coins (sorted back to front by z)
        for (int i = 0; i < coins.size(); i++) {
            GameModels.CoinItem c = coins.get(i);
            if (!c.collected && c.z > 0.02f && c.z < 1.05f) {
                drawCoin(canvas, c, cameraOffsetX);
            }
        }

        // 5. Traffic Vehicles (back to front)
        for (int i = 0; i < traffic.size(); i++) {
            GameModels.TrafficVehicle v = traffic.get(i);
            if (v.z > 0.02f && v.z < 1.08f) {
                drawTrafficVehicle(canvas, v, cameraOffsetX);
            }
        }

        // 6. Player Realistic Sportbike
        float bikeScreenX = laneToScreenX(playerLaneX, 0.86f, cameraOffsetX);
        float bikeScreenY = zToScreenY(0.86f) + wheelBounce;
        drawPlayerBike(canvas, bikeScreenX, bikeScreenY, bike, leanAngle, speedKmh, braking, nitroActive);

        // 7. Particles (exhaust, nitro flames, coin sparkles, crash sparks)
        for (int i = 0; i < particles.size(); i++) {
            GameModels.Particle p = particles.get(i);
            float alpha = Math.max(0f, p.life / p.maxLife);
            paint.setColor(p.color);
            paint.setAlpha((int) (255 * alpha));
            canvas.drawCircle(p.x, p.y, p.size * (0.4f + 0.6f * alpha), paint);
        }
        paint.setAlpha(255);

        // 8. Floating Texts
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        for (int i = 0; i < floatingTexts.size(); i++) {
            GameModels.FloatingText ft = floatingTexts.get(i);
            float alpha = Math.max(0f, ft.life / ft.maxLife);
            paint.setTextSize(screenH * 0.042f);
            paint.setColor(Color.BLACK);
            paint.setAlpha((int) (180 * alpha));
            canvas.drawText(ft.text, ft.x + 2, ft.y + 2, paint);
            paint.setColor(ft.color);
            paint.setAlpha((int) (255 * alpha));
            canvas.drawText(ft.text, ft.x, ft.y, paint);
        }
        paint.setAlpha(255);
    }

    private void drawMountains(Canvas canvas, float horizonY, float cameraOffsetX) {
        float shift = -cameraOffsetX * 0.04f;
        paint.setColor(Color.rgb(30, 27, 56));
        path.reset();
        path.moveTo(-100, horizonY);
        path.lineTo(screenW * 0.12f + shift, horizonY - screenH * 0.11f);
        path.lineTo(screenW * 0.28f + shift, horizonY - screenH * 0.04f);
        path.lineTo(screenW * 0.46f + shift, horizonY - screenH * 0.14f);
        path.lineTo(screenW * 0.65f + shift, horizonY - screenH * 0.05f);
        path.lineTo(screenW * 0.84f + shift, horizonY - screenH * 0.12f);
        path.lineTo(screenW + 100, horizonY);
        path.close();
        canvas.drawPath(path, paint);
    }

    private void drawRoad(Canvas canvas, float horizonY, float roadOffset, float cameraOffsetX) {
        float topLeft = laneToScreenX(-1.0f, 0f, cameraOffsetX);
        float topRight = laneToScreenX(1.0f, 0f, cameraOffsetX);
        float botLeft = laneToScreenX(-1.0f, 1.0f, cameraOffsetX);
        float botRight = laneToScreenX(1.0f, 1.0f, cameraOffsetX);

        // Road shoulders (gravel)
        float shoulderWTop = screenW * 0.015f;
        float shoulderWBot = screenW * 0.07f;
        paint.setColor(Color.rgb(65, 62, 58));
        path.reset();
        path.moveTo(topLeft - shoulderWTop, horizonY);
        path.lineTo(topRight + shoulderWTop, horizonY);
        path.lineTo(botRight + shoulderWBot, screenH);
        path.lineTo(botLeft - shoulderWBot, screenH);
        path.close();
        canvas.drawPath(path, paint);

        // Main asphalt
        paint.setShader(roadGradient);
        path.reset();
        path.moveTo(topLeft, horizonY);
        path.lineTo(topRight, horizonY);
        path.lineTo(botRight, screenH);
        path.lineTo(botLeft, screenH);
        path.close();
        canvas.drawPath(path, paint);
        paint.setShader(null);

        // Edge yellow lines
        paint.setColor(Color.rgb(250, 204, 21));
        paint.setStrokeWidth(Math.max(3f, screenW * 0.004f));
        canvas.drawLine(topLeft, horizonY, botLeft, screenH, paint);
        canvas.drawLine(topRight, horizonY, botRight, screenH, paint);

        // Perspective dashed lane lines (3 inner dividers for 4 lanes)
        float[] dividerLanes = new float[]{-0.5f, 0.0f, 0.5f};
        int segments = 14;
        float cycle = roadOffset % 1.0f;

        paint.setColor(Color.argb(220, 241, 245, 249));
        for (int s = 0; s < segments; s++) {
            float z1 = (s + cycle) / segments;
            float z2 = (s + 0.55f + cycle) / segments;
            if (z2 > 1.0f) z2 = 1.0f;
            if (z1 >= 1.0f || z1 < 0.01f) continue;

            float y1 = zToScreenY(z1);
            float y2 = zToScreenY(z2);
            float stroke = Math.max(1.5f, screenW * 0.007f * depthScale(z1));
            paint.setStrokeWidth(stroke);

            for (float dl : dividerLanes) {
                float x1 = laneToScreenX(dl, z1, cameraOffsetX);
                float x2 = laneToScreenX(dl, z2, cameraOffsetX);
                canvas.drawLine(x1, y1, x2, y2, paint);
            }
        }
    }

    private void drawScenery(Canvas canvas, float roadOffset, float cameraOffsetX) {
        int count = 8;
        float cycle = roadOffset % 1.0f;
        for (int i = 0; i < count; i++) {
            float z = (i + cycle) / count;
            if (z < 0.04f || z > 1.0f) continue;

            float scale = depthScale(z);
            float y = zToScreenY(z);
            float leftX = laneToScreenX(-1.35f, z, cameraOffsetX);
            float rightX = laneToScreenX(1.35f, z, cameraOffsetX);

            float trunkW = screenW * 0.012f * scale;
            float trunkH = screenH * 0.08f * scale;
            float crownR = screenH * 0.055f * scale;

            // Left tree
            paint.setColor(Color.rgb(92, 58, 33));
            canvas.drawRect(leftX - trunkW * 0.5f, y - trunkH, leftX + trunkW * 0.5f, y, paint);
            paint.setColor(Color.rgb(21, 128, 61));
            canvas.drawCircle(leftX, y - trunkH, crownR, paint);

            // Right tree
            paint.setColor(Color.rgb(92, 58, 33));
            canvas.drawRect(rightX - trunkW * 0.5f, y - trunkH, rightX + trunkW * 0.5f, y, paint);
            paint.setColor(Color.rgb(22, 163, 74));
            canvas.drawCircle(rightX, y - trunkH, crownR, paint);
        }
    }

    private void drawCoin(Canvas canvas, GameModels.CoinItem c, float cameraOffsetX) {
        float scale = depthScale(c.z);
        float cx = laneToScreenX(c.laneX, c.z, cameraOffsetX);
        float cy = zToScreenY(c.z) - screenH * 0.035f * scale;
        float radius = screenH * 0.038f * scale;
        float spinWidth = Math.max(0.22f, Math.abs((float) Math.cos(c.spinPhase)));

        // Ground shadow
        paint.setColor(Color.argb(90, 0, 0, 0));
        canvas.drawOval(cx - radius * 0.8f, cy + radius * 0.85f, cx + radius * 0.8f, cy + radius * 1.15f, paint);

        // Outer gold rim
        paint.setColor(Color.rgb(234, 179, 8));
        canvas.drawOval(cx - radius * spinWidth, cy - radius, cx + radius * spinWidth, cy + radius, paint);

        // Inner bright gold
        paint.setColor(Color.rgb(253, 224, 71));
        canvas.drawOval(cx - radius * 0.72f * spinWidth, cy - radius * 0.72f, cx + radius * 0.72f * spinWidth, cy + radius * 0.72f, paint);

        // Coin shine
        if (spinWidth > 0.55f && radius > 7f) {
            paint.setColor(Color.rgb(161, 98, 7));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(radius * 1.05f);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText("$", cx, cy + radius * 0.36f, paint);
        }
    }

    private void drawTrafficVehicle(Canvas canvas, GameModels.TrafficVehicle v, float cameraOffsetX) {
        float scale = depthScale(v.z);
        float cx = laneToScreenX(v.laneX, v.z, cameraOffsetX);
        float baseY = zToScreenY(v.z);

        float vw = screenW * (v.type == 2 ? 0.145f : 0.125f) * scale;
        float vh = screenH * (v.type == 2 ? 0.18f : 0.105f) * scale;

        // Shadow
        paint.setColor(Color.argb(120, 0, 0, 0));
        canvas.drawRoundRect(cx - vw * 0.54f, baseY - vh * 0.12f, cx + vw * 0.54f, baseY + vh * 0.10f, 8 * scale, 8 * scale, paint);

        // Rear tires
        paint.setColor(Color.rgb(17, 24, 39));
        float tireW = vw * 0.18f;
        float tireH = vh * 0.22f;
        canvas.drawRoundRect(cx - vw * 0.48f, baseY - tireH * 0.7f, cx - vw * 0.48f + tireW, baseY + tireH * 0.3f, 4 * scale, 4 * scale, paint);
        canvas.drawRoundRect(cx + vw * 0.48f - tireW, baseY - tireH * 0.7f, cx + vw * 0.48f, baseY + tireH * 0.3f, 4 * scale, 4 * scale, paint);

        // Lower body
        paint.setColor(v.bodyColor);
        canvas.drawRoundRect(cx - vw * 0.5f, baseY - vh * 0.62f, cx + vw * 0.5f, baseY - vh * 0.08f, 10 * scale, 10 * scale, paint);

        if (v.type == 2) {
            // Truck cargo box
            paint.setColor(Color.rgb(226, 232, 240));
            canvas.drawRoundRect(cx - vw * 0.47f, baseY - vh, cx + vw * 0.47f, baseY - vh * 0.40f, 6 * scale, 6 * scale, paint);
            paint.setColor(Color.rgb(148, 163, 184));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, 2f * scale));
            canvas.drawRect(cx - vw * 0.40f, baseY - vh * 0.92f, cx + vw * 0.40f, baseY - vh * 0.46f, paint);
            paint.setStyle(Paint.Style.FILL);
        } else {
            // Car cabin + rear windshield
            paint.setColor(v.bodyColor);
            path.reset();
            path.moveTo(cx - vw * 0.40f, baseY - vh * 0.58f);
            path.lineTo(cx - vw * 0.30f, baseY - vh);
            path.lineTo(cx + vw * 0.30f, baseY - vh);
            path.lineTo(cx + vw * 0.40f, baseY - vh * 0.58f);
            path.close();
            canvas.drawPath(path, paint);

            paint.setColor(Color.rgb(30, 41, 59));
            path.reset();
            path.moveTo(cx - vw * 0.32f, baseY - vh * 0.62f);
            path.lineTo(cx - vw * 0.24f, baseY - vh * 0.92f);
            path.lineTo(cx + vw * 0.24f, baseY - vh * 0.92f);
            path.lineTo(cx + vw * 0.32f, baseY - vh * 0.62f);
            path.close();
            canvas.drawPath(path, paint);
        }

        // Taillights
        paint.setColor(Color.rgb(239, 68, 68));
        float tlW = vw * 0.16f;
        float tlH = vh * 0.14f;
        canvas.drawRoundRect(cx - vw * 0.44f, baseY - vh * 0.42f, cx - vw * 0.44f + tlW, baseY - vh * 0.42f + tlH, 3 * scale, 3 * scale, paint);
        canvas.drawRoundRect(cx + vw * 0.44f - tlW, baseY - vh * 0.42f, cx + vw * 0.44f, baseY - vh * 0.42f + tlH, 3 * scale, 3 * scale, paint);
    }

    private void drawPlayerBike(
            Canvas canvas,
            float bx,
            float by,
            BikeData.BikeSpec bike,
            float leanAngle,
            float speedKmh,
            boolean braking,
            boolean nitroActive
    ) {
        float s = screenH / 720.0f;

        // Ground shadow
        paint.setColor(Color.argb(135, 0, 0, 0));
        canvas.drawOval(bx - 48 * s, by - 10 * s, bx + 48 * s, by + 18 * s, paint);

        canvas.save();
        canvas.translate(bx, by);
        canvas.rotate(leanAngle);

        // Wide Sportbike Rear Tire
        paint.setColor(Color.rgb(17, 24, 39));
        canvas.drawRoundRect(-17 * s, -54 * s, 17 * s, 6 * s, 10 * s, 10 * s, paint);

        // Animated tire tread highlight
        paint.setColor(Color.rgb(55, 65, 81));
        float treadOffset = ((System.currentTimeMillis() % 180) / 180.0f) * 14 * s;
        if (speedKmh > 5f) {
            canvas.drawRect(-12 * s, -48 * s + treadOffset, 12 * s, -42 * s + treadOffset, paint);
            canvas.drawRect(-12 * s, -26 * s + treadOffset, 12 * s, -20 * s + treadOffset, paint);
        }

        // Swingarm & Rear Rim Accent
        paint.setColor(Color.rgb(100, 116, 139));
        canvas.drawRect(-22 * s, -44 * s, -15 * s, -24 * s, paint);
        canvas.drawRect(15 * s, -44 * s, 22 * s, -24 * s, paint);

        // Exhaust Canister (Right side carbon + chrome tip)
        paint.setColor(Color.rgb(31, 41, 55));
        canvas.drawRoundRect(16 * s, -58 * s, 30 * s, -26 * s, 5 * s, 5 * s, paint);
        paint.setColor(Color.rgb(203, 213, 225));
        canvas.drawCircle(23 * s, -26 * s, 5.5f * s, paint);

        // Nitro Exhaust Flame
        if (nitroActive) {
            paint.setColor(Color.argb(220, 56, 189, 248));
            canvas.drawOval(16 * s, -26 * s, 30 * s, 4 * s, paint);
            paint.setColor(Color.rgb(254, 240, 138));
            canvas.drawOval(19 * s, -24 * s, 27 * s, -8 * s, paint);
        }

        // Tail Fairing
        paint.setColor(bike.primaryColor);
        path.reset();
        path.moveTo(-26 * s, -62 * s);
        path.lineTo(-14 * s, -94 * s);
        path.lineTo(14 * s, -94 * s);
        path.lineTo(26 * s, -62 * s);
        path.lineTo(14 * s, -46 * s);
        path.lineTo(-14 * s, -46 * s);
        path.close();
        canvas.drawPath(path, paint);

        // Racing Stripe Accent
        paint.setColor(bike.accentColor);
        canvas.drawRect(-5 * s, -90 * s, 5 * s, -66 * s, paint);

        // LED Tail / Brake Light
        paint.setColor(braking ? Color.rgb(255, 40, 40) : Color.rgb(185, 28, 28));
        canvas.drawRoundRect(-13 * s, -62 * s, 13 * s, -54 * s, 4 * s, 4 * s, paint);
        if (braking) {
            paint.setColor(Color.argb(110, 239, 68, 68));
            canvas.drawCircle(0, -58 * s, 24 * s, paint);
        }

        // Handlebars & Mirrors
        paint.setColor(Color.rgb(30, 41, 59));
        paint.setStrokeWidth(5 * s);
        canvas.drawLine(-42 * s, -104 * s, 42 * s, -104 * s, paint);
        paint.setColor(Color.rgb(148, 163, 184));
        canvas.drawCircle(-44 * s, -108 * s, 5 * s, paint);
        canvas.drawCircle(44 * s, -108 * s, 5 * s, paint);

        // Rider Legs & Knees
        paint.setColor(Color.rgb(15, 23, 42));
        canvas.drawRoundRect(-28 * s, -96 * s, -12 * s, -58 * s, 8 * s, 8 * s, paint);
        canvas.drawRoundRect(12 * s, -96 * s, 28 * s, -58 * s, 8 * s, 8 * s, paint);

        // Rider Racing Jacket Torso
        paint.setColor(Color.rgb(30, 41, 59));
        path.reset();
        path.moveTo(-22 * s, -86 * s);
        path.lineTo(-28 * s, -128 * s);
        path.lineTo(28 * s, -128 * s);
        path.lineTo(22 * s, -86 * s);
        path.close();
        canvas.drawPath(path, paint);

        // Jacket shoulder accents
        paint.setColor(bike.primaryColor);
        canvas.drawRoundRect(-29 * s, -130 * s, -14 * s, -114 * s, 5 * s, 5 * s, paint);
        canvas.drawRoundRect(14 * s, -130 * s, 29 * s, -114 * s, 5 * s, 5 * s, paint);

        // Rider Arms gripping handlebars
        paint.setColor(Color.rgb(51, 65, 85));
        paint.setStrokeWidth(9 * s);
        canvas.drawLine(-24 * s, -122 * s, -36 * s, -104 * s, paint);
        canvas.drawLine(24 * s, -122 * s, 36 * s, -104 * s, paint);

        // Aerodynamic Helmet
        paint.setColor(bike.helmetColor);
        canvas.drawCircle(0, -146 * s, 21 * s, paint);

        // Helmet Tinted Visor Strip & Gloss
        paint.setColor(Color.rgb(15, 23, 42));
        canvas.drawRoundRect(-15 * s, -152 * s, 15 * s, -141 * s, 6 * s, 6 * s, paint);
        paint.setColor(Color.argb(140, 255, 255, 255));
        canvas.drawCircle(-7 * s, -155 * s, 4 * s, paint);

        canvas.restore();
    }

    public void renderHUD(
            Canvas canvas,
            float speedKmh,
            float rpm,
            int gear,
            float nitroCharge,
            int runCoins,
            int score,
            float distanceKm,
            boolean muted,
            boolean leftPressed,
            boolean rightPressed,
            boolean gasPressed,
            boolean brakePressed,
            boolean nitroPressed
    ) {
        float h = screenH;
        float w = screenW;
        float pad = h * 0.03f;

        // Top-Left Score & Distance Card
        paint.setColor(Color.argb(150, 15, 23, 42));
        canvas.drawRoundRect(pad, pad, pad + w * 0.22f, pad + h * 0.13f, 14, 14, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setColor(Color.WHITE);
        paint.setTextSize(h * 0.042f);
        canvas.drawText("SCORE: " + score, pad * 1.5f, pad + h * 0.055f, paint);
        paint.setColor(Color.rgb(148, 163, 184));
        paint.setTextSize(h * 0.032f);
        canvas.drawText(String.format("DIST: %.2f km", distanceKm), pad * 1.5f, pad + h * 0.105f, paint);

        // Top-Center Coin Pill
        float pillW = w * 0.16f;
        float pillH = h * 0.085f;
        paint.setColor(Color.argb(165, 15, 23, 42));
        canvas.drawRoundRect(w * 0.5f - pillW * 0.5f, pad, w * 0.5f + pillW * 0.5f, pad + pillH, pillH * 0.5f, pillH * 0.5f, paint);
        paint.setColor(Color.rgb(250, 204, 21));
        canvas.drawCircle(w * 0.5f - pillW * 0.28f, pad + pillH * 0.5f, pillH * 0.30f, paint);
        paint.setColor(Color.WHITE);
        paint.setTextSize(h * 0.042f);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(String.valueOf(runCoins), w * 0.5f + pillW * 0.10f, pad + pillH * 0.66f, paint);

        // Top-Right Pause & Mute
        drawCircleButton(canvas, btnMute, muted ? "MUTE" : "SFX", muted ? Color.rgb(220, 38, 38) : Color.rgb(30, 41, 59));
        drawCircleButton(canvas, btnPause, "II", Color.rgb(30, 41, 59));

        // Analog Speedometer & RPM Gauge (Bottom Center-Left)
        float gaugeR = h * 0.115f;
        float gx = w * 0.36f;
        float gy = h - pad - gaugeR;
        paint.setColor(Color.argb(180, 15, 23, 42));
        canvas.drawCircle(gx, gy, gaugeR, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(gaugeR * 0.10f);
        paint.setColor(Color.rgb(51, 65, 85));
        canvas.drawArc(gx - gaugeR * 0.82f, gy - gaugeR * 0.82f, gx + gaugeR * 0.82f, gy + gaugeR * 0.82f, 135, 270, false, paint);

        // RPM Arc
        float rpmFrac = Math.min(1f, rpm / 13000f);
        paint.setColor(rpmFrac > 0.82f ? Color.rgb(239, 68, 68) : Color.rgb(56, 189, 248));
        canvas.drawArc(gx - gaugeR * 0.82f, gy - gaugeR * 0.82f, gx + gaugeR * 0.82f, gy + gaugeR * 0.82f, 135, 270 * rpmFrac, false, paint);
        paint.setStyle(Paint.Style.FILL);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(Color.WHITE);
        paint.setTextSize(gaugeR * 0.52f);
        canvas.drawText(String.valueOf((int) speedKmh), gx, gy + gaugeR * 0.12f, paint);
        paint.setColor(Color.rgb(148, 163, 184));
        paint.setTextSize(gaugeR * 0.24f);
        canvas.drawText("KM/H", gx, gy + gaugeR * 0.38f, paint);
        paint.setColor(Color.rgb(250, 204, 21));
        canvas.drawText("G" + gear, gx, gy - gaugeR * 0.35f, paint);

        // Touch Controls
        drawControlButton(canvas, btnLeft, "<", leftPressed, Color.rgb(51, 65, 85));
        drawControlButton(canvas, btnRight, ">", rightPressed, Color.rgb(51, 65, 85));
        drawControlButton(canvas, btnGas, "GAS", gasPressed, Color.rgb(22, 163, 74));
        drawControlButton(canvas, btnBrake, "BRK", brakePressed, Color.rgb(220, 38, 38));
        drawControlButton(canvas, btnNitro, "N2O " + (int) (nitroCharge * 100) + "%", nitroPressed,
                nitroCharge > 0.2f ? Color.rgb(14, 165, 233) : Color.rgb(71, 85, 105));
        drawControlButton(canvas, btnHorn, "HORN", false, Color.rgb(217, 119, 6));
    }

    private void drawCircleButton(Canvas canvas, RectF rect, String label, int bgColor) {
        paint.setColor(bgColor);
        paint.setAlpha(200);
        canvas.drawOval(rect, paint);
        paint.setAlpha(255);
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(rect.height() * 0.34f);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        canvas.drawText(label, rect.centerX(), rect.centerY() + rect.height() * 0.12f, paint);
    }

    private void drawControlButton(Canvas canvas, RectF rect, String label, boolean pressed, int baseColor) {
        paint.setColor(baseColor);
        paint.setAlpha(pressed ? 245 : 155);
        canvas.drawRoundRect(rect, 18, 18, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(pressed ? 5f : 2.5f);
        paint.setColor(pressed ? Color.WHITE : Color.argb(160, 255, 255, 255));
        canvas.drawRoundRect(rect, 18, 18, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(Math.min(rect.width(), rect.height()) * 0.28f);
        canvas.drawText(label, rect.centerX(), rect.centerY() + paint.getTextSize() * 0.35f, paint);
    }

    public void renderMenu(Canvas canvas, BikeData bikeData) {
        paint.setColor(Color.argb(145, 2, 6, 23));
        canvas.drawRect(0, 0, screenW, screenH, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setColor(Color.rgb(250, 204, 21));
        paint.setTextSize(screenH * 0.10f);
        canvas.drawText("MOTO RUSH 3D", screenW * 0.5f, screenH * 0.24f, paint);

        paint.setColor(Color.rgb(226, 232, 240));
        paint.setTextSize(screenH * 0.038f);
        canvas.drawText("Selected: " + bikeData.getSelectedBike().name
                        + "   |   Coins: " + bikeData.getTotalCoins()
                        + "   |   Best: " + bikeData.getHighScore(),
                screenW * 0.5f, screenH * 0.34f, paint);

        drawMenuButton(canvas, btnPlay, "RACE NOW", Color.rgb(22, 163, 74));
        drawMenuButton(canvas, btnGarage, "BIKE GARAGE", Color.rgb(37, 99, 235));
    }

    public void renderGarage(Canvas canvas, BikeData bikeData) {
        paint.setColor(Color.argb(215, 15, 23, 42));
        canvas.drawRect(0, 0, screenW, screenH, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setColor(Color.WHITE);
        paint.setTextSize(screenH * 0.075f);
        canvas.drawText("BIKE GARAGE  -  COINS: " + bikeData.getTotalCoins(), screenW * 0.5f, screenH * 0.14f, paint);

        int selectedId = bikeData.getSelectedBikeId();
        for (int i = 0; i < BikeData.BIKES.length; i++) {
            BikeData.BikeSpec spec = BikeData.BIKES[i];
            RectF card = btnGarageBikes[i];
            boolean unlocked = bikeData.isBikeUnlocked(spec.id);
            boolean selected = (spec.id == selectedId);

            paint.setColor(selected ? Color.rgb(30, 58, 138) : Color.rgb(30, 41, 59));
            canvas.drawRoundRect(card, 20, 20, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(selected ? 6f : 2.5f);
            paint.setColor(selected ? Color.rgb(250, 204, 21) : Color.rgb(71, 85, 105));
            canvas.drawRoundRect(card, 20, 20, paint);
            paint.setStyle(Paint.Style.FILL);

            // Color swatch
            paint.setColor(spec.primaryColor);
            canvas.drawCircle(card.centerX(), card.top + card.height() * 0.22f, card.height() * 0.10f, paint);

            paint.setColor(Color.WHITE);
            paint.setTextSize(card.height() * 0.095f);
            canvas.drawText(spec.name, card.centerX(), card.top + card.height() * 0.44f, paint);

            paint.setColor(Color.rgb(148, 163, 184));
            paint.setTextSize(card.height() * 0.065f);
            canvas.drawText("Top Speed: " + (int) spec.maxSpeedKmh + " km/h", card.centerX(), card.top + card.height() * 0.58f, paint);
            canvas.drawText("Accel: " + spec.acceleration + "x", card.centerX(), card.top + card.height() * 0.68f, paint);

            paint.setColor(selected ? Color.rgb(250, 204, 21) : (unlocked ? Color.rgb(34, 197, 94) : Color.rgb(245, 158, 11)));
            paint.setTextSize(card.height() * 0.085f);
            String status = selected ? "SELECTED" : (unlocked ? "TAP TO RIDE" : "BUY: " + spec.price + " COINS");
            canvas.drawText(status, card.centerX(), card.bottom - card.height() * 0.10f, paint);
        }

        drawMenuButton(canvas, btnMenu, "BACK", Color.rgb(100, 116, 139));
    }

    public void renderPause(Canvas canvas) {
        paint.setColor(Color.argb(175, 2, 6, 23));
        canvas.drawRect(0, 0, screenW, screenH, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setColor(Color.WHITE);
        paint.setTextSize(screenH * 0.09f);
        canvas.drawText("GAME PAUSED", screenW * 0.5f, screenH * 0.30f, paint);

        drawMenuButton(canvas, btnResume, "RESUME", Color.rgb(22, 163, 74));
        drawMenuButton(canvas, btnRestart, "RESTART", Color.rgb(234, 88, 12));
        drawMenuButton(canvas, btnMenu, "MAIN MENU", Color.rgb(71, 85, 105));
    }

    public void renderGameOver(Canvas canvas, int score, int runCoins, float distKm, boolean isNewHigh) {
        paint.setColor(Color.argb(195, 2, 6, 23));
        canvas.drawRect(0, 0, screenW, screenH, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setColor(Color.rgb(239, 68, 68));
        paint.setTextSize(screenH * 0.095f);
        canvas.drawText("CRASHED!", screenW * 0.5f, screenH * 0.22f, paint);

        if (isNewHigh) {
            paint.setColor(Color.rgb(250, 204, 21));
            paint.setTextSize(screenH * 0.045f);
            canvas.drawText("NEW HIGH SCORE!", screenW * 0.5f, screenH * 0.30f, paint);
        }

        paint.setColor(Color.WHITE);
        paint.setTextSize(screenH * 0.048f);
        canvas.drawText("Score: " + score + "   |   Coins: +" + runCoins + String.format("   |   Dist: %.2f km", distKm),
                screenW * 0.5f, screenH * 0.39f, paint);

        drawMenuButton(canvas, btnRestart, "PLAY AGAIN", Color.rgb(22, 163, 74));
        drawMenuButton(canvas, btnMenu, "MAIN MENU", Color.rgb(71, 85, 105));
    }

    private void drawMenuButton(Canvas canvas, RectF rect, String text, int color) {
        paint.setColor(color);
        canvas.drawRoundRect(rect, 22, 22, paint);
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(rect.height() * 0.42f);
        canvas.drawText(text, rect.centerX(), rect.centerY() + paint.getTextSize() * 0.35f, paint);
    }
}
