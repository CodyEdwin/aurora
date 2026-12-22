package com.codyedwin.aurora.game;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.assets.gltf.GltfAsset;
import com.codyedwin.aurora.assets.gltf.GltfLoader;
import com.codyedwin.aurora.render.Environment;
import com.codyedwin.aurora.render.GpuModel;
import com.codyedwin.aurora.render.QualitySettings;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.render.Renderer;
import java.nio.file.Path;

/** Temporary renderer smoke scene (replaced by the full game in the game-module milestone). */
public class StarfallGame extends ApplicationAdapter {
    private Renderer renderer;
    private final RenderScene scene = new RenderScene();
    private int frames;
    private String shotPath;
    private int shotFrames = 6;
    private final Matrix4 tmp = new Matrix4();

    @Override
    public void create() {
        shotPath = System.getProperty("starfall.shot", "");
        shotFrames = Integer.getInteger("starfall.frames", 6);
        renderer = new Renderer(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight(), QualitySettings.preset(QualitySettings.Preset.HIGH));
        Gdx.app.log("Aurora", renderer.caps().summary());
        scene.environment.sunElevationDeg = 13f;
        scene.environment.sunAzimuthDeg = 203f;
        scene.camera.position.set(-17f, 6.2f, 31f);
        scene.camera.lookAt(scene.camera.position, new Vector3(1f, 5.5f, -3f), new Vector3(0f, 1f, 0f));

        place("landing_pad", 0f, 0f, 0f, 0f);
        place("starship_aurora", 0f, 0.55f, 0f, 18f);
        place("habitat_dome", -15f, 0f, -6f, 20f);
        place("outpost_hub", 15f, 0f, -8f, -25f);
        place("comms_tower", 21f, 0f, -18f, 0f);
        place("cargo_container", -11f, 0f, 4f, 28f);
        place("cargo_container", -9.5f, 0f, 8f, -12f);
        place("monolith", -6f, 0f, -15f, 12f);
        place("monolith_arch", 5f, 0f, -18f, -8f);
        place("crystal_cluster", -3.5f, 0f, -9f, 0f);
        place("alien_tree", 10.5f, 0f, 2f, 0f);
        place("alien_tree", -12.5f, 0f, -13f, 60f);
        place("rock_formation", 6.5f, 0f, -8f, 35f);
        place("terminal", 4f, 0f, 8f, -30f);
        place("beacon_post", -8.5f, 0f, -1f, 0f);
        place("beacon_post", 8.5f, 0f, -1f, 0f);
        place("solar_array", 11f, 0f, -17f, 20f);
        place("raider_fighter", 3.5f, 1.5f, 9f, 40f);
    }

    private void place(String name, float x, float y, float z, float yawDeg) {
        byte[] data = Gdx.files.internal("generated/models/" + name + ".glb").readBytes();
        GltfAsset asset = GltfLoader.load(data);
        GpuModel model = GpuModel.upload(asset, renderer.materialLibrary());
        tmp.idt().translate(x, y, z).rotate(Vector3.Y, yawDeg);
        scene.draw(model, tmp);
    }

    @Override
    public void render() {
        int w = Gdx.graphics.getBackBufferWidth();
        int h = Gdx.graphics.getBackBufferHeight();
        Gdx.gl.glViewport(0, 0, w, h);
        Gdx.gl.glClearColor(0.02f, 0.03f, 0.05f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        renderer.render(scene, 1f / 60f);
        frames++;
        if (shotPath != null && !shotPath.isEmpty() && frames >= shotFrames) {
            com.codyedwin.aurora.render.Screenshot.writePng(Path.of(shotPath), w, h, 1);
            Gdx.app.log("Aurora", "shot " + shotPath + " stats: " + renderer.stats().summary());
            Gdx.app.exit();
        }
    }
}
