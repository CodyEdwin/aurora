package com.codyedwin.aurora.core.math;

import com.badlogic.gdx.math.Vector3;

/** Axis-aligned bounding box (min/max representation). */
public final class Aabb {
    public float minX;
    public float minY;
    public float minZ;
    public float maxX;
    public float maxY;
    public float maxZ;

    public Aabb() {
        setEmpty();
    }

    public Aabb(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        set(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public void setEmpty() {
        minX = minY = minZ = Float.POSITIVE_INFINITY;
        maxX = maxY = maxZ = Float.NEGATIVE_INFINITY;
    }

    public Aabb set(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
        return this;
    }

    public Aabb set(Aabb other) {
        return set(other.minX, other.minY, other.minZ, other.maxX, other.maxY, other.maxZ);
    }

    public Aabb setCenter(float cx, float cy, float cz, float halfX, float halfY, float halfZ) {
        return set(cx - halfX, cy - halfY, cz - halfZ, cx + halfX, cy + halfY, cz + halfZ);
    }

    public boolean isEmpty() {
        return minX > maxX || minY > maxY || minZ > maxZ;
    }

    public Aabb expand(float x, float y, float z) {
        if (x < minX) minX = x;
        if (y < minY) minY = y;
        if (z < minZ) minZ = z;
        if (x > maxX) maxX = x;
        if (y > maxY) maxY = y;
        if (z > maxZ) maxZ = z;
        return this;
    }

    public Aabb expand(Vector3 p) {
        return expand(p.x, p.y, p.z);
    }

    public Aabb expand(Aabb o) {
        expand(o.minX, o.minY, o.minZ);
        expand(o.maxX, o.maxY, o.maxZ);
        return this;
    }

    public Aabb grow(float margin) {
        minX -= margin;
        minY -= margin;
        minZ -= margin;
        maxX += margin;
        maxY += margin;
        maxZ += margin;
        return this;
    }

    public boolean intersects(Aabb o) {
        return minX <= o.maxX && maxX >= o.minX
                && minY <= o.maxY && maxY >= o.minY
                && minZ <= o.maxZ && maxZ >= o.minZ;
    }

    public boolean contains(float x, float y, float z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public boolean contains(Vector3 p) {
        return contains(p.x, p.y, p.z);
    }

    public void center(Vector3 out) {
        out.set((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, (minZ + maxZ) * 0.5f);
    }

    public void extents(Vector3 out) {
        out.set((maxX - minX) * 0.5f, (maxY - minY) * 0.5f, (maxZ - minZ) * 0.5f);
    }

    public float halfDiagonal() {
        float ex = (maxX - minX) * 0.5f;
        float ey = (maxY - minY) * 0.5f;
        float ez = (maxZ - minZ) * 0.5f;
        return (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
    }

    /** Squared distance from a point to the box (0 when inside). */
    public float distanceSquared(float x, float y, float z) {
        float dx = Math.max(Math.max(minX - x, 0f), x - maxX);
        float dy = Math.max(Math.max(minY - y, 0f), y - maxY);
        float dz = Math.max(Math.max(minZ - z, 0f), z - maxZ);
        return dx * dx + dy * dy + dz * dz;
    }

    public float distanceSquared(Vector3 p) {
        return distanceSquared(p.x, p.y, p.z);
    }

    /**
     * Slab ray test. Returns the entry distance along the ray (0 if the origin is inside) when the
     * ray hits within {@code maxDistance}, otherwise -1.
     */
    public float intersectRay(Vector3 origin, Vector3 dir, float maxDistance) {
        float tmin = 0f;
        float tmax = maxDistance;
        for (int axis = 0; axis < 3; axis++) {
            float o = axis == 0 ? origin.x : axis == 1 ? origin.y : origin.z;
            float d = axis == 0 ? dir.x : axis == 1 ? dir.y : dir.z;
            float lo = axis == 0 ? minX : axis == 1 ? minY : minZ;
            float hi = axis == 0 ? maxX : axis == 1 ? maxY : maxZ;
            if (Math.abs(d) < 1e-8f) {
                if (o < lo || o > hi) {
                    return -1f;
                }
                continue;
            }
            float inv = 1f / d;
            float t0 = (lo - o) * inv;
            float t1 = (hi - o) * inv;
            if (t0 > t1) {
                float tmp = t0;
                t0 = t1;
                t1 = tmp;
            }
            if (t0 > tmin) tmin = t0;
            if (t1 < tmax) tmax = t1;
            if (tmin > tmax) {
                return -1f;
            }
        }
        return tmin;
    }

    public Aabb copy() {
        return new Aabb(minX, minY, minZ, maxX, maxY, maxZ);
    }

    @Override
    public String toString() {
        return "Aabb[" + minX + "," + minY + "," + minZ + " .. " + maxX + "," + maxY + "," + maxZ + "]";
    }
}
