package com.codyedwin.aurora.render;

import java.util.LinkedHashMap;
import java.util.Map;

/** Per-frame render statistics (draw calls, geometry counts and named pass timings). */
public final class RenderStats {
    private int drawCalls;
    private int instances;
    private int triangles;
    private int vertices;
    private int shadowDrawCalls;
    private int visibleObjects;
    private int culledObjects;
    private int lightCount;
    private final Map<String, Float> passMillis = new LinkedHashMap<>();
    private final Map<String, Integer> counters = new LinkedHashMap<>();

    public void beginFrame() {
        drawCalls = 0;
        instances = 0;
        triangles = 0;
        vertices = 0;
        shadowDrawCalls = 0;
        visibleObjects = 0;
        culledObjects = 0;
        lightCount = 0;
        passMillis.clear();
        counters.clear();
    }

    public void addDraw(int triangleCount, int vertexOrIndexCount, int instanceCount) {
        drawCalls++;
        instances += Math.max(1, instanceCount);
        triangles += triangleCount * Math.max(1, instanceCount);
        vertices += vertexOrIndexCount * Math.max(1, instanceCount);
    }

    public void addShadowDraw(int triangleCount) {
        shadowDrawCalls++;
        triangles += triangleCount;
    }

    public void pass(String name, float millis) {
        passMillis.merge(name, millis, Float::sum);
    }

    public void count(String key, int delta) {
        counters.merge(key, delta, Integer::sum);
    }

    public int drawCalls() {
        return drawCalls;
    }

    public int instances() {
        return instances;
    }

    public int triangles() {
        return triangles;
    }

    public int vertices() {
        return vertices;
    }

    public int shadowDrawCalls() {
        return shadowDrawCalls;
    }

    public int visibleObjects() {
        return visibleObjects;
    }

    public void setVisibleObjects(int visible) {
        this.visibleObjects = visible;
    }

    public int culledObjects() {
        return culledObjects;
    }

    public void setCulledObjects(int culled) {
        this.culledObjects = culled;
    }

    public int lightCount() {
        return lightCount;
    }

    public void setLightCount(int lightCount) {
        this.lightCount = lightCount;
    }

    public Map<String, Float> passMillis() {
        return passMillis;
    }

    public Map<String, Integer> counters() {
        return counters;
    }

    public String summary() {
        return "draws=" + drawCalls + " inst=" + instances + " tris=" + triangles + " shadowDraws=" + shadowDrawCalls
                + " lights=" + lightCount + " visible=" + visibleObjects + " culled=" + culledObjects;
    }
}
