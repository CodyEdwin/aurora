package com.codyedwin.aurora.game;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.codyedwin.aurora.render.QualitySettings;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.render.Renderer;
import com.codyedwin.aurora.render.Screenshot;
import java.nio.file.Path;

/**
 * Starfall: Helios Reach — application entry point. In its current milestone this hosts the
 * deterministic vista renderer used to verify and capture the world (gameplay states are layered in
 * by {@link GameDirector} once present).
 */
public class StarfallGame extends ApplicationAdapter {
    private Renderer renderer;
    private Content content;
    private SurfaceScene surface;
    private final RenderScene scene = new RenderScene();
    private int frames;
    private String shotPath = "";
    private int shotFrames = 8;
    private String view = "outpost";
    private boolean harness;
    private long startNanos;
    private float simTime;

    public static QualitySettings qualityFromProperty() {
        String q = System.getProperty("starfall.quality", "HIGH");
        QualitySettings settings;
        try {
            settings = QualitySettings.preset(QualitySettings.Preset.valueOf(q.toUpperCase()));
        } catch (IllegalArgumentException e) {
            settings = QualitySettings.preset(QualitySettings.Preset.HIGH);
        }
        if ("1".equals(System.getProperty("starfall.noshadows"))) {
            settings.shadows = false;
        }
        if ("1".equals(System.getProperty("starfall.nossao"))) {
            settings.ssao = false;
        }
        return settings;
    }

    @Override
    public void create() {
        shotPath = System.getProperty("starfall.shot", "");
        shotFrames = Integer.getInteger("starfall.frames", 8);
        view = System.getProperty("starfall.view", "outpost");
        harness = !shotPath.isEmpty();
        int w = Gdx.graphics.getBackBufferWidth();
        int h = Gdx.graphics.getBackBufferHeight();
        renderer = new Renderer(w, h, qualityFromProperty());
        Gdx.app.log("Aurora", renderer.caps().summary());
        content = new Content(renderer.materialLibrary());
        surface = new SurfaceScene(1867, null);
        if (!Vistas.apply(view, scene, surface)) {
            Gdx.app.log("Aurora", "Unknown vista '" + view + "' — falling back to outpost");
            Vistas.apply("outpost", scene, surface);
        }
        {
            com.badlogic.gdx.math.Vector3 fwd = new com.badlogic.gdx.math.Vector3();
            com.badlogic.gdx.math.Vector3 rgt = new com.badlogic.gdx.math.Vector3();
            com.badlogic.gdx.math.Vector3 upv = new com.badlogic.gdx.math.Vector3();
            scene.camera.forward(fwd);
            scene.camera.right(rgt);
            scene.camera.up(upv);
            Gdx.app.log("Aurora", "CAM pos=" + scene.camera.position + " fwd=" + fwd + " right=" + rgt + " up=" + upv);
            scene.camera.aspect = w / (float) h;
            scene.camera.update();
            com.badlogic.gdx.math.Vector3 p = new com.badlogic.gdx.math.Vector3(0f, 7f, 4f).mul(scene.camera.viewProj);
            Gdx.app.log("Aurora", "ship ndc=" + p);
            p.set(-14f, 8f, 28f).mul(scene.camera.viewProj);
            Gdx.app.log("Aurora", "dome ndc=" + p);
        }
        // In the harness build all terrain chunks/LODs immediately for a deterministic frame.
        surface.streamer.setBuildBudget(96);
        surface.streamer.setViewDistance(345f);
        startNanos = System.nanoTime();
    }

    @Override
    public void render() {
        int w = Gdx.graphics.getBackBufferWidth();
        int h = Gdx.graphics.getBackBufferHeight();
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 0.05f);
        if (dt <= 0f) {
            dt = 1f / 60f;
        }
        simTime += dt;
        Gdx.gl.glViewport(0, 0, w, h);
        Gdx.gl.glClearColor(0.01f, 0.015f, 0.03f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        scene.beginFrame();
        surface.populate(content, scene, dt);
        renderer.render(scene, dt);
        frames++;
        if (harness && frames >= shotFrames) {
            Screenshot.writePng(Path.of(shotPath), w, h, 1);
            double seconds = (System.nanoTime() - startNanos) / 1e9;
            Gdx.app.log("Aurora", String.format(java.util.Locale.ROOT, "SHOT %s view=%s frames=%d build+render=%.2fs avg=%.3fs",
                    shotPath, view, frames, seconds, seconds / frames));
            Gdx.app.log("Aurora", "STATS " + renderer.stats().summary() + " terrainChunks=" + surface.streamer.lastDrawnChunks
                    + " terrainTris=" + surface.streamer.lastTriangles + " grass=" + surface.grass.lastCount
                    + " internalRes=" + renderer.width() + "x" + renderer.height());
            Gdx.app.exit();
        }
    }

    @Override
    public void resize(int width, int height) {
        if (renderer != null) {
            renderer.resize(width, height);
        }
    }

    @Override
    public void dispose() {
        if (surface != null) {
            surface.streamer.dispose();
        }
        if (content != null) {
            content.dispose();
        }
        if (renderer != null) {
            renderer.dispose();
        }
    }
}
