package com.pkstudy.carrace;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * A static, vertex-coloured mesh uploaded to a VBO. The whole circuit (road,
 * markings, barriers, trees, mountains, sea and clouds) is baked into one or
 * two of these so the GL thread only needs a handful of draw calls.
 */
final class WorldMesh {

    static final int FLOATS_PER_VERTEX = 9;
    private static final int BYTES_PER_VERTEX = FLOATS_PER_VERTEX * 4;

    private int vbo;
    private int vertexCount;

    void upload(Builder builder) {
        FloatBuffer buffer = builder.toBuffer();
        int[] ids = new int[1];
        GLES20.glGenBuffers(1, ids, 0);
        vbo = ids[0];
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, buffer.capacity() * 4,
                buffer, GLES20.GL_STATIC_DRAW);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        vertexCount = buffer.capacity() / FLOATS_PER_VERTEX;
    }

    void draw(int aPosition, int aNormal, int aColor) {
        if (vbo == 0 || vertexCount == 0) {
            return;
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glEnableVertexAttribArray(aPosition);
        GLES20.glVertexAttribPointer(aPosition, 3, GLES20.GL_FLOAT, false,
                BYTES_PER_VERTEX, 0);
        GLES20.glEnableVertexAttribArray(aNormal);
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false,
                BYTES_PER_VERTEX, 12);
        GLES20.glEnableVertexAttribArray(aColor);
        GLES20.glVertexAttribPointer(aColor, 3, GLES20.GL_FLOAT, false,
                BYTES_PER_VERTEX, 24);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
    }

    void release() {
        if (vbo != 0) {
            GLES20.glDeleteBuffers(1, new int[]{vbo}, 0);
            vbo = 0;
            vertexCount = 0;
        }
    }

    // ------------------------------------------------------------ builder

    static final class Builder {

        private float[] data = new float[1 << 18];
        private int size;

        int vertexCount() {
            return size / FLOATS_PER_VERTEX;
        }

        private void vertex(float x, float y, float z,
                            float nx, float ny, float nz, int color) {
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
            data[size++] = ((color >> 16) & 0xFF) / 255f;
            data[size++] = ((color >> 8) & 0xFF) / 255f;
            data[size++] = (color & 0xFF) / 255f;
        }

        FloatBuffer toBuffer() {
            float[] copy = new float[size];
            System.arraycopy(data, 0, copy, 0, size);
            FloatBuffer buffer = ByteBuffer.allocateDirect(copy.length * 4)
                    .order(ByteOrder.nativeOrder())
                    .asFloatBuffer();
            buffer.put(copy).position(0);
            return buffer;
        }

        void triangleN(float ax, float ay, float az,
                       float bx, float by, float bz,
                       float cx, float cy, float cz,
                       float nx, float ny, float nz, int color) {
            vertex(ax, ay, az, nx, ny, nz, color);
            vertex(bx, by, bz, nx, ny, nz, color);
            vertex(cx, cy, cz, nx, ny, nz, color);
        }

        void quadN(float ax, float ay, float az,
                   float bx, float by, float bz,
                   float cx, float cy, float cz,
                   float dx, float dy, float dz,
                   float nx, float ny, float nz, int color) {
            vertex(ax, ay, az, nx, ny, nz, color);
            vertex(bx, by, bz, nx, ny, nz, color);
            vertex(cx, cy, cz, nx, ny, nz, color);
            vertex(ax, ay, az, nx, ny, nz, color);
            vertex(cx, cy, cz, nx, ny, nz, color);
            vertex(dx, dy, dz, nx, ny, nz, color);
        }

        /** Horizontal quad with an upward normal, corners given clockwise. */
        void upQuad(float ax, float az, float bx, float bz,
                    float cx, float cz, float dx, float dz,
                    float y, int color) {
            quadN(ax, y, az, bx, y, bz, cx, y, cz, dx, y, dz,
                    0f, 1f, 0f, color);
        }

        /**
         * Adds a quad whose normal is computed from its corners. Useful for
         * walls and other arbitrary faces.
         */
        void quad(float ax, float ay, float az,
                  float bx, float by, float bz,
                  float cx, float cy, float cz,
                  float dx, float dy, float dz, int color) {
            float ux = bx - ax;
            float uy = by - ay;
            float uz = bz - az;
            float vx = cx - ax;
            float vy = cy - ay;
            float vz = cz - az;
            float nx = uy * vz - uz * vy;
            float ny = uz * vx - ux * vz;
            float nz = ux * vy - uy * vx;
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len < 1e-5f) {
                return;
            }
            nx /= len;
            ny /= len;
            nz /= len;
            quadN(ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz,
                    nx, ny, nz, color);
        }

        void triangle(float ax, float ay, float az,
                      float bx, float by, float bz,
                      float cx, float cy, float cz, int color) {
            float ux = bx - ax;
            float uy = by - ay;
            float uz = bz - az;
            float vx = cx - ax;
            float vy = cy - ay;
            float vz = cz - az;
            float nx = uy * vz - uz * vy;
            float ny = uz * vx - ux * vz;
            float nz = ux * vy - uy * vx;
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len < 1e-5f) {
                return;
            }
            triangleN(ax, ay, az, bx, by, bz, cx, cy, cz,
                    nx / len, ny / len, nz / len, color);
        }

        /** Yaw-rotated box. */
        void box(float cx, float cy, float cz, float sx, float sy, float sz,
                 float yaw, int color) {
            float c = (float) Math.cos(yaw);
            float s = (float) Math.sin(yaw);
            float hx = sx * 0.5f;
            float hy = sy * 0.5f;
            float hz = sz * 0.5f;

            // local corner helper
            float[] px = new float[8];
            float[] py = new float[8];
            float[] pz = new float[8];
            int i = 0;
            for (int xi = -1; xi <= 1; xi += 2) {
                for (int yi = -1; yi <= 1; yi += 2) {
                    for (int zi = -1; zi <= 1; zi += 2) {
                        float lx = xi * hx;
                        float lz = zi * hz;
                        px[i] = cx + lx * c + lz * s;
                        py[i] = cy + yi * hy;
                        pz[i] = cz - lx * s + lz * c;
                        i++;
                    }
                }
            }
            // indices: x fastest? loop order: xi(-1): yi(-1): zi(-1,1) ->0,1 ; yi(1)->2,3 ; xi(1)->4,5,6,7
            // 0=(-,-,-) 1=(-,-,+) 2=(-,+,-) 3=(-,+,+) 4=(+,-,-) 5=(+,-,+) 6=(+,+,-) 7=(+,+,+)
            float nx;
            float nz;
            // -X
            nx = -c; nz = s;
            quadN(px[0], py[0], pz[0], px[1], py[1], pz[1],
                    px[3], py[3], pz[3], px[2], py[2], pz[2], nx, 0f, nz, color);
            // +X
            nx = c; nz = -s;
            quadN(px[4], py[4], pz[4], px[6], py[6], pz[6],
                    px[7], py[7], pz[7], px[5], py[5], pz[5], nx, 0f, nz, color);
            // -Y
            quadN(px[0], py[0], pz[0], px[4], py[4], pz[4],
                    px[5], py[5], pz[5], px[1], py[1], pz[1], 0f, -1f, 0f, color);
            // +Y
            quadN(px[2], py[2], pz[2], px[3], py[3], pz[3],
                    px[7], py[7], pz[7], px[6], py[6], pz[6], 0f, 1f, 0f, color);
            // -Z
            nx = -s; nz = -c;
            quadN(px[0], py[0], pz[0], px[2], py[2], pz[2],
                    px[6], py[6], pz[6], px[4], py[4], pz[4], nx, 0f, nz, color);
            // +Z
            nx = s; nz = c;
            quadN(px[1], py[1], pz[1], px[5], py[5], pz[5],
                    px[7], py[7], pz[7], px[3], py[3], pz[3], nx, 0f, nz, color);
        }

        /** A rectangular beam between two points (used for palm fronds etc.). */
        void beam(float x1, float y1, float z1,
                  float x2, float y2, float z2,
                  float width, float height, int color) {
            float dx = x2 - x1;
            float dy = y2 - y1;
            float dz = z2 - z1;
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1e-4f) {
                return;
            }
            float ux = dx / len;
            float uy = dy / len;
            float uz = dz / len;

            float rx = 0f;
            float ry = 1f;
            float rz = 0f;
            if (Math.abs(uy) > 0.92f) {
                rx = 1f;
                ry = 0f;
                rz = 0f;
            }
            float sx = uy * rz - uz * ry;
            float sy = uz * rx - ux * rz;
            float sz = ux * ry - uy * rx;
            float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            sx /= sl;
            sy /= sl;
            sz /= sl;

            float vx = sy * uz - sz * uy;
            float vy = sz * ux - sx * uz;
            float vz = sx * uy - sy * ux;
            float hw = width * 0.5f;
            float hh = height * 0.5f;

            float[] px = new float[8];
            float[] py = new float[8];
            float[] pz = new float[8];
            int i = 0;
            for (int ei = 0; ei <= 1; ei++) {
                float bx = ei == 0 ? x1 : x2;
                float by = ei == 0 ? y1 : y2;
                float bz = ei == 0 ? z1 : z2;
                for (int a = -1; a <= 1; a += 2) {
                    for (int b = -1; b <= 1; b += 2) {
                        px[i] = bx + sx * hw * a + vx * hh * b;
                        py[i] = by + sy * hw * a + vy * hh * b;
                        pz[i] = bz + sz * hw * a + vz * hh * b;
                        i++;
                    }
                }
            }
            // 0..3 start cap, 4..7 end cap
            quadN(px[0], py[0], pz[0], px[1], py[1], pz[1],
                    px[3], py[3], pz[3], px[2], py[2], pz[2],
                    -ux, -uy, -uz, color);
            quadN(px[4], py[4], pz[4], px[6], py[6], pz[6],
                    px[7], py[7], pz[7], px[5], py[5], pz[5],
                    ux, uy, uz, color);
            // side faces around the beam
            quadN(px[0], py[0], pz[0], px[2], py[2], pz[2],
                    px[6], py[6], pz[6], px[4], py[4], pz[4],
                    -vx, -vy, -vz, color);
            quadN(px[1], py[1], pz[1], px[5], py[5], pz[5],
                    px[7], py[7], pz[7], px[3], py[3], pz[3],
                    vx, vy, vz, color);
            quadN(px[0], py[0], pz[0], px[4], py[4], pz[4],
                    px[5], py[5], pz[5], px[1], py[1], pz[1],
                    -sx, -sy, -sz, color);
            quadN(px[2], py[2], pz[2], px[3], py[3], pz[3],
                    px[7], py[7], pz[7], px[6], py[6], pz[6],
                    sx, sy, sz, color);
        }

        void cylinder(float cx, float baseY, float cz, float radius, float height,
                      int segments, int color) {
            cylinder(cx, baseY, cz, radius, radius, height, segments, color);
        }

        void cylinder(float cx, float baseY, float cz,
                      float rBottom, float rTop, float height,
                      int segments, int color) {
            for (int i = 0; i < segments; i++) {
                double a0 = Math.PI * 2.0 * i / segments;
                double a1 = Math.PI * 2.0 * (i + 1) / segments;
                float x0 = (float) Math.cos(a0);
                float z0 = (float) Math.sin(a0);
                float x1 = (float) Math.cos(a1);
                float z1 = (float) Math.sin(a1);
                float nx0 = x0;
                float nz0 = z0;
                float nx1 = x1;
                float nz1 = z1;
                quadN(cx + x0 * rBottom, baseY, cz + z0 * rBottom,
                        cx + x1 * rBottom, baseY, cz + z1 * rBottom,
                        cx + x1 * rTop, baseY + height, cz + z1 * rTop,
                        cx + x0 * rTop, baseY + height, cz + z0 * rTop,
                        (nx0 + nx1) * 0.5f, 0f, (nz0 + nz1) * 0.5f, color);
                // caps
                if (rTop > 0.001f) {
                    vertex(cx, baseY + height, cz, 0f, 1f, 0f, shade(color, 1.08f));
                    vertex(cx + x0 * rTop, baseY + height, cz + z0 * rTop, 0f, 1f, 0f, shade(color, 1.08f));
                    vertex(cx + x1 * rTop, baseY + height, cz + z1 * rTop, 0f, 1f, 0f, shade(color, 1.08f));
                }
                vertex(cx, baseY, cz, 0f, -1f, 0f, shade(color, 0.75f));
                vertex(cx + x1 * rBottom, baseY, cz + z1 * rBottom, 0f, -1f, 0f, shade(color, 0.75f));
                vertex(cx + x0 * rBottom, baseY, cz + z0 * rBottom, 0f, -1f, 0f, shade(color, 0.75f));
            }
        }

        void cone(float cx, float baseY, float cz, float radius, float height,
                  int segments, int color) {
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
                float ny = radius / Math.max(height, 0.001f);
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                nx /= len;
                ny /= len;
                nz /= len;
                triangleN(cx, baseY + height, cz,
                        cx + x0 * radius, baseY, cz + z0 * radius,
                        cx + x1 * radius, baseY, cz + z1 * radius,
                        nx, ny, nz, color);
                vertex(cx, baseY, cz, 0f, -1f, 0f, shade(color, 0.7f));
                vertex(cx + x1 * radius, baseY, cz + z1 * radius, 0f, -1f, 0f, shade(color, 0.7f));
                vertex(cx + x0 * radius, baseY, cz + z0 * radius, 0f, -1f, 0f, shade(color, 0.7f));
            }
        }

        void disc(float cx, float y, float cz, float radius, int segments, int color) {
            for (int i = 0; i < segments; i++) {
                double a0 = Math.PI * 2.0 * i / segments;
                double a1 = Math.PI * 2.0 * (i + 1) / segments;
                vertex(cx, y, cz, 0f, 1f, 0f, color);
                vertex(cx + (float) Math.cos(a0) * radius, y,
                        cz + (float) Math.sin(a0) * radius, 0f, 1f, 0f, color);
                vertex(cx + (float) Math.cos(a1) * radius, y,
                        cz + (float) Math.sin(a1) * radius, 0f, 1f, 0f, color);
            }
        }

        void ring(float cx, float y, float cz, float inner, float outer,
                  int segments, int color) {
            for (int i = 0; i < segments; i++) {
                double a0 = Math.PI * 2.0 * i / segments;
                double a1 = Math.PI * 2.0 * (i + 1) / segments;
                float x0 = (float) Math.cos(a0);
                float z0 = (float) Math.sin(a0);
                float x1 = (float) Math.cos(a1);
                float z1 = (float) Math.sin(a1);
                upQuad(cx + x0 * inner, cz + z0 * inner,
                        cx + x0 * outer, cz + z0 * outer,
                        cx + x1 * outer, cz + z1 * outer,
                        cx + x1 * inner, cz + z1 * inner, y, color);
            }
        }

        private static int shade(int color, float factor) {
            int r = Math.min(255, (int) (((color >> 16) & 0xFF) * factor));
            int g = Math.min(255, (int) (((color >> 8) & 0xFF) * factor));
            int b = Math.min(255, (int) ((color & 0xFF) * factor));
            return (r << 16) | (g << 8) | b;
        }
    }
}
