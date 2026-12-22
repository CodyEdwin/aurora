package com.codyedwin.aurora.game;

import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.render.Environment;
import com.codyedwin.aurora.render.RenderScene;

/**
 * Named camera + lighting presets used for the screenshot gallery, title backdrop and the
 * deterministic headless harness. Each vista frames one region of Vesper Frontier (or orbit).
 */
public final class Vistas {
    private Vistas() {
    }

    /** Applies the vista to the scene camera and environment. Returns false when the name is unknown. */
    public static boolean apply(String name, RenderScene scene, SurfaceScene surface) {
        if (surface == null) {
            return false;
        }
        Environment env = scene.environment;
        env.space = false;
        env.skyBodies = true;
        env.clouds = true;
        env.cloudCoverage = 0.52f;
        env.cloudOpacity = 0.85f;
        env.autoExposure = true;
        env.exposureBiasEV = 0.2f;
        env.envIntensity = 1.15f;
        env.fogDensity = 0.0021f;
        env.gasGiantRadius = 0.115f;
        env.gasGiantAzimuthDeg = 18f;
        env.gasGiantElevationDeg = 17f;
        Vector3 eye = scene.camera.position;
        Vector3 target = new Vector3();
        switch (name) {
            case "outpost" -> {
                eye.set(7.6f, 8.6f, 16.4f);
                target.set(-3.2f, 9.3f, 3.0f);
                scene.camera.fovDeg = 66f;
                env.sunElevationDeg = 11.5f;
                env.sunAzimuthDeg = 198f;
                env.gasGiantAzimuthDeg = 336f;
                env.gasGiantElevationDeg = 17f;
                env.exposureBiasEV = 0.15f;
                env.fogDensity = 0.0011f;
                env.cloudCoverage = 0.44f;
            }
            case "title" -> {
                eye.set(0.8f, 8.3f, 31.2f);
                target.set(1.2f, 10.4f, 4f);
                scene.camera.fovDeg = 56f;
                env.sunElevationDeg = 9.5f;
                env.sunAzimuthDeg = 204f;
                env.gasGiantAzimuthDeg = 4f;
                env.gasGiantElevationDeg = 21f;
                env.exposureBiasEV = 0.3f;
            }
            case "dawn_expanse" -> {
                float x = 62f, z = -88f;
                eye.set(x, surface.terrain.height(x, z) + 1.9f, z);
                target.set(138f, surface.terrain.height(138f, -160f) + 7f, -162f);
                scene.camera.fovDeg = 66f;
                env.sunElevationDeg = 12f;
                env.sunAzimuthDeg = 42f;
                env.gasGiantAzimuthDeg = 8f;
                env.gasGiantElevationDeg = 21f;
                env.cloudCoverage = 0.46f;
                env.exposureBiasEV = 0.15f;
                env.fogDensity = 0.0017f;
            }
            case "cobalt_flats" -> {
                float x = -112f, z = 20f;
                eye.set(x, surface.terrain.height(x, z) + 2.2f, z);
                target.set(-170f, 6.0f, -44f);
                scene.camera.fovDeg = 64f;
                env.sunElevationDeg = 7.5f;
                env.sunAzimuthDeg = 296f;
                env.gasGiantAzimuthDeg = 322f;
                env.gasGiantElevationDeg = 14f;
                env.cloudCoverage = 0.5f;
                env.exposureBiasEV = 0.2f;
                env.fogDensity = 0.0026f;
            }
            case "lake" -> {
                float x = -132f, z = 2f;
                eye.set(x, surface.terrain.height(x, z) + 1.8f, z);
                target.set(-172f, 4.5f, -48f);
                scene.camera.fovDeg = 62f;
                env.sunElevationDeg = 8f;
                env.sunAzimuthDeg = 288f;
                env.gasGiantAzimuthDeg = 318f;
                env.gasGiantElevationDeg = 15f;
                env.exposureBiasEV = 0.18f;
            }
            case "wreck" -> {
                float x = 98f, z = 150f;
                eye.set(x, surface.terrain.height(x, z) + 2.6f, z);
                target.set(121f, surface.terrain.height(121f, 184f) + 7.5f, 184f);
                scene.camera.fovDeg = 64f;
                env.sunElevationDeg = 11f;
                env.sunAzimuthDeg = 252f;
                env.gasGiantAzimuthDeg = 158f;
                env.gasGiantElevationDeg = 17f;
                env.cloudCoverage = 0.5f;
                env.exposureBiasEV = 0.2f;
                env.fogDensity = 0.0024f;
            }
            case "monolith" -> {
                float x = -118f, z = 142f;
                eye.set(x, surface.terrain.height(x, z) + 2.4f, z);
                target.set(-120f, 15.5f, 178f);
                scene.camera.fovDeg = 62f;
                env.sunElevationDeg = 8.5f;
                env.sunAzimuthDeg = 236f;
                env.gasGiantAzimuthDeg = 188f;
                env.gasGiantElevationDeg = 18f;
                env.cloudCoverage = 0.44f;
                env.exposureBiasEV = 0.3f;
                env.fogDensity = 0.0023f;
            }
            case "ship_check" -> {
                eye.set(0f, 28f, 36f);
                target.set(0f, 7f, 4f);
                scene.camera.fovDeg = 50f;
                env.sunElevationDeg = 22f;
                env.sunAzimuthDeg = 200f;
                surface.onlyModel = "starship_aurora";
                env.exposureBiasEV = 0.2f;
            }
            case "overview" -> {
                eye.set(14f, 30f, 44f);
                target.set(0f, 6f, 14f);
                scene.camera.fovDeg = 62f;
                env.sunElevationDeg = 20f;
                env.sunAzimuthDeg = 200f;
                env.exposureBiasEV = 0.2f;
            }
            default -> {
                return false;
            }
        }
        scene.camera.lookAt(eye, target, new Vector3(0f, 1f, 0f));
        return true;
    }
}
