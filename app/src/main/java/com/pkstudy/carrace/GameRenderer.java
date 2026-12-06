package com.pkstudy.carrace;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * OpenGL ES 2.0 renderer for the Phase 1 game screen.
 *
 * It draws a full 3D scene (sky, ground, road, guardrails, trees, mountains and
 * a primitive 3D sports car) from a third-person chase camera. The car stays at
 * the origin and the road elements scroll towards the camera, which gives a
 * smooth driving illusion without moving the camera through the world.
 */
final class GameRenderer implements GLSurfaceView.Renderer {

    private static final String VERTEX_SHADER =
            "uniform mat4 uMvp;\n" +
            "uniform mat4 uModel;\n" +
            "uniform mat4 uView;\n" +
            "uniform vec3 uLightDir;\n" +
            "attribute vec3 aPosition;\n" +
            "attribute vec3 aNormal;\n" +
            "varying float vLight;\n" +
            "varying float vDepth;\n" +
            "void main() {\n" +
            "    vec4 world = uModel * vec4(aPosition, 1.0);\n" +
            "    vec3 normal = normalize((uModel * vec4(aNormal, 0.0)).xyz);\n" +
            "    vLight = 0.42 + 0.58 * max(dot(normal, normalize(uLightDir)), 0.0);\n" +
            "    vDepth = max(0.0, -(uView * world).z);\n" +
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
            "void main() {\n" +
            "    float light = mix(1.0, vLight, uLit);\n" +
            "    float fog = smoothstep(uFogNear, uFogFar, vDepth);\n" +
            "    gl_FragColor = vec4(mix(uColor.rgb * light, uFogColor, fog), uColor.a);\n" +
            "}\n";

    // Environment palette.
    private static final float SKY_R = 0.39f;
    private static final float SKY_G = 0.66f;
    private static final float SKY_B = 0.88f;
    private static final int COLOR_GRASS = 0x3F7A3A;
    private static final int COLOR_ROAD = 0x34373C;
    private static final int COLOR_SHOULDER = 0x50545A;
    private static final int COLOR_LINE = 0xF2F2E9;
    private static final int COLOR_RAIL = 0xA9B0B5;
    private static final int COLOR_POST = 0x70787E;
    private static final int COLOR_TRUNK = 0x5A3A1E;
    private static final int COLOR_LEAF_DARK = 0x1E6B2E;
    private static final int COLOR_LEAF_LIGHT = 0x2E8B3E;
    private static final int COLOR_MOUNTAIN_NEAR = 0x4C6B52;
    private static final int COLOR_MOUNTAIN_FAR = 0x6A8570;

    // Car palette.
    private static final int COLOR_CAR = 0xD01818;
    private static final int COLOR_CAR_DARK = 0x8E0F0F;
    private static final int COLOR_WINDOW = 0x101820;
    private static final int COLOR_TIRE = 0x0E1012;
    private static final int COLOR_HUB = 0xB8BEC4;
    private static final int COLOR_BLACK_TRIM = 0x14181C;
    private static final int COLOR_TAIL = 0xFF2020;
    private static final int COLOR_HEAD = 0xFFF3B0;
    private static final int COLOR_PLATE = 0xF4F4F0;
    private static final int COLOR_WHITE = 0xF4F4F4;

    private final GameWorld world = new GameWorld();

    private final float[] projection = new float[16];
    private final float[] view = new float[16];
    private final float[] viewProjection = new float[16];
    private final float[] model = new float[16];
    private final float[] local = new float[16];
    private final float[] partModel = new float[16];
    private final float[] mvp = new float[16];
    private final float[] carBase = new float[16];

    private int program;
    private int aPosition;
    private int aNormal;
    private int uMvp;
    private int uModel;
    private int uView;
    private int uLightDir;
    private int uColor;
    private int uLit;
    private int uFogColor;
    private int uFogNear;
    private int uFogFar;

    private Mesh cube;
    private Mesh plane;
    private Mesh cone;
    private Mesh cylinder;
    private Mesh disc;

    private int viewWidth;
    private int viewHeight;
    private long lastFrameNs;

    GameRenderer() {
    }

    GameWorld getWorld() {
        return world;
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

        uMvp = GLES20.glGetUniformLocation(program, "uMvp");
        uModel = GLES20.glGetUniformLocation(program, "uModel");
        uView = GLES20.glGetUniformLocation(program, "uView");
        uLightDir = GLES20.glGetUniformLocation(program, "uLightDir");
        uColor = GLES20.glGetUniformLocation(program, "uColor");
        uLit = GLES20.glGetUniformLocation(program, "uLit");
        uFogColor = GLES20.glGetUniformLocation(program, "uFogColor");
        uFogNear = GLES20.glGetUniformLocation(program, "uFogNear");
        uFogFar = GLES20.glGetUniformLocation(program, "uFogFar");

        cube = Mesh.cube();
        plane = Mesh.plane();
        cone = Mesh.cone(16);
        cylinder = Mesh.cylinder(16);
        disc = Mesh.disc(24);

        lastFrameNs = System.nanoTime();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        viewWidth = Math.max(1, width);
        viewHeight = Math.max(1, height);
        GLES20.glViewport(0, 0, viewWidth, viewHeight);
        float aspect = (float) viewWidth / (float) viewHeight;
        Matrix.perspectiveM(projection, 0, 62f, aspect, 1.2f, 320f);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        if (lastFrameNs == 0L) {
            lastFrameNs = now;
        }
        float dt = (now - lastFrameNs) / 1_000_000_000f;
        lastFrameNs = now;
        world.update(dt);

        float time = world.getElapsedSeconds();
        updateCamera(time);

        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0);

        GLES20.glClearColor(SKY_R, SKY_G, SKY_B, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glUseProgram(program);

        GLES20.glUniformMatrix4fv(uView, 1, false, view, 0);
        GLES20.glUniform3f(uLightDir, 0.35f, 0.90f, 0.50f);
        GLES20.glUniform3f(uFogColor, SKY_R, SKY_G, SKY_B);
        GLES20.glUniform1f(uFogNear, 90f);
        GLES20.glUniform1f(uFogFar, 245f);

        drawEnvironment();
        drawRoad(time);
        drawScenery();
        drawCar(time);

        GLES20.glDisableVertexAttribArray(aPosition);
        GLES20.glDisableVertexAttribArray(aNormal);
    }

    private void updateCamera(float time) {
        float speedFactor = Math.min(1f, world.getSpeedKmh() / 150f);
        float sway = 0.035f * (float) Math.sin(time * 1.7f) * speedFactor;
        float bob = 0.018f * (float) Math.sin(time * 14f) * speedFactor;
        Matrix.setLookAtM(view, 0,
                sway, 2.45f + bob, 5.4f,
                0f, 1.05f, -3.5f,
                0f, 1f, 0f);
    }

    // ------------------------------------------------------------ scene

    private void drawEnvironment() {
        // ground
        drawStatic(plane, 0f, 0f, -130f, 700f, 1f, 560f, COLOR_GRASS, 1f);

        // mountains in the distance
        drawStatic(cone, -46f, 0f, -145f, 36f, 42f, 36f, COLOR_MOUNTAIN_NEAR, 1f);
        drawStatic(cone, -78f, 0f, -200f, 56f, 60f, 56f, COLOR_MOUNTAIN_FAR, 1f);
        drawStatic(cone, 50f, 0f, -160f, 42f, 46f, 42f, COLOR_MOUNTAIN_NEAR, 1f);
        drawStatic(cone, 82f, 0f, -210f, 60f, 64f, 60f, COLOR_MOUNTAIN_FAR, 1f);
        drawStatic(cone, -22f, 0f, -235f, 64f, 52f, 64f, COLOR_MOUNTAIN_FAR, 1f);
    }

    private void drawRoad(float time) {
        // The road surface and its painted markings are almost coplanar. Pull
        // each layer progressively towards the camera with polygon offset so
        // they never fight for the same depth values in the distance.
        GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL);

        // asphalt
        GLES20.glPolygonOffset(-1f, -2f);
        drawStatic(plane, 0f, 0.02f, -130f, 13f, 1f, 560f, COLOR_ROAD, 1f);
        // shoulders
        GLES20.glPolygonOffset(-1f, -3f);
        drawStatic(plane, -7.1f, 0.015f, -130f, 2.0f, 1f, 560f, COLOR_SHOULDER, 1f);
        drawStatic(plane, 7.1f, 0.015f, -130f, 2.0f, 1f, 560f, COLOR_SHOULDER, 1f);

        // solid edge lines
        GLES20.glPolygonOffset(-1f, -6f);
        drawStatic(plane, -6.15f, 0.06f, -130f, 0.15f, 1f, 560f, COLOR_LINE, 0f);
        drawStatic(plane, 6.15f, 0.06f, -130f, 0.15f, 1f, 560f, COLOR_LINE, 0f);

        // animated dashed lane dividers
        float scroll = world.getDistanceMeters();
        float offset = scroll % 6f;
        for (int i = 0; i < 42; i++) {
            float z = 10f - i * 6f + offset;
            drawStatic(plane, -2.1f, 0.06f, z, 0.16f, 1f, 3f, COLOR_LINE, 0f);
            drawStatic(plane, 2.1f, 0.06f, z, 0.16f, 1f, 3f, COLOR_LINE, 0f);
        }

        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL);

        // guardrails: static top rail plus scrolling posts for motion
        drawStatic(cube, -7.6f, 0.72f, -130f, 0.12f, 0.24f, 560f, COLOR_RAIL, 1f);
        drawStatic(cube, 7.6f, 0.72f, -130f, 0.12f, 0.24f, 560f, COLOR_RAIL, 1f);
        float postOffset = scroll % 10f;
        for (int i = 0; i < 26; i++) {
            float z = 10f - i * 10f + postOffset;
            drawStatic(cube, -7.6f, 0.38f, z, 0.15f, 0.76f, 0.15f, COLOR_POST, 1f);
            drawStatic(cube, 7.6f, 0.38f, z, 0.15f, 0.76f, 0.15f, COLOR_POST, 1f);
        }
    }

    private void drawScenery() {
        float scroll = world.getDistanceMeters();
        float treeOffset = scroll % 16f;
        for (int i = 0; i < 24; i++) {
            float z = 8f - i * 16f + treeOffset;
            float side = (i % 2 == 0) ? -1f : 1f;
            float x = side * (10f + (i % 3) * 1.3f);
            drawStatic(cylinder, x, 0.8f, z, 0.20f, 1.6f, 0.20f, COLOR_TRUNK, 1f);
            drawStatic(cone, x, 1.4f, z, 1.3f, 2.2f, 1.3f, COLOR_LEAF_DARK, 1f);
            drawStatic(cone, x, 2.5f, z, 0.9f, 1.6f, 0.9f, COLOR_LEAF_LIGHT, 1f);
        }
    }

    // ------------------------------------------------------------ car

    private void drawCar(float time) {
        float speedFactor = Math.min(1f, world.getSpeedKmh() / 150f);
        float roll = 0.65f * (float) Math.sin(time * 1.1f) * speedFactor
                + 0.12f * (float) Math.sin(time * 3.7f) * speedFactor;
        float bob = 0.012f * (float) Math.sin(time * 18f) * speedFactor;

        Matrix.setIdentityM(carBase, 0);
        Matrix.translateM(carBase, 0, 0f, bob + 0.45f, 0f);
        Matrix.rotateM(carBase, 0, roll, 0f, 0f, 1f);
        Matrix.translateM(carBase, 0, 0f, -0.45f, 0f);

        drawShadow();
        drawWheels();

        // lower body
        drawCarPart(0f, 0.55f, 0f, 2.1f, 0.42f, 4.5f, COLOR_CAR, 1f);
        // upper body
        drawCarPart(0f, 0.78f, -0.1f, 1.95f, 0.30f, 3.8f, COLOR_CAR, 1f);
        // hood
        drawCarPart(0f, 0.95f, -1.55f, 1.75f, 0.18f, 1.2f, COLOR_CAR_DARK, 1f);
        // cabin
        drawCarPart(0f, 1.12f, 0.35f, 1.55f, 0.52f, 1.9f, COLOR_CAR, 1f);
        // roof panel
        drawCarPart(0f, 1.39f, 0.4f, 1.45f, 0.06f, 1.5f, COLOR_CAR_DARK, 1f);

        // rear and front glass
        drawCarPart(0f, 1.20f, 1.31f, 1.35f, 0.40f, 0.03f, COLOR_WINDOW, 1f);
        drawCarPart(0f, 1.20f, -0.61f, 1.35f, 0.36f, 0.03f, COLOR_WINDOW, 1f);
        // side glass
        drawCarPart(-0.785f, 1.17f, 0.35f, 0.03f, 0.32f, 1.5f, COLOR_WINDOW, 1f);
        drawCarPart(0.785f, 1.17f, 0.35f, 0.03f, 0.32f, 1.5f, COLOR_WINDOW, 1f);

        // bumpers / skirts
        drawCarPart(0f, 0.47f, 2.27f, 2.1f, 0.26f, 0.16f, COLOR_BLACK_TRIM, 1f);
        drawCarPart(0f, 0.47f, -2.27f, 2.1f, 0.26f, 0.16f, COLOR_BLACK_TRIM, 1f);
        drawCarPart(-1.04f, 0.38f, 0f, 0.06f, 0.18f, 3.2f, COLOR_BLACK_TRIM, 1f);
        drawCarPart(1.04f, 0.38f, 0f, 0.06f, 0.18f, 3.2f, COLOR_BLACK_TRIM, 1f);

        // rear spoiler
        drawCarPart(0f, 1.20f, 2.02f, 2.0f, 0.07f, 0.42f, COLOR_BLACK_TRIM, 1f);
        drawCarPart(-0.72f, 0.965f, 2.02f, 0.08f, 0.44f, 0.16f, COLOR_BLACK_TRIM, 1f);
        drawCarPart(0.72f, 0.965f, 2.02f, 0.08f, 0.44f, 0.16f, COLOR_BLACK_TRIM, 1f);

        // mirrors
        drawCarPart(-1.02f, 1.12f, -0.55f, 0.18f, 0.08f, 0.14f, COLOR_CAR_DARK, 1f);
        drawCarPart(1.02f, 1.12f, -0.55f, 0.18f, 0.08f, 0.14f, COLOR_CAR_DARK, 1f);

        // racing stripes
        drawCarPart(-0.20f, 1.048f, -1.55f, 0.14f, 0.015f, 1.2f, COLOR_WHITE, 1f);
        drawCarPart(0.20f, 1.048f, -1.55f, 0.14f, 0.015f, 1.2f, COLOR_WHITE, 1f);
        drawCarPart(-0.20f, 1.425f, 0.4f, 0.14f, 0.015f, 1.5f, COLOR_WHITE, 1f);
        drawCarPart(0.20f, 1.425f, 0.4f, 0.14f, 0.015f, 1.5f, COLOR_WHITE, 1f);

        // lights and number plate
        drawCarPart(-0.62f, 0.70f, 2.265f, 0.55f, 0.13f, 0.06f, COLOR_TAIL, 0f);
        drawCarPart(0.62f, 0.70f, 2.265f, 0.55f, 0.13f, 0.06f, COLOR_TAIL, 0f);
        drawCarPart(0f, 0.64f, 2.36f, 0.52f, 0.05f, 0.05f, COLOR_TAIL, 0f);
        drawCarPart(0f, 0.50f, 2.36f, 0.72f, 0.22f, 0.03f, COLOR_PLATE, 0f);
        drawCarPart(-0.65f, 0.82f, -2.265f, 0.48f, 0.12f, 0.05f, COLOR_HEAD, 0f);
        drawCarPart(0.65f, 0.82f, -2.265f, 0.48f, 0.12f, 0.05f, COLOR_HEAD, 0f);
    }

    private void drawShadow() {
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);

        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, 0f, 0.045f, 0.15f);
        Matrix.scaleM(model, 0, 1.75f, 1f, 3.0f);
        drawMesh(disc, model, 0x000000, 0.36f, 0f);

        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void drawWheels() {
        float spin = (float) ((world.getDistanceMeters() / 0.42f * 57.2958f) % 360.0);
        drawWheel(-0.98f, 0.44f, -1.45f, spin);
        drawWheel(0.98f, 0.44f, -1.45f, spin);
        drawWheel(-0.98f, 0.44f, 1.45f, spin);
        drawWheel(0.98f, 0.44f, 1.45f, spin);
    }

    private void drawWheel(float x, float y, float z, float spin) {
        Matrix.setIdentityM(local, 0);
        Matrix.translateM(local, 0, x, y, z);
        Matrix.rotateM(local, 0, spin, 1f, 0f, 0f);
        Matrix.rotateM(local, 0, 90f, 0f, 0f, 1f);
        Matrix.scaleM(local, 0, 0.42f, 0.34f, 0.42f);
        Matrix.multiplyMM(partModel, 0, carBase, 0, local, 0);
        drawMesh(cylinder, partModel, COLOR_TIRE, 0.85f, 1f);

        Matrix.setIdentityM(local, 0);
        Matrix.translateM(local, 0, x, y, z);
        Matrix.rotateM(local, 0, spin, 1f, 0f, 0f);
        Matrix.rotateM(local, 0, 90f, 0f, 0f, 1f);
        Matrix.scaleM(local, 0, 0.24f, 0.35f, 0.24f);
        Matrix.multiplyMM(partModel, 0, carBase, 0, local, 0);
        drawMesh(cylinder, partModel, COLOR_HUB, 0.85f, 1f);
    }

    // ------------------------------------------------------------ drawing helpers

    private void drawCarPart(float x, float y, float z, float sx, float sy, float sz,
                             int color, float lit) {
        Matrix.setIdentityM(local, 0);
        Matrix.translateM(local, 0, x, y, z);
        Matrix.scaleM(local, 0, sx, sy, sz);
        Matrix.multiplyMM(partModel, 0, carBase, 0, local, 0);
        drawMesh(cube, partModel, color, 1f, lit);
    }

    private void drawStatic(Mesh mesh, float x, float y, float z,
                            float sx, float sy, float sz, int color, float lit) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, x, y, z);
        Matrix.scaleM(model, 0, sx, sy, sz);
        drawMesh(mesh, model, color, 1f, lit);
    }

    private void drawMesh(Mesh mesh, float[] modelMatrix, int color, float lit) {
        drawMesh(mesh, modelMatrix, color, 1f, lit);
    }

    private void drawMesh(Mesh mesh, float[] modelMatrix, int color, float alpha, float lit) {
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, modelMatrix, 0);
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0);

        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        GLES20.glUniform4f(uColor, r, g, b, alpha);
        GLES20.glUniform1f(uLit, lit);

        mesh.draw(aPosition, aNormal);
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
        GLES20.glLinkProgram(handle);

        int[] linked = new int[1];
        GLES20.glGetProgramiv(handle, GLES20.GL_LINK_STATUS, linked, 0);
        if (linked[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(handle);
            GLES20.glDeleteProgram(handle);
            GLES20.glDeleteShader(vertex);
            GLES20.glDeleteShader(fragment);
            throw new RuntimeException("OpenGL program link failed: " + log);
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
