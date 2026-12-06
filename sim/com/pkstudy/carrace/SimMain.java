package com.pkstudy.carrace;

public final class SimMain {
    private static final float[] TMP = new float[8];
    private static final int[] IDX = new int[1];
    private static final float[] LAT = new float[1];

    public static void main(String[] args) {
        Track track = new Track();
        System.out.printf("track length=%.1fm%n", track.length());
        int[] vehicles = {0, 1, 2, 3};
        for (int v : vehicles) {
            run(track, GameSession.MODE_QUICK, v, 0);
        }
        run(track, GameSession.MODE_TIME, 0, 1);
        run(track, GameSession.MODE_FREE, 3, 2);
    }

    private static void run(Track track, int mode, int vehicle, int driver) {
        GameSession s = new GameSession(track, mode, vehicle, driver, 0f, 0);
        float dt = 1f / 60f;
        float maxSpeed = 0f;
        float minLap = 999f;
        int lastLap = 0;
        long steps = 0;
        float timeLimit = mode == GameSession.MODE_FREE ? 40f : 240f;
        while (steps * dt < timeLimit) {
            autopilot(s);
            s.update(dt);
            steps++;
            if (s.state == GameSession.STATE_FINISHED) {
                break;
            }
            maxSpeed = Math.max(maxSpeed, s.getSpeedKmh());
            int lap = s.getLap();
            if (lap != lastLap && lap > 1) {
                System.out.printf("  vehicle %d lap %d t=%.1f best=%.1f last=%.1f%n",
                        vehicle, lap, s.raceTime, s.getBestLap(), s.getLastLap());
            }
            lastLap = lap;
            if (Float.isNaN(s.player.x) || Float.isNaN(s.player.z) || Float.isNaN(s.player.speed)) {
                throw new RuntimeException("NaN in physics");
            }
        }
        System.out.printf(
                "mode=%d veh=%d state=%d t=%.1f laps=%d pos=%d best=%.1f crash=%d maxKmh=%.0f%n",
                mode, vehicle, s.state, s.getRaceTime(), s.getLap(), s.getPosition(),
                s.getBestLap(), s.crashCounter, maxSpeed);
        if (mode != GameSession.MODE_FREE && s.state != GameSession.STATE_FINISHED) {
            System.out.printf("  !! player did not finish in %.0fs, progress=%.0f/%.0f%n",
                    timeLimit, s.player.progress, track.length());
        }
        if (mode == GameSession.MODE_QUICK) {
            for (GameSession.Racer r : s.getRacers()) {
                System.out.printf("   %s lap=%d prog=%.0f finished=%s finPos=%d t=%.1f%n",
                        r.name, r.lap, r.progress, r.finished, r.finishPosition, r.finishTime);
            }
        }
    }

    private static void autopilot(GameSession s) {
        GameSession.Racer p = s.player;
        if (s.state != GameSession.STATE_RACING) {
            s.input.gas = false;
            s.input.brake = false;
            return;
        }
        float look = 14f + Math.abs(p.speed) * 0.25f;
        TMP[0] = 0;
        s.track.sampleAt(p.progress + look, TMP);
        float dx = TMP[0] - p.x;
        float dz = TMP[1] - p.z;
        float desired = (float) Math.atan2(dx, -dz);
        float diff = desired - p.heading;
        while (diff > Math.PI) diff -= Math.PI * 2;
        while (diff < -Math.PI) diff += Math.PI * 2;
        float lateral = s.track.lateralAt(p.x, p.z, p.progress);
        float steer = diff * 2.0f - lateral * 0.035f;
        s.input.steer = Math.max(-1f, Math.min(1f, steer));
        s.input.tilt = 0f;

        s.track.sampleAt(p.progress + 24f, TMP);
        float k = Math.abs(TMP[6]);
        float corner = k > 0.0004f ? (float) Math.sqrt(15f / k) : 999f;
        float target = Math.min(p.spec.maxSpeed, corner * 1.02f);
        if (Math.abs(p.speed) > target * 1.02f && p.speed > 10f) {
            s.input.gas = false;
            s.input.brake = true;
        } else {
            s.input.gas = true;
            s.input.brake = false;
        }
        s.input.nitro = p.nitro > 60f;
    }
}
