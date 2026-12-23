package com.codyedwin.aurora.game;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.gameplay.orbit.OrbitSimulation;
import com.codyedwin.aurora.gameplay.orbit.OrbitTarget;
import com.codyedwin.aurora.render.Environment;
import com.codyedwin.aurora.render.GpuModel;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipModule;
import java.util.List;
import java.util.Map;

/**
 * Builds the render scene for Vesper Orbit from an {@link OrbitSimulation}: deep-space sky, planet
 * Vesper below, the rotating relay station, asteroid field, raider fighters and the player's ship
 * assembled from its {@link ShipBlueprint} module grid (each module is a 2.35 m shipyard part GLB).
 */
public final class OrbitScene {
    public static final float MODULE_SPACING = 2.35f;

    private final GpuModel planetModel;
    private final GpuModel stationModel;
    private final GpuModel asteroidModel;
    private final GpuModel raiderModel;
    private final GpuModel stationCargoModel;
    private final GpuModel stationSolarModel;
    private final GpuModel stationMastModel;
    private final GpuModel[] moduleModels = new GpuModel[ShipModule.values().length];
    private final Matrix4 shipMat = new Matrix4();
    private final Matrix4 tmpMat = new Matrix4();
    private final Vector3 tmpVec = new Vector3();

    public OrbitScene(Content content) {
        planetModel = content.model("planet_vesper");
        stationModel = content.model("relay_station");
        // v1.1 station collision props reuse existing procedural outpost models around the station.
        stationCargoModel = content.model("cargo_container");
        stationSolarModel = content.model("solar_array");
        stationMastModel = content.model("comms_tower");
        asteroidModel = content.model("asteroid");
        raiderModel = content.model("raider_fighter");
        for (ShipModule m : ShipModule.values()) {
            moduleModels[m.ordinal()] = content.model("ship_" + m.name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    /** Deep-space palette: black starfield, hard white sun, minimal fog and bright stars. */
    public static void configureEnvironment(Environment env) {
        env.space = true;
        env.skyBodies = false;
        env.clouds = false;
        // Fixed exposure: auto-exposure would treat the dark starfield as "underexposed" and blow
        // out the planet and ship to white on a maxed-out adaptation curve.
        env.autoExposure = false;
        // High sun over the orbital plane: lights the top of planet Vesper, the station and the
        // ship's upper hull while keeping the starfield dark navy (exposure ~1.7x fixed).
        env.sunIntensity = 3.6f;
        env.sunElevationDeg = 42f;
        env.sunAzimuthDeg = 142f;
        env.envIntensity = 1.0f;
        env.exposureBiasEV = 0.85f;
        env.fogDensity = 0.000012f;
        env.fogMaxOpacity = 0.12f;
        env.fogHeightFalloff = 0.0001f;
        env.fogBaseHeight = 0f;
    }

    /** World transform of the player's ship including yaw/pitch/roll (forward is -Z at yaw 0). */
    public static void shipTransform(OrbitSimulation sim, Matrix4 out) {
        out.idt().translate(sim.position)
                .rotate(Vector3.Y, -sim.yawDeg)
                .rotate(Vector3.X, sim.pitchDeg)
                .rotate(Vector3.Z, sim.rollDeg);
    }

    /** Pose transform for any ship/object with flight-convention yaw/pitch/roll. */
    public static void poseTransform(Matrix4 out, float x, float y, float z, float yawDeg, float pitchDeg, float rollDeg) {
        out.idt().translate(x, y, z)
                .rotate(Vector3.Y, -yawDeg)
                .rotate(Vector3.X, pitchDeg)
                .rotate(Vector3.Z, rollDeg);
    }

    /** Draws any blueprint ship at an orbital pose (used for NPC trader/raider hulls). */
    public void drawBlueprintShip(ShipBlueprint bp, float x, float y, float z, float yawDeg, float pitchDeg,
                                  float rollDeg, RenderScene scene) {
        if (bp == null) {
            return;
        }
        poseTransform(shipMat, x, y, z, yawDeg, pitchDeg, rollDeg);
        drawShip(bp, shipMat, scene);
    }

    /** Draws a ship's blueprint modules parented to the given world transform. */
    private void drawShip(ShipBlueprint bp, Matrix4 parent, RenderScene scene) {
        if (bp == null) {
            return;
        }
        for (Map.Entry<String, ShipModule> en : bp.cells().entrySet()) {
            String[] xyz = en.getKey().split(",");
            int gx = Integer.parseInt(xyz[0]), gy = Integer.parseInt(xyz[1]), gz = Integer.parseInt(xyz[2]);
            tmpMat.set(parent).translate(gx * MODULE_SPACING, gy * MODULE_SPACING, gz * MODULE_SPACING);
            scene.draw(moduleModels[en.getValue().ordinal()], tmpMat);
        }
    }

    /**
     * Fills the scene with the orbit environment, planet, station, asteroids, local ship, remote
     * ships and raiders. {@code remoteShips} may be null/empty; {@code targets} switches raider
     * rendering to the shared-world target list (null = internal single-player raiders).
     */
    public void populate(OrbitSimulation sim, RenderScene scene, List<SharedOrbitLink.RemoteShip> remoteShips,
                         List<OrbitTarget> targets) {
        populate(sim, scene, remoteShips, targets, false);
    }

    /**
     * Same as {@link #populate(OrbitSimulation, RenderScene, List, List)} with an option to hide the
     * local ship exterior (first-person cockpit view: the camera sits inside the cockpit, so drawing
     * the hull around it would clip through the canopy). Remote ships, raiders, station, planet and
     * asteroids are unaffected.
     */
    public void populate(OrbitSimulation sim, RenderScene scene, List<SharedOrbitLink.RemoteShip> remoteShips,
                         List<OrbitTarget> targets, boolean hideLocalShip) {
        configureEnvironment(scene.environment);
        if (!sim.isVesperDestination()) {
            scene.environment.spaceTintR = sim.skyTintR;
            scene.environment.spaceTintG = sim.skyTintG;
            scene.environment.spaceTintB = sim.skyTintB;
            scene.environment.fogDensity = 0.000022f;
            scene.environment.fogMaxOpacity = 0.2f;
        }
        // Destination planet: unit sphere GLB scaled to the simulation's planet radius and tinted by its palette.
        tmpMat.idt().translate(0f, sim.planetCenterY, 0f)
                .rotate(Vector3.Y, 18f + sim.time * 0.4f)
                .scl(sim.planetRadius);
        scene.draw(planetModel, tmpMat, sim.planetTintR, sim.planetTintG, sim.planetTintB, 1f);
        // Relay station slowly rotating with beacon lights (station presence follows the destination profile).
        if (sim.stationPresent) {
            float stationYaw = OrbitSimulation.stationYawDeg(sim.time);
            tmpMat.idt().translate(OrbitSimulation.STATION_POS)
                    .rotate(Vector3.Y, stationYaw)
                    .scl(3.4f);
            float stR = sim.isVesperDestination() ? 1f : sim.asteroidTintR;
            float stG = sim.isVesperDestination() ? 1f : sim.asteroidTintG;
            float stB = sim.isVesperDestination() ? 1f : sim.asteroidTintB;
            scene.draw(stationModel, tmpMat, stR, stG, stB, 1f);
            // v1.1 exterior station props share the station frame and spin (matches collision props).
            for (OrbitSimulation.StationProp prop : OrbitSimulation.stationProps()) {
                if (prop.model == null || prop.model.isEmpty()) {
                    continue;
                }
                GpuModel model = switch (prop.model) {
                    case "cargo_container" -> stationCargoModel;
                    case "solar_array" -> stationSolarModel;
                    case "comms_tower" -> stationMastModel;
                    default -> null;
                };
                if (model == null) {
                    continue;
                }
                tmpMat.idt().translate(OrbitSimulation.STATION_POS)
                        .rotate(Vector3.Y, stationYaw)
                        .translate(prop.localX, prop.localY, prop.localZ)
                        .rotate(Vector3.Y, prop.yawDeg + sim.time * 8f)
                        .scl(prop.modelScale);
                scene.draw(model, tmpMat, stR, stG, stB, 1f);
            }
        }
        // Asteroid field (distance-culled at 1200 m); the shared mining-belt grid stays aligned across worlds.
        float camX = scene.camera.position.x, camY = scene.camera.position.y, camZ = scene.camera.position.z;
        for (OrbitSimulation.Asteroid a : sim.asteroids) {
            float dx = a.position.x - camX, dy = a.position.y - camY, dz = a.position.z - camZ;
            if (dx * dx + dy * dy + dz * dz > 1200f * 1200f) {
                continue;
            }
            tmpMat.idt().translate(a.position)
                    .rotate(Vector3.Y, a.yawDeg + sim.time * 2.5f)
                    .scl(a.scale * 1.05f);
            scene.draw(asteroidModel, tmpMat, sim.asteroidTintR, sim.asteroidTintG, sim.asteroidTintB, 1f);
        }
        // Player ship assembled from the blueprint grid (hidden in first-person cockpit view).
        if (!hideLocalShip) {
            shipTransform(sim, shipMat);
            drawShip(sim.blueprint, shipMat, scene);
        }
        // Remote players' ships in orbit (assembled from their blueprints at replicated poses).
        if (remoteShips != null) {
            for (int i = 0; i < remoteShips.size(); i++) {
                SharedOrbitLink.RemoteShip rs = remoteShips.get(i);
                if (rs == null || rs.blueprint == null) {
                    continue;
                }
                poseTransform(shipMat, rs.x, rs.y, rs.z, rs.yawDeg, rs.pitchDeg, rs.rollDeg);
                drawShip(rs.blueprint, shipMat, scene);
            }
        }
        // Raider fighters: shared-world targets when linked, otherwise the standalone simulation wing.
        if (targets != null) {
            for (OrbitTarget t : targets) {
                if (t == null || !t.alive) {
                    continue;
                }
                tmpMat.idt().translate(t.x, t.y, t.z).rotate(Vector3.Y, -t.yawDeg).rotate(Vector3.Z, 180f).scl(0.9f);
                scene.draw(raiderModel, tmpMat);
            }
        } else {
            for (OrbitSimulation.Raider rd : sim.raiders) {
                if (rd.state == 2) {
                    continue;
                }
                tmpMat.idt().translate(rd.position).rotate(Vector3.Y, -rd.yawDeg).rotate(Vector3.Z, 180f).scl(0.9f);
                scene.draw(raiderModel, tmpMat);
            }
        }
    }
}
