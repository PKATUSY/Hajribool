package com.pkstudy.bikerace;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

/**
 * Stores bike models, stats, and persistent player progress (coins, high score, unlocked bikes).
 */
public class BikeData {

    private static final String PREFS_NAME = "moto_rush_prefs";
    private static final String KEY_COINS = "total_coins";
    private static final String KEY_HIGH_SCORE = "high_score";
    private static final String KEY_BEST_DIST = "best_distance";
    private static final String KEY_SELECTED_BIKE = "selected_bike";
    private static final String KEY_UNLOCKED_PREFIX = "bike_unlocked_";

    public static class BikeSpec {
        public final int id;
        public final String name;
        public final String subtitle;
        public final int price;
        public final float maxSpeedKmh;
        public final float acceleration;
        public final float handling;
        public final int primaryColor;
        public final int accentColor;
        public final int helmetColor;

        public BikeSpec(int id, String name, String subtitle, int price,
                        float maxSpeedKmh, float acceleration, float handling,
                        int primaryColor, int accentColor, int helmetColor) {
            this.id = id;
            this.name = name;
            this.subtitle = subtitle;
            this.price = price;
            this.maxSpeedKmh = maxSpeedKmh;
            this.acceleration = acceleration;
            this.handling = handling;
            this.primaryColor = primaryColor;
            this.accentColor = accentColor;
            this.helmetColor = helmetColor;
        }
    }

    public static final BikeSpec[] BIKES = new BikeSpec[]{
            new BikeSpec(
                    0, "Street 250", "Balanced Streetfighter", 0,
                    195f, 1.0f, 1.0f,
                    Color.rgb(220, 38, 38), Color.rgb(245, 158, 11), Color.rgb(239, 68, 68)
            ),
            new BikeSpec(
                    1, "Ninja ZX-6R", "High-Revving Supersport", 120,
                    245f, 1.25f, 1.15f,
                    Color.rgb(16, 185, 129), Color.rgb(163, 230, 53), Color.rgb(34, 197, 94)
            ),
            new BikeSpec(
                    2, "Hyper RR 1000", "Track Beast + Fast Nitro", 300,
                    299f, 1.50f, 1.30f,
                    Color.rgb(37, 99, 235), Color.rgb(250, 204, 21), Color.rgb(59, 130, 246)
            )
    };

    private final SharedPreferences prefs;

    public BikeData(Context context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!prefs.contains(KEY_UNLOCKED_PREFIX + 0)) {
            prefs.edit().putBoolean(KEY_UNLOCKED_PREFIX + 0, true).apply();
        }
    }

    public int getTotalCoins() {
        return prefs.getInt(KEY_COINS, 0);
    }

    public void addCoins(int amount) {
        if (amount <= 0) return;
        prefs.edit().putInt(KEY_COINS, getTotalCoins() + amount).apply();
    }

    public int getHighScore() {
        return prefs.getInt(KEY_HIGH_SCORE, 0);
    }

    public boolean updateHighScore(int score) {
        if (score > getHighScore()) {
            prefs.edit().putInt(KEY_HIGH_SCORE, score).apply();
            return true;
        }
        return false;
    }

    public float getBestDistance() {
        return prefs.getFloat(KEY_BEST_DIST, 0f);
    }

    public void updateBestDistance(float distKm) {
        if (distKm > getBestDistance()) {
            prefs.edit().putFloat(KEY_BEST_DIST, distKm).apply();
        }
    }

    public boolean isBikeUnlocked(int bikeId) {
        if (bikeId == 0) return true;
        return prefs.getBoolean(KEY_UNLOCKED_PREFIX + bikeId, false);
    }

    public int getSelectedBikeId() {
        int id = prefs.getInt(KEY_SELECTED_BIKE, 0);
        if (id < 0 || id >= BIKES.length || !isBikeUnlocked(id)) {
            return 0;
        }
        return id;
    }

    public BikeSpec getSelectedBike() {
        return BIKES[getSelectedBikeId()];
    }

    public void selectBike(int bikeId) {
        if (bikeId >= 0 && bikeId < BIKES.length && isBikeUnlocked(bikeId)) {
            prefs.edit().putInt(KEY_SELECTED_BIKE, bikeId).apply();
        }
    }

    public boolean buyAndSelectBike(int bikeId) {
        if (bikeId < 0 || bikeId >= BIKES.length) return false;
        if (isBikeUnlocked(bikeId)) {
            selectBike(bikeId);
            return true;
        }
        int coins = getTotalCoins();
        int price = BIKES[bikeId].price;
        if (coins >= price) {
            prefs.edit()
                    .putInt(KEY_COINS, coins - price)
                    .putBoolean(KEY_UNLOCKED_PREFIX + bikeId, true)
                    .putInt(KEY_SELECTED_BIKE, bikeId)
                    .apply();
            return true;
        }
        return false;
    }
}
