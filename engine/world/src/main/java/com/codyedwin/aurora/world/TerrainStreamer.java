package com.codyedwin.aurora.world;

import com.badlogic.gdx.utils.Disposable;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.render.gl.GpuMesh;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Streams terrain chunks around the camera: selects LODs by distance, builds missing meshes with a
 * per-frame budget and evicts chunks that have been out of range for a while.
 */
public final class TerrainStreamer implements Disposable {
    public static final int CHUNK_SIZE = 64;
    public static final int[] SEGMENTS = {40, 20, 10};
    public static final float[] LOD_DISTANCES = {110f, 215f, Float.MAX_VALUE};

    private static final class Entry {
        final GpuMesh[] lods = new GpuMesh[3];
        int lastUsedFrame;
        float centerY = Float.NaN;
    }

    private final TerrainField field;
    private final Map<Long, Entry> entries = new HashMap<>();
    private float viewDistance = 345f;
    private int frame;
    private int builtThisFrame;
    public int buildBudget = 3;
    public int lastLoadedChunks;
    public int lastDrawnChunks;
    public int lastTriangles;

    // Reusable nearest-first candidate list (insertion-sorted on distance while filling).
    private int[] candCx = new int[512];
    private int[] candCz = new int[512];
    private float[] candDist = new float[512];
    private int candCount;

    public TerrainStreamer(TerrainField field) {
        this.field = field;
    }

    public void setViewDistance(float viewDistance) {
        this.viewDistance = viewDistance;
    }

    public void setBuildBudget(int budget) {
        this.buildBudget = budget;
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    /**
     * Updates streaming and appends visible chunk meshes to the scene. Missing chunks are built
     * nearest-first within {@link #buildBudget} so the area around the player appears before the
     * horizon, and a chunk's centre height is cached once per entry instead of resampled per frame.
     */
    public void update(float camX, float camZ, RenderScene scene) {
        frame++;
        builtThisFrame = 0;
        int minCx = (int) Math.floor((camX - viewDistance) / CHUNK_SIZE);
        int maxCx = (int) Math.floor((camX + viewDistance) / CHUNK_SIZE);
        int minCz = (int) Math.floor((camZ - viewDistance) / CHUNK_SIZE);
        int maxCz = (int) Math.floor((camZ + viewDistance) / CHUNK_SIZE);
        candCount = 0;
        // Collect chunks in range, keeping the list sorted by distance from the camera.
        for (int cz = minCz; cz <= maxCz; cz++) {
            for (int cx = minCx; cx <= maxCx; cx++) {
                float centerX = cx * CHUNK_SIZE + CHUNK_SIZE * 0.5f;
                float centerZ = cz * CHUNK_SIZE + CHUNK_SIZE * 0.5f;
                float dx = centerX - camX, dz = centerZ - camZ;
                float dist = (float) Math.sqrt(dx * dx + dz * dz);
                if (dist > viewDistance + CHUNK_SIZE * 0.3f) {
                    continue;
                }
                float worldD = (float) Math.sqrt(centerX * centerX + centerZ * centerZ);
                if (worldD > TerrainField.WORLD_RADIUS + CHUNK_SIZE) {
                    continue;
                }
                addCandidate(cx, cz, dist);
            }
        }
        int drawn = 0;
        int tris = 0;
        for (int ci = 0; ci < candCount; ci++) {
            int cx = candCx[ci];
            int cz = candCz[ci];
            float dist = candDist[ci];
            float centerX = cx * CHUNK_SIZE + CHUNK_SIZE * 0.5f;
            float centerZ = cz * CHUNK_SIZE + CHUNK_SIZE * 0.5f;
            int lod = dist < LOD_DISTANCES[0] ? 0 : dist < LOD_DISTANCES[1] ? 1 : 2;
            long key = key(cx, cz);
            Entry e = entries.get(key);
            if (e == null) {
                e = new Entry();
                entries.put(key, e);
            }
            e.lastUsedFrame = frame;
            if (Float.isNaN(e.centerY)) {
                e.centerY = field.height(centerX, centerZ);
            }
            if (e.lods[lod] == null) {
                if (builtThisFrame < buildBudget) {
                    e.lods[lod] = TerrainChunk.build(field, cx, cz, CHUNK_SIZE, SEGMENTS[lod], 6f);
                    builtThisFrame++;
                } else {
                    lod = firstAvailable(e);
                    if (lod < 0) {
                        continue;
                    }
                }
            }
            GpuMesh mesh = e.lods[lod];
            RenderScene.TerrainDraw td = new RenderScene.TerrainDraw();
            td.mesh = mesh;
            td.centerX = centerX;
            td.centerZ = centerZ;
            td.centerY = e.centerY;
            scene.terrain.add(td);
            drawn++;
            tris += mesh.triangleCount();
        }
        lastDrawnChunks = drawn;
        lastTriangles = tris;
        lastLoadedChunks = entries.size();
        // Evict chunks unused for a while.
        if (frame % 30 == 0) {
            Iterator<Map.Entry<Long, Entry>> it = entries.entrySet().iterator();
            while (it.hasNext()) {
                Entry e = it.next().getValue();
                if (frame - e.lastUsedFrame > 240) {
                    for (int i = 0; i < 3; i++) {
                        if (e.lods[i] != null) {
                            e.lods[i].dispose();
                        }
                    }
                    it.remove();
                }
            }
        }
    }

    /** Inserts a candidate into the reusable arrays, keeping them sorted by ascending distance. */
    private void addCandidate(int cx, int cz, float dist) {
        if (candCount == candCx.length) {
            int cap = candCx.length * 2;
            candCx = java.util.Arrays.copyOf(candCx, cap);
            candCz = java.util.Arrays.copyOf(candCz, cap);
            candDist = java.util.Arrays.copyOf(candDist, cap);
        }
        int pos = candCount;
        while (pos > 0 && candDist[pos - 1] > dist) {
            candCx[pos] = candCx[pos - 1];
            candCz[pos] = candCz[pos - 1];
            candDist[pos] = candDist[pos - 1];
            pos--;
        }
        candCx[pos] = cx;
        candCz[pos] = cz;
        candDist[pos] = dist;
        candCount++;
    }

    private static int firstAvailable(Entry e) {
        for (int i = 0; i < 3; i++) {
            if (e.lods[i] != null) {
                return i;
            }
        }
        return -1;
    }

    /** Number of chunks that still miss a mesh at their ideal LOD (for loading screens/tests). */
    public int pendingChunks(float camX, float camZ) {
        int pending = 0;
        int minCx = (int) Math.floor((camX - viewDistance) / CHUNK_SIZE);
        int maxCx = (int) Math.floor((camX + viewDistance) / CHUNK_SIZE);
        int minCz = (int) Math.floor((camZ - viewDistance) / CHUNK_SIZE);
        int maxCz = (int) Math.floor((camZ + viewDistance) / CHUNK_SIZE);
        for (int cz = minCz; cz <= maxCz; cz++) {
            for (int cx = minCx; cx <= maxCx; cx++) {
                float centerX = cx * CHUNK_SIZE + CHUNK_SIZE * 0.5f;
                float centerZ = cz * CHUNK_SIZE + CHUNK_SIZE * 0.5f;
                float dist = (float) Math.sqrt((centerX - camX) * (centerX - camX) + (centerZ - camZ) * (centerZ - camZ));
                if (dist > viewDistance) {
                    continue;
                }
                int lod = dist < LOD_DISTANCES[0] ? 0 : dist < LOD_DISTANCES[1] ? 1 : 2;
                Entry e = entries.get(key(cx, cz));
                if (e == null || e.lods[lod] == null) {
                    pending++;
                }
            }
        }
        return pending;
    }

    @Override
    public void dispose() {
        for (Entry e : entries.values()) {
            for (int i = 0; i < 3; i++) {
                if (e.lods[i] != null) {
                    e.lods[i].dispose();
                }
            }
        }
        entries.clear();
    }
}
