package com.pkstudy.carrace;

/** Offline tool: reports how much geometry the static world bakes into its VBO. */
public final class WorldStats {
    public static void main(String[] args) {
        Track track = new Track();
        WorldMesh.Builder builder = new WorldMesh.Builder();
        track.buildWorld(builder);
        int vertices = builder.vertexCount();
        float mb = vertices * WorldMesh.FLOATS_PER_VERTEX * 4f / (1024f * 1024f);
        System.out.printf("track %.1fm world vertices=%d vbo=%.2f MB%n",
                track.length(), vertices, mb);
    }
}
