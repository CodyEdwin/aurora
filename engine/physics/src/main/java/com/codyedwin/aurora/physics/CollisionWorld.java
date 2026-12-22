package com.codyedwin.aurora.physics;

import com.badlogic.gdx.math.Vector3;
import java.util.ArrayList;
import java.util.List;

/**
 * Static collision world: analytic height field + oriented boxes. Provides world ray casts
 * (weapons, scanner, placement), character ground queries and horizontal capsule-vs-box push-out
 * with sliding and step-up support.
 */
public final class CollisionWorld {
    private final HeightSampler terrain;
    private final List<Obb> boxes = new ArrayList<>();
    private final float[] local = new float[2];
    private final float[] world = new float[2];

    public CollisionWorld(HeightSampler terrain) {
        this.terrain = terrain;
    }

    public HeightSampler terrain() {
        return terrain;
    }

    public void addBox(Obb box) {
        boxes.add(box);
    }

    public List<Obb> boxes() {
        return boxes;
    }

    public void clearBoxes() {
        boxes.clear();
    }

    // ------------------------------------------------------------------ ray casts

    public boolean raycast(Vector3 origin, Vector3 dir, float maxDist, RayHit out) {
        out.reset();
        raycastTerrain(origin, dir, maxDist, out);
        float best = out.hit ? out.t : maxDist;
        for (int i = 0; i < boxes.size(); i++) {
            Obb b = boxes.get(i);
            float t = rayBox(origin, dir, b);
            if (t >= 0f && t < best) {
                best = t;
                out.hit = true;
                out.t = t;
                out.kind = 2;
                out.boxIndex = i;
                out.point.set(origin).mulAdd(dir, t);
                computeBoxNormal(b, out.point, out.normal);
            }
        }
        return out.hit;
    }

    /** Directional light style shadow-free visibility check (used by AI line of sight). */
    public boolean lineOfSight(Vector3 from, Vector3 to) {
        Vector3 d = new Vector3(to).sub(from);
        float len = d.len();
        if (len < 1e-3f) {
            return true;
        }
        d.scl(1f / len);
        RayHit hit = new RayHit();
        raycast(from, d, len, hit);
        return !hit.hit || hit.t > len - 0.1f;
    }

    private void raycastTerrain(Vector3 origin, Vector3 dir, float maxDist, RayHit out) {
        float step = 0.45f;
        float t = 0.05f;
        float prevT = 0f;
        float prevDiff = origin.y - terrain.height(origin.x, origin.z);
        if (prevDiff < 0f) {
            return; // starting below terrain
        }
        while (t <= maxDist) {
            float x = origin.x + dir.x * t;
            float y = origin.y + dir.y * t;
            float z = origin.z + dir.z * t;
            float diff = y - terrain.height(x, z);
            if (diff <= 0f) {
                // Bisect between prevT and t.
                float lo = prevT, hi = t;
                for (int i = 0; i < 10; i++) {
                    float mid = (lo + hi) * 0.5f;
                    float my = origin.y + dir.y * mid;
                    float mh = terrain.height(origin.x + dir.x * mid, origin.z + dir.z * mid);
                    if (my - mh <= 0f) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                float ht = (lo + hi) * 0.5f;
                out.hit = true;
                out.t = ht;
                out.kind = 1;
                out.boxIndex = -1;
                out.point.set(origin).mulAdd(dir, ht);
                float e = 0.6f;
                float hL = terrain.height(out.point.x - e, out.point.z);
                float hR = terrain.height(out.point.x + e, out.point.z);
                float hD = terrain.height(out.point.x, out.point.z - e);
                float hU = terrain.height(out.point.x, out.point.z + e);
                out.normal.set(hL - hR, 2f * e, hD - hU).nor();
                return;
            }
            prevT = t;
            prevDiff = diff;
            t += Math.max(step, Math.abs(diff) * 0.25f);
        }
    }

    /** Ray vs yaw-oriented box; returns entry distance or -1. */
    private float rayBox(Vector3 o, Vector3 d, Obb b) {
        float ox = o.x - b.cx, oy = o.y - b.cy, oz = o.z - b.cz;
        // To local space (inverse yaw).
        float lox = ox * b.cos - oz * b.sin;
        float loz = ox * b.sin + oz * b.cos;
        float ldx = d.x * b.cos - d.z * b.sin;
        float ldz = d.x * b.sin + d.z * b.cos;
        float tmin = 0f, tmax = Float.MAX_VALUE;
        float[] os = {lox, oy, loz};
        float[] ds = {ldx, d.y, ldz};
        float[] hs = {b.hx, b.hy, b.hz};
        for (int a = 0; a < 3; a++) {
            if (Math.abs(ds[a]) < 1e-7f) {
                if (os[a] < -hs[a] || os[a] > hs[a]) {
                    return -1f;
                }
                continue;
            }
            float inv = 1f / ds[a];
            float t0 = (-hs[a] - os[a]) * inv;
            float t1 = (hs[a] - os[a]) * inv;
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

    private void computeBoxNormal(Obb b, Vector3 p, Vector3 out) {
        float lx = (p.x - b.cx) * b.cos - (p.z - b.cz) * b.sin;
        float ly = p.y - b.cy;
        float lz = (p.x - b.cx) * b.sin + (p.z - b.cz) * b.cos;
        float dx = Math.abs(Math.abs(lx) - b.hx);
        float dy = Math.abs(Math.abs(ly) - b.hy);
        float dz = Math.abs(Math.abs(lz) - b.hz);
        float nx = 0, ny = 0, nz = 0;
        if (dx <= dy && dx <= dz) {
            nx = Math.signum(lx);
        } else if (dy <= dz) {
            ny = Math.signum(ly);
        } else {
            nz = Math.signum(lz);
        }
        // Local normal to world (rotate by +yaw).
        out.set(nx * b.cos + nz * b.sin, ny, -nx * b.sin + nz * b.cos).nor();
    }

    // ------------------------------------------------------------------ character helpers

    private final List<Obb> nearby = new ArrayList<>();

    private void gatherNearby(float x, float z, float radius, float feetY, float height) {
        nearby.clear();
        for (Obb b : boxes) {
            float ex = b.hx + b.hz + radius + 0.5f;
            float dx = x - b.cx, dz = z - b.cz;
            if (dx * dx + dz * dz > ex * ex) {
                continue;
            }
            if (b.maxY() < feetY - 0.01f || b.minY() > feetY + height) {
                continue;
            }
            nearby.add(b);
        }
    }

    /**
     * Highest walkable surface under a character capsule footprint. Box tops count as ground when
     * they are at or below {@code feetY + stepHeight}.
     */
    public float groundHeight(float x, float z, float feetY, float radius, float stepHeight) {
        float ground = terrain.height(x, z);
        for (Obb b : boxes) {
            if (b.maxY() > feetY + stepHeight || b.maxY() < ground) {
                continue;
            }
            // Circle vs box footprint in local space (expanded by a fraction of the radius).
            b.toLocal(x, z, local);
            float ex = b.hx + radius * 0.55f;
            float ez = b.hz + radius * 0.55f;
            if (Math.abs(local[0]) <= ex && Math.abs(local[1]) <= ez) {
                ground = Math.max(ground, b.maxY());
            }
        }
        return ground;
    }

    /**
     * Resolves horizontal capsule-vs-box penetration by pushing {@code position} out along the
     * shallowest axis (sliding). Call after applying horizontal movement. Returns true when pushed.
     */
    public boolean resolveHorizontal(Vector3 position, float radius, float height) {
        boolean collided = false;
        gatherNearby(position.x, position.z, radius, position.y, height);
        for (int iter = 0; iter < 3; iter++) {
            boolean any = false;
            for (Obb b : nearby) {
                // Step-up: if the box top is just above the feet, allow walking onto it.
                if (b.maxY() - position.y <= 0.55f && b.maxY() - position.y > 0f) {
                    continue;
                }
                if (b.minY() >= position.y + height || b.maxY() <= position.y + 0.05f) {
                    continue;
                }
                b.toLocal(position.x, position.z, local);
                float ex = b.hx + radius;
                float ez = b.hz + radius;
                float lx = local[0], lz = local[1];
                if (Math.abs(lx) >= ex || Math.abs(lz) >= ez) {
                    continue; // outside expanded box (corner rounding is approximated by the square)
                }
                // Push out along the axis of least penetration.
                float penX = ex - Math.abs(lx);
                float penZ = ez - Math.abs(lz);
                if (penX < penZ) {
                    lx += Math.signum(lx == 0 ? 1f : lx) * penX;
                } else {
                    lz += Math.signum(lz == 0 ? 1f : lz) * penZ;
                }
                b.toWorld(lx, lz, world);
                position.x = world[0];
                position.z = world[1];
                any = true;
                collided = true;
            }
            if (!any) {
                break;
            }
        }
        return collided;
    }

    /** True if a point is inside any box (used for quick trigger/pickup validation). */
    public boolean pointInBox(float x, float y, float z) {
        for (Obb b : boxes) {
            if (y < b.minY() || y > b.maxY()) {
                continue;
            }
            b.toLocal(x, z, local);
            if (Math.abs(local[0]) <= b.hx && Math.abs(local[1]) <= b.hz) {
                return true;
            }
        }
        return false;
    }
}
