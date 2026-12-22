package com.codyedwin.aurora.game;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;

/**
 * Boot stub for task t1 (scaffold verification). Replaced by the real game application in t14.
 */
public class StarfallGame extends ApplicationAdapter {
    private int frames = 0;
    private String shotPath;
    private int shotFrames = 3;

    @Override
    public void create() {
        shotPath = System.getProperty("starfall.shot", "");
        shotFrames = Integer.getInteger("starfall.frames", 3);
        Gdx.app.log("AuroraBoot", "GL_VENDOR=" + Gdx.gl.glGetString(GL20.GL_VENDOR));
        Gdx.app.log("AuroraBoot", "GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
        Gdx.app.log("AuroraBoot", "GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
    }

    @Override
    public void render() {
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(0.04f, 0.07f, 0.13f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        frames++;
        if (shotPath != null && !shotPath.isEmpty() && frames >= shotFrames) {
            Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
            PixmapIO.writePNG(Gdx.files.absolute(shotPath), pm, -1, true);
            pm.dispose();
            Gdx.app.log("AuroraBoot", "screenshot written: " + shotPath);
            Gdx.app.exit();
        }
    }
}
