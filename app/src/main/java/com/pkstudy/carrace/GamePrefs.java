package com.pkstudy.carrace;

import android.content.Context;
import android.content.SharedPreferences;

/** Persistent garage, settings and best-lap storage. */
final class GamePrefs {

    private static final String FILE = "car_race_prefs";

    private final SharedPreferences prefs;

    GamePrefs(Context context) {
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    int vehicle() {
        return clamp(prefs.getInt("vehicle", 0), 0, VehicleSpec.ALL.length - 1);
    }

    void setVehicle(int index) {
        prefs.edit().putInt("vehicle", clamp(index, 0, VehicleSpec.ALL.length - 1)).apply();
    }

    int driver() {
        return clamp(prefs.getInt("driver", 0), 0, DriverSpec.ALL.length - 1);
    }

    void setDriver(int index) {
        prefs.edit().putInt("driver", clamp(index, 0, DriverSpec.ALL.length - 1)).apply();
    }

    int camera() {
        return clamp(prefs.getInt("camera", GameSession.CAMERA_CHASE),
                0, GameSession.CAMERA_COUNT - 1);
    }

    void setCamera(int mode) {
        prefs.edit().putInt("camera", clamp(mode, 0, GameSession.CAMERA_COUNT - 1)).apply();
    }

    boolean sound() {
        return prefs.getBoolean("sound", true);
    }

    void setSound(boolean value) {
        prefs.edit().putBoolean("sound", value).apply();
    }

    boolean tilt() {
        return prefs.getBoolean("tilt", true);
    }

    void setTilt(boolean value) {
        prefs.edit().putBoolean("tilt", value).apply();
    }

    boolean tiltInvert() {
        return prefs.getBoolean("tiltInvert", false);
    }

    void setTiltInvert(boolean value) {
        prefs.edit().putBoolean("tiltInvert", value).apply();
    }

    float bestLap(int mode) {
        return prefs.getFloat("bestLap" + mode, 0f);
    }

    void saveBestLap(int mode, float lap) {
        if (lap <= 0f) {
            return;
        }
        float previous = bestLap(mode);
        if (previous <= 0f || lap < previous) {
            prefs.edit().putFloat("bestLap" + mode, lap).apply();
        }
    }

    void clearBestLaps() {
        SharedPreferences.Editor editor = prefs.edit();
        for (int i = 0; i < 3; i++) {
            editor.remove("bestLap" + i);
        }
        editor.apply();
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
