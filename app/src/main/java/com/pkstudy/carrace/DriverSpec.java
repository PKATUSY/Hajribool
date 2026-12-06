package com.pkstudy.carrace;

/** Cosmetic driver profile. */
final class DriverSpec {

    final String name;
    final String tagline;
    final int suitColor;
    final int helmetColor;

    private DriverSpec(String name, String tagline, int suitColor, int helmetColor) {
        this.name = name;
        this.tagline = tagline;
        this.suitColor = suitColor;
        this.helmetColor = helmetColor;
    }

    static final DriverSpec[] ALL = {
            new DriverSpec("ARJUN", "The ace", 0xD32F2F, 0xFFC107),
            new DriverSpec("MEERA", "Ice line", 0x00BCD4, 0xF4F4F4),
            new DriverSpec("KABIR", "Wildcard", 0xF9A825, 0x171A20)
    };
}
