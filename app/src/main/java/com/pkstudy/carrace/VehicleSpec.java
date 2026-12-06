package com.pkstudy.carrace;

/** Static description of a selectable vehicle. */
final class VehicleSpec {

    static final int TYPE_CAR = 0;
    static final int TYPE_BIKE = 1;

    final String name;
    final String className;
    final String tagline;
    final int type;
    final int bodyColor;
    final int accentColor;
    final int stripeColor;
    final int rimColor;
    final float maxSpeed;   // m/s
    final float accel;      // m/s2
    final float brake;      // m/s2
    final float grip;       // steering multiplier
    final float halfWidth;
    final float halfLength;
    final float wheelBase;
    final int style;

    private VehicleSpec(String name, String className, String tagline, int type,
                        int bodyColor, int accentColor, int stripeColor, int rimColor,
                        float maxSpeed, float accel, float brake, float grip,
                        float halfWidth, float halfLength, float wheelBase, int style) {
        this.name = name;
        this.className = className;
        this.tagline = tagline;
        this.type = type;
        this.bodyColor = bodyColor;
        this.accentColor = accentColor;
        this.stripeColor = stripeColor;
        this.rimColor = rimColor;
        this.maxSpeed = maxSpeed;
        this.accel = accel;
        this.brake = brake;
        this.grip = grip;
        this.halfWidth = halfWidth;
        this.halfLength = halfLength;
        this.wheelBase = wheelBase;
        this.style = style;
    }

    float maxSpeedKmh() {
        return maxSpeed * 3.6f;
    }

    static final VehicleSpec[] ALL = {
            new VehicleSpec(
                    "FALCON GT", "SUPERCAR", "Balanced all-rounder",
                    TYPE_CAR, 0xD01818, 0x8E0F0F, 0xF4F4F4, 0xB8BEC4,
                    61.0f, 12.6f, 26.0f, 1.00f,
                    1.05f, 2.25f, 2.75f, 0),
            new VehicleSpec(
                    "VORTEX X", "HYPERCAR", "Top speed monster",
                    TYPE_CAR, 0x1565C0, 0x0B3C7A, 0x00E5FF, 0xDDE3E8,
                    64.5f, 11.6f, 25.0f, 1.08f,
                    1.06f, 2.32f, 2.82f, 1),
            new VehicleSpec(
                    "BLAZE RS", "MUSCLE", "Explosive acceleration",
                    TYPE_CAR, 0xF9A825, 0x8A5A00, 0x171A20, 0x61686E,
                    58.0f, 14.8f, 27.0f, 0.94f,
                    1.08f, 2.28f, 2.85f, 2),
            new VehicleSpec(
                    "RAPTOR 900", "SUPERBIKE", "Flicks through corners",
                    TYPE_BIKE, 0x2E7D32, 0x00E676, 0xF4F4F4, 0x2B2F33,
                    61.5f, 15.6f, 28.0f, 1.22f,
                    0.50f, 1.20f, 1.50f, 3)
    };

    /** AI vehicles, excluding the player's choice. */
    static VehicleSpec[] aiVehicles(int playerVehicle) {
        VehicleSpec[] result = new VehicleSpec[3];
        int cursor = 0;
        for (int i = 0; i < ALL.length && cursor < 3; i++) {
            if (i != playerVehicle) {
                result[cursor++] = ALL[i];
            }
        }
        return result;
    }
}
