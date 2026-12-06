package com.pkstudy.carrace;

import android.content.Context;
import android.opengl.GLSurfaceView;

/**
 * Full screen OpenGL surface. The HUD lives in a normal View above this one so
 * the 3D scene can render uninterrupted while buttons stay crisp.
 */
public class GameSurfaceView extends GLSurfaceView {

    private final GameRenderer renderer;

    public GameSurfaceView(Context context) {
        super(context);
        setEGLContextClientVersion(2);
        setEGLConfigChooser(8, 8, 8, 0, 16, 0);
        renderer = new GameRenderer();
        setRenderer(renderer);
        setRenderMode(RENDERMODE_CONTINUOUSLY);
        setPreserveEGLContextOnPause(true);
        setFocusable(true);
    }

    public GameRenderer getRenderer() {
        return renderer;
    }

    public void onResumeGame() {
        onResume();
    }

    public void onPauseGame() {
        renderer.getWorld().setPaused(true);
        onPause();
    }
}
