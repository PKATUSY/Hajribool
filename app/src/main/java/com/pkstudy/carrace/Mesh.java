package com.pkstudy.carrace;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Small immutable mesh (interleaved position + normal) with static builders for
 * the primitive shapes used in Phase 1: box, ground plane, cone, cylinder and
 * disc. All shapes are centred on the origin and unit sized, so they can be
 * placed and scaled with a model matrix.
 */
final class Mesh {

    private static final int FLOATS_PER_VERTEX = 6;
    private static final int BYTES_PER_VERTEX = FLOATS_PER_VERTEX * 4;

    private final FloatBuffer buffer;
    private final int vertexCount;

    private Mesh(float[] data) {
        vertexCount = data.length / FLOATS_PER_VERTEX;
        buffer = ByteBuffer.allocateDirect(data.length * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        buffer.put(data).position(0);
    }

    void draw(int positionHandle, int normalHandle) {
        buffer.position(0);
        GLES20.glEnableVertexAttribArray(positionHandle);
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false,
                BYTES_PER_VERTEX, buffer);

        buffer.position(3);
        GLES20.glEnableVertexAttribArray(normalHandle);
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false,
                BYTES_PER_VERTEX, buffer);

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount);
    }

    // ------------------------------------------------------------ builders

    static Mesh cube() {
        Builder b = new Builder();

        // front (+Z)
        b.quad(-0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f,
                0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0f, 0f, 1f);
        // back (-Z)
        b.quad(0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,
                -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0f, 0f, -1f);
        // right (+X)
        b.quad(0.5f, -0.5f, 0.5f, 0.5f, -0.5f, -0.5f,
                0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 1f, 0f, 0f);
        // left (-X)
        b.quad(-0.5f, -0.5f, -0.5f, -0.5f, -0.5f, 0.5f,
                -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, -0.5f, -1f, 0f, 0f);
        // top (+Y)
        b.quad(-0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f,
                0.5f, 0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0f, 1f, 0f);
        // bottom (-Y)
        b.quad(-0.5f, -0.5f, -0.5f, 0.5f, -0.5f, -0.5f,
                0.5f, -0.5f, 0.5f, -0.5f, -0.5f, 0.5f, 0f, -1f, 0f);

        return b.build();
    }

    static Mesh plane() {
        Builder b = new Builder();
        b.triangle(-0.5f, 0f, -0.5f, -0.5f, 0f, 0.5f, 0.5f, 0f, 0.5f, 0f, 1f, 0f);
        b.triangle(-0.5f, 0f, -0.5f, 0.5f, 0f, 0.5f, 0.5f, 0f, -0.5f, 0f, 1f, 0f);
        return b.build();
    }

    static Mesh disc(int segments) {
        Builder b = new Builder();
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0 * i / segments;
            double a1 = Math.PI * 2.0 * (i + 1) / segments;
            float x0 = (float) Math.cos(a0);
            float z0 = (float) Math.sin(a0);
            float x1 = (float) Math.cos(a1);
            float z1 = (float) Math.sin(a1);
            b.triangle(0f, 0f, 0f, x0, 0f, z0, x1, 0f, z1, 0f, 1f, 0f);
        }
        return b.build();
    }

    static Mesh cone(int segments) {
        Builder b = new Builder();
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0 * i / segments;
            double a1 = Math.PI * 2.0 * (i + 1) / segments;
            double mid = (a0 + a1) * 0.5;
            float x0 = (float) Math.cos(a0);
            float z0 = (float) Math.sin(a0);
            float x1 = (float) Math.cos(a1);
            float z1 = (float) Math.sin(a1);

            float nx = (float) Math.cos(mid);
            float nz = (float) Math.sin(mid);
            float len = (float) Math.sqrt(nx * nx + 1f + nz * nz);
            nx /= len;
            float ny = 1f / len;
            nz /= len;

            b.triangle(0f, 1f, 0f, nx, ny, nz,
                    x0, 0f, z0, nx, ny, nz,
                    x1, 0f, z1, nx, ny, nz);

            b.triangle(0f, 0f, 0f, 0f, -1f, 0f,
                    x1, 0f, z1, 0f, -1f, 0f,
                    x0, 0f, z0, 0f, -1f, 0f);
        }
        return b.build();
    }


    static Mesh sphere(int rings, int segments) {
        Builder b = new Builder();
        for (int r = 0; r < rings; r++) {
            double p0 = Math.PI * r / rings;
            double p1 = Math.PI * (r + 1) / rings;
            float y0 = (float) Math.cos(p0);
            float y1 = (float) Math.cos(p1);
            float rad0 = (float) Math.sin(p0);
            float rad1 = (float) Math.sin(p1);
            for (int s = 0; s < segments; s++) {
                double t0 = Math.PI * 2.0 * s / segments;
                double t1 = Math.PI * 2.0 * (s + 1) / segments;
                float x00 = rad0 * (float) Math.cos(t0);
                float z00 = rad0 * (float) Math.sin(t0);
                float x01 = rad0 * (float) Math.cos(t1);
                float z01 = rad0 * (float) Math.sin(t1);
                float x10 = rad1 * (float) Math.cos(t0);
                float z10 = rad1 * (float) Math.sin(t0);
                float x11 = rad1 * (float) Math.cos(t1);
                float z11 = rad1 * (float) Math.sin(t1);

                b.triangle(x00, y0, z00, x00, y0, z00,
                        x10, y1, z10, x10, y1, z10,
                        x11, y1, z11, x11, y1, z11);
                b.triangle(x00, y0, z00, x00, y0, z00,
                        x11, y1, z11, x11, y1, z11,
                        x01, y0, z01, x01, y0, z01);
            }
        }
        return b.build();
    }

    static Mesh cylinder(int segments) {
        Builder b = new Builder();
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0 * i / segments;
            double a1 = Math.PI * 2.0 * (i + 1) / segments;
            float x0 = (float) Math.cos(a0);
            float z0 = (float) Math.sin(a0);
            float x1 = (float) Math.cos(a1);
            float z1 = (float) Math.sin(a1);
            float nx0 = (float) Math.cos(a0);
            float nz0 = (float) Math.sin(a0);
            float nx1 = (float) Math.cos(a1);
            float nz1 = (float) Math.sin(a1);

            b.quadWithPerVertexNormals(
                    x0, -0.5f, z0, nx0, 0f, nz0,
                    x1, -0.5f, z1, nx1, 0f, nz1,
                    x1, 0.5f, z1, nx1, 0f, nz1,
                    x0, 0.5f, z0, nx0, 0f, nz0);

            b.triangle(0f, 0.5f, 0f, 0f, 1f, 0f,
                    x0, 0.5f, z0, 0f, 1f, 0f,
                    x1, 0.5f, z1, 0f, 1f, 0f);
            b.triangle(0f, -0.5f, 0f, 0f, -1f, 0f,
                    x1, -0.5f, z1, 0f, -1f, 0f,
                    x0, -0.5f, z0, 0f, -1f, 0f);
        }
        return b.build();
    }

    // ------------------------------------------------------------ builder

    private static final class Builder {
        private float[] data = new float[6 * 1024];
        private int size;

        void add(float x, float y, float z, float nx, float ny, float nz) {
            if (size + FLOATS_PER_VERTEX > data.length) {
                float[] bigger = new float[data.length * 2];
                System.arraycopy(data, 0, bigger, 0, size);
                data = bigger;
            }
            data[size++] = x;
            data[size++] = y;
            data[size++] = z;
            data[size++] = nx;
            data[size++] = ny;
            data[size++] = nz;
        }

        void triangle(float ax, float ay, float az, float anx, float any, float anz,
                      float bx, float by, float bz, float bnx, float bny, float bnz,
                      float cx, float cy, float cz, float cnx, float cny, float cnz) {
            add(ax, ay, az, anx, any, anz);
            add(bx, by, bz, bnx, bny, bnz);
            add(cx, cy, cz, cnx, cny, cnz);
        }

        void triangle(float ax, float ay, float az,
                      float bx, float by, float bz,
                      float cx, float cy, float cz,
                      float nx, float ny, float nz) {
            add(ax, ay, az, nx, ny, nz);
            add(bx, by, bz, nx, ny, nz);
            add(cx, cy, cz, nx, ny, nz);
        }

        void quad(float ax, float ay, float az,
                  float bx, float by, float bz,
                  float cx, float cy, float cz,
                  float dx, float dy, float dz,
                  float nx, float ny, float nz) {
            add(ax, ay, az, nx, ny, nz);
            add(bx, by, bz, nx, ny, nz);
            add(cx, cy, cz, nx, ny, nz);
            add(ax, ay, az, nx, ny, nz);
            add(cx, cy, cz, nx, ny, nz);
            add(dx, dy, dz, nx, ny, nz);
        }

        void quadWithPerVertexNormals(
                float ax, float ay, float az, float anx, float any, float anz,
                float bx, float by, float bz, float bnx, float bny, float bnz,
                float cx, float cy, float cz, float cnx, float cny, float cnz,
                float dx, float dy, float dz, float dnx, float dny, float dnz) {
            add(ax, ay, az, anx, any, anz);
            add(bx, by, bz, bnx, bny, bnz);
            add(cx, cy, cz, cnx, cny, cnz);
            add(ax, ay, az, anx, any, anz);
            add(cx, cy, cz, cnx, cny, cnz);
            add(dx, dy, dz, dnx, dny, dnz);
        }

        Mesh build() {
            float[] copy = new float[size];
            System.arraycopy(data, 0, copy, 0, size);
            return new Mesh(copy);
        }
    }
}
