package com.codyedwin.aurora.world;

import com.codyedwin.aurora.core.math.Noise;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.render.gl.GpuMesh;
import java.util.HashMap;
import java.util.Map;

/**
 * Deterministic instanced grass clumps around the camera. Placement is hashed per world grid cell
 * (stable while walking) and cached grass-coverage values avoid re-evaluating the splat field.
 */
public final class GrassField {
    private final TerrainField field;
    private final Map<Long, Float> weightCache = new HashMap<>();
    private float renderRadius = 38f;
    private float cellSize = 1.7f;
    public int lastCount;

    public GrassField(TerrainField field) {
        this.field = field;
    }

    public void setRenderRadius(float renderRadius) {
        this.renderRadius = renderRadius;
    }

    private float cachedGrass(float x, float z) {
        int ix = (int) Math.floor(x / 4f);
        int iz = (int) Math.floor(z / 4f);
        long key = ((long) ix << 32) ^ (iz & 0xFFFFFFFFL);
        Float cached = weightCache.get(key);
        if (cached == null) {
            if (weightCache.size() > 60000) {
                weightCache.clear();
            }
            cached = field.grassWeight(ix * 4f + 2f, iz * 4f + 2f);
            weightCache.put(key, cached);
        }
        return cached;
    }

    /** Adds grass instances to the scene's foliage batch. */
    public void populate(RenderScene scene, GpuMesh grassQuad, RenderScene.GpuTextureRef atlas, float camX, float camY, float camZ) {
        RenderScene.FoliageBatch batch = scene.foliage(grassQuad, atlas);
        int minIx = (int) Math.floor((camX - renderRadius) / cellSize);
        int maxIx = (int) Math.floor((camX + renderRadius) / cellSize);
        int minIz = (int) Math.floor((camZ - renderRadius) / cellSize);
        int maxIz = (int) Math.floor((camZ + renderRadius) / cellSize);
        int count = 0;
        float r2 = renderRadius * renderRadius;
        for (int iz = minIz; iz <= maxIz; iz++) {
            for (int ix = minIx; ix <= maxIx; ix++) {
                // Two clumps per cell (main + offset companion) for a dense, non-gridded look.
                for (int layer = 0; layer < 2; layer++) {
                    int h = Noise.hash(ix, iz, 0x51F3 + layer * 7919);
                    float jx = (h & 0xFFFF) / 65535f;
                    float jz = ((h >>> 16) & 0xFFFF) / 65535f;
                    float x = (ix + jx) * cellSize;
                    float z = (iz + jz) * cellSize;
                    float dx = x - camX, dz = z - camZ;
                    float d2 = dx * dx + dz * dz;
                    if (d2 > r2) {
                        continue;
                    }
                    float g0 = cachedGrass(x, z);
                    if (g0 < 0.42f) {
                        continue;
                    }
                    // Thin out toward the edge of the grass radius.
                    float edge = 1f - Math.max(0f, (float) Math.sqrt(d2) / renderRadius - 0.72f) / 0.28f;
                    int h2 = Noise.hash(ix, iz, 0x9E37 + layer * 104729);
                    if (((h2 & 0xFFFF) / 65535f) > g0 * edge * 1.15f) {
                        continue;
                    }
                    // Skip the outpost concrete apron and anything underwater.
                    if (field.outpostDistance(x, z) < 54f || field.hasWater(x, z)) {
                        continue;
                    }
                    float y = field.height(x, z);
                    float yaw = ((h2 >>> 16) & 0xFFFF) / 65535f * 6.2831853f;
                    float height = 0.55f + ((h & 0xFF) / 255f) * 0.65f;
                    float width = 1.15f + (((h >>> 8) & 0xFF) / 255f) * 0.95f;
                    float phase = ((h2 >>> 8) & 0xFF) / 255f * 6.2831853f;
                    // Colour variation: teal to olive, with occasional dry yellow clumps.
                    float tone = ((h >>> 24) & 0xFF) / 255f;
                    float r = 0.78f + tone * 0.32f;
                    float g = 0.84f + (1f - tone) * 0.26f;
                    float b = 0.72f + tone * 0.2f;
                    if ((h2 & 0x1F) == 3) {
                        r = 1.12f;
                        g = 1.0f;
                        b = 0.62f;
                    }
                    batch.add(x, y - 0.04f, z, height, (float) Math.cos(yaw), (float) Math.sin(yaw), width, phase, r, g, b, 1f);
                    count++;
                }
            }
        }
        lastCount = count;
    }
}
