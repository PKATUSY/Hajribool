package com.pkstudy.carrace;

import java.util.Random;

/**
 * The coastal circuit: a smooth closed loop generated in polar coordinates,
 * sampled by arc length, with tangent/normal/curvature for physics and AI.
 * It also bakes the complete static environment into a {@link WorldMesh}.
 */
final class Track {

    static final int SAMPLES = 720;
    static final float HALF_WIDTH = 8.0f;
    static final float BARRIER_LATERAL = 9.15f;
    static final float ROAD_Y = 0.08f;
    static final float DRIVE_LIMIT = 8.05f;

    // environment palette
    private static final int C_GRASS = 0x3E7D44;
    private static final int C_GRASS_DARK = 0x336B3B;
    private static final int C_SAND = 0xC9B382;
    private static final int C_OCEAN = 0x14536B;
    private static final int C_OCEAN_DEEP = 0x0E3F55;
    private static final int C_ROAD = 0x3B3E44;
    private static final int C_ROAD_DARK = 0x34373D;
    private static final int C_LINE = 0xE9E7DC;
    private static final int C_CURB_RED = 0xC62828;
    private static final int C_CURB_WHITE = 0xECECEC;
    private static final int C_RAIL = 0xA7AFB6;
    private static final int C_POST = 0x59616A;
    private static final int C_GANTRY = 0x1C2128;
    private static final int C_GOLD = 0xFFC107;
    private static final int C_TRUNK = 0x5C3B22;
    private static final int C_PALM = 0x2F8F4E;
    private static final int C_PALM_LIGHT = 0x43A85E;
    private static final int C_PINE = 0x1F6B34;
    private static final int C_PINE_LIGHT = 0x2E8445;
    private static final int C_MOUNTAIN = 0x3F6B4B;
    private static final int C_MOUNTAIN_TOP = 0x78827E;
    private static final int C_ROCK = 0x767B78;
    private static final int C_CLOUD = 0xF2F5F7;
    private static final int C_LIGHTHOUSE_RED = 0xC23B32;
    private static final int C_LIGHTHOUSE_WHITE = 0xEFEADF;

    final float length;
    private final float[] px = new float[SAMPLES];
    private final float[] pz = new float[SAMPLES];
    private final float[] tx = new float[SAMPLES];
    private final float[] tz = new float[SAMPLES];
    private final float[] nx = new float[SAMPLES];
    private final float[] nz = new float[SAMPLES];
    private final float[] dist = new float[SAMPLES];
    private final float[] curvature = new float[SAMPLES];

    private final float[] scratchA = new float[8];
    private final float[] scratchB = new float[8];

    Track() {
        final int raw = 3600;
        double[] rawX = new double[raw + 1];
        double[] rawZ = new double[raw + 1];
        double[] rawS = new double[raw + 1];
        for (int i = 0; i <= raw; i++) {
            double t = Math.PI * 2.0 * i / raw;
            double r = 150.0
                    + 30.0 * Math.sin(2.0 * t + 0.8)
                    + 10.0 * Math.sin(3.0 * t + 2.2)
                    + 5.0 * Math.cos(5.0 * t);
            rawX[i] = r * Math.cos(t);
            rawZ[i] = r * Math.sin(t);
            if (i > 0) {
                rawS[i] = rawS[i - 1] + Math.hypot(
                        rawX[i] - rawX[i - 1], rawZ[i] - rawZ[i - 1]);
            }
        }
        length = (float) rawS[raw];

        int cursor = 0;
        for (int i = 0; i < SAMPLES; i++) {
            double target = length * i / SAMPLES;
            while (cursor < raw - 1 && rawS[cursor + 1] < target) {
                cursor++;
            }
            double span = rawS[cursor + 1] - rawS[cursor];
            double f = span > 1e-9 ? (target - rawS[cursor]) / span : 0;
            px[i] = (float) (rawX[cursor] + (rawX[cursor + 1] - rawX[cursor]) * f);
            pz[i] = (float) (rawZ[cursor] + (rawZ[cursor + 1] - rawZ[cursor]) * f);
            dist[i] = (float) target;
        }

        for (int i = 0; i < SAMPLES; i++) {
            int a = (i - 1 + SAMPLES) % SAMPLES;
            int c = (i + 1) % SAMPLES;
            float dx = px[c] - px[a];
            float dz = pz[c] - pz[a];
            float len = (float) Math.sqrt(dx * dx + dz * dz);
            tx[i] = dx / len;
            tz[i] = dz / len;
            // right-hand normal
            nx[i] = -tz[i];
            nz[i] = tx[i];
        }

        // signed curvature from neighbouring points
        for (int i = 0; i < SAMPLES; i++) {
            int a = (i - 1 + SAMPLES) % SAMPLES;
            int c = (i + 1) % SAMPLES;
            float abx = px[i] - px[a];
            float abz = pz[i] - pz[a];
            float bcx = px[c] - px[i];
            float bcz = pz[c] - pz[i];
            float cax = px[a] - px[c];
            float caz = pz[a] - pz[c];
            float cross = abx * bcz - abz * bcx;
            float ab = (float) Math.hypot(abx, abz);
            float bc = (float) Math.hypot(bcx, bcz);
            float ca = (float) Math.hypot(cax, caz);
            float denom = ab * bc * ca;
            curvature[i] = denom > 1e-5f ? 2f * cross / denom : 0f;
        }
        for (int pass = 0; pass < 3; pass++) {
            float[] smooth = new float[SAMPLES];
            for (int i = 0; i < SAMPLES; i++) {
                float total = 0f;
                for (int k = -2; k <= 2; k++) {
                    total += curvature[(i + k + SAMPLES) % SAMPLES];
                }
                smooth[i] = total / 5f;
            }
            System.arraycopy(smooth, 0, curvature, 0, SAMPLES);
        }
    }

    int sampleCount() {
        return SAMPLES;
    }

    float length() {
        return length;
    }

    /**
     * Interpolated centreline data: out = {x, z, tx, tz, nx, nz, curvature}.
     */
    void sampleAt(float s, float[] out) {
        float wrapped = wrap(s);
        float f = wrapped / length * SAMPLES;
        int i0 = (int) Math.floor(f) % SAMPLES;
        int i1 = (i0 + 1) % SAMPLES;
        float t = f - (float) Math.floor(f);
        out[0] = px[i0] + (px[i1] - px[i0]) * t;
        out[1] = pz[i0] + (pz[i1] - pz[i0]) * t;
        float utx = tx[i0] + (tx[i1] - tx[i0]) * t;
        float utz = tz[i0] + (tz[i1] - tz[i0]) * t;
        float len = (float) Math.hypot(utx, utz);
        if (len < 1e-5f) {
            len = 1f;
        }
        out[2] = utx / len;
        out[3] = utz / len;
        out[4] = -out[3];
        out[5] = out[2];
        out[6] = curvature[i0] + (curvature[i1] - curvature[i0]) * t;
    }

    float wrap(float s) {
        float v = s % length;
        if (v < 0f) {
            v += length;
        }
        return v;
    }

    float headingAt(float s) {
        sampleAt(s, scratchA);
        return (float) Math.atan2(scratchA[2], -scratchA[3]);
    }

    int nearestIndex(float x, float z, int hint) {
        int best = 0;
        float bestDist = Float.MAX_VALUE;
        int start;
        int end;
        if (hint >= 0 && hint < SAMPLES) {
            start = hint - 40;
            end = hint + 40;
        } else {
            start = 0;
            end = SAMPLES;
        }
        for (int k = start; k <= end; k++) {
            int i = (k % SAMPLES + SAMPLES) % SAMPLES;
            float dx = x - px[i];
            float dz = z - pz[i];
            float d = dx * dx + dz * dz;
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        if (bestDist > 900f) {
            for (int i = 0; i < SAMPLES; i++) {
                float dx = x - px[i];
                float dz = z - pz[i];
                float d = dx * dx + dz * dz;
                if (d < bestDist) {
                    bestDist = d;
                    best = i;
                }
            }
        }
        return best;
    }

    /**
     * Distance along the lap for a world point. outIndex[0] receives the nearest
     * centreline sample so callers can keep a search hint.
     */
    float progressAt(float x, float z, int hint, int[] outIndex, float[] lateralOut) {
        int i = nearestIndex(x, z, hint);
        float dx = x - px[i];
        float dz = z - pz[i];
        float along = dx * tx[i] + dz * tz[i];
        float s = dist[i] + along;
        if (s < 0f) {
            s += length;
        } else if (s >= length) {
            s -= length;
        }
        if (outIndex != null) {
            outIndex[0] = i;
        }
        if (lateralOut != null) {
            lateralOut[0] = dx * nx[i] + dz * nz[i];
        }
        return s;
    }

    float lateralAt(float x, float z, float s) {
        sampleAt(s, scratchA);
        return (x - scratchA[0]) * scratchA[4] + (z - scratchA[1]) * scratchA[5];
    }

    float[] minimapPoints(int count) {
        float[] points = new float[count * 2];
        // Local scratch: the HUD builds the map on the UI thread while the GL
        // thread is already simulating, so do not share Track.scratchA.
        float[] sample = new float[8];
        for (int i = 0; i < count; i++) {
            sampleAt(length * i / count, sample);
            points[i * 2] = sample[0];
            points[i * 2 + 1] = sample[1];
        }
        return points;
    }

    // ------------------------------------------------------------ world

    void buildWorld(WorldMesh.Builder b) {
        Random rnd = new Random(20261206L);

        // sea, beach and island
        b.disc(0f, -0.9f, 0f, 1450f, 128, C_OCEAN_DEEP);
        b.disc(0f, -0.65f, 0f, 330f, 96, C_OCEAN);
        b.ring(0f, 0.01f, 0f, 232f, 252f, 128, C_SAND);
        b.disc(0f, 0.02f, 0f, 233f, 128, C_GRASS);
        b.disc(0f, 0.035f, 0f, 112f, 64, C_GRASS_DARK);

        buildRoad(b, rnd);
        buildBarriers(b);
        buildScenery(b, rnd);
        buildMountains(b);
        buildLighthouse(b);
        buildDistantIslands(b);
        buildClouds(b, rnd);
    }

    private void buildRoad(WorldMesh.Builder b, Random rnd) {
        float[] a = scratchA;
        float[] c = scratchB;
        for (int i = 0; i < SAMPLES; i++) {
            int j = (i + 1) % SAMPLES;
            // asphalt
            int roadColor = ((i / 7) % 2 == 0) ? C_ROAD : C_ROAD_DARK;
            b.upQuad(px[i] - nx[i] * HALF_WIDTH, pz[i] - nz[i] * HALF_WIDTH,
                    px[j] - nx[j] * HALF_WIDTH, pz[j] - nz[j] * HALF_WIDTH,
                    px[j] + nx[j] * HALF_WIDTH, pz[j] + nz[j] * HALF_WIDTH,
                    px[i] + nx[i] * HALF_WIDTH, pz[i] + nz[i] * HALF_WIDTH,
                    ROAD_Y, roadColor);

            // solid edge lines
            addStrip(b, i, j, 7.42f, 7.62f, ROAD_Y + 0.022f, C_LINE);
            addStrip(b, i, j, -7.62f, -7.42f, ROAD_Y + 0.022f, C_LINE);

            // red / white curbs
            int curbColor = ((int) (dist[i] / 4f)) % 2 == 0 ? C_CURB_RED : C_CURB_WHITE;
            addStrip(b, i, j, 7.9f, 8.72f, ROAD_Y + 0.012f, curbColor);
            addStrip(b, i, j, -8.72f, -7.9f, ROAD_Y + 0.012f, curbColor);

            // dashed centre line
            if ((int) (dist[i] / 4f) % 2 == 0) {
                addStrip(b, i, j, -0.09f, 0.09f, ROAD_Y + 0.02f, C_LINE);
            }
        }

        // checkered start band around s=0
        for (int row = 0; row < 2; row++) {
            float s0 = row * 0.9f - 0.9f;
            float s1 = s0 + 0.9f;
            for (int col = 0; col < 12; col++) {
                float lat0 = -HALF_WIDTH + col * (HALF_WIDTH * 2f / 12f);
                float lat1 = lat0 + (HALF_WIDTH * 2f / 12f);
                int color = ((row + col) % 2 == 0) ? 0xF4F4F0 : 0x171A20;
                flatRect(b, s0, s1, lat0, lat1, ROAD_Y + 0.03f, color, a, c);
            }
        }

        // start gantry
        sampleAt(0f, a);
        float gantryYaw = headingAt(0f);
        float leftX = a[0] - a[4] * 10.6f;
        float leftZ = a[1] - a[5] * 10.6f;
        float rightX = a[0] + a[4] * 10.6f;
        float rightZ = a[1] + a[5] * 10.6f;
        b.box(leftX, 3.2f, leftZ, 0.7f, 6.4f, 0.7f, gantryYaw, C_GANTRY);
        b.box(rightX, 3.2f, rightZ, 0.7f, 6.4f, 0.7f, gantryYaw, C_GANTRY);
        b.beam(leftX, 6.15f, leftZ, rightX, 6.15f, rightZ, 0.75f, 0.75f, C_GANTRY);
        b.beam(leftX, 6.62f, leftZ, rightX, 6.62f, rightZ, 0.15f, 0.16f, C_GOLD);
        b.box(leftX, 5.9f, leftZ, 1.1f, 0.25f, 1.1f, gantryYaw, C_GOLD);
        b.box(rightX, 5.9f, rightZ, 1.1f, 0.25f, 1.1f, gantryYaw, C_GOLD);
    }

    private void addStrip(WorldMesh.Builder b, int i, int j,
                          float lat0, float lat1, float y, int color) {
        // normals are up; wind order does not matter with culling disabled
        b.upQuad(px[i] + nx[i] * lat0, pz[i] + nz[i] * lat0,
                px[j] + nx[j] * lat0, pz[j] + nz[j] * lat0,
                px[j] + nx[j] * lat1, pz[j] + nz[j] * lat1,
                px[i] + nx[i] * lat1, pz[i] + nz[i] * lat1,
                y, color);
    }

    private void flatRect(WorldMesh.Builder b, float s0, float s1,
                          float lat0, float lat1, float y, int color,
                          float[] a, float[] c) {
        sampleAt(s0, a);
        sampleAt(s1, c);
        float ax = a[0] + a[4] * lat0;
        float az = a[1] + a[5] * lat0;
        float bx = c[0] + c[4] * lat0;
        float bz = c[1] + c[5] * lat0;
        float cx = c[0] + c[4] * lat1;
        float cz = c[1] + c[5] * lat1;
        float dx = a[0] + a[4] * lat1;
        float dz = a[1] + a[5] * lat1;
        b.upQuad(ax, az, bx, bz, cx, cz, dx, dz, y, color);
    }

    private void buildBarriers(WorldMesh.Builder b) {
        for (int i = 0; i < SAMPLES; i++) {
            int j = (i + 1) % SAMPLES;
            for (int side = -1; side <= 1; side += 2) {
                float lat = BARRIER_LATERAL * side;
                float ix0 = px[i] + nx[i] * lat;
                float iz0 = pz[i] + nz[i] * lat;
                float ix1 = px[j] + nx[j] * lat;
                float iz1 = pz[j] + nz[j] * lat;
                // inward face
                b.quadN(ix0, 0.55f, iz0, ix1, 0.55f, iz1,
                        ix1, 0.9f, iz1, ix0, 0.9f, iz0,
                        -nx[i] * side, 0f, -nz[i] * side, C_RAIL);
                // outward face
                b.quadN(ix0, 0.55f, iz0, ix0, 0.9f, iz0,
                        ix1, 0.9f, iz1, ix1, 0.55f, iz1,
                        nx[i] * side, 0f, nz[i] * side, C_RAIL);
                // top cap
                float top0 = lat - 0.11f * side;
                float top1 = lat + 0.11f * side;
                b.upQuad(px[i] + nx[i] * top0, pz[i] + nz[i] * top0,
                        px[j] + nx[j] * top0, pz[j] + nz[j] * top0,
                        px[j] + nx[j] * top1, pz[j] + nz[j] * top1,
                        px[i] + nx[i] * top1, pz[i] + nz[i] * top1,
                        0.9f, C_RAIL);
            }
        }
        for (int i = 0; i < SAMPLES; i += 4) {
            float yaw = headingAt(dist[i]);
            for (int side = -1; side <= 1; side += 2) {
                float lat = BARRIER_LATERAL * side;
                b.box(px[i] + nx[i] * lat, 0.46f, pz[i] + nz[i] * lat,
                        0.15f, 0.92f, 0.15f, yaw, C_POST);
            }
        }
    }

    private void buildScenery(WorldMesh.Builder b, Random rnd) {
        for (float s = 16f; s < length - 16f; s += 23f) {
            sampleAt(s, scratchA);
            float outwardSign = (scratchA[0] * scratchA[4] + scratchA[1] * scratchA[5]) >= 0f ? 1f : -1f;
            float offset = 12.5f + rnd.nextFloat() * 7.5f;
            float x = scratchA[0] + scratchA[4] * offset * outwardSign;
            float z = scratchA[1] + scratchA[5] * offset * outwardSign;
            palm(b, x, z, 0.85f + rnd.nextFloat() * 0.5f, rnd);
        }
        for (float s = 30f; s < length - 10f; s += 27f) {
            sampleAt(s, scratchA);
            float outwardSign = (scratchA[0] * scratchA[4] + scratchA[1] * scratchA[5]) >= 0f ? 1f : -1f;
            float offset = 12f + rnd.nextFloat() * 9f;
            float x = scratchA[0] - scratchA[4] * offset * outwardSign;
            float z = scratchA[1] - scratchA[5] * offset * outwardSign;
            pine(b, x, z, 0.8f + rnd.nextFloat() * 0.55f);
        }
        for (float s = 40f; s < length - 20f; s += 51f) {
            sampleAt(s, scratchA);
            float sign = rnd.nextBoolean() ? 1f : -1f;
            float offset = 10.5f + rnd.nextFloat() * 4.5f;
            float x = scratchA[0] + scratchA[4] * offset * sign;
            float z = scratchA[1] + scratchA[5] * offset * sign;
            b.box(x, 0.35f + rnd.nextFloat() * 0.2f, z,
                    1.2f + rnd.nextFloat() * 1.8f,
                    0.7f + rnd.nextFloat() * 0.9f,
                    1.0f + rnd.nextFloat() * 1.6f,
                    rnd.nextFloat() * 6.28f, C_ROCK);
        }
        // rocks on the beach
        for (int i = 0; i < 18; i++) {
            double angle = rnd.nextFloat() * Math.PI * 2.0;
            float radius = 226f + rnd.nextFloat() * 18f;
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            b.box(x, 0.1f + rnd.nextFloat() * 0.35f, z,
                    0.8f + rnd.nextFloat() * 2.2f,
                    0.5f + rnd.nextFloat() * 1.2f,
                    0.8f + rnd.nextFloat() * 2.0f,
                    rnd.nextFloat() * 6.28f, C_ROCK);
        }
    }

    private void palm(WorldMesh.Builder b, float x, float z, float scale, Random rnd) {
        float leanX = (rnd.nextFloat() - 0.5f) * 1.8f * scale;
        float leanZ = (rnd.nextFloat() - 0.5f) * 1.8f * scale;
        float h = 4.6f * scale;
        b.cylinder(x, 0f, z, 0.26f * scale, 0.18f * scale, h * 0.5f, 8, C_TRUNK);
        b.cylinder(x + leanX * 0.35f, h * 0.5f, z + leanZ * 0.35f,
                0.18f * scale, 0.13f * scale, h * 0.5f, 8, C_TRUNK);
        float crownX = x + leanX * 0.7f;
        float crownZ = z + leanZ * 0.7f;
        float crownY = h;
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2.0 * i / 8 + rnd.nextDouble() * 0.25;
            float dirX = (float) Math.cos(angle);
            float dirZ = (float) Math.sin(angle);
            float tip = (2.0f + rnd.nextFloat() * 0.9f) * scale;
            b.beam(crownX, crownY, crownZ,
                    crownX + dirX * tip, crownY - 0.9f * scale + rnd.nextFloat() * 0.3f,
                    crownZ + dirZ * tip,
                    0.5f * scale, 0.09f * scale,
                    i % 2 == 0 ? C_PALM : C_PALM_LIGHT);
        }
        b.box(crownX, crownY - 0.1f, crownZ, 0.3f * scale, 0.3f * scale, 0.3f * scale,
                0f, 0x6B4A2A);
    }

    private void pine(WorldMesh.Builder b, float x, float z, float scale) {
        b.cylinder(x, 0f, z, 0.24f * scale, 0.16f * scale, 1.8f * scale, 7, C_TRUNK);
        b.cone(x, 1.2f * scale, z, 1.75f * scale, 3.4f * scale, 8, C_PINE);
        b.cone(x, 2.9f * scale, z, 1.25f * scale, 2.6f * scale, 8, C_PINE_LIGHT);
        b.cone(x, 4.3f * scale, z, 0.75f * scale, 1.7f * scale, 8, C_PINE);
    }

    private void buildMountains(WorldMesh.Builder b) {
        mountain(b, -28f, -18f, 42f, 58f);
        mountain(b, 24f, 35f, 38f, 46f);
        mountain(b, -58f, 42f, 34f, 40f);
        mountain(b, 56f, -32f, 30f, 36f);
        mountain(b, 4f, -64f, 40f, 50f);
        mountain(b, 0f, 78f, 30f, 34f);
    }

    private void mountain(WorldMesh.Builder b, float x, float z, float radius, float height) {
        b.cone(x, 0f, z, radius, height, 12, C_MOUNTAIN);
        b.cone(x, height * 0.55f, z, radius * 0.52f, height * 0.5f, 10, C_MOUNTAIN_TOP);
    }

    private void buildLighthouse(WorldMesh.Builder b) {
        float angle = 2.35f;
        float x = (float) Math.cos(angle) * 238f;
        float z = (float) Math.sin(angle) * 238f;
        b.cylinder(x, 0f, z, 3.2f, 2.3f, 14f, 12, C_LIGHTHOUSE_RED);
        b.cylinder(x, 3.6f, z, 2.6f, 2.1f, 4.0f, 12, C_LIGHTHOUSE_WHITE);
        b.cylinder(x, 7.6f, z, 2.3f, 1.7f, 4.0f, 12, C_LIGHTHOUSE_RED);
        b.cylinder(x, 11.6f, z, 1.9f, 1.4f, 3.5f, 12, C_LIGHTHOUSE_WHITE);
        b.cylinder(x, 15.1f, z, 1.6f, 1.6f, 0.4f, 12, C_GANTRY);
        b.cylinder(x, 15.5f, z, 1.15f, 1.15f, 1.4f, 12, 0xE8E3C3);
        b.cone(x, 16.9f, z, 1.5f, 1.4f, 10, C_LIGHTHOUSE_RED);
        b.box(x + 1.6f, 16.2f, z, 0.6f, 0.6f, 0.6f, 0f, C_GOLD);
    }

    private void buildDistantIslands(WorldMesh.Builder b) {
        island(b, 430f, -260f, 60f, 52f);
        island(b, -520f, 190f, 85f, 40f);
        island(b, 320f, 470f, 70f, 68f);
        island(b, -250f, -520f, 55f, 34f);
    }

    private void island(WorldMesh.Builder b, float x, float z, float sandRadius, float peak) {
        b.disc(x, -0.55f, z, sandRadius * 1.5f, 24, C_SAND);
        b.cone(x, -0.5f, z, sandRadius, peak, 10, C_MOUNTAIN);
        b.cone(x, peak * 0.45f, z, sandRadius * 0.45f, peak * 0.6f, 8, C_MOUNTAIN_TOP);
    }

    private void buildClouds(WorldMesh.Builder b, Random rnd) {
        for (int i = 0; i < 7; i++) {
            double angle = rnd.nextDouble() * Math.PI * 2.0;
            float radius = 260f + rnd.nextFloat() * 380f;
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            float y = 95f + rnd.nextFloat() * 55f;
            float size = 14f + rnd.nextFloat() * 22f;
            b.box(x, y, z, size, 4.5f, size * 0.55f, (float) angle + 0.4f, C_CLOUD);
            b.box(x + size * 0.45f, y - 1.2f, z - size * 0.1f,
                    size * 0.75f, 3.5f, size * 0.45f, (float) angle + 1.1f, C_CLOUD);
            b.box(x - size * 0.5f, y - 0.8f, z + size * 0.15f,
                    size * 0.6f, 3.0f, size * 0.4f, (float) angle - 0.6f, C_CLOUD);
        }
    }
}
