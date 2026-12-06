package com.pkstudy.carrace;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * The complete 3D renderer: coastal circuit, four racers, drone, particles and
 * the rotating showroom. Everything static lives in a single vertex-coloured
 * VBO so a full frame needs only a handful of environment draw calls.
 */
final class GameRenderer implements GLSurfaceView.Renderer {

    private static final String VERTEX_SHADER =
            "uniform mat4 uMvp;\n" +
            "uniform mat4 uModel;\n" +
            "uniform mat4 uView;\n" +
            "uniform vec3 uLightDir;\n" +
            "uniform float uUseVertexColor;\n" +
            "attribute vec3 aPosition;\n" +
            "attribute vec3 aNormal;\n" +
            "attribute vec3 aColor;\n" +
            "varying float vLight;\n" +
            "varying float vDepth;\n" +
            "varying vec3 vColor;\n" +
            "void main() {\n" +
            "    vec4 world = uModel * vec4(aPosition, 1.0);\n" +
            "    vec3 n = normalize((uModel * vec4(aNormal, 0.0)).xyz);\n" +
            "    vLight = 0.40 + 0.60 * max(dot(n, normalize(uLightDir)), 0.0);\n" +
            "    vDepth = max(0.0, -(uView * world).z);\n" +
            "    vColor = mix(vec3(1.0), aColor, uUseVertexColor);\n" +
            "    gl_Position = uMvp * vec4(aPosition, 1.0);\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "precision mediump float;\n" +
            "uniform vec4 uColor;\n" +
            "uniform float uLit;\n" +
            "uniform vec3 uFogColor;\n" +
            "uniform float uFogNear;\n" +
            "uniform float uFogFar;\n" +
            "varying float vLight;\n" +
            "varying float vDepth;\n" +
            "varying vec3 vColor;\n" +
            "void main() {\n" +
            "    float light = mix(1.0, vLight, uLit);\n" +
            "    float fog = smoothstep(uFogNear, uFogFar, vDepth);\n" +
            "    vec3 base = uColor.rgb * vColor * light;\n" +
            "    gl_FragColor = vec4(mix(base, uFogColor, fog), uColor.a);\n" +
            "}\n";

    private static final String SKY_VERTEX =
            "attribute vec2 aPosition;\n" +
            "varying vec2 vUV;\n" +
            "void main() {\n" +
            "    vUV = aPosition * 0.5 + 0.5;\n" +
            "    gl_Position = vec4(aPosition, 0.999, 1.0);\n" +
            "}\n";

    private static final String SKY_FRAGMENT =
            "precision mediump float;\n" +
            "uniform vec3 uTopColor;\n" +
            "uniform vec3 uBottomColor;\n" +
            "uniform vec3 uSunColor;\n" +
            "uniform vec2 uSunPos;\n" +
            "uniform float uGlow;\n" +
            "varying vec2 vUV;\n" +
            "void main() {\n" +
            "    float t = smoothstep(0.0, 0.85, vUV.y);\n" +
            "    vec3 col = mix(uBottomColor, uTopColor, pow(t, 0.85));\n" +
            "    float d = distance(vUV, uSunPos);\n" +
            "    col += uSunColor * (exp(-d * d * 130.0) * uGlow + exp(-d * d * 22.0) * uGlow * 0.30);\n" +
            "    col += uSunColor * exp(-abs(vUV.y - 0.06) * 34.0) * 0.05 * uGlow;\n" +
            "    gl_FragColor = vec4(col, 1.0);\n" +
            "}\n";

    private static final float SKY_R = 0.55f;
    private static final float SKY_G = 0.73f;
    private static final float SKY_B = 0.83f;

    private static final int COLOR_GLASS = 0x0E1720;
    private static final int COLOR_TIRE = 0x0C0E10;
    private static final int COLOR_BLACK = 0x12161B;
    private static final int COLOR_WHITE = 0xF2F2EC;
    private static final int COLOR_HEADLIGHT = 0xFFF3C4;
    private static final int COLOR_TAIL = 0xFF2A1D;
    private static final int COLOR_PLATE = 0xE8E4D8;
    private static final int COLOR_SUIT_DARK = 0x171D24;

    final Track track = new Track();

    private volatile GameSession session;
    private volatile int showroomVehicle = 0;
    private volatile int showroomDriver = 0;
    private float showroomClock;
    private volatile float showroomBias = 1f;
    private volatile float showroomBiasTarget = 1f;

    private final WorldMesh worldMesh = new WorldMesh();
    private final WorldMesh studioMesh = new WorldMesh();

    private final float[] projection = new float[16];
    private final float[] view = new float[16];
    private final float[] viewProjection = new float[16];
    private final float[] model = new float[16];
    private final float[] local = new float[16];
    private final float[] partModel = new float[16];
    private final float[] mvp = new float[16];
    private final float[] root = new float[16];
    private final float[] droneRoot = new float[16];
    private final float[] sample = new float[8];

    private int program;
    private int aPosition;
    private int aNormal;
    private int aColor;
    private int uMvp;
    private int uModel;
    private int uView;
    private int uLightDir;
    private int uColor;
    private int uLit;
    private int uFogColor;
    private int uFogNear;
    private int uFogFar;
    private int uUseVertexColor;

    private int skyProgram;
    private int skyPosition;
    private int skyTop;
    private int skyBottom;
    private int skySunColor;
    private int skySunPos;
    private int skyGlow;
    private FloatBuffer skyBuffer;

    private Mesh cube;
    private Mesh plane;
    private Mesh cone;
    private Mesh cylinder;
    private Mesh sphere;
    private Mesh disc;

    private int viewWidth = 1;
    private int viewHeight = 1;
    private long lastFrameNs;
    private float clock;

    private final float[] camPos = new float[3];
    private final float[] camLook = new float[3];
    private boolean cameraReady;
    private float cameraHeightOffset;
    private float droneX;
    private float droneY;
    private float droneZ;

    GameRenderer() {
    }

    GameSession getSession() {
        return session;
    }

    void setSession(GameSession newSession) {
        session = newSession;
        cameraReady = false;
        lastFrameNs = System.nanoTime();
    }

    void setShowroomSelection(int vehicle, int driver) {
        showroomVehicle = Math.max(0, Math.min(VehicleSpec.ALL.length - 1, vehicle));
        showroomDriver = Math.max(0, Math.min(DriverSpec.ALL.length - 1, driver));
    }

    void setCameraHeight(float offset) {
        cameraHeightOffset = Math.max(-1.2f, Math.min(2.8f, offset));
    }

    void setShowroomBias(float target) {
        showroomBiasTarget = target;
    }

    int getShowroomVehicle() {
        return showroomVehicle;
    }

    // ------------------------------------------------------------ lifecycle

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(SKY_R, SKY_G, SKY_B, 1f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthFunc(GLES20.GL_LEQUAL);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        GLES20.glDisable(GLES20.GL_BLEND);

        program = createProgram();
        aPosition = 0;
        aNormal = 1;
        aColor = 2;

        uMvp = GLES20.glGetUniformLocation(program, "uMvp");
        uModel = GLES20.glGetUniformLocation(program, "uModel");
        uView = GLES20.glGetUniformLocation(program, "uView");
        uLightDir = GLES20.glGetUniformLocation(program, "uLightDir");
        uColor = GLES20.glGetUniformLocation(program, "uColor");
        uLit = GLES20.glGetUniformLocation(program, "uLit");
        uFogColor = GLES20.glGetUniformLocation(program, "uFogColor");
        uFogNear = GLES20.glGetUniformLocation(program, "uFogNear");
        uFogFar = GLES20.glGetUniformLocation(program, "uFogFar");
        uUseVertexColor = GLES20.glGetUniformLocation(program, "uUseVertexColor");

        skyProgram = createSkyProgram();
        skyPosition = 0;
        skyTop = GLES20.glGetUniformLocation(skyProgram, "uTopColor");
        skyBottom = GLES20.glGetUniformLocation(skyProgram, "uBottomColor");
        skySunColor = GLES20.glGetUniformLocation(skyProgram, "uSunColor");
        skySunPos = GLES20.glGetUniformLocation(skyProgram, "uSunPos");
        skyGlow = GLES20.glGetUniformLocation(skyProgram, "uGlow");

        cube = Mesh.cube();
        plane = Mesh.plane();
        cone = Mesh.cone(14);
        cylinder = Mesh.cylinder(16);
        sphere = Mesh.sphere(8, 14);
        disc = Mesh.disc(28);

        skyBuffer = ByteBuffer.allocateDirect(12 * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        skyBuffer.put(new float[]{
                -1f, -1f, 1f, -1f, 1f, 1f,
                -1f, -1f, 1f, 1f, -1f, 1f
        }).position(0);

        worldMesh.release();
        WorldMesh.Builder worldBuilder = new WorldMesh.Builder();
        track.buildWorld(worldBuilder);
        worldMesh.upload(worldBuilder);

        studioMesh.release();
        WorldMesh.Builder studioBuilder = new WorldMesh.Builder();
        buildStudio(studioBuilder);
        studioMesh.upload(studioBuilder);

        lastFrameNs = System.nanoTime();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        viewWidth = Math.max(1, width);
        viewHeight = Math.max(1, height);
        GLES20.glViewport(0, 0, viewWidth, viewHeight);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        if (lastFrameNs == 0L) {
            lastFrameNs = now;
        }
        float dt = (now - lastFrameNs) / 1_000_000_000f;
        lastFrameNs = now;
        if (dt <= 0f || dt > 0.25f) {
            dt = 0.016f;
        }
        clock += dt;

        GameSession current = session;
        if (current == null) {
            showroomClock += dt;
            showroomBias += (showroomBiasTarget - showroomBias) * Math.min(1f, dt * 4.5f);
            renderShowroom(showroomClock);
        } else {
            current.update(dt);
            renderRace(current, dt);
        }
    }

    // ------------------------------------------------------------ race frame

    private void renderRace(GameSession game, float dt) {
        GameSession.Racer player = game.player;
        float speedFactor = Math.min(1f, Math.abs(player.speed) / player.spec.maxSpeed);
        float fov = 62f + speedFactor * 7f + (player.boosting ? 5f : 0f);
        applyProjection(fov, 0.35f, 1100f);

        updateDrone(game, dt);
        updateRaceCamera(game, dt, speedFactor);
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0);

        GLES20.glClearColor(SKY_R, SKY_G, SKY_B, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        drawSky(0x1E4F7B, 0xC9DEE9, 0xFFF4D3, 0.76f, 0.80f, 0.95f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);

        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(uView, 1, false, view, 0);
        GLES20.glUniform3f(uLightDir, -0.38f, 0.84f, 0.38f);
        GLES20.glUniform3f(uFogColor, 0.78f, 0.87f, 0.91f);
        GLES20.glUniform1f(uFogNear, 130f);
        GLES20.glUniform1f(uFogFar, 600f);
        GLES20.glUniform1f(uUseVertexColor, 1f);
        GLES20.glUniform4f(uColor, 1f, 1f, 1f, 1f);
        GLES20.glUniform1f(uLit, 1f);
        // The static world is already in world space: use the view-projection
        // directly and an identity model matrix. Without this the VBO would be
        // transformed by the previous frame's last vehicle/part matrix.
        GLES20.glUniformMatrix4fv(uMvp, 1, false, viewProjection, 0);
        Matrix.setIdentityM(model, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0);
        worldMesh.draw(aPosition, aNormal, aColor);
        GLES20.glDisableVertexAttribArray(aColor);
        GLES20.glUniform1f(uUseVertexColor, 0f);

        drawStartLights(game);
        drawRacerShadows(game);
        drawRacers(game, speedFactor);

        if (game.getCameraMode() == GameSession.CAMERA_CHASE) {
            drawDrone(game);
        }

        drawParticles(game);

        GLES20.glDisableVertexAttribArray(aPosition);
        GLES20.glDisableVertexAttribArray(aNormal);
    }

    private void drawRacers(GameSession game, float speedFactor) {
        for (GameSession.Racer racer : game.getRacers()) {
            boolean player = racer.player;
            float roll;
            if (racer.spec.type == VehicleSpec.TYPE_BIKE) {
                roll = -racer.steerAngle * 30f * Math.min(1f, Math.abs(racer.speed) / 18f);
            } else {
                roll = racer.steerAngle * 6.5f * Math.min(1f, Math.abs(racer.speed) / 25f);
            }
            Matrix.setIdentityM(root, 0);
            Matrix.translateM(root, 0, racer.x, Track.ROAD_Y, racer.z);
            Matrix.rotateM(root, 0, (float) Math.toDegrees(-racer.heading), 0f, 1f, 0f);
            if (Math.abs(roll) > 0.01f) {
                Matrix.rotateM(root, 0, roll, 0f, 0f, 1f);
            }

            float spin = racer.wheelSpin * 57.2958f;
            float steer = -(float) Math.toDegrees(racer.steerAngle);
            if (racer.spec.type == VehicleSpec.TYPE_BIKE) {
                drawBike(racer.spec, racer.driver, spin, steer, racer.boosting && player);
            } else {
                drawCar(racer.spec, racer.driver, spin, steer, racer.boosting && player);
            }

            if (player && racer.boosting) {
                drawBoostGlow(racer);
            }
        }
    }

    private void drawRacerShadows(GameSession game) {
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        for (GameSession.Racer racer : game.getRacers()) {
            float width = racer.spec.type == VehicleSpec.TYPE_BIKE ? 0.55f : 1.35f;
            float length = racer.spec.type == VehicleSpec.TYPE_BIKE ? 1.15f : 2.45f;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, racer.x, Track.ROAD_Y + 0.018f, racer.z);
            Matrix.rotateM(model, 0, (float) Math.toDegrees(-racer.heading), 0f, 1f, 0f);
            Matrix.scaleM(model, 0, width, 1f, length);
            drawMeshColored(disc, model, 0x000000, 0.34f, 0f);
        }
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void drawBoostGlow(GameSession.Racer racer) {
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glDepthMask(false);
        float pulse = 0.75f + 0.25f * (float) Math.sin(clock * 25f);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, racer.x, Track.ROAD_Y + 0.02f, racer.z);
        Matrix.scaleM(model, 0, 1.8f, 1f, 2.8f);
        drawMeshColored(disc, model, 0x00B8FF, 0.22f * pulse, 0f);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void drawStartLights(GameSession game) {
        float[] data = sample;
        track.sampleAt(0f, data);
        boolean green = game.state == GameSession.STATE_RACING && game.goFlash > 0f;
        boolean red = game.state == GameSession.STATE_COUNTDOWN;
        if (!green && !red) {
            return;
        }
        int color = green ? 0x2BFF6E : 0xFF2B2B;
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glDepthMask(false);
        for (int i = 0; i < 5; i++) {
            float lat = -4f + i * 2f;
            float x = data[0] + data[4] * lat;
            float z = data[1] + data[5] * lat;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, x, 5.55f, z);
            Matrix.scaleM(model, 0, 0.62f, 0.62f, 0.62f);
            drawMeshColored(sphere, model, color, 0.16f, 0f);
        }
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        for (int i = 0; i < 5; i++) {
            float lat = -4f + i * 2f;
            float x = data[0] + data[4] * lat;
            float z = data[1] + data[5] * lat;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, x, 5.55f, z);
            Matrix.scaleM(model, 0, 0.27f, 0.27f, 0.27f);
            drawMeshColored(sphere, model, color, 1f, 0f);
        }
    }

    private void drawParticles(GameSession game) {
        if (game.particleCount <= 0) {
            return;
        }
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);

        float rx = view[0];
        float ry = view[4];
        float rz = view[8];
        float ux = view[1];
        float uy = view[5];
        float uz = view[9];
        float fx = -view[2];
        float fy = -view[6];
        float fz = -view[10];

        for (int i = 0; i < game.particleCount; i++) {
            float life = game.partLife[i];
            float max = Math.max(0.001f, game.partMaxLife[i]);
            float t = Math.max(0f, Math.min(1f, life / max));
            float size = game.partSize[i] * (0.7f + 0.55f * (1f - t));
            Matrix.setIdentityM(partModel, 0);
            partModel[0] = rx * size;
            partModel[1] = ry * size;
            partModel[2] = rz * size;
            partModel[4] = fx * size;
            partModel[5] = fy * size;
            partModel[6] = fz * size;
            partModel[8] = ux * size;
            partModel[9] = uy * size;
            partModel[10] = uz * size;
            partModel[12] = game.partX[i];
            partModel[13] = game.partY[i];
            partModel[14] = game.partZ[i];
            float alpha = Math.min(0.85f, t * 0.95f);
            int color = game.partColor[i];
            if ((color & 0x00FFFFFF) == 0x40C4FF || (color & 0x00FFFFFF) == 0xFF6D00
                    || (color & 0x00FFFFFF) == 0xFFD54F) {
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
            } else {
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            }
            drawMeshColored(plane, partModel, color, alpha, 0f);
        }
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    // ------------------------------------------------------------ cameras

    private void updateRaceCamera(GameSession game, float dt, float speedFactor) {
        GameSession.Racer p = game.player;
        float fx = (float) Math.sin(p.heading);
        float fz = -(float) Math.cos(p.heading);
        float baseY = Track.ROAD_Y;

        float targetX;
        float targetY;
        float targetZ;
        float lookX;
        float lookY;
        float lookZ;
        float smooth;
        int mode = game.getCameraMode();

        if (mode == GameSession.CAMERA_HOOD) {
            // The height control also works from the hood view, but keep its
            // range tighter so the camera never dips into the road or floats
            // unrealistically far above the bonnet.
            float hoodOffset = Math.max(-0.55f, Math.min(1.40f, cameraHeightOffset));
            targetX = p.x + fx * 0.9f;
            targetY = baseY + 1.34f + hoodOffset;
            targetZ = p.z + fz * 0.9f;
            lookX = p.x + fx * 16f;
            lookY = baseY + 1.20f;
            lookZ = p.z + fz * 16f;
            smooth = 1f - (float) Math.exp(-dt * 22f);
        } else if (mode == GameSession.CAMERA_DRONE) {
            targetX = droneX;
            targetY = droneY;
            targetZ = droneZ;
            lookX = p.x + fx * 9f;
            lookY = baseY + 0.8f;
            lookZ = p.z + fz * 9f;
            smooth = 1f - (float) Math.exp(-dt * 6f);
        } else {
            // Keep the chase camera centred behind the car and at a stable
            // height: no steering roll or speed-based bobbing. The player can
            // raise/lower it with the camera-height buttons.
            targetX = p.x - fx * 7.4f;
            targetY = baseY + 3.05f + cameraHeightOffset;
            targetZ = p.z - fz * 7.4f;
            lookX = p.x + fx * 9.5f;
            lookY = baseY + 1.05f;
            lookZ = p.z + fz * 9.5f;
            smooth = 1f - (float) Math.exp(-dt * 14f);
        }

        if (!cameraReady) {
            camPos[0] = targetX;
            camPos[1] = targetY;
            camPos[2] = targetZ;
            camLook[0] = lookX;
            camLook[1] = lookY;
            camLook[2] = lookZ;
            cameraReady = true;
        } else {
            camPos[0] += (targetX - camPos[0]) * smooth;
            camPos[1] += (targetY - camPos[1]) * smooth;
            camPos[2] += (targetZ - camPos[2]) * smooth;
            camLook[0] += (lookX - camLook[0]) * smooth;
            camLook[1] += (lookY - camLook[1]) * smooth;
            camLook[2] += (lookZ - camLook[2]) * smooth;
        }

        float shake = game.cameraShake;
        float shX = 0f;
        float shY = 0f;
        if (shake > 0.01f) {
            float amp = Math.min(0.32f, shake * 0.16f);
            shX = (float) Math.sin(clock * 73f) * amp;
            shY = (float) Math.cos(clock * 61f) * amp;
        }

        Matrix.setLookAtM(view, 0,
                camPos[0] + shX, camPos[1] + shY, camPos[2],
                camLook[0] + shX * 0.5f, camLook[1] + shY * 0.5f, camLook[2],
                0f, 1f, 0f);
    }

    private void updateDrone(GameSession game, float dt) {
        GameSession.Racer p = game.player;
        float fx = (float) Math.sin(p.heading);
        float fz = -(float) Math.cos(p.heading);
        float rx = (float) Math.cos(p.heading);
        float rz = (float) Math.sin(p.heading);
        boolean aerial = game.getCameraMode() == GameSession.CAMERA_DRONE;
        float back = aerial ? 2.8f : 2.9f;
        float side = aerial ? 0f : 2.1f;
        float height = aerial ? 6.2f : 4.3f;
        float targetX = p.x - fx * back + rx * side;
        float targetY = Track.ROAD_Y + height + cameraHeightOffset;
        float targetZ = p.z - fz * back + rz * side;
        float smooth = 1f - (float) Math.exp(-dt * 5.5f);
        if (!cameraReady) {
            droneX = targetX;
            droneY = targetY;
            droneZ = targetZ;
        } else {
            droneX += (targetX - droneX) * smooth;
            droneY += (targetY - droneY) * smooth;
            droneZ += (targetZ - droneZ) * smooth;
        }
    }

    private void drawDrone(GameSession game) {
        GameSession.Racer p = game.player;
        Matrix.setIdentityM(droneRoot, 0);
        Matrix.translateM(droneRoot, 0, droneX, droneY, droneZ);
        Matrix.rotateM(droneRoot, 0, (float) Math.toDegrees(-p.heading), 0f, 1f, 0f);
        Matrix.rotateM(droneRoot, 0, 3f + (float) Math.sin(clock * 1.7f) * 2f, 0f, 0f, 1f);

        drawPart(droneRoot, sphere, 0f, 0f, 0f, 0.28f, 0.13f, 0.2f,
                0f, 0f, 0f, 0x1B222C, 1f, 1f);
        drawPart(droneRoot, cube, 0f, 0.09f, 0f, 0.26f, 0.06f, 0.18f,
                0f, 0f, 0f, 0x2C3540, 1f, 1f);
        drawPart(droneRoot, cube, 0f, 0.02f, -0.18f, 0.12f, 0.08f, 0.08f,
                0f, 0f, 0f, 0x00E5FF, 0f, 1f);

        for (int arm = 0; arm < 2; arm++) {
            float yaw = arm == 0 ? 45f : -45f;
            drawPart(droneRoot, cube, 0f, 0.01f, 0f, 2.5f, 0.05f, 0.075f,
                    0f, yaw, 0f, 0x242C36, 1f, 1f);
        }
        for (int i = 0; i < 4; i++) {
            float sx = (i == 0 || i == 3) ? 1f : -1f;
            float sz = (i < 2) ? 1f : -1f;
            float hx = sx * 0.88f;
            float hz = sz * 0.88f;
            drawPart(droneRoot, cylinder, hx, 0.07f, hz, 0.10f, 0.10f, 0.10f,
                    0f, 0f, 0f, 0x11161C, 1f, 1f);
            float spin = clock * (32f + i * 3f) + i * 40f;
            drawPart(droneRoot, cube, hx, 0.13f, hz, 0.65f, 0.012f, 0.06f,
                    0f, spin, 0f, 0xB9C6D2, 0.9f, 1f);
            drawPart(droneRoot, cube, hx, 0.13f, hz, 0.06f, 0.012f, 0.65f,
                    0f, spin, 0f, 0xB9C6D2, 0.9f, 1f);

            int led = (i % 2 == 0) ? 0xFF3B30 : 0x2BFF6E;
            drawPart(droneRoot, sphere, hx * 0.87f, 0.01f, hz * 0.87f,
                    0.055f, 0.055f, 0.055f, 0f, 0f, 0f, led, 0f, 1f);
        }

        drawPart(droneRoot, cube, 0f, -0.10f, 0f, 0.18f, 0.12f, 0.15f,
                0f, 0f, 0f, 0x0D1116, 1f, 1f);
        drawPart(droneRoot, cube, -0.14f, -0.17f, 0f, 0.03f, 0.16f, 0.03f,
                0f, 0f, 0f, 0x3A4550, 1f, 1f);
        drawPart(droneRoot, cube, 0.14f, -0.17f, 0f, 0.03f, 0.16f, 0.03f,
                0f, 0f, 0f, 0x3A4550, 1f, 1f);
    }

    // ------------------------------------------------------------ showroom

    private void renderShowroom(float time) {
        applyProjection(46f, 0.1f, 220f);
        float closeness = 1f - showroomBias;
        float angle = 0.68f;
        float radius = 9.6f - closeness * 1.15f;
        float cx = (float) Math.sin(angle) * radius;
        float cz = (float) Math.cos(angle) * radius;
        float lookX = -2.35f * showroomBias;
        float lookY = 0.85f - closeness * 0.52f;
        Matrix.setLookAtM(view, 0, cx, 3.55f - closeness * 0.22f, cz,
                lookX, lookY, 0f, 0f, 1f, 0f);
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0);

        GLES20.glClearColor(0.02f, 0.03f, 0.045f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        drawSky(0x05080D, 0x253449, 0xFFC65C, 0.72f, 0.62f, 0.55f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);

        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(uView, 1, false, view, 0);
        GLES20.glUniform3f(uLightDir, -0.35f, 0.9f, 0.45f);
        GLES20.glUniform3f(uFogColor, 0.02f, 0.03f, 0.045f);
        GLES20.glUniform1f(uFogNear, 300f);
        GLES20.glUniform1f(uFogFar, 700f);
        GLES20.glUniform1f(uUseVertexColor, 1f);
        GLES20.glUniform4f(uColor, 1f, 1f, 1f, 1f);
        GLES20.glUniform1f(uLit, 1f);
        GLES20.glUniformMatrix4fv(uMvp, 1, false, viewProjection, 0);
        Matrix.setIdentityM(model, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0);
        studioMesh.draw(aPosition, aNormal, aColor);
        GLES20.glDisableVertexAttribArray(aColor);
        GLES20.glUniform1f(uUseVertexColor, 0f);

        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, 0f, 0.188f, 0f);
        Matrix.scaleM(model, 0, 1.55f, 1f, 2.75f);
        drawMeshColored(disc, model, 0x000000, 0.45f, 0f);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);

        VehicleSpec spec = VehicleSpec.ALL[showroomVehicle];
        DriverSpec driver = DriverSpec.ALL[showroomDriver];
        float yaw = 32f + time * 11f;
        Matrix.setIdentityM(root, 0);
        Matrix.translateM(root, 0, 0f, 0.19f, 0f);
        Matrix.rotateM(root, 0, yaw, 0f, 1f, 0f);
        if (spec.type == VehicleSpec.TYPE_BIKE) {
            drawBike(spec, driver, time * 140f, 0f, false);
        } else {
            drawCar(spec, driver, time * 120f, 0f, false);
        }

        drawDriverFigure(2.55f, 0.19f, 1.1f, 208f, driver);

        GLES20.glDisableVertexAttribArray(aPosition);
        GLES20.glDisableVertexAttribArray(aNormal);
    }

    private void buildStudio(WorldMesh.Builder b) {
        b.disc(0f, -0.02f, 0f, 34f, 64, 0x05080C);
        b.disc(0f, 0f, 0f, 8.2f, 64, 0x0A0F16);
        b.ring(0f, 0.005f, 0f, 7.8f, 8.25f, 64, 0x1C2A3A);
        b.ring(0f, 0.008f, 0f, 4.62f, 4.72f, 64, 0x8A6A12);
        b.ring(0f, 0.01f, 0f, 5.0f, 5.05f, 64, 0x3A4A5C);
        b.cylinder(0f, -0.02f, 0f, 3.72f, 3.72f, 0.20f, 40, 0x101720);
        b.disc(0f, 0.185f, 0f, 3.72f, 40, 0x18212C);
        b.ring(0f, 0.19f, 0f, 3.42f, 3.62f, 48, 0x4A3A10);

        for (int i = 0; i < 14; i++) {
            double a = Math.PI * 2.0 * i / 14.0;
            float x = (float) Math.cos(a) * 6.2f;
            float z = (float) Math.sin(a) * 6.2f;
            b.box(x, 0.012f, z, 3.1f, 0.015f, 0.045f,
                    (float) -a, i % 2 == 0 ? 0x2A3848 : 0x1B2633);
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2.0 * i / 8.0 + 0.12;
            float x = (float) Math.cos(a) * 6.85f;
            float z = (float) Math.sin(a) * 6.85f;
            b.box(x, 2.55f, z, 0.16f, 5.1f, 0.5f, (float) -a, 0x18232F);
            b.box(x, 4.35f, z, 0.22f, 0.6f, 0.56f, (float) -a, 0xC79A25);
        }
    }

    private void drawDriverFigure(float x, float y, float z, float yaw, DriverSpec driver) {
        Matrix.setIdentityM(root, 0);
        Matrix.translateM(root, 0, x, y, z);
        Matrix.rotateM(root, 0, yaw, 0f, 1f, 0f);

        int pants = 0x1A2028;
        drawPart(root, cube, -0.12f, 0.44f, 0f, 0.17f, 0.88f, 0.20f,
                0f, 0f, 0f, pants, 1f, 1f);
        drawPart(root, cube, 0.12f, 0.44f, 0f, 0.17f, 0.88f, 0.20f,
                0f, 0f, 0f, pants, 1f, 1f);
        drawPart(root, cube, -0.12f, 0.04f, 0.05f, 0.18f, 0.12f, 0.30f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        drawPart(root, cube, 0.12f, 0.04f, 0.05f, 0.18f, 0.12f, 0.30f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        drawPart(root, cube, 0f, 1.12f, 0f, 0.50f, 0.58f, 0.28f,
                0f, 0f, 0f, driver.suitColor, 1f, 1f);
        drawPart(root, cube, 0f, 1.10f, -0.15f, 0.30f, 0.24f, 0.02f,
                0f, 0f, 0f, COLOR_PLATE, 1f, 1f);
        drawPart(root, cube, -0.31f, 1.10f, 0f, 0.13f, 0.52f, 0.16f,
                0f, 0f, -8f, driver.suitColor, 1f, 1f);
        drawPart(root, cube, 0.31f, 1.10f, 0f, 0.13f, 0.52f, 0.16f,
                0f, 0f, 8f, driver.suitColor, 1f, 1f);
        drawPart(root, sphere, 0f, 1.56f, 0f, 0.18f, 0.19f, 0.18f,
                0f, 0f, 0f, driver.helmetColor, 1f, 1f);
        drawPart(root, cube, 0f, 1.55f, -0.15f, 0.24f, 0.10f, 0.05f,
                0f, 0f, 0f, COLOR_GLASS, 0.8f, 1f);
        drawPart(root, cube, 0f, 0.78f, 0f, 0.55f, 0.08f, 0.30f,
                0f, 0f, 0f, 0x11151B, 1f, 1f);
    }

    // ------------------------------------------------------------ vehicles

    private void drawCar(VehicleSpec spec, DriverSpec driver,
                         float spinDeg, float steerDeg, boolean boosting) {
        int body = spec.bodyColor;
        int accent = spec.accentColor;
        int stripe = spec.stripeColor;
        int rim = spec.rimColor;
        int glass = COLOR_GLASS;

        drawWheel(-0.92f, 0.36f, -1.40f, 0.36f, 0.30f, spinDeg, steerDeg, rim);
        drawWheel(0.92f, 0.36f, -1.40f, 0.36f, 0.30f, spinDeg, steerDeg, rim);
        drawWheel(-0.92f, 0.36f, 1.40f, 0.36f, 0.30f, spinDeg, 0f, rim);
        drawWheel(0.92f, 0.36f, 1.40f, 0.36f, 0.30f, spinDeg, 0f, rim);

        drawPart(root, cube, 0f, 0.60f, 0f, 1.76f, 0.34f, 4.12f,
                0f, 0f, 0f, body, 1f, 1f);
        drawPart(root, cube, 0f, 0.37f, 0f, 1.90f, 0.16f, 4.24f,
                0f, 0f, 0f, accent, 1f, 1f);
        drawPart(root, cube, 0f, 0.52f, -2.13f, 1.82f, 0.24f, 0.18f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        drawPart(root, cube, 0f, 0.52f, 2.13f, 1.80f, 0.24f, 0.18f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        drawPart(root, cube, -0.92f, 0.40f, 0f, 0.10f, 0.18f, 3.12f,
                0f, 0f, 0f, accent, 1f, 1f);
        drawPart(root, cube, 0.92f, 0.40f, 0f, 0.10f, 0.18f, 3.12f,
                0f, 0f, 0f, accent, 1f, 1f);

        drawPart(root, cube, 0f, 0.79f, -1.47f, 1.62f, 0.13f, 1.16f,
                0f, 0f, 0f, body, 1f, 1f);
        drawPart(root, cube, 0f, 0.72f, -0.82f, 1.74f, 0.10f, 0.24f,
                0f, 0f, 0f, accent, 1f, 1f);

        drawPart(root, cube, 0f, 1.01f, 0.10f, 1.45f, 0.42f, 1.64f,
                0f, 0f, 0f, body, 1f, 1f);
        drawPart(root, cube, 0f, 1.235f, 0.15f, 1.31f, 0.06f, 1.18f,
                0f, 0f, 0f, accent, 1f, 1f);
        drawPart(root, cube, 0f, 1.045f, -0.735f, 1.28f, 0.36f, 0.055f,
                -22f, 0f, 0f, glass, 0.9f, 1f);
        drawPart(root, cube, 0f, 1.045f, 0.99f, 1.26f, 0.33f, 0.055f,
                20f, 0f, 0f, glass, 0.9f, 1f);
        drawPart(root, cube, -0.735f, 1.045f, 0.13f, 0.03f, 0.30f, 1.32f,
                0f, 0f, 0f, glass, 0.9f, 1f);
        drawPart(root, cube, 0.735f, 1.045f, 0.13f, 0.03f, 0.30f, 1.32f,
                0f, 0f, 0f, glass, 0.9f, 1f);

        drawPart(root, cube, -0.66f, 1.02f, 2.04f, 0.07f, 0.26f, 0.12f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        drawPart(root, cube, 0.66f, 1.02f, 2.04f, 0.07f, 0.26f, 0.12f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        float wingY = spec.style == 2 ? 1.20f : 1.06f;
        float wingW = spec.style == 0 ? 1.76f : 1.64f;
        drawPart(root, cube, 0f, wingY, 2.03f, wingW, 0.065f, 0.44f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        drawPart(root, cube, 0f, wingY + 0.04f, 2.22f, wingW * 0.94f, 0.035f, 0.05f,
                0f, 0f, 0f, accent, 1f, 1f);

        drawPart(root, cube, -0.96f, 1.02f, -0.53f, 0.22f, 0.08f, 0.14f,
                0f, 0f, 0f, accent, 1f, 1f);
        drawPart(root, cube, 0.96f, 1.02f, -0.53f, 0.22f, 0.08f, 0.14f,
                0f, 0f, 0f, accent, 1f, 1f);
        drawPart(root, cube, -0.86f, 0.99f, -0.52f, 0.10f, 0.04f, 0.05f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        drawPart(root, cube, 0.86f, 0.99f, -0.52f, 0.10f, 0.04f, 0.05f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);

        // racing stripes
        drawPart(root, cube, -0.19f, 0.862f, -1.46f, 0.13f, 0.016f, 1.08f,
                0f, 0f, 0f, stripe, 1f, 1f);
        drawPart(root, cube, 0.19f, 0.862f, -1.46f, 0.13f, 0.016f, 1.08f,
                0f, 0f, 0f, stripe, 1f, 1f);
        drawPart(root, cube, -0.19f, 1.268f, 0.15f, 0.13f, 0.016f, 1.16f,
                0f, 0f, 0f, stripe, 1f, 1f);
        drawPart(root, cube, 0.19f, 1.268f, 0.15f, 0.13f, 0.016f, 1.16f,
                0f, 0f, 0f, stripe, 1f, 1f);
        drawPart(root, cube, -0.915f, 0.56f, 0f, 0.014f, 0.10f, 2.78f,
                0f, 0f, 0f, stripe, 1f, 1f);
        drawPart(root, cube, 0.915f, 0.56f, 0f, 0.014f, 0.10f, 2.78f,
                0f, 0f, 0f, stripe, 1f, 1f);

        if (spec.style == 2) {
            drawPart(root, cube, 0f, 0.872f, -1.32f, 0.52f, 0.12f, 0.60f,
                    0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        } else if (spec.style == 1) {
            drawPart(root, cube, 0f, 1.10f, -1.16f, 0.34f, 0.10f, 0.36f,
                    0f, 0f, 0f, accent, 1f, 1f);
        }

        drawPart(root, cube, -0.61f, 0.66f, -2.215f, 0.44f, 0.10f, 0.035f,
                0f, 0f, 0f, COLOR_HEADLIGHT, 0f, 1f);
        drawPart(root, cube, 0.61f, 0.66f, -2.215f, 0.44f, 0.10f, 0.035f,
                0f, 0f, 0f, COLOR_HEADLIGHT, 0f, 1f);
        drawPart(root, cube, 0f, 0.60f, 2.225f, 0.48f, 0.05f, 0.03f,
                0f, 0f, 0f, 0xFF261B, 0f, 1f);
        drawPart(root, cube, -0.60f, 0.64f, 2.225f, 0.46f, 0.10f, 0.035f,
                0f, 0f, 0f, COLOR_TAIL, 0f, 1f);
        drawPart(root, cube, 0.60f, 0.64f, 2.225f, 0.46f, 0.10f, 0.035f,
                0f, 0f, 0f, COLOR_TAIL, 0f, 1f);
        drawPart(root, cube, 0f, 0.47f, 2.232f, 0.55f, 0.16f, 0.025f,
                0f, 0f, 0f, COLOR_PLATE, 0.8f, 1f);

        int exhaust = boosting ? 0x64D8FF : 0x242A31;
        drawPart(root, cylinder, -0.46f, 0.35f, 2.24f, 0.09f, 0.14f, 0.09f,
                90f, 0f, 0f, exhaust, 0f, 1f);
        drawPart(root, cylinder, 0.46f, 0.35f, 2.24f, 0.09f, 0.14f, 0.09f,
                90f, 0f, 0f, exhaust, 0f, 1f);

        if (driver.helmetColor != 0) {
            drawPart(root, cube, 0f, 1.245f, 0.70f, 0.22f, 0.02f, 0.16f,
                    0f, 0f, 0f, driver.helmetColor, 0.8f, 1f);
        }
    }

    private void drawBike(VehicleSpec spec, DriverSpec driver,
                          float spinDeg, float steerDeg, boolean boosting) {
        int body = spec.bodyColor;
        int accent = spec.accentColor;
        int dark = 0x151A20;

        drawWheel(0f, 0.34f, 0.72f, 0.34f, 0.14f, spinDeg, 0f, spec.rimColor);
        drawWheel(0f, 0.34f, -0.72f, 0.34f, 0.14f, spinDeg, steerDeg, spec.rimColor);

        drawPart(root, cube, 0f, 0.52f, 0f, 0.18f, 0.20f, 1.42f,
                0f, 0f, 0f, accent, 1f, 1f);
        drawPart(root, cube, 0f, 0.50f, 0.02f, 0.44f, 0.38f, 0.54f,
                0f, 0f, 0f, dark, 1f, 1f);
        drawPart(root, cube, 0f, 0.80f, 0.08f, 0.46f, 0.28f, 0.64f,
                0f, 0f, 0f, body, 1f, 1f);
        drawPart(root, cube, 0f, 0.84f, 0.56f, 0.34f, 0.11f, 0.52f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        drawPart(root, cube, 0f, 0.88f, 0.88f, 0.28f, 0.12f, 0.32f,
                0f, 0f, 0f, body, 1f, 1f);
        drawPart(root, cube, 0f, 0.59f, -0.52f, 0.46f, 0.18f, 0.72f,
                0f, 0f, 0f, accent, 1f, 1f);
        drawPart(root, cube, 0f, 0.79f, -0.62f, 0.44f, 0.38f, 0.42f,
                0f, 0f, 0f, body, 1f, 1f);
        drawPart(root, cube, 0f, 0.80f, -0.84f, 0.26f, 0.14f, 0.05f,
                0f, 0f, 0f, COLOR_HEADLIGHT, 0f, 1f);
        drawPart(root, cube, 0f, 1.00f, -0.52f, 0.70f, 0.045f, 0.055f,
                0f, 0f, 0f, dark, 1f, 1f);
        drawPart(root, cube, -0.33f, 1.00f, -0.52f, 0.12f, 0.06f, 0.07f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        drawPart(root, cube, 0.33f, 1.00f, -0.52f, 0.12f, 0.06f, 0.07f,
                0f, 0f, 0f, COLOR_BLACK, 1f, 1f);
        drawPart(root, cube, -0.09f, 0.62f, -0.62f, 0.055f, 0.58f, 0.09f,
                -18f, 0f, 0f, 0x8A929B, 1f, 1f);
        drawPart(root, cube, 0.09f, 0.62f, -0.62f, 0.055f, 0.58f, 0.09f,
                -18f, 0f, 0f, 0x8A929B, 1f, 1f);
        drawPart(root, cube, 0.20f, 0.47f, 0.36f, 0.13f, 0.13f, 0.64f,
                -6f, 0f, 0f, 0x3F464E, 1f, 1f);
        drawPart(root, cylinder, 0.28f, 0.47f, 0.72f, 0.075f, 0.24f, 0.075f,
                90f, 0f, 0f, 0x252B32, 0f, 1f);

        // rider
        drawPart(root, cube, -0.17f, 0.78f, 0.30f, 0.15f, 0.46f, 0.24f,
                8f, 0f, -4f, driver.suitColor, 1f, 1f);
        drawPart(root, cube, 0.17f, 0.78f, 0.30f, 0.15f, 0.46f, 0.24f,
                8f, 0f, 4f, driver.suitColor, 1f, 1f);
        drawPart(root, cube, 0f, 1.15f, 0.24f, 0.43f, 0.50f, 0.30f,
                14f, 0f, 0f, driver.suitColor, 1f, 1f);
        drawPart(root, cube, -0.26f, 1.02f, -0.08f, 0.11f, 0.12f, 0.46f,
                -18f, 0f, 0f, driver.suitColor, 1f, 1f);
        drawPart(root, cube, 0.26f, 1.02f, -0.08f, 0.11f, 0.12f, 0.46f,
                -18f, 0f, 0f, driver.suitColor, 1f, 1f);
        drawPart(root, sphere, 0f, 1.47f, -0.02f, 0.18f, 0.19f, 0.18f,
                0f, 0f, 0f, driver.helmetColor, 1f, 1f);
        drawPart(root, cube, 0f, 1.47f, -0.18f, 0.24f, 0.10f, 0.05f,
                0f, 0f, 0f, COLOR_GLASS, 0.8f, 1f);

        drawPart(root, cube, 0f, 0.86f, 0.77f, 0.32f, 0.025f, 0.20f,
                0f, 0f, 0f, spec.stripeColor, 1f, 1f);
        int exhaust = boosting ? 0x64D8FF : 0x2B3138;
        drawPart(root, cylinder, 0.29f, 0.45f, 0.78f, 0.07f, 0.18f, 0.07f,
                90f, 0f, 0f, exhaust, 0f, 1f);
    }

    private void drawWheel(float x, float y, float z, float radius, float width,
                           float spinDeg, float steerDeg, int rimColor) {
        Matrix.setIdentityM(local, 0);
        Matrix.translateM(local, 0, x, y, z);
        Matrix.rotateM(local, 0, steerDeg, 0f, 1f, 0f);
        Matrix.rotateM(local, 0, spinDeg, 1f, 0f, 0f);
        Matrix.rotateM(local, 0, 90f, 0f, 0f, 1f);
        Matrix.scaleM(local, 0, radius, width, radius);
        Matrix.multiplyMM(partModel, 0, root, 0, local, 0);
        drawMeshColored(cylinder, partModel, COLOR_TIRE, 1f, 1f);

        Matrix.setIdentityM(local, 0);
        Matrix.translateM(local, 0, x, y, z);
        Matrix.rotateM(local, 0, steerDeg, 0f, 1f, 0f);
        Matrix.rotateM(local, 0, spinDeg, 1f, 0f, 0f);
        Matrix.rotateM(local, 0, 90f, 0f, 0f, 1f);
        Matrix.scaleM(local, 0, radius * 0.52f, width * 1.04f, radius * 0.52f);
        Matrix.multiplyMM(partModel, 0, root, 0, local, 0);
        drawMeshColored(cylinder, partModel, rimColor, 1f, 1f);
    }

    private void drawPart(float[] base, Mesh mesh,
                          float x, float y, float z,
                          float sx, float sy, float sz,
                          float rx, float ry, float rz,
                          int color, float lit, float alpha) {
        Matrix.setIdentityM(local, 0);
        Matrix.translateM(local, 0, x, y, z);
        if (ry != 0f) {
            Matrix.rotateM(local, 0, ry, 0f, 1f, 0f);
        }
        if (rx != 0f) {
            Matrix.rotateM(local, 0, rx, 1f, 0f, 0f);
        }
        if (rz != 0f) {
            Matrix.rotateM(local, 0, rz, 0f, 0f, 1f);
        }
        Matrix.scaleM(local, 0, sx, sy, sz);
        Matrix.multiplyMM(partModel, 0, base, 0, local, 0);
        drawMeshColored(mesh, partModel, color, alpha, lit);
    }

    // ------------------------------------------------------------ sky & draw helpers

    private void drawSky(int top, int bottom, int sun, float sunX, float sunY, float glow) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(false);
        GLES20.glUseProgram(skyProgram);
        GLES20.glUniform3f(skyTop, ((top >> 16) & 0xFF) / 255f,
                ((top >> 8) & 0xFF) / 255f, (top & 0xFF) / 255f);
        GLES20.glUniform3f(skyBottom, ((bottom >> 16) & 0xFF) / 255f,
                ((bottom >> 8) & 0xFF) / 255f, (bottom & 0xFF) / 255f);
        GLES20.glUniform3f(skySunColor, ((sun >> 16) & 0xFF) / 255f,
                ((sun >> 8) & 0xFF) / 255f, (sun & 0xFF) / 255f);
        GLES20.glUniform2f(skySunPos, sunX, sunY);
        GLES20.glUniform1f(skyGlow, glow);

        skyBuffer.position(0);
        GLES20.glEnableVertexAttribArray(skyPosition);
        GLES20.glVertexAttribPointer(skyPosition, 2, GLES20.GL_FLOAT, false, 8, skyBuffer);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6);
        GLES20.glDisableVertexAttribArray(skyPosition);
        GLES20.glDepthMask(true);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }

    private void drawMeshColored(Mesh mesh, float[] modelMatrix, int color,
                                 float alpha, float lit) {
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, modelMatrix, 0);
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0);
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        GLES20.glUniform4f(uColor, r, g, b, alpha);
        GLES20.glUniform1f(uLit, lit);
        GLES20.glUniform1f(uUseVertexColor, 0f);
        mesh.draw(aPosition, aNormal);
    }

    private void applyProjection(float fov, float near, float far) {
        float aspect = (float) viewWidth / (float) viewHeight;
        Matrix.perspectiveM(projection, 0, fov, aspect, near, far);
    }

    // ------------------------------------------------------------ shaders

    private int createProgram() {
        int vertex = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        int handle = GLES20.glCreateProgram();
        if (handle == 0) {
            throw new RuntimeException("Could not create OpenGL program");
        }
        GLES20.glAttachShader(handle, vertex);
        GLES20.glAttachShader(handle, fragment);
        GLES20.glBindAttribLocation(handle, 0, "aPosition");
        GLES20.glBindAttribLocation(handle, 1, "aNormal");
        GLES20.glBindAttribLocation(handle, 2, "aColor");
        GLES20.glLinkProgram(handle);
        int[] linked = new int[1];
        GLES20.glGetProgramiv(handle, GLES20.GL_LINK_STATUS, linked, 0);
        if (linked[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(handle);
            GLES20.glDeleteProgram(handle);
            throw new RuntimeException("OpenGL program link failed: " + log);
        }
        GLES20.glDeleteShader(vertex);
        GLES20.glDeleteShader(fragment);
        return handle;
    }

    private int createSkyProgram() {
        int vertex = compileShader(GLES20.GL_VERTEX_SHADER, SKY_VERTEX);
        int fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, SKY_FRAGMENT);
        int handle = GLES20.glCreateProgram();
        GLES20.glAttachShader(handle, vertex);
        GLES20.glAttachShader(handle, fragment);
        GLES20.glBindAttribLocation(handle, 0, "aPosition");
        GLES20.glLinkProgram(handle);
        int[] linked = new int[1];
        GLES20.glGetProgramiv(handle, GLES20.GL_LINK_STATUS, linked, 0);
        if (linked[0] == 0) {
            throw new RuntimeException("Sky program link failed: "
                    + GLES20.glGetProgramInfoLog(handle));
        }
        GLES20.glDeleteShader(vertex);
        GLES20.glDeleteShader(fragment);
        return handle;
    }

    private int compileShader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        if (shader == 0) {
            throw new RuntimeException("Could not create shader");
        }
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new RuntimeException("Shader compile failed: " + log);
        }
        return shader;
    }
}
