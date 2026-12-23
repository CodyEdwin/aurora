package com.codyedwin.aurora.world;

import com.codyedwin.aurora.core.math.Easing;
import com.codyedwin.aurora.core.math.Rng;
import com.codyedwin.aurora.physics.CollisionWorld;
import com.codyedwin.aurora.physics.Obb;
import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic placement data for Vesper Frontier: props with colliders, landmark composition of
 * each region, light sources, enemy spawn points, ore nodes and interaction points. The world is
 * built once from a seed and shared by rendering, physics, gameplay and networking.
 */
public final class WorldLayout {
    public static final class Prop {
        public final String model;
        public final float x, y, z, yaw, scale;
        public final String tag;

        Prop(String model, float x, float y, float z, float yaw, float scale, String tag) {
            this.model = model;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.scale = scale;
            this.tag = tag;
        }
    }

    public static final class LightSpec {
        public final float x, y, z, r, g, b, intensity, range;
        public final boolean flicker;

        LightSpec(float x, float y, float z, float r, float g, float b, float intensity, float range, boolean flicker) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.r = r;
            this.g = g;
            this.b = b;
            this.intensity = intensity;
            this.range = range;
            this.flicker = flicker;
        }
    }

    public static final class EnemySpawn {
        public final String kind; // "sentinel" or "wisp"
        public final float x, y, z, yaw;

        EnemySpawn(String kind, float x, float y, float z, float yaw) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
        }
    }

    public static final class Interactable {
        public final String id;
        public final String kind; // "terminal", "beacon", "ore", "ship", "shrine"
        public final String label;
        public final float x, y, z, radius;

        Interactable(String id, String kind, String label, float x, float y, float z, float radius) {
            this.id = id;
            this.kind = kind;
            this.label = label;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
        }
    }

    public final TerrainField terrain;
    public final List<Prop> props = new ArrayList<>();
    public final List<LightSpec> lights = new ArrayList<>();
    public final List<EnemySpawn> enemySpawns = new ArrayList<>();
    public final List<Interactable> interactables = new ArrayList<>();
    public final List<Prop> oreNodes = new ArrayList<>();

    // Outpost anchors.
    public final float padX = 0f;
    public final float padZ = 4f;
    public final float padTopY = TerrainField.OUTPOST_HEIGHT;
    public final float shipX = 0f;
    public final float shipY = TerrainField.OUTPOST_HEIGHT + 0.02f;
    public final float shipZ = 4f;
    public final float spawnX = 2.6f;
    public final float spawnZ = 24.5f;
    public final float spawnYawDeg = -7f; // aimed at the Aurora-7 on its landing pad
    public final float relayX = 8.4f;
    public final float relayY = TerrainField.OUTPOST_HEIGHT;
    public final float relayZ = 20.2f;

    public final boolean frontier;

    public WorldLayout(TerrainField terrain) {
        this(terrain, false, 1867L, null, 0);
    }

    /**
     * v0.8: builds either the authored Vesper Frontier (frontier=false) or a seeded frontier
     * outpost layout (landing pad + ship + deterministic rocks/crystal outcrops/beacon/enemies).
     */
    public WorldLayout(TerrainField terrain, boolean frontier, long seed, float[] rawWeights, int enemyCount) {
        this.terrain = terrain;
        this.frontier = frontier;
        if (!frontier) {
            buildOutpost();
            buildDawnExpanse();
            buildCobaltFlats();
            buildWreck();
            buildMonolithBasin();
            addEnemySpawns();
        } else {
            buildFrontierOutpost();
            buildFrontierScatter(seed, rawWeights, enemyCount);
        }
    }

    /** Minimal shared landing site on a frontier world: pad, parked ship, beacons and supplies. */
    private void buildFrontierOutpost() {
        float y = TerrainField.OUTPOST_HEIGHT;
        prop("landing_pad", padX, y - 0.5f, padZ, 0f, true, "landing_pad");
        prop("starship_aurora", shipX, shipY, shipZ, 0f, true, "ship");
        interact("ship", "ship", "Board the Aurora-7", shipX + 4.6f, shipY + 1.2f, shipZ + 1.5f, 3.2f);
        prop("cargo_container", -10.5f, y, 15f, 26f, true, "cargo");
        prop("cargo_container", 13.5f, y, 15f, 68f, true, "cargo");
        prop("terminal", relayX, y, relayZ, 196f, true, "terminal");
        beacon(-8.6f, padZ + 8.6f, y, true);
        beacon(8.6f, padZ + 8.6f, y, true);
        beacon(-8.6f, padZ - 8.6f, y, true);
        beacon(8.6f, padZ - 8.6f, y, true);
        light(11f, y + 2.4f, 20f, 0.45f, 0.85f, 1.0f, 1.8f, 12f, false);
    }

    /** Deterministic seeded wilderness around the landing site (crystals, flora, rocks, beacon, fauna). */
    private void buildFrontierScatter(long seed, float[] rawWeights, int enemyCount) {
        Rng rnd = new Rng(seed ^ 0x0F207E1E5L);
        float crystalW = rawWeights != null && rawWeights.length > 1 ? (rawWeights[0] + rawWeights[1]) * 0.5f : 0.5f;
        float fiberW = rawWeights != null && rawWeights.length > 4 ? rawWeights[4] : 0.5f;
        int crystals = 0, placed = 0, attempts = 0;
        while (placed < 30 && attempts++ < 220) {
            float ang = rnd.range(0f, 6.2831853f);
            float rad = rnd.range(32f, 220f);
            float x = (float) Math.cos(ang) * rad;
            float z = 22f + (float) Math.sin(ang) * rad;
            if (terrain.outpostDistance(x, z) < 30f || terrain.hasWater(x, z)) {
                continue;
            }
            float[] n = new float[3];
            terrain.normal(x, z, n);
            if (n[1] < 0.72f) {
                continue;
            }
            float pick = rnd.nextFloat();
            float yaw = rnd.range(0f, 360f);
            if (pick < 0.20f + crystalW * 0.28f && crystals < 10) {
                prop("crystal_cluster", x, -0.12f, z, yaw, false, "ore");
                Prop p = props.get(props.size() - 1);
                oreNodes.add(p);
                if (crystals < 6) {
                    interact("ore_frontier_" + crystals, "ore", "Mine crystal ore", p.x, p.y + 0.8f, p.z, 3.2f);
                }
                crystals++;
            } else if (pick < 0.44f + fiberW * 0.24f) {
                prop("alien_tree", x, -0.1f, z, yaw, false, "tree");
            } else {
                prop("rock_formation", x, -0.3f, z, yaw, false, "rock");
            }
            placed++;
        }
        // Survey beacon on a seeded rim location.
        float ang = rnd.range(0.2f, 2.8f);
        float bx = (float) Math.cos(ang) * 96f;
        float bz = 22f + (float) Math.sin(ang) * 78f;
        if (terrain.hasWater(bx, bz)) {
            bx = -bx;
        }
        prop("beacon_post", bx, -0.05f, bz, 0f, false, "beacon");
        light(bx, h(bx, bz) + 2.75f, bz, 0.55f, 0.85f, 1.0f, 2.4f, 14f, true);
        interact("beacon_frontier", "beacon", "Plant a survey beacon", bx, h(bx, bz) + 1.2f, bz, 2.8f);
        // Seed-driven fauna (Sentinel/Wisp mix); 0 enemies on peaceful hazard-free low-risk worlds.
        for (int i = 0; i < Math.max(0, Math.min(6, enemyCount)); i++) {
            float ea = rnd.range(0f, 6.2831853f);
            float er = rnd.range(78f, 180f);
            float ex = (float) Math.cos(ea) * er;
            float ez = 22f + (float) Math.sin(ea) * er;
            if (terrain.hasWater(ex, ez)) {
                ex += 24f;
            }
            enemySpawn(i < (enemyCount + 1) / 2 ? "sentinel" : "wisp", ex, ez, rnd.range(0f, 360f));
        }
    }

    // ------------------------------------------------------------------ helpers

    private float h(float x, float z) {
        return terrain.height(x, z);
    }

    /** Adds a prop grounded on the terrain (or at a fixed y when {@code fixedY} is true). */
    private Prop prop(String model, float x, float y, float z, float yaw, boolean fixedY, String tag) {
        float py = fixedY ? y : terrain.height(x, z) + y;
        Prop p = new Prop(model, x, py, z, yaw, 1f, tag);
        props.add(p);
        return p;
    }

    private void box(float cx, float cy, float cz, float sx, float sy, float sz, float yaw, String tag, CollisionWorld world) {
        world.addBox(new Obb(cx, cy, cz, sx, sy, sz, yaw));
    }

    private void light(float x, float y, float z, float r, float g, float b, float intensity, float range, boolean flicker) {
        lights.add(new LightSpec(x, y, z, r, g, b, intensity, range, flicker));
    }

    private void interact(String id, String kind, String label, float x, float y, float z, float radius) {
        interactables.add(new Interactable(id, kind, label, x, y, z, radius));
    }

    public void buildColliders(CollisionWorld world) {
        for (Prop p : props) {
            switch (p.model) {
                case "habitat_dome" -> box(p.x, p.y + 2.2f, p.z, 9.0f, 4.4f, 9.0f, p.yaw, p.tag, world);
                case "outpost_hub" -> box(p.x, p.y + 2.4f, p.z, 7.4f, 4.8f, 7.4f, p.yaw, p.tag, world);
                case "comms_tower" -> box(p.x, p.y + 2.0f, p.z, 4.6f, 4.0f, 4.6f, p.yaw, p.tag, world);
                case "cargo_container" -> box(p.x, p.y + 1.35f, p.z, 6.1f, 2.7f, 2.6f, p.yaw, p.tag, world);
                case "terminal" -> box(p.x, p.y + 0.8f, p.z, 1.4f, 1.6f, 0.9f, p.yaw, p.tag, world);
                case "beacon_post" -> box(p.x, p.y + 1.3f, p.z, 0.3f, 2.6f, 0.3f, 0f, p.tag, world);
                case "solar_array" -> box(p.x, p.y + 1.2f, p.z, 4.4f, 2.4f, 3.0f, p.yaw, p.tag, world);
                case "crystal_cluster" -> box(p.x, p.y + 1.3f, p.z, 2.4f, 2.6f, 2.4f, p.yaw, p.tag, world);
                case "monolith" -> box(p.x, p.y + 4.8f, p.z, 2.8f, 9.2f, 1.1f, p.yaw, p.tag, world);
                case "monolith_arch" -> {
                    box(p.x, p.y + 3.6f, p.z, 7.2f, 7.2f, 1.2f, p.yaw, p.tag, world);
                }
                case "alien_tree" -> box(p.x, p.y + 2.6f, p.z, 1.0f, 5.2f, 1.0f, p.yaw, p.tag, world);
                case "freighter_wreck" -> {
                    float yawRad = (float) Math.toRadians(p.yaw);
                    float c = (float) Math.cos(yawRad), s = (float) Math.sin(yawRad);
                    addRotatedBox(world, p, 0f, 4.2f, 0f, 12.5f, 8.5f, 34f);
                    addRotatedBox(world, p, -2f, 3.6f, 20f, 8.4f, 5.2f, 9f);
                    addRotatedBox(world, p, 9.5f, 2.2f, 7.5f, 4.2f, 4.0f, 7.5f);
                    addRotatedBox(world, p, -5.2f, 1.2f, 13f, 5.4f, 2.4f, 2.4f);
                }
                case "rock_formation" -> box(p.x, p.y + 0.8f, p.z, 3.4f, 1.6f, 3.4f, p.yaw, p.tag, world);
                case "starship_aurora" -> {
                    addRotatedBox(world, p, 0f, 1.8f, 0.4f, 3.2f, 2.2f, 9.0f);
                    addRotatedBox(world, p, 0f, 1.6f, 2.2f, 11.0f, 0.8f, 3.6f);
                    addRotatedBox(world, p, 0f, 1.9f, 5.4f, 5.0f, 1.8f, 2.8f);
                }
                case "raider_fighter" -> box(p.x, p.y + 1.2f, p.z, 5.5f, 1.6f, 6.0f, p.yaw, p.tag, world);
                default -> {
                }
            }
        }
    }

    private void addRotatedBox(CollisionWorld world, Prop p, float lx, float ly, float lz, float sx, float sy, float sz) {
        float yawRad = (float) Math.toRadians(p.yaw);
        float c = (float) Math.cos(yawRad), s = (float) Math.sin(yawRad);
        // RotateY(yaw): x' = x*c + z*s, z' = -x*s + z*c (matches LibGDX Matrix4.rotate(Y, yaw)).
        float wx = p.x + lx * c + lz * s;
        float wz = p.z - lx * s + lz * c;
        world.addBox(new Obb(wx, p.y + ly, wz, sx, sy, sz, p.yaw));
    }

    private void beacon(float x, float z, float y, boolean withLight) {
        prop("beacon_post", x, y, z, 0f, true, "beacon");
        if (withLight) {
            light(x, y + 2.75f, z, 1.0f, 0.74f, 0.45f, 2.4f, 13f, true);
        }
    }

    // ------------------------------------------------------------------ outpost

    private void buildOutpost() {
        float y = TerrainField.OUTPOST_HEIGHT;
        prop("landing_pad", padX, y - 0.5f, padZ, 0f, true, "landing_pad");
        prop("starship_aurora", shipX, shipY, shipZ, 0f, true, "ship");
        interact("ship", "ship", "Board the Aurora-7", shipX + 4.6f, shipY + 1.2f, shipZ + 1.5f, 3.2f);

        prop("outpost_hub", 11f, y, 27f, -18f, true, "building");
        prop("habitat_dome", -14f, y, 28f, 22f, true, "building");
        prop("habitat_dome", 15f, y, 45f, -12f, true, "building");
        prop("comms_tower", 17f, y, 40f, 12f, true, "building");
        prop("solar_array", -13f, y, 45f, 22f, true, "building");
        prop("solar_array", 4f, y, 51f, -8f, true, "building");
        prop("solar_array", 25f, y, 27f, 85f, true, "building");
        prop("cargo_container", -10.5f, y, 15f, 26f, true, "cargo");
        prop("cargo_container", -9.5f, y, 18.6f, -14f, true, "cargo");
        prop("cargo_container", 13.5f, y, 15f, 68f, true, "cargo");
        prop("cargo_container", -16f, y, 38f, 82f, true, "cargo");
        prop("terminal", relayX, y, relayZ, 196f, true, "terminal");
        interact("relay", "terminal", "Restore the comms relay", relayX, y + 1.1f, relayZ, 2.4f);

        // Pad perimeter beacons and path markers toward the outpost.
        beacon(-8.6f, padZ + 8.6f, y, true);
        beacon(8.6f, padZ + 8.6f, y, true);
        beacon(-8.6f, padZ - 8.6f, y, true);
        beacon(8.6f, padZ - 8.6f, y, true);
        beacon(-4.5f, 26f, y, true);
        beacon(4.5f, 26f, y, true);
        beacon(-20f, 22f, y, true);
        beacon(22f, 22f, y, true);
        // Outpost fill lights (cool interior spill from the hub / dome airlocks).
        light(11f, y + 2.6f, 31.2f, 0.45f, 0.85f, 1.0f, 2.0f, 11f, false);
        light(-14f, y + 2.0f, 33.4f, 1.0f, 0.72f, 0.42f, 1.6f, 9f, false);
        light(24.5f, y + 2.2f, 30f, 0.5f, 0.9f, 1.0f, 1.4f, 9f, false);
        // Wreck debris near the outpost edge for visual continuity.
        prop("rock_formation", -30f, 0f, 8f, 40f, false, "rock");
        prop("rock_formation", 31f, 0f, 52f, 110f, false, "rock");
        prop("crystal_cluster", 24f, 0f, 54f, 0f, false, "ore");
        oreNodes.add(props.get(props.size() - 1));
        interact("ore_outpost", "ore", "Mine cobalt crystal", 24f, h(24f, 54f) + 0.8f, 54f, 3.0f);
    }

    // ------------------------------------------------------------------ Dawn Expanse

    private void buildDawnExpanse() {
        Rng rnd = new Rng(9001);
        for (int i = 0; i < 46; i++) {
            float x = 40f + rnd.nextFloat() * 190f;
            float z = -230f + rnd.nextFloat() * 190f;
            if (h(x, z) < TerrainField.WATER_LEVEL + 1.5f) {
                continue;
            }
            float[] n = new float[3];
            terrain.normal(x, z, n);
            if (n[1] < 0.82f) {
                continue;
            }
            prop("alien_tree", x, -0.12f, z, rnd.nextFloat() * 360f, false, "tree");
        }
        for (int i = 0; i < 16; i++) {
            float x = 30f + rnd.nextFloat() * 220f;
            float z = -250f + rnd.nextFloat() * 210f;
            if (h(x, z) > TerrainField.WATER_LEVEL + 1.2f) {
                prop("rock_formation", x, -0.3f, z, rnd.nextFloat() * 360f, false, "rock");
            }
        }
        // Survey beacon on a Dawn Expanse hill.
        float bx = 128f, bz = -158f;
        prop("beacon_post", bx, -0.05f, bz, 0f, false, "beacon");
        light(bx, h(bx, bz) + 2.75f, bz, 0.45f, 0.9f, 1.0f, 2.6f, 14f, true);
        interact("beacon_dawn", "beacon", "Survey the Dawn Expanse", bx, h(bx, bz) + 1.2f, bz, 2.8f);
        prop("crystal_cluster", 62f, -0.25f, -66f, 20f, false, "ore");
        oreNodes.add(props.get(props.size() - 1));
        interact("ore_dawn", "ore", "Mine cobalt crystal", 62f, h(62f, -66f) + 0.8f, -66f, 3.0f);
        enemySpawn("sentinel", 96f, -120f, 140f);
        enemySpawn("sentinel", 150f, -180f, 30f);
        enemySpawn("wisp", 78f, -96f, 0f);
    }

    // ------------------------------------------------------------------ Cobalt Flats

    private void buildCobaltFlats() {
        Rng rnd = new Rng(4711);
        // Crystal clusters along the terraces and shore.
        int placed = 0;
        for (int i = 0; i < 80 && placed < 16; i++) {
            float ang = rnd.nextFloat() * 360f;
            float rad = 30f + rnd.nextFloat() * 95f;
            float x = TerrainField.LAKE_X + (float) Math.cos(Math.toRadians(ang)) * rad;
            float z = TerrainField.LAKE_Z + (float) Math.sin(Math.toRadians(ang)) * rad;
            float hh = h(x, z);
            if (hh < TerrainField.WATER_LEVEL + 0.1f) {
                continue;
            }
            float[] n = new float[3];
            terrain.normal(x, z, n);
            if (n[1] < 0.72f) {
                continue;
            }
            prop("crystal_cluster", x, -0.15f, z, rnd.nextFloat() * 360f, false, "ore");
            Prop p = props.get(props.size() - 1);
            oreNodes.add(p);
            if (placed < 7) {
                light(p.x, p.y + 1.6f, p.z, 0.25f, 0.85f, 1.0f, 1.6f, 13f, true);
            }
            if (placed < 5) {
                interact("ore_cobalt_" + placed, "ore", "Mine cobalt crystal", p.x, p.y + 0.8f, p.z, 3.2f);
            }
            placed++;
        }
        for (int i = 0; i < 14; i++) {
            float ang = rnd.nextFloat() * 360f;
            float rad = 84f + rnd.nextFloat() * 70f;
            float x = TerrainField.LAKE_X + (float) Math.cos(Math.toRadians(ang)) * rad;
            float z = TerrainField.LAKE_Z + (float) Math.sin(Math.toRadians(ang)) * rad;
            if (h(x, z) > TerrainField.WATER_LEVEL + 0.6f && terrain.outpostDistance(x, z) > 70f) {
                prop("rock_formation", x, -0.35f, z, rnd.nextFloat() * 360f, false, "rock");
            }
        }
        // Survey beacon on the western rim of the lake.
        float bx = -244f, bz = -64f;
        prop("beacon_post", bx, -0.05f, bz, 0f, false, "beacon");
        light(bx, h(bx, bz) + 2.75f, bz, 0.45f, 0.9f, 1.0f, 2.6f, 14f, true);
        interact("beacon_cobalt", "beacon", "Survey the Cobalt Flats", bx, h(bx, bz) + 1.2f, bz, 2.8f);
        enemySpawn("sentinel", -128f, -70f, 90f);
        enemySpawn("sentinel", -196f, -128f, 200f);
        enemySpawn("wisp", -150f, 10f, 0f);
        enemySpawn("wisp", -210f, -20f, 0f);
    }

    // ------------------------------------------------------------------ Meridian Wreck

    private void buildWreck() {
        float wx = 122f, wz = 186f;
        float wy = h(wx, wz) + 0.2f;
        Prop wreck = prop("freighter_wreck", wx, wy, wz, 38f, true, "wreck");
        light(wx + 7.5f, wy + 4.0f, wz - 6.0f, 1.0f, 0.45f, 0.14f, 2.6f, 15f, true);
        light(wx - 5.0f, wy + 5.0f, wz + 2.0f, 0.4f, 0.85f, 1.0f, 1.8f, 12f, true);
        for (int i = 0; i < 12; i++) {
            Rng r = new Rng(700 + i);
            float ang = r.nextFloat() * 360f;
            float dist = 18f + r.nextFloat() * 34f;
            float x = wx + (float) Math.cos(Math.toRadians(ang)) * dist;
            float z = wz + (float) Math.sin(Math.toRadians(ang)) * dist;
            if (h(x, z) < TerrainField.WATER_LEVEL + 0.5f || terrain.canyonMask(x, z) < 0.05f) {
                continue;
            }
            if (i % 3 == 0) {
                prop("crystal_cluster", x, -0.15f, z, r.nextFloat() * 360f, false, "ore");
                oreNodes.add(props.get(props.size() - 1));
            } else if (i % 3 == 1) {
                prop("rock_formation", x, -0.3f, z, r.nextFloat() * 360f, false, "rock");
            } else {
                prop("alien_tree", x, -0.1f, z, r.nextFloat() * 360f, false, "tree");
            }
        }
        float bx = 132f, bz = 246f;
        prop("beacon_post", bx, -0.05f, bz, 0f, false, "beacon");
        light(bx, h(bx, bz) + 2.75f, bz, 1.0f, 0.6f, 0.3f, 2.6f, 15f, true);
        interact("beacon_wreck", "beacon", "Survey the Meridian Wreck", bx, h(bx, bz) + 1.2f, bz, 2.8f);
        interact("ore_wreck", "ore", "Mine cobalt crystal", wx + 14f, h(wx + 14f, wz - 8f) + 0.8f, wz - 8f, 3.4f);
        prop("crystal_cluster", wx + 14f, -0.15f, wz - 8f, 40f, false, "ore");
        oreNodes.add(props.get(props.size() - 1));
        enemySpawn("sentinel", wx - 12f, wz - 10f, 40f);
        enemySpawn("sentinel", wx + 10f, wz + 16f, 210f);
        enemySpawn("sentinel", wx - 20f, wz + 22f, 140f);
        enemySpawn("wisp", wx + 2f, wz - 18f, 0f);
        enemySpawn("wisp", wx - 16f, wz + 6f, 0f);
    }

    // ------------------------------------------------------------------ Monolith Basin

    private void buildMonolithBasin() {
        float cx = Regions.MONOLITH_BASIN.centerX, cz = Regions.MONOLITH_BASIN.centerZ;
        int count = 8;
        for (int i = 0; i < count; i++) {
            double ang = i * (2.0 * Math.PI / count) + 0.25;
            float x = cx + (float) Math.cos(ang) * 24f;
            float z = cz + (float) Math.sin(ang) * 24f;
            float yaw = (float) Math.toDegrees(ang) + 90f;
            prop("monolith", x, -0.05f, z, yaw, false, "monolith");
            light(x, h(x, z) + 3.6f, z, 0.2f, 0.8f, 1.0f, 1.9f, 12f, true);
        }
        prop("monolith_arch", cx, -0.1f, cz - 26f, 0f, false, "monolith");
        // Central altar: crystal cluster on a low plinth.
        prop("crystal_cluster", cx, 0.05f, cz, 30f, false, "shrine");
        interact("shrine", "shrine", "Attune with the Monolith", cx, h(cx, cz) + 1.4f, cz, 4.2f);
        light(cx, h(cx, cz) + 2.8f, cz, 0.25f, 0.85f, 1.0f, 3.0f, 20f, true);
        Rng rnd = new Rng(31337);
        for (int i = 0; i < 10; i++) {
            double ang = rnd.nextFloat() * Math.PI * 2.0;
            float rad = 36f + rnd.nextFloat() * 28f;
            float x = cx + (float) Math.cos(ang) * rad;
            float z = cz + (float) Math.sin(ang) * rad;
            prop("rock_formation", x, -0.35f, z, rnd.nextFloat() * 360f, false, "rock");
        }
        enemySpawn("sentinel", cx + 8f, cz + 10f, 200f);
        enemySpawn("sentinel", cx - 10f, cz - 8f, 30f);
        enemySpawn("sentinel", cx + 16f, cz - 16f, 260f);
        enemySpawn("wisp", cx - 14f, cz + 14f, 0f);
        enemySpawn("wisp", cx + 4f, cz - 20f, 0f);
    }

    private void enemySpawn(String kind, float x, float z, float yaw) {
        enemySpawns.add(new EnemySpawn(kind, x, h(x, z), z, yaw));
    }

    // ------------------------------------------------------------------ global scattering

    /** Adds generic world dressing (rocks, alien trees) away from the authored landmarks. */
    private void addEnemySpawns() {
        // Outpost outskirts: a few patrolling sentinels outside the settlement.
        enemySpawn("sentinel", -34f, 48f, 60f);
        enemySpawn("sentinel", 36f, 58f, 240f);
        enemySpawn("wisp", 28f, 12f, 0f);
        enemySpawn("wisp", -28f, 30f, 0f);
    }
}
