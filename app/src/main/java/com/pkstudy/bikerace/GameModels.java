package com.pkstudy.bikerace;

import android.graphics.Color;

/**
 * Shared game entities and state definitions for Moto Rush 3D.
 */
public class GameModels {

    public enum GameState {
        MENU,
        GARAGE,
        PLAYING,
        PAUSED,
        GAME_OVER
    }

    public static class TrafficVehicle {
        public float laneX;      // -1.0 (left edge) to +1.0 (right edge)
        public float z;          // 0.0 (horizon) to 1.0 (player plane)
        public float speedKmh;
        public int type;         // 0=Sedan, 1=Sports, 2=Truck, 3=Taxi
        public int bodyColor;
        public boolean nearMissed;

        public TrafficVehicle(float laneX, float speedKmh, int type, int bodyColor) {
            this.laneX = laneX;
            this.z = 0.02f;
            this.speedKmh = speedKmh;
            this.type = type;
            this.bodyColor = bodyColor;
            this.nearMissed = false;
        }
    }

    public static class CoinItem {
        public float laneX;
        public float z;
        public float spinPhase;
        public boolean collected;

        public CoinItem(float laneX, float z, float spinPhase) {
            this.laneX = laneX;
            this.z = z;
            this.spinPhase = spinPhase;
            this.collected = false;
        }
    }

    public static class Particle {
        public float x, y, vx, vy;
        public float life, maxLife;
        public float size;
        public int color;

        public Particle(float x, float y, float vx, float vy, float maxLife, float size, int color) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = maxLife;
            this.maxLife = maxLife;
            this.size = size;
            this.color = color;
        }
    }

    public static class FloatingText {
        public String text;
        public float x, y;
        public float life, maxLife;
        public int color;

        public FloatingText(String text, float x, float y, float maxLife, int color) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.life = maxLife;
            this.maxLife = maxLife;
            this.color = color;
        }
    }

    public static final int[] CAR_COLORS = new int[]{
            Color.rgb(220, 38, 38),
            Color.rgb(37, 99, 235),
            Color.rgb(22, 163, 74),
            Color.rgb(234, 179, 8),
            Color.rgb(147, 51, 234),
            Color.rgb(229, 231, 235),
            Color.rgb(75, 85, 99)
    };
}
