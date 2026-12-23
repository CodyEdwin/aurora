package com.codyedwin.aurora.game;

import com.badlogic.gdx.math.Matrix4;
import com.codyedwin.aurora.core.math.Noise;
import com.codyedwin.aurora.core.math.Rng;
import com.codyedwin.aurora.physics.CollisionWorld;
import com.codyedwin.aurora.render.QualitySettings;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.world.GrassField;
import com.codyedwin.aurora.world.TerrainField;
import com.codyedwin.aurora.world.TerrainProfile;
import com.codyedwin.aurora.world.TerrainStreamer;
import com.codyedwin.aurora.world.WorldLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Renders Vesper Frontier: streams terrain chunks, draws placed props, grass, the cobalt lake,
 * flickering lights (nearest to the camera) and ambient particles (embers + dust motes).
 */
public final class SurfaceScene {
    public final TerrainProfile profile;
    public final TerrainField terrain;
    public final WorldLayout layout;
    public final CollisionWorld collision;
    public final TerrainStreamer streamer;
    public final GrassField grass;
    private final Matrix4 tmp = new Matrix4();
    private final List<WorldLayout.LightSpec> sorted = new ArrayList<>();
    private float time;
    public String onlyModel = null;
    public boolean drawGrass = true;
    public boolean drawAmbientParticles = true;
    public float grassRadius = 38f;
    /** Ambient particle budget: dust mote count and ember density around nearby lights. */
    public int ambientParticles = 48;
    /** Static props farther than this from the camera are not submitted (meters). */
    public float propDrawDistance = 1000f;
    /**
     * Sandbox presentation: the layout's static Aurora-7 on the pad is hidden because the world's
     * player-built ships are parked there instead (see SurfaceSession#populateSandbox).
     */
    public boolean hideLandingShip;
    /** Elapsed presentation time (seconds), drives gentle hover bob for parked ships. */
    public float elapsed() {
        return time;
    }
    // Instrumentation: last populate() CPU split (nanoseconds) for on-device telemetry.
    public long lastPopulateNanos;
    public long lastStreamerNanos;
    public long lastGrassNanos;

    /**
     * Applies the graphics quality budget to world density: grass scatter radius and ambient
     * particle counts. Called at startup and whenever the player switches preset from the menu.
     */
    public void applyQuality(QualitySettings quality) {
        grassRadius = Math.max(0f, quality.grassRadius);
        ambientParticles = Math.max(0, quality.ambientParticles);
        drawGrass = grassRadius > 0.5f;
        drawAmbientParticles = ambientParticles > 0;
        propDrawDistance = Math.max(40f, quality.propDrawDistance);
        streamer.setViewDistance(Math.max(96f, quality.viewDistance));
        streamer.setBuildBudget(Math.max(1, quality.terrainBuildBudget));
    }

    public SurfaceScene(int seed, CollisionWorld externalCollision) {
        this.profile = TerrainProfile.VESPER;
        this.terrain = new TerrainField(seed);
        this.collision = externalCollision != null ? externalCollision : new CollisionWorld(terrain::height);
        this.layout = new WorldLayout(terrain);
        layout.buildColliders(this.collision);
        this.streamer = new TerrainStreamer(terrain);
        this.grass = new GrassField(terrain);
    }

    /** v0.8: builds the procedural surface world described by a seeded {@link TerrainProfile}. */
    public SurfaceScene(TerrainProfile profile, CollisionWorld externalCollision) {
        this.profile = profile != null ? profile : TerrainProfile.VESPER;
        if (this.profile.frontier) {
            this.terrain = new TerrainField(this.profile.seed, this.profile);
            this.collision = externalCollision != null ? externalCollision : new CollisionWorld(terrain::height);
            this.layout = new WorldLayout(terrain, true, this.profile.layoutSeed, this.profile.rawWeights,
                    this.profile.enemyCount);
        } else {
            int seed = this.profile.seed != 0 ? this.profile.seed : 1867;
            this.terrain = new TerrainField(seed);
            this.collision = externalCollision != null ? externalCollision : new CollisionWorld(terrain::height);
            this.layout = new WorldLayout(terrain);
        }
        layout.buildColliders(this.collision);
        this.streamer = new TerrainStreamer(terrain);
        this.grass = new GrassField(terrain);
    }

    public void populate(Content content, RenderScene scene, float dt) {
        long tStart = System.nanoTime();
        time += dt;
        float camX = scene.camera.position.x;
        float camY = scene.camera.position.y;
        float camZ = scene.camera.position.z;
        streamer.update(camX, camZ, scene);
        lastStreamerNanos = System.nanoTime() - tStart;
        if (profile.frontier) {
            // Seeded frontier biome palette drives the sky/fog atmosphere.
            scene.environment.surfaceSkyTintR = profile.skyTintR;
            scene.environment.surfaceSkyTintG = profile.skyTintG;
            scene.environment.surfaceSkyTintB = profile.skyTintB;
            scene.environment.fogDensity = 0.0022f * profile.fogBoost;
            scene.environment.fogMaxOpacity = 0.93f;
        }

        // Props (distance-culled so models with no nearby instance drop out of every pass).
        float propLimitSq = propDrawDistance * propDrawDistance;
        for (WorldLayout.Prop p : layout.props) {
            if (hideLandingShip && "starship_aurora".equals(p.model)) {
                continue;
            }
            if (onlyModel != null && !p.model.equals(onlyModel)) {
                continue;
            }
            float pdx = p.x - camX, pdz = p.z - camZ;
            if (onlyModel == null && pdx * pdx + pdz * pdz > propLimitSq) {
                continue;
            }
            tmp.idt().translate(p.x, p.y, p.z).rotate(com.badlogic.gdx.math.Vector3.Y, p.yaw).scl(p.scale);
            scene.draw(content.model(p.model), tmp);
        }

        // Grass.
        long tGrass = System.nanoTime();
        if (drawGrass) {
            grass.setRenderRadius(grassRadius);
            grass.populate(scene, content.grassQuad, content.grassAtlasRef, camX, camY, camZ);
        }
        lastGrassNanos = System.nanoTime() - tGrass;

        // Liquid surface (authored cobalt lake on Vesper; seeded basin on ocean worlds; none on dry worlds).
        if (terrain.hasWater && terrain.lakeRadius > 1f) {
            RenderScene.WaterDraw w = new RenderScene.WaterDraw();
            w.transform.idt().translate(terrain.lakeCenterX, TerrainField.WATER_LEVEL, terrain.lakeCenterZ).scl(360f, 1f, 360f);
            if (profile.frontier) {
                w.deepR = profile.waterR;
                w.deepG = profile.waterG;
                w.deepB = profile.waterB;
            } else {
                w.deepR = 0.015f;
                w.deepG = 0.075f;
                w.deepB = 0.11f;
            }
            w.absorption = 0.42f;
            w.waveStrength = 0.32f;
            scene.water.add(w);
        }

        // Nearest lights (up to the shader budget) with subtle flicker.
        sorted.clear();
        sorted.addAll(layout.lights);
        sorted.sort(Comparator.comparingDouble(l -> {
            float dx = l.x - camX, dy = l.y - camY, dz = l.z - camZ;
            return dx * dx + dy * dy + dz * dz;
        }));
        int lightBudget = Math.min(sorted.size(), Math.min(scene.pointLights.size() + 18, 20));
        for (int i = 0; i < lightBudget; i++) {
            WorldLayout.LightSpec l = sorted.get(i);
            float dx = l.x - camX, dz = l.z - camZ;
            if (dx * dx + dz * dz > 150f * 150f) {
                break;
            }
            float flicker = 1f;
            if (l.flicker) {
                float phase = l.x * 0.37f + l.z * 0.23f;
                flicker = 0.82f + 0.12f * (float) Math.sin(time * 9.3f + phase) + 0.07f * (float) Math.sin(time * 23.1f + phase * 2.3f);
            }
            scene.pointLights.add(new RenderScene.PointLight().set(l.x, l.y, l.z, l.r, l.g, l.b, l.intensity * flicker, l.range));
        }

        if (drawAmbientParticles) {
            addEmbers(scene, camX, camY, camZ);
            addDust(scene, camX, camY, camZ);
        }
        lastPopulateNanos = System.nanoTime() - tStart;
    }

    private void addEmbers(RenderScene scene, float camX, float camY, float camZ) {
        RenderScene.ParticleBatch add = scene.particles(true);
        int perLight = Math.max(1, ambientParticles / 5);
        for (int li = 0; li < Math.min(sorted.size(), 8); li++) {
            WorldLayout.LightSpec l = sorted.get(li);
            float dx = l.x - camX, dz = l.z - camZ;
            if (dx * dx + dz * dz > 70f * 70f) {
                continue;
            }
            for (int i = 0; i < perLight; i++) {
                float seed = li * 31f + i * 7.7f;
                float cycle = 2.6f + (i % 4) * 0.6f;
                float age = ((time + seed * 0.37f) % cycle) / cycle;
                float ang = seed + age * 3.2f;
                float rad = 0.15f + age * 0.7f + (i % 3) * 0.12f;
                float x = l.x + (float) Math.cos(ang) * rad;
                float z = l.z + (float) Math.sin(ang) * rad;
                float y = l.y - 0.15f + age * 2.3f;
                float fade = (1f - age) * Math.min(1f, age * 8f);
                add.add(x, y, z, 0.085f * (0.6f + 0.6f * fade), l.r * 2.6f, l.g * 1.9f, l.b * 1.2f, 0.85f * fade, 1f, 1f, seed, 0f);
            }
        }
    }

    private void addDust(RenderScene scene, float camX, float camY, float camZ) {
        RenderScene.ParticleBatch alpha = scene.particles(false);
        for (int i = 0; i < ambientParticles; i++) {
            Rng rnd = new Rng(5000 + i);
            float bx = rnd.range(-11f, 11f);
            float by = rnd.range(-4f, 6f);
            float bz = rnd.range(-11f, 11f);
            float drift = time * rnd.range(0.08f, 0.22f);
            float x = camX + ((bx + drift) % 22f + 22f) % 22f - 11f;
            float y = camY + by + (float) Math.sin(time * 0.4f + i) * 0.4f;
            float z = camZ + ((bz - drift * 0.6f) % 22f + 22f) % 22f - 11f;
            float tw = 0.55f + 0.45f * (float) Math.sin(time * 1.3f + i * 2.1f);
            float pr = profile.frontier ? 0.55f + profile.accentR * 0.85f : 1.25f;
            float pg = profile.frontier ? 0.55f + profile.accentG * 0.85f : 1.0f;
            float pb = profile.frontier ? 0.55f + profile.accentB * 0.85f : 0.72f;
            alpha.add(x, y, z, 0.06f + (i % 4) * 0.02f, pr, pg, pb, 0.32f * tw, 1f, 0f, i * 1.3f, 0.4f);
        }
    }

    /** Pulsing cyan motes around the monolith ring and crystal clusters (called by gameplay ambience if desired). */
    public float noiseAt(float x, float z, int seed) {
        return Noise.fbm2(x, z, 3, 2f, 0.5f, seed);
    }
}
