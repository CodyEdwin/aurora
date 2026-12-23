package com.codyedwin.aurora.assetgen;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Procedural glTF/GLB model generator for Starfall: Helios Reach. Produces outpost modules,
 * starships, weapons, alien landmarks, a skinned animated Sentinel Frame and orbit set pieces.
 * Material names match the generated PBR texture sets so the runtime can bind textures by name.
 */
public final class ModelGen {
    private final Path modelsDir;

    // Material indices shared by all models (order matches addMaterials()).
    int M_HULL, M_DARK, M_PAINT, M_HAZARD, M_DECK, M_INTERIOR, M_SOLAR, M_CONCRETE, M_BASALT, M_REGOLITH,
            M_GRASS, M_COBALT, M_CRYSTAL, M_MONOLITH, M_BARK, M_GLOW, M_THRUSTER, M_RED, M_SCREEN, M_GLASS, M_LAMP, M_FRAME;

    public ModelGen(Path outRoot) {
        this.modelsDir = outRoot.resolve("generated/models");
    }

    private int addMat(GlbWriter glb, String name, float r, float g, float b, float metallic, float roughness, float er, float eg, float eb, float strength) {
        GlbWriter.Material m = new GlbWriter.Material();
        m.name = name;
        m.baseColor = new float[] {r, g, b, 1f};
        m.metallic = metallic;
        m.roughness = roughness;
        m.emissive = new float[] {er, eg, eb};
        m.emissiveStrength = strength;
        return glb.addMaterial(m);
    }

    private GlbWriter newGlb() {
        GlbWriter glb = new GlbWriter();
        M_HULL = addMat(glb, "hull_panel", 0.78f, 0.76f, 0.73f, 0.3f, 0.5f, 0, 0, 0, 1f);
        M_DARK = addMat(glb, "hull_dark", 0.10f, 0.11f, 0.13f, 0.8f, 0.45f, 0, 0, 0, 1f);
        M_PAINT = addMat(glb, "painted_metal", 0.80f, 0.33f, 0.06f, 0.2f, 0.5f, 0, 0, 0, 1f);
        M_HAZARD = addMat(glb, "hazard_stripe", 0.80f, 0.6f, 0.06f, 0.2f, 0.55f, 0, 0, 0, 1f);
        M_DECK = addMat(glb, "deck_plating", 0.34f, 0.35f, 0.38f, 0.85f, 0.45f, 0, 0, 0, 1f);
        M_INTERIOR = addMat(glb, "interior_panel", 0.56f, 0.58f, 0.62f, 0.2f, 0.55f, 0, 0, 0, 1f);
        M_SOLAR = addMat(glb, "solar_cells", 0.03f, 0.06f, 0.15f, 0.3f, 0.2f, 0, 0, 0, 1f);
        M_CONCRETE = addMat(glb, "concrete_pad", 0.42f, 0.41f, 0.39f, 0.0f, 0.85f, 0, 0, 0, 1f);
        M_BASALT = addMat(glb, "rock_basalt", 0.12f, 0.13f, 0.15f, 0.05f, 0.8f, 0, 0, 0, 1f);
        M_REGOLITH = addMat(glb, "regolith", 0.48f, 0.4f, 0.3f, 0.0f, 0.9f, 0, 0, 0, 1f);
        M_GRASS = addMat(glb, "alien_grass", 0.18f, 0.27f, 0.12f, 0.0f, 0.85f, 0, 0, 0, 1f);
        M_COBALT = addMat(glb, "cobalt_ore", 0.10f, 0.2f, 0.25f, 0.1f, 0.6f, 0.03f, 0.4f, 0.55f, 1.6f);
        M_CRYSTAL = addMat(glb, "crystal", 0.25f, 0.7f, 0.9f, 0.1f, 0.15f, 0, 0, 0, 1f);
        M_MONOLITH = addMat(glb, "monolith", 0.03f, 0.035f, 0.045f, 0.2f, 0.25f, 0.05f, 0.7f, 0.9f, 2.0f);
        M_BARK = addMat(glb, "alien_bark", 0.16f, 0.18f, 0.12f, 0.0f, 0.85f, 0, 0, 0, 1f);
        // Emissive-only support materials (no textures needed; flat PBR factors).
        M_GLOW = addMat(glb, "engine_glow", 0.05f, 0.4f, 0.6f, 0.2f, 0.3f, 0.06f, 0.55f, 0.9f, 1.5f);
        M_THRUSTER = addMat(glb, "thruster_orange", 1.0f, 0.42f, 0.1f, 0.1f, 0.4f, 1.0f, 0.36f, 0.06f, 2.0f);
        M_RED = addMat(glb, "warn_red", 0.9f, 0.1f, 0.08f, 0.2f, 0.4f, 1.0f, 0.1f, 0.06f, 2.0f);
        M_SCREEN = addMat(glb, "screen_glow", 0.1f, 0.6f, 0.55f, 0.1f, 0.2f, 0.05f, 0.6f, 0.55f, 1.3f);
        M_GLASS = addMat(glb, "visor_glass", 0.02f, 0.045f, 0.08f, 0.9f, 0.06f, 0, 0, 0, 1f);
        M_LAMP = addMat(glb, "lamp_warm", 1.0f, 0.8f, 0.55f, 0.1f, 0.3f, 1.0f, 0.68f, 0.38f, 1.6f);
        M_FRAME = addMat(glb, "frame_metal", 0.2f, 0.21f, 0.24f, 0.85f, 0.4f, 0, 0, 0, 1f);
        return glb;
    }

    private void save(String name, GlbWriter glb) throws IOException {
        Files.createDirectories(modelsDir);
        byte[] bytes = glb.build();
        Files.write(modelsDir.resolve(name + ".glb"), bytes);
        System.out.println("[assetgen] model " + name + " (" + bytes.length + " bytes)");
    }

    public void generateAll(boolean force) throws IOException {
        Files.createDirectories(modelsDir);
        String[] all = {"habitat_dome", "outpost_hub", "comms_tower", "solar_array", "cargo_container", "terminal",
                "beacon_post", "landing_pad", "freighter_wreck", "monolith", "monolith_arch", "crystal_cluster",
                "alien_tree", "rock_formation", "starship_aurora", "raider_fighter", "vk7_rifle", "sentinel_frame",
                "wisp_drone", "pathfinder", "relay_station", "asteroid",
                "ship_cockpit", "ship_hull", "ship_engine", "ship_thruster", "ship_cannon", "ship_shield",
                "ship_cargo", "ship_miner", "ship_power", "ship_grav", "ship_shield_cargo", "planet_vesper"};
        for (String name : all) {
            Path f = modelsDir.resolve(name + ".glb");
            if (!force && Files.exists(f) && Files.size(f) > 100) {
                continue;
            }
            build(name);
        }
    }

    private void build(String name) throws IOException {
        GlbWriter glb = newGlb();
        Geo g = new Geo();
        switch (name) {
            case "habitat_dome" -> habitatDome(g);
            case "outpost_hub" -> outpostHub(g);
            case "comms_tower" -> commsTower(g);
            case "solar_array" -> solarArray(g);
            case "cargo_container" -> cargoContainer(g);
            case "terminal" -> terminal(g);
            case "beacon_post" -> beaconPost(g);
            case "landing_pad" -> landingPad(g);
            case "freighter_wreck" -> freighterWreck(g);
            case "monolith" -> monolith(g);
            case "monolith_arch" -> monolithArch(g);
            case "crystal_cluster" -> crystalCluster(g);
            case "alien_tree" -> alienTree(g);
            case "rock_formation" -> rockFormation(g);
            case "starship_aurora" -> starship(g);
            case "raider_fighter" -> raiderFighter(g);
            case "vk7_rifle" -> vk7Rifle(g);
            case "sentinel_frame" -> {
                sentinel(glb);
                save(name, glb);
                return;
            }
            case "wisp_drone" -> wispDrone(g);
            case "pathfinder" -> pathfinder(g);
            case "relay_station" -> relayStation(g);
            case "asteroid" -> {
                g.rockAt(0, 0, 0, 6f, 0.85f, 77, M_BASALT, 18, 12);
                g.rockAt(3.5f, 1.5f, 1.2f, 2.2f, 0.9f, 91, M_BASALT, 12, 8);
            }
            // ---- modular shipyard parts (each fits a 2 m grid cell centred on the origin; forward = -Z) ----
            case "ship_cockpit" -> shipCockpit(g);
            case "ship_hull" -> shipHull(g);
            case "ship_engine" -> shipEngine(g);
            case "ship_thruster" -> shipThruster(g);
            case "ship_cannon" -> shipCannon(g);
            case "ship_shield" -> shipShield(g);
            case "ship_cargo" -> shipCargo(g);
            case "ship_miner" -> shipMiner(g);
            case "ship_power" -> shipPower(g);
            case "ship_grav" -> shipGrav(g);
            case "ship_shield_cargo" -> shipShieldCargo(g);
            case "planet_vesper" -> planetVesper(glb, g);
            default -> throw new IllegalArgumentException(name);
        }
        int mesh = glb.addMesh(name, g.build());
        GlbWriter.Node node = new GlbWriter.Node();
        node.name = name;
        node.mesh = mesh;
        glb.addNode(node);
        save(name, glb);
    }


    // ------------------------------------------------------------------ modular shipyard parts

    private void shipCockpit(Geo g) {
        // Glass canopy pod with a dark frame ring and side console lights.
        g.boxAt(0, 0, 0.15f, 1.9f, 1.7f, 1.5f, M_HULL);
        g.boxAt(0, 0.92f, 0.2f, 1.5f, 0.16f, 1.2f, M_DARK);
        g.sphereAt(0, 0.28f, -0.55f, 0.86f, 16, 10, M_GLASS, 0.95f, 0.62f, 1.7f);
        g.boxAt(0, 0.28f, -0.62f, 1.8f, 0.12f, 1.5f, M_DARK);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 0.98f, 0.1f, 0.1f, 0.08f, 0.5f, 1.2f, M_PAINT);
            g.boxAt(sx * 0.55f, 0.86f, 0.1f, 0.35f, 0.08f, 0.4f, M_SCREEN);
        }
    }

    private void shipHull(Geo g) {
        // Reinforced structural plate with deck top, ribs and hazard edging.
        g.boxAt(0, 0, 0, 2.0f, 1.8f, 2.0f, M_HULL);
        g.boxAt(0, 0.94f, 0, 1.7f, 0.08f, 1.7f, M_DECK);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 1.01f, 0.1f, 0, 0.08f, 1.1f, 1.7f, M_DARK);
            g.boxAt(sx * 0.55f, -0.36f, 1.01f, 0.2f, 0.7f, 0.06f, M_HAZARD);
        }
        g.boxAt(0, 0.99f, 0.65f, 1.2f, 0.06f, 0.25f, M_PAINT);
    }

    private void shipEngine(Geo g) {
        // Main ion engine: blocky housing with two large glowing exhaust bells toward +Z.
        g.boxAt(0, 0, 0, 1.9f, 1.7f, 1.8f, M_HULL);
        g.boxAt(0, 0.94f, 0.05f, 1.3f, 0.12f, 1.2f, M_DARK);
        g.boxAt(0, -0.86f, 0.05f, 1.5f, 0.1f, 1.3f, M_DARK);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.push();
            g.translate(sx * 0.5f, 0, 1.4f);
            g.rotateX(90);
            g.cylY(0.5f, 0.42f, 1.2f, 14, M_HULL, false, true);
            g.cylYAt(0, 0.95f, 0, 0.46f, 0.46f, 0.22f, 14, M_DARK, false, false);
            g.cylYAt(0, 1.22f, 0, 0.4f, 0.36f, 0.14f, 14, M_GLOW, true, true);
            g.pop();
        }
        g.boxAt(0, 1.0f, -0.35f, 0.16f, 0.08f, 0.9f, M_PAINT);
    }

    private void shipThruster(Geo g) {
        // Small manoeuvring thruster pod with orange RCS nozzles.
        g.boxAt(0, 0, 0, 1.8f, 1.3f, 1.6f, M_DARK);
        g.boxAt(0, 0.7f, 0, 1.4f, 0.1f, 1.2f, M_HULL);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.cylYAt(sx * 0.72f, 0.72f, 0.2f, 0.16f, 0.1f, 0.4f, 10, M_THRUSTER, true, true);
            g.push();
            g.translate(sx * 0.2f, 0.75f, 0.2f);
            g.cylYAt(0, 0.1f, 0, 0.14f, 0.1f, 0.3f, 10, M_THRUSTER, true, true);
            g.pop();
        }
        g.boxAt(0, 0, -0.82f, 1.0f, 0.5f, 0.08f, M_PAINT);
    }

    private void shipCannon(Geo g) {
        // Pulse cannon turret: base ring, twin barrels pointing forward (-Z), cyan capacitors.
        g.push();
        g.translate(0, -0.2f, 0);
        g.cylY(0.8f, 0.7f, 0.7f, 14, M_FRAME, true, false);
        g.cylYAt(0, 0.7f, 0, 0.55f, 0.45f, 0.45f, 12, M_DARK, true, true);
        g.pop();
        g.boxAt(0, 0.35f, 0.3f, 1.1f, 0.8f, 1.1f, M_HULL);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.push();
            g.translate(sx * 0.3f, 0.38f, -0.3f);
            g.rotateX(-90);
            g.cylY(0.17f, 0.15f, 1.9f, 10, M_DARK, true, true);
            g.cylYAt(0, 1.85f, 0, 0.19f, 0.19f, 0.14f, 10, M_GLOW, true, true);
            g.pop();
        }
        g.boxAt(0, 0.78f, 0.55f, 0.5f, 0.12f, 0.5f, M_GLOW);
    }

    private void shipShield(Geo g) {
        // Deflector emitter: frame cube with a glowing core and emitter rings.
        g.boxAt(0, 0, 0, 1.7f, 1.5f, 1.7f, M_FRAME);
        g.cylYAt(0, 0.2f, 0, 0.52f, 0.52f, 1.5f, 16, M_GLOW, true, true);
        g.torusYAt(0, 0.78f, 0, 0.78f, 0.12f, 18, 8, M_HULL);
        g.torusYAt(0, -0.38f, 0, 0.88f, 0.09f, 18, 8, M_SCREEN);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 0.9f, 0.3f, 0, 0.08f, 0.5f, 0.9f, M_PAINT);
        }
    }

    private void shipCargo(Geo g) {
        // Cargo bay container with hazard bands and a cargo latch door on top.
        g.boxAt(0, 0, 0, 2.0f, 1.8f, 2.2f, M_DECK);
        g.boxAt(0, 0.95f, 0, 1.6f, 0.1f, 1.8f, M_DARK);
        for (int sz = -1; sz <= 1; sz += 2) {
            g.boxAt(0, 0.05f, sz * 1.12f, 1.7f, 0.28f, 0.06f, M_HAZARD);
            g.boxAt(0, -0.65f, sz * 1.1f, 1.2f, 0.12f, 0.08f, M_PAINT);
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 1.02f, 0.1f, 0, 0.06f, 0.9f, 1.4f, M_FRAME);
        }
    }

    private void shipShieldCargo(Geo g) {
        // Shielded cargo hold: baffled container with emitter cage rails and cyan dampener strips.
        g.boxAt(0, 0, 0, 2.0f, 1.8f, 2.2f, M_DECK);
        g.boxAt(0, 0.95f, 0, 1.7f, 0.12f, 1.9f, M_DARK);
        for (int sz = -1; sz <= 1; sz += 2) {
            g.boxAt(0, 0.05f, sz * 1.12f, 1.8f, 0.22f, 0.06f, M_GLOW);
            g.boxAt(0, -0.65f, sz * 1.1f, 1.2f, 0.12f, 0.08f, M_PAINT);
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            // Emitter cage frame + dampener coils on both flanks.
            g.boxAt(sx * 1.04f, 0.1f, 0, 0.08f, 1.3f, 1.6f, M_FRAME);
            g.boxAt(sx * 1.1f, 0.55f, 0, 0.06f, 0.12f, 1.2f, M_GLOW);
            g.boxAt(sx * 1.1f, -0.35f, 0, 0.06f, 0.12f, 1.2f, M_GLOW);
        }
        g.cylYAt(0, 0.98f, 0.2f, 0.28f, 0.2f, 0.14f, 10, M_SCREEN, true, true);
        g.cylYAt(0, 0.98f, -0.55f, 0.22f, 0.16f, 0.12f, 10, M_GLOW, true, true);
    }

    private void shipMiner(Geo g) {
        // Mining laser rig: struts, drill barrel forward, glowing emitter lens, ore hopper.
        g.boxAt(0, 0, 0.25f, 1.8f, 1.5f, 1.5f, M_HULL);
        g.boxAt(0, 0.8f, 0.35f, 1.2f, 0.12f, 1.0f, M_DARK);
        g.push();
        g.translate(0, 0, -0.35f);
        g.rotateX(-90);
        g.cylY(0.42f, 0.3f, 1.7f, 12, M_FRAME, false, true);
        g.cylYAt(0, 1.5f, 0, 0.34f, 0.2f, 0.35f, 12, M_DARK, true, true);
        g.cylYAt(0, 1.84f, 0, 0.26f, 0.26f, 0.1f, 12, M_GLOW, true, true);
        g.pop();
        g.sphereAt(0, 0.5f, 0.7f, 0.35f, 12, 8, M_COBALT, 1f, 0.8f, 1f);
        g.boxAt(0, -0.78f, 0.3f, 1.2f, 0.1f, 1.0f, M_PAINT);
    }

    private void shipPower(Geo g) {
        // Fusion reactor: ribbed housing with a bright glowing core and heat sink fins.
        g.boxAt(0, 0, 0, 1.8f, 1.7f, 1.8f, M_DARK);
        for (int i = -1; i <= 1; i++) {
            g.boxAt(0, 0, i * 0.62f, 1.86f, 1.76f, 0.14f, M_FRAME);
        }
        g.cylYAt(0, 0.15f, 0, 0.5f, 0.5f, 1.6f, 16, M_GLOW, true, true);
        g.cylYAt(0, 0.92f, 0, 0.62f, 0.58f, 0.16f, 16, M_HULL, true, true);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 0.95f, 0.1f, 0, 0.12f, 1.0f, 1.2f, M_PAINT);
        }
    }

    private void shipGrav(Geo g) {
        // Fold-space grav drive: dark coil housing with glowing violet rings and a core lens.
        g.boxAt(0, 0, 0, 1.9f, 1.7f, 1.9f, M_DARK);
        g.boxAt(0, 0.9f, 0, 1.5f, 0.12f, 1.5f, M_HULL);
        g.torusYAt(0, 0.38f, 0, 0.74f, 0.15f, 18, 7, M_GLOW);
        g.torusYAt(0, -0.32f, 0, 0.82f, 0.13f, 18, 7, M_PAINT);
        g.cylYAt(0, 0.0f, 0, 0.36f, 0.36f, 1.8f, 14, M_FRAME, true, true);
        g.sphereAt(0, 0.0f, 0, 0.3f, 14, 9, M_GLOW, 0.62f, 0.38f, 1.0f);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 0.98f, 0.08f, 0, 0.1f, 1.0f, 1.2f, M_FRAME);
            g.boxAt(sx * 0.55f, 0.94f, 0, 0.32f, 0.06f, 0.44f, M_SCREEN);
        }
    }

    private void planetVesper(GlbWriter glb, Geo g) {
        // Banded ocean/desert world: unit sphere (scale to radius 2400 in-engine) with raised cloud bands.
        int ocean = addMat(glb, "vesper_ocean", 0.07f, 0.24f, 0.34f, 0.05f, 0.62f, 0.006f, 0.02f, 0.03f, 1f);
        int land = addMat(glb, "vesper_land", 0.42f, 0.3f, 0.18f, 0.0f, 0.85f, 0, 0, 0, 1f);
        int cloud = addMat(glb, "vesper_clouds", 0.78f, 0.8f, 0.82f, 0.0f, 0.9f, 0.02f, 0.02f, 0.025f, 1f);
        g.ellipsoid(1f, 1f, 1f, 1f, 64, 40, ocean);
        // Bands of land/clouds as slightly raised latitude rings.
        float[] lat = {0.55f, 0.22f, -0.1f, -0.42f, -0.68f};
        for (int i = 0; i < lat.length; i++) {
            float h = lat[i];
            float ringR = (float) Math.sqrt(Math.max(0.01, 1f - h * h));
            g.torusYAt(0, h, 0, ringR + 0.015f, i % 2 == 0 ? 0.055f : 0.085f, 48, 8, i % 2 == 0 ? cloud : land);
        }
        // Polar caps.
        g.sphereAt(0, 0.985f, 0, 0.16f, 16, 8, cloud, 1f, 0.35f, 1f);
        g.sphereAt(0, -0.985f, 0, 0.16f, 16, 8, cloud, 1f, 0.35f, 1f);
    }

    // ------------------------------------------------------------------ outpost & props

    private void habitatDome(Geo g) {
        g.cylYAt(0, 0f, 0, 5.25f, 5.25f, 0.6f, 28, M_DARK, true, true);
        g.domeAt(0, 0.6f, 0, 5.0f, 28, 12, M_HULL);
        // Accent rings and seams on the dome.
        g.cylYAt(0, 1.5f, 0, 4.78f, 4.68f, 0.35f, 28, M_PAINT, false, false);
        g.cylYAt(0, 3.3f, 0, 4.15f, 4.05f, 0.28f, 28, M_DARK, false, false);
        g.domeAt(0, 0.62f, 0, 5.08f, 28, 12, M_DARK); // inner shell hidden? (kept as thin rim fallback)
        // Remove inner dome visual dominance with a slightly larger outer shell:
        // (the dome above is replaced by an airlock and roof details)
        g.boxAt(0, 1.55f, 5.0f, 2.4f, 2.5f, 0.5f, M_DARK);
        g.boxAt(0, 1.35f, 5.3f, 1.6f, 1.8f, 0.25f, M_INTERIOR);
        g.boxAt(0, 2.95f, 5.0f, 3.0f, 0.3f, 0.8f, M_PAINT);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6.0;
            float x = (float) (Math.sin(a) * 5.05), z = (float) (Math.cos(a) * 5.05);
            g.boxRot(x, 1.0f, z, 0.22f, 1.0f, 0.22f, (float) Math.toDegrees(a), 0, 0, M_DARK);
        }
        g.strut(0, 5.55f, 0, 0, 7.4f, 0, 0.07f, 0.04f, 8, M_FRAME);
        g.sphereAt(0, 7.45f, 0, 0.14f, 8, 6, M_RED, 1, 1, 1);
        // Roof vents and AC units.
        g.cylYAt(1.6f, 4.2f, -1.2f, 0.5f, 0.5f, 0.8f, 12, M_DARK, true, true);
        g.cylYAt(-1.4f, 4.45f, -1.5f, 0.4f, 0.4f, 0.7f, 12, M_FRAME, true, true);
        g.boxAt(-1.2f, 3.4f, 3.3f, 1.3f, 0.12f, 0.9f, M_SOLAR);
        g.boxAt(1.5f, 3.9f, 3.0f, 1.2f, 0.12f, 0.9f, M_SOLAR);
    }

    private void outpostHub(Geo g) {
        g.cylYAt(0, 0f, 0, 4.3f, 4.3f, 0.45f, 24, M_DECK, true, true);
        g.cylYAt(0, 0.45f, 0, 3.7f, 3.7f, 4.0f, 24, M_HULL, false, false);
        g.cylYAt(0, 1.6f, 0, 3.76f, 3.76f, 0.5f, 24, M_HAZARD, false, false);
        g.cylYAt(0, 4.45f, 0, 4.0f, 3.2f, 0.65f, 24, M_DARK, true, true);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0;
            float x = (float) (Math.sin(a) * 3.72), z = (float) (Math.cos(a) * 3.72);
            g.boxRot(x, 2.45f, z, 0.3f, 4.0f, 0.3f, (float) Math.toDegrees(a), 0, 0, M_DARK);
        }
        // Docking port (front) and observation window band.
        g.boxAt(0, 1.55f, 3.85f, 2.5f, 2.3f, 1.1f, M_DARK);
        g.boxAt(0, 1.45f, 4.42f, 1.7f, 1.8f, 0.16f, M_INTERIOR);
        g.boxAt(0, 2.75f, 3.8f, 2.9f, 0.28f, 1.2f, M_PAINT);
        for (int i = 0; i < 6; i++) {
            double a = (i + 0.5) * Math.PI / 3.0;
            float x = (float) (Math.sin(a) * 3.76), z = (float) (Math.cos(a) * 3.76);
            g.boxRot(x, 3.1f, z, 0.06f, 0.42f, 1.0f, (float) Math.toDegrees(a), 0, 0, M_GLASS);
        }
        g.strut(0, 5.1f, 0, 0, 9.2f, 0, 0.09f, 0.05f, 8, M_FRAME);
        g.boxAt(0, 6.6f, 0, 1.2f, 0.08f, 0.08f, M_FRAME);
        g.sphereAt(0, 9.25f, 0, 0.16f, 8, 6, M_RED, 1, 1, 1);
        g.cylYAt(1.8f, 5.1f, -0.6f, 0.55f, 0.55f, 0.9f, 12, M_DARK, true, true);
        g.cylYAt(-1.6f, 5.1f, -0.9f, 0.5f, 0.5f, 0.7f, 12, M_FRAME, true, true);
        g.boxAt(0.3f, 5.2f, 1.6f, 1.9f, 0.25f, 1.3f, M_SCREEN);
    }

    private void commsTower(Geo g) {
        g.boxAt(0, 0.5f, 0, 5.2f, 1.0f, 5.2f, M_CONCRETE);
        float[][] corners = {{1.8f, 1.8f}, {1.8f, -1.8f}, {-1.8f, 1.8f}, {-1.8f, -1.8f}};
        for (float[] c : corners) {
            g.strut(c[0], 1.0f, c[1], c[0] * 0.28f, 20.0f, c[1] * 0.28f, 0.16f, 0.09f, 8, M_DARK);
        }
        for (int lvl = 0; lvl < 5; lvl++) {
            float y0 = 1.0f + lvl * 3.8f;
            float y1 = y0 + 3.8f;
            float s0 = 1.8f - lvl * 0.304f;
            float s1 = 1.8f - (lvl + 1) * 0.304f;
            // Horizontal ring + X bracing on all four sides.
            g.strut(s0, y0, s0, s0, y0, -s0, 0.07f, 0.07f, 6, M_FRAME);
            g.strut(-s0, y0, s0, -s0, y0, -s0, 0.07f, 0.07f, 6, M_FRAME);
            g.strut(s0, y0, s0, -s0, y0, s0, 0.07f, 0.07f, 6, M_FRAME);
            g.strut(s0, y0, -s0, -s0, y0, -s0, 0.07f, 0.07f, 6, M_FRAME);
            g.strut(s0, y0, s0, s1, y1, -s1, 0.055f, 0.055f, 6, M_PAINT);
            g.strut(-s0, y0, -s0, -s1, y1, s1, 0.055f, 0.055f, 6, M_PAINT);
            g.strut(s0, y0, -s0, -s1, y1, -s1, 0.055f, 0.055f, 6, M_PAINT);
            g.strut(-s0, y0, s0, s1, y1, s1, 0.055f, 0.055f, 6, M_PAINT);
        }
        g.boxAt(0, 17.2f, 0, 2.8f, 0.22f, 2.8f, M_DECK);
        g.boxAt(0, 17.55f, 0, 2.4f, 0.5f, 2.4f, M_DARK);
        g.strut(0, 17.3f, 0, 0, 25.5f, 0, 0.1f, 0.04f, 8, M_FRAME);
        // Parabolic dish angled toward the sky.
        g.push();
        g.translate(1.3f, 22.0f, 0.2f);
        g.rotateZ(-55);
        g.cylY(0.25f, 2.0f, 0.9f, 18, M_HULL, true, false);
        g.cylYAt(0, 0.3f, 0, 0.12f, 0.12f, 1.6f, 8, M_FRAME, true, true);
        g.pop();
        g.boxAt(-1.4f, 20.5f, 0.4f, 0.7f, 0.9f, 0.7f, M_DARK);
        g.sphereAt(0, 25.6f, 0, 0.18f, 8, 6, M_RED, 1, 1, 1);
        g.sphereAt(1.25f, 17.55f, 1.25f, 0.12f, 8, 6, M_LAMP, 1, 1, 1);
        g.sphereAt(-1.25f, 17.55f, -1.25f, 0.12f, 8, 6, M_LAMP, 1, 1, 1);
        for (int i = 0; i < 4; i++) {
            float sx = (i & 1) == 0 ? 2.3f : -2.3f;
            float sz = (i & 2) == 0 ? 2.3f : -2.3f;
            g.boxAt(sx, 1.3f, sz, 0.5f, 0.6f, 0.5f, M_HAZARD);
        }
    }

    private void solarArray(Geo g) {
        g.boxAt(0, 0.2f, 0, 3.6f, 0.4f, 2.4f, M_CONCRETE);
        g.boxAt(0, 0.75f, 0, 1.0f, 0.8f, 0.9f, M_DARK);
        g.boxAt(0.51f, 0.78f, 0, 0.06f, 0.4f, 0.5f, M_SCREEN);
        g.cylYAt(0, 0.4f, 0, 0.32f, 0.32f, 1.2f, 12, M_PAINT, true, true);
        g.strut(-1.4f, 1.25f, 0f, -1.4f, 2.35f, 0f, 0.12f, 0.1f, 8, M_FRAME);
        g.strut(1.4f, 1.25f, 0f, 1.4f, 2.35f, 0f, 0.12f, 0.1f, 8, M_FRAME);
        g.push();
        g.translate(0, 2.55f, 0);
        g.rotateX(-32);
        g.box(4.7f, 0.16f, 3.3f, M_DARK);
        g.boxAt(0, 0.1f, 0, 4.3f, 0.06f, 2.9f, M_SOLAR);
        g.boxAt(0, 0.13f, 1.62f, 4.7f, 0.09f, 0.1f, M_FRAME);
        g.boxAt(0, 0.13f, -1.62f, 4.7f, 0.09f, 0.1f, M_FRAME);
        g.boxAt(0, 0.13f, 0, 0.08f, 0.1f, 3.3f, M_FRAME);
        g.boxAt(2.32f, 0.13f, 0, 0.08f, 0.1f, 3.3f, M_FRAME);
        g.boxAt(-2.32f, 0.13f, 0, 0.08f, 0.1f, 3.3f, M_FRAME);
        g.pop();
    }

    private void cargoContainer(Geo g) {
        g.boxAt(0, 1.35f, 0, 6.0f, 2.7f, 2.5f, M_PAINT);
        for (int i = 0; i < 12; i++) {
            float x = -2.75f + i * 0.5f;
            g.boxAt(x, 1.35f, 1.28f, 0.14f, 2.5f, 0.12f, M_DARK);
            g.boxAt(x, 1.35f, -1.28f, 0.14f, 2.5f, 0.12f, M_DARK);
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                g.boxAt(sx * 2.95f, 1.4f, sz * 1.2f, 0.16f, 2.8f, 0.16f, M_FRAME);
            }
        }
        g.boxAt(0, 0.55f, 1.3f, 5.6f, 0.35f, 0.05f, M_HAZARD);
        g.boxAt(0, 0.55f, -1.3f, 5.6f, 0.35f, 0.05f, M_HAZARD);
        g.boxAt(3.02f, 1.35f, 0, 0.06f, 2.4f, 2.3f, M_DARK);
        g.boxAt(3.05f, 1.35f, 0, 0.05f, 2.3f, 0.06f, M_FRAME);
        g.boxAt(0, 2.74f, 0, 5.6f, 0.1f, 2.3f, M_DARK);
        g.boxAt(-1.6f, 1.6f, 1.28f, 1.2f, 0.8f, 0.03f, M_INTERIOR);
    }

    private void terminal(Geo g) {
        g.boxAt(0, 0.05f, 0, 1.3f, 0.1f, 0.9f, M_DECK);
        g.cylYAt(0, 0.1f, 0, 0.16f, 0.12f, 0.85f, 10, M_FRAME, false, false);
        g.push();
        g.translate(0, 1.05f, 0);
        g.rotateX(-28);
        g.box(1.4f, 0.14f, 0.8f, M_DARK);
        g.boxAt(0, 0.085f, 0.02f, 1.15f, 0.03f, 0.62f, M_SCREEN);
        for (int i = 0; i < 3; i++) {
            g.boxAt(-0.35f + i * 0.35f, 0.09f, -0.3f, 0.22f, 0.04f, 0.1f, M_PAINT);
        }
        g.pop();
        g.boxAt(0.55f, 1.2f, -0.25f, 0.12f, 0.7f, 0.14f, M_DARK);
        g.sphereAt(0.55f, 1.6f, -0.25f, 0.06f, 6, 5, M_GLOW, 1, 1, 1);
    }

    private void beaconPost(Geo g) {
        g.cylYAt(0, 0f, 0, 0.3f, 0.24f, 0.16f, 12, M_DECK, true, true);
        g.cylYAt(0, 0.16f, 0, 0.08f, 0.055f, 2.3f, 10, M_DARK, false, false);
        g.cylYAt(0, 2.46f, 0, 0.28f, 0.28f, 0.12f, 12, M_PAINT, true, true);
        g.cylYAt(0, 2.58f, 0, 0.2f, 0.2f, 0.36f, 12, M_LAMP, false, false);
        g.cylYAt(0, 2.94f, 0, 0.3f, 0.12f, 0.16f, 12, M_DARK, true, true);
        g.boxAt(0, 1.2f, 0.09f, 0.22f, 0.3f, 0.06f, M_HAZARD);
    }

    private void landingPad(Geo g) {
        // Octagonal concrete pad, 18 m across, top surface at y=0.5.
        g.push();
        g.translate(0, 0, 0);
        g.rotateY(22.5f);
        g.cylY(9.6f, 9.6f, 0.5f, 8, M_CONCRETE, true, false);
        g.pop();
        g.torusYAt(0, 0.52f, 0, 8.4f, 0.2f, 40, 6, M_HAZARD);
        g.torusYAt(0, 0.52f, 0, 5.6f, 0.14f, 36, 6, M_PAINT);
        g.boxAt(0, 0.53f, 2.2f, 3.2f, 0.04f, 0.7f, M_PAINT);
        g.boxAt(0, 0.53f, -2.2f, 3.2f, 0.04f, 0.7f, M_PAINT);
        g.boxAt(0, 0.53f, 0, 0.7f, 0.04f, 3.4f, M_PAINT);
        for (int i = 0; i < 4; i++) {
            float a = (float) (Math.PI / 4 + i * Math.PI / 2);
            float x = (float) (Math.sin(a) * 9.0), z = (float) (Math.cos(a) * 9.0);
            g.push();
            g.translate(x, 0, z);
            g.rotateY((float) Math.toDegrees(a));
            g.boxAt(0, 0.35f, 0, 0.5f, 0.7f, 0.5f, M_DARK);
            g.cylYAt(0, 0.7f, 0, 0.07f, 0.06f, 1.6f, 8, M_FRAME, false, false);
            g.cylYAt(0, 2.3f, 0, 0.2f, 0.2f, 0.3f, 10, M_LAMP, true, true);
            g.boxAt(0, 2.72f, 0, 0.44f, 0.08f, 0.44f, M_DARK);
            g.pop();
        }
        // Fuel tanks and service crates on the edge.
        g.cylYAt(7.2f, 0.5f, -5.2f, 0.9f, 0.9f, 2.6f, 14, M_PAINT, true, true);
        g.cylYAt(5.9f, 0.5f, -6.4f, 0.7f, 0.7f, 2.2f, 14, M_HULL, true, true);
        g.boxAt(-7.3f, 1.15f, 4.6f, 1.6f, 1.3f, 1.2f, M_DARK);
    }

    private void freighterWreck(Geo g) {
        // Main hull section: a fat cylinder lying along Z, tilted into the ground.
        g.push();
        g.translate(0, 4.4f, 0);
        g.rotateZ(16);
        g.rotateY(9);
        g.push();
        g.rotateX(90);
        g.translate(0, -26f, 0);
        g.cylY(6.6f, 6.2f, 34f, 22, M_DARK, true, true);
        g.pop();
        // Hull panel bands and rings along the fuselage.
        for (int i = 0; i < 7; i++) {
            float z = -24f + i * 7.6f;
            g.push();
            g.translate(0, 0, z);
            g.torusYAt(0, 0, 0, 6.45f, 0.28f, 26, 6, i == 2 ? M_PAINT : M_FRAME);
            g.pop();
        }
        // Large armor panels scattered along the side.
        for (int i = 0; i < 9; i++) {
            float z = -22f + i * 5.2f;
            float a = (float) (-50 + (i % 3) * 42);
            g.push();
            g.translate(0, 0, z);
            g.rotateZ(a);
            g.boxAt(0, 5.9f, 0, 3.6f, 0.22f, 3.4f, (i % 2 == 0) ? M_HULL : M_DARK);
            g.pop();
        }
        // Bridge / bow block (detached-forward piece).
        g.push();
        g.translate(-1.5f, 2.4f, -20.5f);
        g.rotateY(14);
        g.rotateX(9);
        g.box(8.4f, 5.0f, 9.0f, M_HULL);
        g.boxAt(0, 2.7f, -1.2f, 5.4f, 1.6f, 4.4f, M_DARK);
        g.boxAt(0, 2.9f, -3.42f, 4.4f, 1.0f, 0.1f, M_GLASS);
        g.boxAt(0, 0.4f, 4.55f, 6.8f, 0.9f, 0.2f, M_HAZARD);
        g.cylYAt(2.6f, 3.4f, -3.6f, 0.08f, 0.05f, 2.8f, 8, M_FRAME, false, false);
        g.pop();
        g.pop();
        // Torn engine nacelle on the ground.
        g.push();
        g.translate(9.5f, 1.9f, 7.5f);
        g.rotateY(-28);
        g.rotateZ(64);
        g.cylY(2.1f, 1.7f, 7.5f, 18, M_DARK, true, true);
        g.cylYAt(0, 6.9f, 0, 1.4f, 1.2f, 1.2f, 18, M_FRAME, true, true);
        g.cylYAt(0, 8.05f, 0, 1.0f, 0.9f, 0.2f, 18, M_THRUSTER, true, true);
        g.pop();
        // Scattered debris plates.
        g.rockAt(-8.5f, 0.5f, 5.5f, 2.2f, 0.55f, 31, M_DARK, 10, 7);
        g.rockAt(7.8f, 0.35f, -7.5f, 1.6f, 0.5f, 47, M_BASALT, 10, 7);
        g.boxRot(5.5f, 0.35f, 11.5f, 3.6f, 0.18f, 2.2f, 24, 8, 6, M_HULL);
        g.boxRot(-6.4f, 0.3f, -10.5f, 4.4f, 0.2f, 2.6f, -18, 5, -9, M_HULL);
        g.boxRot(12.5f, 0.3f, 1.2f, 2.8f, 0.16f, 1.6f, 65, 12, 4, M_DARK);
        // Cargo containers spilled out of the hold.
        g.boxRot(-4.8f, 1.15f, 12.8f, 5.4f, 2.3f, 2.3f, 36, 0, 4, M_PAINT);
        g.boxRot(3.2f, 1.05f, 14.2f, 4.8f, 2.1f, 2.2f, -22, 0, -3, M_HULL);
    }

    private void monolith(Geo g) {
        g.boxAt(0, 0.25f, 0, 3.6f, 0.5f, 1.8f, M_BASALT);
        g.boxAt(0, 0.6f, 0, 3.0f, 0.3f, 1.3f, M_MONOLITH);
        g.boxAt(0, 5.2f, 0, 2.6f, 9.0f, 0.85f, M_MONOLITH);
        g.boxRot(0, 9.95f, 0, 2.0f, 0.6f, 0.8f, 0, 0, 0, M_MONOLITH);
        // Glowing conduits.
        g.boxAt(-0.75f, 5.0f, 0.44f, 0.07f, 6.2f, 0.03f, M_GLOW);
        g.boxAt(0.75f, 5.0f, 0.44f, 0.07f, 6.2f, 0.03f, M_GLOW);
        g.boxAt(0f, 1.9f, 0.44f, 0.9f, 0.06f, 0.03f, M_GLOW);
        g.boxAt(-0.75f, 5.0f, -0.44f, 0.07f, 6.2f, 0.03f, M_GLOW);
        g.boxAt(0.75f, 5.0f, -0.44f, 0.07f, 6.2f, 0.03f, M_GLOW);
    }

    private void monolithArch(Geo g) {
        g.boxAt(-2.3f, 3.6f, 0, 1.2f, 7.2f, 1.0f, M_MONOLITH);
        g.boxAt(2.3f, 3.6f, 0, 1.2f, 7.2f, 1.0f, M_MONOLITH);
        g.boxAt(0, 7.75f, 0, 6.4f, 1.1f, 1.15f, M_MONOLITH);
        g.boxAt(0, 0.2f, 0, 7.4f, 0.4f, 2.2f, M_BASALT);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 2.3f, 3.6f, 0.51f, 0.08f, 5.6f, 0.03f, M_GLOW);
            g.boxAt(sx * 2.3f, 3.6f, -0.51f, 0.08f, 5.6f, 0.03f, M_GLOW);
        }
        g.boxAt(0, 7.75f, 0.585f, 4.2f, 0.1f, 0.03f, M_GLOW);
        g.boxAt(0, 7.75f, -0.585f, 4.2f, 0.1f, 0.03f, M_GLOW);
    }

    private void crystalCluster(Geo g) {
        g.rockAt(0, 0.2f, 0, 1.5f, 0.55f, 13, M_BASALT, 14, 9);
        float[][] shards = {
                {0f, 0.3f, 0f, 0.42f, 3.4f, 0f, 0f, 0f},
                {0.5f, 0.25f, 0.2f, 0.3f, 2.4f, 18f, 0f, 22f},
                {-0.55f, 0.25f, 0.1f, 0.32f, 2.6f, -16f, 0f, -26f},
                {0.1f, 0.25f, -0.55f, 0.28f, 2.1f, 22f, 20f, 6f},
                {-0.2f, 0.25f, 0.6f, 0.26f, 2.0f, -12f, 24f, 14f},
                {0.85f, 0.2f, -0.35f, 0.2f, 1.4f, 32f, 8f, 38f},
                {-0.9f, 0.2f, -0.3f, 0.22f, 1.6f, -34f, 6f, -36f},
                {0.25f, 0.2f, 0.95f, 0.18f, 1.2f, -8f, 34f, 12f},
        };
        for (float[] s : shards) {
            g.push();
            g.translate(s[0], s[1], s[2]);
            g.rotateY(s[5]);
            g.rotateX(s[6]);
            g.rotateZ(s[7]);
            g.cylY(s[3], s[3] * 0.18f, s[4], 6, M_CRYSTAL, true, false);
            g.pop();
        }
        // Small glowing ore chunks at the base.
        g.rockAt(1.1f, 0.12f, 0.7f, 0.35f, 0.7f, 5, M_COBALT, 8, 6);
        g.rockAt(-1.0f, 0.1f, 0.9f, 0.28f, 0.7f, 9, M_COBALT, 8, 6);
    }

    private void alienTree(Geo g) {
        g.push();
        g.rotateZ(4);
        g.cylY(0.5f, 0.2f, 5.6f, 9, M_BARK, false, false);
        g.pop();
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 0.4;
            float x = (float) (Math.sin(a) * 0.9), z = (float) (Math.cos(a) * 0.9);
            g.strut((float) (x * 0.4f), 0.8f, (float) (z * 0.4f), x, 0.05f, z, 0.18f, 0.1f, 7, M_BARK);
        }
        g.strut(0.1f, 4.4f, 0f, 1.5f, 6.0f, 0.6f, 0.16f, 0.09f, 7, M_BARK);
        g.strut(0.05f, 4.8f, 0f, -1.3f, 6.3f, -0.7f, 0.16f, 0.09f, 7, M_BARK);
        g.strut(0f, 5.2f, 0f, 0.2f, 7.0f, -0.4f, 0.15f, 0.08f, 7, M_BARK);
        // Flattened alien canopy blobs.
        float[][] blobs = {{0.2f, 7.3f, -0.2f, 2.3f, 0.62f}, {1.8f, 6.4f, 0.7f, 1.8f, 0.6f}, {-1.6f, 6.6f, -0.8f, 1.9f, 0.58f},
                {0.6f, 6.2f, 1.6f, 1.5f, 0.6f}, {-0.5f, 6.9f, 1.2f, 1.4f, 0.62f}};
        for (float[] b : blobs) {
            g.sphereAt(b[0], b[1], b[2], b[3], 12, 8, M_GRASS, 1f, b[4], 1f);
        }
    }

    private void rockFormation(Geo g) {
        g.rockAt(0, 0.6f, 0, 2.4f, 0.82f, 3, M_BASALT, 16, 11);
        g.rockAt(2.6f, 0.35f, 0.9f, 1.3f, 0.75f, 11, M_BASALT, 12, 8);
        g.rockAt(-2.2f, 0.25f, -0.8f, 1.0f, 0.7f, 23, M_BASALT, 12, 8);
        g.rockAt(0.6f, 0.2f, -2.4f, 0.75f, 0.7f, 37, M_COBALT, 10, 7);
    }

    // ------------------------------------------------------------------ starships

    private void starship(Geo g) {
        // Aurora-7: nose toward -Z, ~18 m long.
        g.boxAt(0, 1.7f, 0.3f, 3.0f, 1.9f, 8.6f, M_HULL);
        g.boxAt(0, 1.7f, 0.3f, 2.2f, 1.2f, 8.8f, M_DARK); // center spine strip
        // Nose cone (tapered cylinder along -Z).
        g.push();
        g.translate(0, 1.55f, -4.0f);
        g.rotateX(-90);
        g.scale(1f, 1f, 0.72f);
        g.cylY(1.5f, 0.32f, 3.8f, 14, M_HULL, true, false);
        g.pop();
        // Cockpit canopy and frame.
        g.sphereAt(0, 2.75f, -2.2f, 0.86f, 14, 8, M_GLASS, 0.95f, 0.62f, 2.3f);
        g.boxAt(0, 2.62f, -2.2f, 1.9f, 0.16f, 4.2f, M_DARK);
        g.boxAt(0, 2.98f, -1.15f, 1.72f, 0.1f, 0.14f, M_PAINT);
        // Side stripes and panel accents.
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 1.52f, 2.15f, -2.4f, 0.06f, 0.34f, 3.2f, M_PAINT);
            g.boxAt(sx * 1.52f, 1.3f, 2.4f, 0.06f, 0.5f, 3.6f, M_DARK);
            g.boxAt(sx * 1.0f, 2.72f, 1.4f, 0.5f, 0.14f, 1.2f, M_DECK);
        }
        // Rear engine block and main engines (white hull cladding with amber accents).
        g.boxAt(0, 1.8f, 5.0f, 4.6f, 1.7f, 2.4f, M_HULL);
        g.boxAt(0, 2.72f, 4.7f, 2.8f, 0.22f, 1.9f, M_PAINT);
        g.boxAt(0, 1.25f, 6.25f, 4.4f, 0.4f, 0.2f, M_HAZARD);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 1.35f, 1.9f, 6.22f, 0.6f, 0.9f, 0.08f, M_DARK);
            g.push();
            g.translate(sx * 1.75f, 1.9f, 5.6f);
            g.rotateX(90); // cylinder extends toward +Z
            g.cylY(0.95f, 0.82f, 3.8f, 16, M_HULL, false, true);
            g.cylYAt(0, 1.2f, 0, 0.98f, 0.98f, 0.42f, 16, M_PAINT, false, false);
            g.cylYAt(0, 2.3f, 0, 0.9f, 0.9f, 0.3f, 16, M_DARK, false, false);
            g.cylYAt(0, 3.25f, 0, 0.86f, 0.9f, 0.4f, 16, M_DARK, true, true);
            g.cylYAt(0, 3.68f, 0, 0.72f, 0.72f, 0.12f, 16, M_GLOW, true, true);
            g.pop();
        }
        // Swept wings with orange accents and winglets.
        for (int sx = -1; sx <= 1; sx += 2) {
            g.push();
            g.translate(sx * 3.4f, 1.55f, 2.2f);
            g.rotateY(sx * 24f);
            g.rotateZ(sx * 6f);
            g.box(5.0f, 0.22f, 3.3f, M_HULL);
            g.boxAt(sx * 1.2f, 0.14f, 0.4f, 3.0f, 0.05f, 0.55f, M_PAINT);
            g.boxAt(sx * 2.45f, 0.15f, 0.0f, 0.28f, 0.3f, 3.3f, M_DARK);
            g.pop();
            g.push();
            g.translate(sx * 5.85f, 2.25f, 3.2f);
            g.rotateY(sx * 24f);
            g.rotateZ(sx * 30f);
            g.box(0.18f, 1.5f, 2.0f, M_DARK);
            g.boxAt(0, 0.5f, 0.4f, 0.1f, 0.3f, 1.2f, M_PAINT);
            g.pop();
        }
        // Landing gear: three struts with feet reaching y=0.
        g.strut(-1.1f, 0.9f, -2.4f, -1.3f, 0.12f, -2.6f, 0.11f, 0.09f, 8, M_FRAME);
        g.boxAt(-1.3f, 0.08f, -2.6f, 0.5f, 0.16f, 0.8f, M_DARK);
        g.strut(1.1f, 0.9f, -2.4f, 1.3f, 0.12f, -2.6f, 0.11f, 0.09f, 8, M_FRAME);
        g.boxAt(1.3f, 0.08f, -2.6f, 0.5f, 0.16f, 0.8f, M_DARK);
        g.strut(0f, 1.0f, 3.4f, 0f, 0.12f, 3.4f, 0.12f, 0.1f, 8, M_FRAME);
        g.boxAt(0f, 0.08f, 3.4f, 1.0f, 0.16f, 0.6f, M_DARK);
        // Dorsal antenna and running lights.
        g.strut(0, 2.9f, 3.6f, 0, 4.2f, 4.1f, 0.06f, 0.03f, 6, M_FRAME);
        g.sphereAt(0, 4.25f, 4.12f, 0.09f, 6, 5, M_RED, 1, 1, 1);
        g.sphereAt(-1.45f, 1.75f, -3.4f, 0.08f, 6, 5, M_LAMP, 1, 1, 1);
        g.sphereAt(1.45f, 1.75f, -3.4f, 0.08f, 6, 5, M_GLOW, 1, 1, 1);
        // Belly cargo pods.
        g.boxAt(-0.95f, 0.72f, 1.2f, 0.8f, 0.5f, 2.4f, M_DARK);
        g.boxAt(0.95f, 0.72f, 1.2f, 0.8f, 0.5f, 2.4f, M_DARK);
    }

    private void raiderFighter(Geo g) {
        g.boxAt(0, 1.1f, 0.4f, 1.5f, 0.95f, 5.2f, M_DARK);
        g.push();
        g.translate(0, 1.05f, -2.1f);
        g.rotateX(-90);
        g.scale(1f, 1f, 0.68f);
        g.cylY(0.8f, 0.08f, 2.9f, 8, M_DARK, true, false);
        g.pop();
        g.sphereAt(0, 1.72f, -0.6f, 0.42f, 10, 7, M_GLASS, 0.9f, 0.55f, 2.0f);
        for (int sx = -1; sx <= 1; sx += 2) {
            g.push();
            g.translate(sx * 2.1f, 1.1f, 0.5f);
            g.rotateY(-sx * 30f);
            g.rotateZ(-sx * 16f);
            g.box(3.6f, 0.14f, 1.15f, M_DARK);
            g.boxAt(sx * 1.0f, 0f, -0.58f, 3.0f, 0.09f, 0.1f, M_RED);
            g.pop();
            // Engine nacelles with orange thrusters.
            g.push();
            g.translate(sx * 0.95f, 1.15f, 2.9f);
            g.rotateX(90);
            g.cylY(0.55f, 0.48f, 2.4f, 12, M_FRAME, false, true);
            g.cylYAt(0, 2.2f, 0, 0.46f, 0.46f, 0.12f, 12, M_THRUSTER, true, true);
            g.pop();
            // Tail fins.
            g.push();
            g.translate(sx * 0.85f, 1.7f, 2.2f);
            g.rotateZ(-sx * 28f);
            g.box(0.12f, 1.5f, 1.7f, M_DARK);
            g.boxAt(0f, 0.45f, 0f, 0.14f, 0.3f, 1.4f, M_RED);
            g.pop();
        }
        g.boxAt(0, 1.6f, 3.0f, 0.14f, 1.1f, 1.4f, M_FRAME);
    }

    private void vk7Rifle(Geo g) {
        // Viewmodel rifle: barrel toward -Z, origin at the receiver; ~0.9 m long.
        g.uvScale = 2.2f;
        g.boxAt(0, 0, 0, 0.078f, 0.115f, 0.42f, M_DARK);
        g.boxAt(0, 0.012f, -0.33f, 0.064f, 0.078f, 0.30f, M_HULL);
        for (int i = 0; i < 5; i++) {
            g.boxAt(0, 0.012f, -0.21f - i * 0.055f, 0.076f, 0.03f, 0.022f, M_FRAME);
        }
        g.push();
        g.translate(0, 0.018f, -0.48f);
        g.rotateX(-90);
        g.cylY(0.024f, 0.02f, 0.3f, 10, M_FRAME, true, false);
        g.cylYAt(0, 0.26f, 0, 0.034f, 0.034f, 0.09f, 10, M_PAINT, true, true);
        g.cylYAt(0, 0.345f, 0, 0.026f, 0.026f, 0.025f, 10, M_GLOW, true, true);
        g.pop();
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 0.044f, 0.0f, -0.1f, 0.012f, 0.035f, 0.16f, M_GLOW);
            g.boxAt(sx * 0.041f, 0.016f, 0.09f, 0.02f, 0.05f, 0.12f, M_PAINT);
        }
        // Energy cell / magazine.
        g.boxRot(0, -0.1f, -0.06f, 0.042f, 0.15f, 0.085f, 0, -12, 0, M_PAINT);
        g.boxAt(0, -0.165f, -0.075f, 0.046f, 0.035f, 0.06f, M_FRAME);
        // Grip.
        g.boxRot(0, -0.11f, 0.12f, 0.046f, 0.135f, 0.058f, 0, 18, 0, M_DARK);
        // Stock.
        g.boxAt(0, -0.005f, 0.32f, 0.052f, 0.095f, 0.24f, M_DARK);
        g.boxAt(0, -0.012f, 0.45f, 0.06f, 0.125f, 0.035f, M_PAINT);
        g.boxAt(0, 0.04f, 0.3f, 0.07f, 0.03f, 0.18f, M_HULL);
        // Top rail and holographic sight.
        g.boxAt(0, 0.068f, -0.05f, 0.032f, 0.022f, 0.4f, M_FRAME);
        g.boxAt(0, 0.105f, -0.05f, 0.062f, 0.06f, 0.1f, M_DARK);
        g.boxAt(0, 0.108f, -0.102f, 0.046f, 0.042f, 0.012f, M_GLOW);
        g.boxAt(0, 0.105f, 0.0f, 0.05f, 0.035f, 0.035f, M_FRAME);
        // Underslung rail light.
        g.boxAt(0.0f, -0.045f, -0.32f, 0.036f, 0.03f, 0.09f, M_FRAME);
        g.boxAt(0.0f, -0.046f, -0.37f, 0.02f, 0.02f, 0.012f, M_LAMP);
        g.uvScale = 0.5f;
    }

    private void wispDrone(Geo g) {
        g.sphereAt(0, 0, 0, 0.42f, 12, 8, M_DARK, 1f, 0.78f, 1.15f);
        g.sphereAt(0, -0.02f, -0.4f, 0.17f, 10, 7, M_RED, 1f, 1f, 0.7f);
        g.torusYAt(0, 0.02f, 0, 0.62f, 0.055f, 20, 6, M_HULL);
        g.boxAt(0, 0.26f, 0.1f, 0.5f, 0.07f, 0.6f, M_HULL);
        g.boxAt(0, 0.0f, 0.5f, 0.3f, 0.2f, 0.1f, M_PAINT);
        for (int i = 0; i < 3; i++) {
            double a = i * 2.0 * Math.PI / 3.0 + Math.PI / 6.0;
            float x = (float) (Math.sin(a) * 0.52), z = (float) (Math.cos(a) * 0.52);
            g.cylYAt(x, -0.08f, z, 0.11f, 0.08f, 0.2f, 8, M_FRAME, true, true);
            g.cylYAt(x, -0.1f, z, 0.075f, 0.075f, 0.02f, 8, M_GLOW, true, true);
        }
    }

    private void pathfinder(Geo g) {
        // Co-op remote avatar: 1.85 m armored explorer, origin at the feet, facing -Z.
        g.boxAt(-0.14f, 0.48f, 0, 0.2f, 0.86f, 0.24f, M_DARK);
        g.boxAt(0.14f, 0.48f, 0, 0.2f, 0.86f, 0.24f, M_DARK);
        g.boxAt(-0.14f, 0.28f, 0, 0.24f, 0.24f, 0.27f, M_HULL);
        g.boxAt(0.14f, 0.28f, 0, 0.24f, 0.24f, 0.27f, M_HULL);
        g.boxAt(-0.14f, 0.055f, -0.06f, 0.2f, 0.11f, 0.36f, M_FRAME);
        g.boxAt(0.14f, 0.055f, -0.06f, 0.2f, 0.11f, 0.36f, M_FRAME);
        g.boxAt(0, 1.02f, 0, 0.5f, 0.32f, 0.34f, M_DARK); // hips
        g.boxAt(0, 1.32f, 0, 0.6f, 0.5f, 0.38f, M_HULL); // torso
        g.boxAt(0, 1.38f, -0.2f, 0.42f, 0.3f, 0.06f, M_DARK); // chest rig
        g.boxAt(0, 1.4f, -0.235f, 0.2f, 0.1f, 0.03f, M_SCREEN);
        g.boxAt(0, 1.34f, 0.28f, 0.46f, 0.6f, 0.2f, M_INTERIOR); // backpack
        g.boxAt(-0.24f, 1.36f, 0.3f, 0.1f, 0.75f, 0.12f, M_PAINT);
        g.boxAt(0.24f, 1.36f, 0.3f, 0.1f, 0.75f, 0.12f, M_PAINT);
        g.boxAt(0, 1.7f, 0, 0.2f, 0.12f, 0.2f, M_DARK); // neck
        g.sphereAt(0, 1.86f, 0, 0.2f, 14, 10, M_HULL, 1f, 1.05f, 1.05f); // helmet
        g.sphereAt(0, 1.86f, -0.11f, 0.15f, 12, 8, M_GLASS, 1.0f, 0.72f, 0.7f); // visor
        g.boxAt(0, 2.01f, 0.05f, 0.1f, 0.05f, 0.22f, M_PAINT); // helmet crest
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxRot(sx * 0.39f, 1.42f, 0, 0.17f, 0.42f, 0.2f, 0, 0, sx * -8, M_HULL);
            g.boxRot(sx * 0.45f, 1.08f, -0.04f, 0.15f, 0.42f, 0.17f, 0, 12, sx * -4, M_DARK);
            g.boxAt(sx * 0.47f, 0.84f, -0.08f, 0.13f, 0.16f, 0.15f, M_FRAME);
            g.boxAt(sx * 0.31f, 1.73f, 0, 0.2f, 0.13f, 0.3f, M_PAINT); // shoulder pads
            g.boxAt(sx * 0.16f, 0.66f, -0.13f, 0.16f, 0.16f, 0.08f, M_PAINT);
        }
        g.boxAt(0, 1.06f, -0.17f, 0.56f, 0.07f, 0.06f, M_FRAME); // belt
    }

    private void relayStation(Geo g) {
        // Orbital relay station: central spine along Z, large habitat ring, solar wings, dishes.
        g.push();
        g.rotateX(90);
        g.translate(0, -14f, 0);
        g.cylY(3.0f, 3.0f, 28f, 16, M_HULL, true, true);
        g.cylYAt(0, 4f, 0, 3.3f, 3.3f, 2.2f, 16, M_DARK, false, false);
        g.cylYAt(0, 12f, 0, 3.5f, 3.5f, 3.0f, 16, M_DARK, true, true);
        g.cylYAt(0, 22f, 0, 3.3f, 3.3f, 2.2f, 16, M_PAINT, false, false);
        g.pop();
        // Habitat ring around the Z axis.
        g.push();
        g.translate(0, 0, 0.5f);
        g.rotateX(90);
        g.torusY(24f, 1.7f, 44, 10, M_HULL);
        g.torusYAt(0, 0.4f, 0, 24f, 0.45f, 44, 6, M_PAINT);
        g.torusYAt(0, -0.4f, 0, 24f, 0.45f, 44, 6, M_DARK);
        g.pop();
        // Spokes.
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2.0 + Math.PI / 4.0;
            float x = (float) (Math.sin(a) * 22.5f), y = (float) (Math.cos(a) * 22.5f);
            g.strut((float) (x * 0.13f), (float) (y * 0.13f), 0.5f, x, y, 0.5f, 0.55f, 0.4f, 8, M_DARK);
            g.boxRot(x, y, 0.5f, 2.2f, 2.2f, 3.2f, 0, 0, (float) Math.toDegrees(-a), M_HULL);
            g.sphereAt((float) (Math.sin(a) * 24f), (float) (Math.cos(a) * 24f), 1.6f, 0.32f, 8, 6, M_LAMP, 1, 1, 1);
        }
        // Solar wings.
        for (int sx = -1; sx <= 1; sx += 2) {
            g.boxAt(sx * 9.0f, 0, 8.0f, 9.0f, 0.3f, 0.5f, M_FRAME);
            g.boxAt(sx * 15.0f, 0, 8.0f, 11.0f, 0.16f, 5.4f, M_SOLAR);
            g.boxAt(sx * 15.0f, 0.14f, 8.0f, 11.2f, 0.06f, 0.16f, M_FRAME);
            g.boxAt(sx * 15.0f, 0.14f, 8.0f, 0.16f, 0.07f, 5.4f, M_FRAME);
            g.boxAt(sx * 15.0f, 0, 8.0f, 11.2f, 0.24f, 0.3f, M_DARK);
            g.boxAt(sx * 15.0f, 0, -6.0f, 11.0f, 0.16f, 5.4f, M_SOLAR);
            g.boxAt(sx * 15.0f, 0, -6.0f, 11.2f, 0.24f, 0.3f, M_DARK);
            g.boxAt(sx * 9.0f, 0, -6.0f, 9.0f, 0.3f, 0.5f, M_FRAME);
        }
        // Comms dishes and docking collar.
        g.push();
        g.translate(0, 4.6f, 5.5f);
        g.rotateX(38);
        g.cylY(0.3f, 3.2f, 1.3f, 18, M_HULL, true, false);
        g.cylYAt(0, 0.4f, 0, 0.16f, 0.16f, 2.4f, 8, M_FRAME, true, true);
        g.pop();
        g.sphereAt(0, -4.2f, 0, 1.1f, 12, 8, M_DARK, 1, 1, 1);
        g.sphereAt(0, 4.2f, -12.8f, 0.25f, 8, 6, M_RED, 1, 1, 1);
        g.sphereAt(0, -4.2f, 12.8f, 0.25f, 8, 6, M_GLOW, 1, 1, 1);
        g.boxAt(5.5f, 0, 12.5f, 0.4f, 0.4f, 1.5f, M_LAMP);
        g.boxAt(-5.5f, 0, 12.5f, 0.4f, 0.4f, 1.5f, M_LAMP);
    }

    // ------------------------------------------------------------------ skinned Sentinel Frame

    private static Quaternion eulerQ(float pitchDeg, float yawDeg, float rollDeg) {
        Quaternion q = new Quaternion().setEulerAngles(yawDeg, pitchDeg, rollDeg);
        return q.nor();
    }

    private static float[] q(float pitch, float yaw, float roll) {
        Quaternion qq = eulerQ(pitch, yaw, roll);
        return new float[] {qq.x, qq.y, qq.z, qq.w};
    }

    private static final class Rig {
        final GlbWriter glb;
        final List<String> names = new ArrayList<>();
        final List<Integer> nodeIds = new ArrayList<>();
        final List<float[]> restLocalT = new ArrayList<>();
        final List<float[]> restLocalR = new ArrayList<>();
        final Map<String, Integer> index = new LinkedHashMap<>();
        final List<float[]> restGlobal = new ArrayList<>();
        final List<int[]> parent = new ArrayList<>();
        int meshNode;

        Rig(GlbWriter glb) {
            this.glb = glb;
        }

        int bone(String name, String parentName, float tx, float ty, float tz) {
            GlbWriter.Node n = new GlbWriter.Node();
            n.name = name;
            n.translation = new float[] {tx, ty, tz};
            n.rotation = new float[] {0, 0, 0, 1};
            n.scale = new float[] {1, 1, 1};
            int nodeId = glb.addNode(n);
            int idx = names.size();
            names.add(name);
            nodeIds.add(nodeId);
            restLocalT.add(new float[] {tx, ty, tz});
            restLocalR.add(new float[] {0, 0, 0, 1});
            parent.add(new int[] {parentName == null ? -1 : index.get(parentName)});
            index.put(name, idx);
            if (parentName != null) {
                glb.nodes.get(nodeIds.get(index.get(parentName))).children.add(nodeId);
            }
            // Rest global = parent global * local (no rotation in rest pose).
            float[] pg = parentName == null ? new float[] {0, 0, 0} : restGlobal.get(index.get(parentName));
            restGlobal.add(new float[] {pg[0] + tx, pg[1] + ty, pg[2] + tz});
            return idx;
        }

        void makeSkin(String meshName, List<GlbWriter.Prim> prims) {
            int mesh = glb.addMesh(meshName, prims);
            GlbWriter.Node meshNodeDef = new GlbWriter.Node();
            meshNodeDef.name = meshName + "_mesh";
            meshNodeDef.mesh = mesh;
            meshNodeDef.skin = 0;
            meshNode = glb.addNode(meshNodeDef);
            // Root bone gets the mesh as child so the whole rig can be transformed via root.
            glb.nodes.get(nodeIds.get(0)).children.add(meshNode);
            GlbWriter.Skin skin = new GlbWriter.Skin();
            skin.name = "rig";
            skin.joints = new int[nodeIds.size()];
            skin.inverseBindMatrices = new float[nodeIds.size() * 16];
            for (int i = 0; i < nodeIds.size(); i++) {
                skin.joints[i] = nodeIds.get(i);
                Matrix4 m = new Matrix4().setToTranslation(restGlobal.get(i)[0], restGlobal.get(i)[1], restGlobal.get(i)[2]);
                m.inv();
                System.arraycopy(m.val, 0, skin.inverseBindMatrices, i * 16, 16);
            }
            glb.addSkin(skin);
        }
    }

    private void sentinel(GlbWriter glb) {
        Rig rig = new Rig(glb);
        // Nodes: 0 root, 1 pelvis, 2 spine, 3 chest, 4 head, L arm 5-8, R arm 9-12, L leg 13-15, R leg 16-18.
        rig.bone("root", null, 0f, 0f, 0f);
        rig.bone("pelvis", "root", 0f, 1.35f, 0f);
        rig.bone("spine", "pelvis", 0f, 0.35f, 0f);
        rig.bone("chest", "spine", 0f, 0.45f, 0f);
        rig.bone("head", "chest", 0f, 0.35f, 0f);
        for (int s = 0; s < 2; s++) {
            String sfx = s == 0 ? "L" : "R";
            float sgn = s == 0 ? 1f : -1f;
            rig.bone("shoulder" + sfx, "chest", sgn * 0.52f, 0.2f, 0f);
            rig.bone("upperArm" + sfx, "shoulder" + sfx, sgn * 0.12f, 0f, 0f);
            rig.bone("forearm" + sfx, "upperArm" + sfx, 0f, -0.55f, 0f);
            rig.bone("hand" + sfx, "forearm" + sfx, 0f, -0.5f, 0f);
        }
        for (int s = 0; s < 2; s++) {
            String sfx = s == 0 ? "L" : "R";
            float sgn = s == 0 ? 1f : -1f;
            rig.bone("thigh" + sfx, "pelvis", sgn * 0.24f, -0.05f, 0f);
            rig.bone("shin" + sfx, "thigh" + sfx, 0f, -0.6f, 0f);
            rig.bone("foot" + sfx, "shin" + sfx, 0f, -0.55f, 0f);
        }
        int B_PELVIS = rig.index.get("pelvis"), B_SPINE = rig.index.get("spine"), B_CHEST = rig.index.get("chest"), B_HEAD = rig.index.get("head");

        Geo g = new Geo();
        // ---- geometry in bind pose, each part rigidly bound to its bone ----
        g.bind(B_PELVIS);
        g.boxAt(0, 1.32f, 0, 0.64f, 0.32f, 0.44f, M_DARK);
        g.boxAt(0, 1.3f, 0.23f, 0.26f, 0.16f, 0.05f, M_HULL);
        g.boxAt(0, 1.3f, 0.26f, 0.1f, 0.08f, 0.03f, M_GLOW);
        g.boxAt(0, 1.12f, 0, 0.5f, 0.16f, 0.36f, M_FRAME);

        g.bind(B_SPINE);
        g.boxAt(0, 1.75f, 0, 0.42f, 0.34f, 0.34f, M_FRAME);
        g.boxAt(0, 1.75f, 0.18f, 0.22f, 0.24f, 0.05f, M_DECK);

        g.bind(B_CHEST);
        g.boxAt(0, 2.12f, 0, 0.98f, 0.62f, 0.56f, M_DARK);
        g.boxAt(0, 2.15f, 0.31f, 0.72f, 0.42f, 0.1f, M_HULL);
        g.boxAt(0, 2.18f, 0.37f, 0.16f, 0.16f, 0.05f, M_RED);
        g.boxAt(0, 2.44f, -0.02f, 0.56f, 0.18f, 0.46f, M_HULL);
        g.boxAt(0.62f, 2.42f, 0, 0.44f, 0.3f, 0.5f, M_HULL);
        g.boxAt(-0.62f, 2.42f, 0, 0.44f, 0.3f, 0.5f, M_HULL);
        g.boxAt(0.62f, 2.42f, 0.1f, 0.46f, 0.08f, 0.34f, M_PAINT);
        g.boxAt(-0.62f, 2.42f, 0.1f, 0.46f, 0.08f, 0.34f, M_PAINT);
        g.boxAt(0, 1.92f, -0.2f, 0.6f, 0.5f, 0.22f, M_FRAME);

        g.bind(B_HEAD);
        g.boxAt(0, 2.56f, 0.02f, 0.36f, 0.3f, 0.36f, M_DARK);
        g.boxAt(0, 2.58f, 0.21f, 0.3f, 0.075f, 0.05f, M_RED);
        g.boxAt(0, 2.72f, 0, 0.24f, 0.06f, 0.3f, M_HULL);
        g.strut(0.14f, 2.7f, -0.1f, 0.2f, 3.0f, -0.14f, 0.025f, 0.015f, 5, M_FRAME);

        for (int s = 0; s < 2; s++) {
            String sfx = s == 0 ? "L" : "R";
            float sgn = s == 0 ? 1f : -1f;
            int bUpper = rig.index.get("upperArm" + sfx), bFore = rig.index.get("forearm" + sfx), bHand = rig.index.get("hand" + sfx);
            g.bind(bUpper);
            g.sphereAt(sgn * 0.64f, 2.32f, 0, 0.17f, 10, 7, M_FRAME, 1, 1, 1);
            g.boxAt(sgn * 0.66f, 2.08f, 0, 0.22f, 0.5f, 0.26f, M_DARK);
            g.boxAt(sgn * 0.66f, 2.12f, 0.15f, 0.16f, 0.3f, 0.05f, M_HULL);
            g.bind(bFore);
            g.sphereAt(sgn * 0.66f, 1.8f, 0, 0.15f, 10, 7, M_DECK, 1, 1, 1);
            g.boxAt(sgn * 0.66f, 1.56f, 0.01f, 0.25f, 0.52f, 0.29f, M_HULL);
            g.boxAt(sgn * 0.66f, 1.5f, 0.16f, 0.12f, 0.34f, 0.05f, M_PAINT);
            g.boxAt(sgn * 0.8f, 1.6f, 0.0f, 0.05f, 0.3f, 0.2f, M_GLOW);
            g.bind(bHand);
            g.boxAt(sgn * 0.66f, 1.27f, 0.02f, 0.2f, 0.14f, 0.22f, M_DARK);
            g.boxAt(sgn * 0.6f, 1.13f, 0.06f, 0.055f, 0.2f, 0.08f, M_DECK);
            g.boxAt(sgn * 0.72f, 1.13f, 0.06f, 0.055f, 0.2f, 0.08f, M_DECK);
        }
        for (int s = 0; s < 2; s++) {
            String sfx = s == 0 ? "L" : "R";
            float sgn = s == 0 ? 1f : -1f;
            int bThigh = rig.index.get("thigh" + sfx), bShin = rig.index.get("shin" + sfx), bFoot = rig.index.get("foot" + sfx);
            g.bind(bThigh);
            g.sphereAt(sgn * 0.24f, 1.3f, 0, 0.18f, 10, 7, M_FRAME, 1, 1, 1);
            g.boxAt(sgn * 0.24f, 1.0f, 0, 0.28f, 0.6f, 0.34f, M_DARK);
            g.boxAt(sgn * 0.24f, 1.02f, 0.16f, 0.2f, 0.36f, 0.05f, M_HULL);
            g.bind(bShin);
            g.sphereAt(sgn * 0.24f, 0.7f, 0.02f, 0.16f, 10, 7, M_DECK, 1, 1, 1);
            g.boxAt(sgn * 0.24f, 0.42f, 0.01f, 0.25f, 0.58f, 0.32f, M_HULL);
            g.boxAt(sgn * 0.24f, 0.5f, 0.18f, 0.12f, 0.3f, 0.05f, M_PAINT);
            g.boxAt(sgn * 0.24f, 0.3f, -0.16f, 0.18f, 0.3f, 0.07f, M_GLOW);
            g.bind(bFoot);
            g.boxAt(sgn * 0.24f, 0.07f, 0.08f, 0.3f, 0.14f, 0.52f, M_DARK);
            g.boxAt(sgn * 0.24f, 0.05f, 0.3f, 0.26f, 0.1f, 0.12f, M_DECK);
        }
        g.unbind();
        List<GlbWriter.Prim> prims = g.build();
        rig.makeSkin("sentinel", prims);

        // ---- animations ----
        // idle: 2.0 s loop (pelvis bob, arm sway, head scan)
        {
            int a = glb.addAnimation("idle");
            GlbWriter.Animation an = glb.animations.get(a);
            addChannel(an, rig, "pelvis", 0, new float[] {0f, 1f, 2f},
                    new float[] {0, 1.35f, 0, 0, 1.32f, 0, 0, 1.35f, 0}, 0);
            addChannel(an, rig, "chest", 1, new float[] {0f, 1f, 2f}, qs(new float[][] {{0, 0, 0}, {0, 0, 2.5f}, {0, 0, 0}}), 1);
            addChannel(an, rig, "head", 1, new float[] {0f, 0.7f, 1.4f, 2f}, qs(new float[][] {{0, 0, 0}, {0, 14, 0}, {0, -12, 0}, {0, 0, 0}}), 1);
            addChannel(an, rig, "upperArmL", 1, new float[] {0f, 1f, 2f}, qs(new float[][] {{4, 0, 4}, {-4, 0, 7}, {4, 0, 4}}), 1);
            addChannel(an, rig, "upperArmR", 1, new float[] {0f, 1f, 2f}, qs(new float[][] {{4, 0, -4}, {-4, 0, -7}, {4, 0, -4}}), 1);
            addChannel(an, rig, "forearmL", 1, new float[] {0f, 1f, 2f}, qs(new float[][] {{-12, 0, 0}, {-18, 0, 0}, {-12, 0, 0}}), 1);
            addChannel(an, rig, "forearmR", 1, new float[] {0f, 1f, 2f}, qs(new float[][] {{-12, 0, 0}, {-18, 0, 0}, {-12, 0, 0}}), 1);
        }
        // walk: 1.0 s loop
        {
            int a = glb.addAnimation("walk");
            GlbWriter.Animation an = glb.animations.get(a);
            float[] t4 = {0f, 0.25f, 0.5f, 0.75f, 1f};
            addChannel(an, rig, "thighL", 1, t4, qs(new float[][] {{26, 0, 0}, {0, 0, 0}, {-24, 0, 0}, {2, 0, 0}, {26, 0, 0}}), 1);
            addChannel(an, rig, "thighR", 1, t4, qs(new float[][] {{-24, 0, 0}, {2, 0, 0}, {26, 0, 0}, {0, 0, 0}, {-24, 0, 0}}), 1);
            addChannel(an, rig, "shinL", 1, t4, qs(new float[][] {{-8, 0, 0}, {-4, 0, 0}, {-14, 0, 0}, {-46, 0, 0}, {-8, 0, 0}}), 1);
            addChannel(an, rig, "shinR", 1, t4, qs(new float[][] {{-14, 0, 0}, {-46, 0, 0}, {-8, 0, 0}, {-4, 0, 0}, {-14, 0, 0}}), 1);
            addChannel(an, rig, "footL", 1, t4, qs(new float[][] {{-8, 0, 0}, {0, 0, 0}, {10, 0, 0}, {0, 0, 0}, {-8, 0, 0}}), 1);
            addChannel(an, rig, "footR", 1, t4, qs(new float[][] {{10, 0, 0}, {0, 0, 0}, {-8, 0, 0}, {0, 0, 0}, {10, 0, 0}}), 1);
            addChannel(an, rig, "upperArmL", 1, t4, qs(new float[][] {{-22, 0, 4}, {0, 0, 4}, {24, 0, 4}, {0, 0, 4}, {-22, 0, 4}}), 1);
            addChannel(an, rig, "upperArmR", 1, t4, qs(new float[][] {{24, 0, -4}, {0, 0, -4}, {-22, 0, -4}, {0, 0, -4}, {24, 0, -4}}), 1);
            addChannel(an, rig, "forearmL", 1, t4, qs(new float[][] {{-10, 0, 0}, {-22, 0, 0}, {-30, 0, 0}, {-18, 0, 0}, {-10, 0, 0}}), 1);
            addChannel(an, rig, "forearmR", 1, t4, qs(new float[][] {{-30, 0, 0}, {-18, 0, 0}, {-10, 0, 0}, {-22, 0, 0}, {-30, 0, 0}}), 1);
            addChannel(an, rig, "pelvis", 0, new float[] {0f, 0.25f, 0.5f, 0.75f, 1f},
                    new float[] {0, 1.36f, 0, 0, 1.33f, 0, 0, 1.36f, 0, 0, 1.33f, 0, 0, 1.36f, 0}, 0);
            addChannel(an, rig, "chest", 1, new float[] {0f, 0.25f, 0.5f, 0.75f, 1f}, qs(new float[][] {{3, 5, 0}, {3, 0, 0}, {3, -5, 0}, {3, 0, 0}, {3, 5, 0}}), 1);
        }
        // run: 0.6 s loop, leaning forward
        {
            int a = glb.addAnimation("run");
            GlbWriter.Animation an = glb.animations.get(a);
            float[] t4 = {0f, 0.15f, 0.3f, 0.45f, 0.6f};
            addChannel(an, rig, "thighL", 1, t4, qs(new float[][] {{46, 0, 0}, {2, 0, 0}, {-36, 0, 0}, {6, 0, 0}, {46, 0, 0}}), 1);
            addChannel(an, rig, "thighR", 1, t4, qs(new float[][] {{-36, 0, 0}, {6, 0, 0}, {46, 0, 0}, {2, 0, 0}, {-36, 0, 0}}), 1);
            addChannel(an, rig, "shinL", 1, t4, qs(new float[][] {{-20, 0, 0}, {-8, 0, 0}, {-24, 0, 0}, {-78, 0, 0}, {-20, 0, 0}}), 1);
            addChannel(an, rig, "shinR", 1, t4, qs(new float[][] {{-24, 0, 0}, {-78, 0, 0}, {-20, 0, 0}, {-8, 0, 0}, {-24, 0, 0}}), 1);
            addChannel(an, rig, "upperArmL", 1, t4, qs(new float[][] {{-46, 0, 8}, {0, 0, 8}, {40, 0, 8}, {0, 0, 8}, {-46, 0, 8}}), 1);
            addChannel(an, rig, "upperArmR", 1, t4, qs(new float[][] {{40, 0, -8}, {0, 0, -8}, {-46, 0, -8}, {0, 0, -8}, {40, 0, -8}}), 1);
            addChannel(an, rig, "forearmL", 1, t4, qs(new float[][] {{-50, 0, 0}, {-62, 0, 0}, {-74, 0, 0}, {-56, 0, 0}, {-50, 0, 0}}), 1);
            addChannel(an, rig, "forearmR", 1, t4, qs(new float[][] {{-74, 0, 0}, {-56, 0, 0}, {-50, 0, 0}, {-62, 0, 0}, {-74, 0, 0}}), 1);
            addChannel(an, rig, "chest", 1, new float[] {0f, 0.15f, 0.3f, 0.45f, 0.6f}, qs(new float[][] {{14, 7, 0}, {14, 0, 0}, {14, -7, 0}, {14, 0, 0}, {14, 7, 0}}), 1);
            addChannel(an, rig, "pelvis", 0, new float[] {0f, 0.15f, 0.3f, 0.45f, 0.6f},
                    new float[] {0, 1.3f, 0, 0, 1.24f, 0, 0, 1.3f, 0, 0, 1.24f, 0, 0, 1.3f, 0}, 0);
        }
        // attack: 0.9 s one-shot overhead slam with both arms
        {
            int a = glb.addAnimation("attack");
            GlbWriter.Animation an = glb.animations.get(a);
            float[] t = {0f, 0.3f, 0.42f, 0.55f, 0.9f};
            addChannel(an, rig, "upperArmL", 1, t, qs(new float[][] {{0, 0, 4}, {-150, 0, 14}, {-128, 0, 10}, {-24, 0, 4}, {0, 0, 4}}), 1);
            addChannel(an, rig, "upperArmR", 1, t, qs(new float[][] {{0, 0, -4}, {-150, 0, -14}, {-128, 0, -10}, {-24, 0, -4}, {0, 0, -4}}), 1);
            addChannel(an, rig, "forearmL", 1, t, qs(new float[][] {{-15, 0, 0}, {-55, 0, 0}, {-40, 0, 0}, {-8, 0, 0}, {-15, 0, 0}}), 1);
            addChannel(an, rig, "forearmR", 1, t, qs(new float[][] {{-15, 0, 0}, {-55, 0, 0}, {-40, 0, 0}, {-8, 0, 0}, {-15, 0, 0}}), 1);
            addChannel(an, rig, "chest", 1, t, qs(new float[][] {{0, 0, 0}, {-14, 0, 0}, {6, 0, 0}, {26, 0, 0}, {0, 0, 0}}), 1);
            addChannel(an, rig, "pelvis", 0, t, new float[] {0, 1.35f, 0, 0, 1.42f, 0, 0, 1.32f, 0, 0, 1.16f, 0, 0, 1.35f, 0}, 0);
            addChannel(an, rig, "thighL", 1, t, qs(new float[][] {{0, 0, 0}, {-8, 0, 0}, {18, 0, 0}, {32, 0, 0}, {0, 0, 0}}), 1);
            addChannel(an, rig, "thighR", 1, t, qs(new float[][] {{0, 0, 0}, {-8, 0, 0}, {18, 0, 0}, {32, 0, 0}, {0, 0, 0}}), 1);
            addChannel(an, rig, "shinL", 1, t, qs(new float[][] {{0, 0, 0}, {-10, 0, 0}, {-26, 0, 0}, {-40, 0, 0}, {0, 0, 0}}), 1);
            addChannel(an, rig, "shinR", 1, t, qs(new float[][] {{0, 0, 0}, {-10, 0, 0}, {-26, 0, 0}, {-40, 0, 0}, {0, 0, 0}}), 1);
        }
        // hit: 0.4 s one-shot recoil
        {
            int a = glb.addAnimation("hit");
            GlbWriter.Animation an = glb.animations.get(a);
            float[] t = {0f, 0.1f, 0.4f};
            addChannel(an, rig, "chest", 1, t, qs(new float[][] {{0, 0, 0}, {-18, 9, 0}, {0, 0, 0}}), 1);
            addChannel(an, rig, "head", 1, t, qs(new float[][] {{0, 0, 0}, {-16, -10, 0}, {0, 0, 0}}), 1);
            addChannel(an, rig, "upperArmL", 1, t, qs(new float[][] {{0, 0, 4}, {-24, 0, 24}, {0, 0, 4}}), 1);
            addChannel(an, rig, "upperArmR", 1, t, qs(new float[][] {{0, 0, -4}, {-24, 0, -24}, {0, 0, -4}}), 1);
            addChannel(an, rig, "pelvis", 0, t, new float[] {0, 1.35f, 0, 0, 1.32f, 0.12f, 0, 1.35f, 0}, 0);
        }
        // death: 1.5 s collapse backward (root rotation + pelvis drop)
        {
            int a = glb.addAnimation("death");
            GlbWriter.Animation an = glb.animations.get(a);
            float[] t = {0f, 0.35f, 0.75f, 1.1f, 1.5f};
            addChannel(an, rig, "root", 1, t, qs(new float[][] {{0, 0, 0}, {-18, 0, 0}, {-62, 0, 8}, {-84, 0, 10}, {-88, 0, 10}}), 1);
            addChannel(an, rig, "pelvis", 0, t, new float[] {0, 1.35f, 0, 0, 1.25f, 0, 0, 0.95f, 0, 0, 0.7f, 0, 0, 0.62f, 0}, 0);
            addChannel(an, rig, "chest", 1, t, qs(new float[][] {{0, 0, 0}, {-10, 0, 0}, {12, 0, 0}, {18, 0, 0}, {18, 0, 0}}), 1);
            addChannel(an, rig, "upperArmL", 1, t, qs(new float[][] {{0, 0, 4}, {-40, 0, 30}, {-70, 0, 46}, {-88, 0, 52}, {-88, 0, 52}}), 1);
            addChannel(an, rig, "upperArmR", 1, t, qs(new float[][] {{0, 0, -4}, {-40, 0, -30}, {-70, 0, -46}, {-88, 0, -52}, {-88, 0, -52}}), 1);
            addChannel(an, rig, "thighL", 1, t, qs(new float[][] {{0, 0, 0}, {20, 0, 0}, {46, 0, 4}, {60, 0, 6}, {62, 0, 6}}), 1);
            addChannel(an, rig, "thighR", 1, t, qs(new float[][] {{0, 0, 0}, {14, 0, 0}, {36, 0, -4}, {50, 0, -6}, {52, 0, -6}}), 1);
            addChannel(an, rig, "shinL", 1, t, qs(new float[][] {{0, 0, 0}, {-24, 0, 0}, {-50, 0, 0}, {-36, 0, 0}, {-30, 0, 0}}), 1);
            addChannel(an, rig, "shinR", 1, t, qs(new float[][] {{0, 0, 0}, {-20, 0, 0}, {-42, 0, 0}, {-30, 0, 0}, {-24, 0, 0}}), 1);
        }
    }

    private static float[] qs(float[][] eulers) {
        float[] out = new float[eulers.length * 4];
        for (int i = 0; i < eulers.length; i++) {
            float[] qq = q(eulers[i][0], eulers[i][1], eulers[i][2]);
            System.arraycopy(qq, 0, out, i * 4, 4);
        }
        return out;
    }

    private static void addChannel(GlbWriter.Animation an, Rig rig, String bone, int path, float[] times, float[] values, int unused) {
        int nodePos = rig.index.get(bone);
        int samplerIndex = an.samplers.size();
        int comps = path == 1 ? 4 : 3;
        an.samplers.add(new GlbWriter.AnimSampler(times, values, comps, 0));
        an.channels.add(new GlbWriter.AnimChannel(rig.nodeIds.get(nodePos), path, samplerIndex));
    }
}
