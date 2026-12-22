package com.codyedwin.aurora.assetgen;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.core.math.Noise;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Procedural geometry builder producing grouped primitives (one per material) with positions,
 * normals, tangents and world-scaled UVs. Supports a transform stack plus boxes, rotated boxes,
 * cylinders, cones, struts between points, ellipsoids, domes, tori and noise-displaced rocks.
 */
final class Geo {
    private static final class FloatList {
        float[] data = new float[256];
        int size;

        void add(float v) {
            if (size == data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            data[size++] = v;
        }

        float[] toArray() {
            return java.util.Arrays.copyOf(data, size);
        }
    }

    private static final class IntList {
        int[] data = new int[256];
        int size;

        void add(int v) {
            if (size == data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            data[size++] = v;
        }

        int[] toArray() {
            return java.util.Arrays.copyOf(data, size);
        }
    }

    private static final class PB {
        final FloatList pos = new FloatList();
        final FloatList nrm = new FloatList();
        final FloatList tan = new FloatList();
        final FloatList uv = new FloatList();
        final IntList idx = new IntList();
        final Integer bone;
        final IntList joints = new IntList();
        final FloatList weights = new FloatList();
        int vertexCount;

        PB(Integer bone) {
            this.bone = bone;
        }

        void vertex(Matrix4 xf, float x, float y, float z, float nx, float ny, float nz, float tx, float ty, float tz, float tw, float u, float v) {
            Vector3 p = new Vector3(x, y, z).mul(xf);
            pos.add(p.x);
            pos.add(p.y);
            pos.add(p.z);
            Vector3 n = new Vector3(nx, ny, nz).rot(xf).nor();
            nrm.add(n.x);
            nrm.add(n.y);
            nrm.add(n.z);
            Vector3 t = new Vector3(tx, ty, tz).rot(xf).nor();
            tan.add(t.x);
            tan.add(t.y);
            tan.add(t.z);
            tan.add(tw);
            uv.add(u);
            uv.add(v);
            if (bone != null) {
                joints.add(bone);
                joints.add(0);
                joints.add(0);
                joints.add(0);
                weights.add(1f);
                weights.add(0f);
                weights.add(0f);
                weights.add(0f);
            }
            vertexCount++;
        }

        int tri(int a, int b, int c) {
            idx.add(a);
            idx.add(b);
            idx.add(c);
            return 0;
        }
    }

    private final Map<Long, PB> groups = new LinkedHashMap<>();
    private int currentBone = -1;
    private final Deque<Matrix4> stack = new ArrayDeque<>();
    private Matrix4 xf = new Matrix4();
    private final Matrix4 identity = new Matrix4();
    float uvScale = 0.5f;

    private PB pb(int material) {
        long key = ((long) material << 32) | (currentBone + 1L);
        return groups.computeIfAbsent(key, k -> new PB(currentBone < 0 ? null : currentBone));
    }

    /** Binds subsequently generated vertices to a skeleton joint index (rigid skinning). */
    void bind(int boneIndex) {
        currentBone = boneIndex;
    }

    /** Stops skinning subsequent geometry. */
    void unbind() {
        currentBone = -1;
    }

    // ------------------------------------------------------------------ transform stack

    void reset() {
        xf.idt();
        stack.clear();
    }

    void push() {
        stack.push(new Matrix4(xf));
    }

    void pop() {
        xf = stack.pop();
    }

    void setIdentity() {
        xf.idt();
    }

    void translate(float x, float y, float z) {
        xf.translate(x, y, z);
    }

    void rotateY(float deg) {
        xf.rotate(Vector3.Y, deg);
    }

    void rotateX(float deg) {
        xf.rotate(Vector3.X, deg);
    }

    void rotateZ(float deg) {
        xf.rotate(Vector3.Z, deg);
    }

    void scale(float sx, float sy, float sz) {
        xf.scale(sx, sy, sz);
    }

    // ------------------------------------------------------------------ primitives

    /** Axis-aligned box centered at the local origin. */
    void box(float sx, float sy, float sz, int mat) {
        PB pb = pb(mat);
        float hx = sx * 0.5f, hy = sy * 0.5f, hz = sz * 0.5f;
        // +Z
        quad(pb, -hx, -hy, hz, hx, -hy, hz, hx, hy, hz, -hx, hy, hz, 0, 0, 1, 1, 0, 0, 1);
        // -Z
        quad(pb, hx, -hy, -hz, -hx, -hy, -hz, -hx, hy, -hz, hx, hy, -hz, 0, 0, -1, -1, 0, 0, 1);
        // +X
        quad(pb, hx, -hy, hz, hx, -hy, -hz, hx, hy, -hz, hx, hy, hz, 1, 0, 0, 0, 0, -1, 1);
        // -X
        quad(pb, -hx, -hy, -hz, -hx, -hy, hz, -hx, hy, hz, -hx, hy, -hz, -1, 0, 0, 0, 0, 1, 1);
        // +Y
        quad(pb, -hx, hy, hz, hx, hy, hz, hx, hy, -hz, -hx, hy, -hz, 0, 1, 0, 1, 0, 0, 0, 1);
        // -Y
        quad(pb, -hx, -hy, -hz, hx, -hy, -hz, hx, -hy, hz, -hx, -hy, hz, 0, -1, 0, 1, 0, 0, 0, 1);
    }

    /** Box with its center at the given local-coordinate position (applied through the transform stack). */
    void boxAt(float x, float y, float z, float sx, float sy, float sz, int mat) {
        push();
        translate(x, y, z);
        box(sx, sy, sz, mat);
        pop();
    }

    void boxRot(float x, float y, float z, float sx, float sy, float sz, float yawDeg, float pitchDeg, float rollDeg, int mat) {
        push();
        translate(x, y, z);
        rotateY(yawDeg);
        rotateX(pitchDeg);
        rotateZ(rollDeg);
        box(sx, sy, sz, mat);
        pop();
    }

    private void quad(PB pb, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3,
                      float nx, float ny, float nz, float tx, float ty, float tz, float... uvs) {
        int base = pb.vertexCount;
        float[] px = {x0, x1, x2, x3};
        float[] py = {y0, y1, y2, y3};
        float[] pz = {z0, z1, z2, z3};
        // Tangent (tx,ty,tz) defines U; bitangent = cross(normal, tangent) defines V.
        float bx = ny * tz - nz * ty;
        float by = nz * tx - nx * tz;
        float bz = nx * ty - ny * tx;
        for (int i = 0; i < 4; i++) {
            float u = (px[i] * tx + py[i] * ty + pz[i] * tz) * uvScale;
            float v = (px[i] * bx + py[i] * by + pz[i] * bz) * uvScale;
            pb.vertex(xf, px[i], py[i], pz[i], nx, ny, nz, tx, ty, tz, 1f, u, v);
        }
        pb.tri(base, base + 1, base + 2);
        pb.tri(base, base + 2, base + 3);
    }

    /** Cylinder/cone along +Y from y=0 to y=height with bottom radius r0 and top radius r1. */
    void cylY(float r0, float r1, float height, int seg, int mat, boolean capTop, boolean capBottom) {
        PB pb = pb(mat);
        float slope = (r0 - r1) / Math.max(height, 1e-5f);
        int ringBase = pb.vertexCount;
        for (int i = 0; i <= seg; i++) {
            float a = (float) (i * 2.0 * Math.PI / seg);
            float sx = (float) Math.sin(a);
            float cz = (float) Math.cos(a);
            float nx = sx, ny = slope, nz = cz;
            float nlen = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            nx /= nlen;
            ny /= nlen;
            nz /= nlen;
            float tx = cz, tz = -sx;
            float u = a * (r0 + r1) * 0.5f * uvScale;
            pb.vertex(xf, sx * r0, 0f, cz * r0, nx, ny, nz, tx, 0f, tz, 1f, u, 0f);
            pb.vertex(xf, sx * r1, height, cz * r1, nx, ny, nz, tx, 0f, tz, 1f, u, height * uvScale);
        }
        for (int i = 0; i < seg; i++) {
            int a = ringBase + i * 2;
            int b = a + 1;
            int c = a + 2;
            int d = a + 3;
            pb.tri(a, c, b);
            pb.tri(b, c, d);
        }
        if (capTop && r1 > 1e-5f) {
            cap(pb, r1, height, 1f, seg);
        }
        if (capBottom && r0 > 1e-5f) {
            cap(pb, r0, 0f, -1f, seg);
        }
    }

    private void cap(PB pb, float r, float y, float dir, int seg) {
        int center = pb.vertexCount;
        pb.vertex(xf, 0f, y, 0f, 0f, dir, 0f, 1f, 0f, 0f, 1f, 0f, 0f);
        int start = pb.vertexCount;
        for (int i = 0; i <= seg; i++) {
            float a = (float) (i * 2.0 * Math.PI / seg);
            float sx = (float) Math.sin(a);
            float cz = (float) Math.cos(a);
            pb.vertex(xf, sx * r, y, cz * r, 0f, dir, 0f, 1f, 0f, 0f, 1f, sx * r * uvScale, cz * r * uvScale);
        }
        for (int i = 0; i < seg; i++) {
            if (dir > 0) {
                pb.tri(center, start + i, start + i + 1);
            } else {
                pb.tri(center, start + i + 1, start + i);
            }
        }
    }

    void cylYAt(float x, float y, float z, float r0, float r1, float height, int seg, int mat, boolean capTop, boolean capBottom) {
        push();
        translate(x, y, z);
        cylY(r0, r1, height, seg, mat, capTop, capBottom);
        pop();
    }

    private final Matrix4 tmpMat = new Matrix4();
    private final Quaternion tmpQuat = new Quaternion();
    private final Vector3 tmpDir = new Vector3();
    private final Vector3 tmpUp = new Vector3(0f, 1f, 0f);

    /** Straight strut (cylinder) between two points in the current model-space coordinates. */
    void strut(float x0, float y0, float z0, float x1, float y1, float z1, float r0, float r1, int seg, int mat) {
        // Compute the world position of both endpoints (through the current transform stack).
        Vector3 a = new Vector3(x0, y0, z0).mul(xf);
        Vector3 b = new Vector3(x1, y1, z1).mul(xf);
        tmpDir.set(b).sub(a);
        float len = tmpDir.len();
        if (len < 1e-5f) {
            return;
        }
        tmpDir.scl(1f / len);
        tmpQuat.setFromCross(tmpUp, tmpDir);
        tmpQuat.nor();
        // Remove the current transform: work directly in world/model space.
        Matrix4 saved = xf;
        xf = identity;
        push();
        setIdentity();
        translate(a.x, a.y, a.z);
        tmpMat.set(tmpQuat);
        xf.mul(tmpMat);
        cylY(r0, r1, len, seg, mat, true, true);
        pop();
        xf = saved;
    }

    /** Ellipsoid centred at the local origin. */
    void ellipsoid(float r, float sx, float sy, float sz, int seg, int rings, int mat) {
        PB pb = pb(mat);
        int base = pb.vertexCount;
        for (int y = 0; y <= rings; y++) {
            double lat = -Math.PI / 2.0 + Math.PI * y / rings;
            float cl = (float) Math.cos(lat), sl = (float) Math.sin(lat);
            for (int x = 0; x <= seg; x++) {
                double lon = 2.0 * Math.PI * x / seg;
                float so = (float) Math.sin(lon), co = (float) Math.cos(lon);
                float px = cl * so * r * sx, py = sl * r * sy, pz = cl * co * r * sz;
                float nx = cl * so / sx, ny = sl / sy, nz = cl * co / sz;
                float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                nx /= nl; ny /= nl; nz /= nl;
                float tx = co, ty = 0f, tz = -so;
                pb.vertex(xf, px, py, pz, nx, ny, nz, tx, ty, tz, 1f, (float) lon * r * uvScale, (float) lat * r * uvScale);
            }
        }
        for (int y = 0; y < rings; y++) {
            for (int x = 0; x < seg; x++) {
                int a = base + y * (seg + 1) + x;
                int b = a + seg + 1;
                pb.tri(a, a + 1, b);
                pb.tri(a + 1, b + 1, b);
            }
        }
    }

    void sphereAt(float x, float y, float z, float r, int seg, int rings, int mat, float sx, float sy, float sz) {
        push();
        translate(x, y, z);
        ellipsoid(r, sx, sy, sz, seg, rings, mat);
        pop();
    }

    /** Upper hemisphere dome with base at y=0 (radius r). */
    void dome(float r, int seg, int rings, int mat) {
        PB pb = pb(mat);
        int base = pb.vertexCount;
        for (int y = 0; y <= rings; y++) {
            double lat = Math.PI * 0.5 * y / rings;
            float cl = (float) Math.cos(lat), sl = (float) Math.sin(lat);
            for (int x = 0; x <= seg; x++) {
                double lon = 2.0 * Math.PI * x / seg;
                float so = (float) Math.sin(lon), co = (float) Math.cos(lon);
                pb.vertex(xf, cl * so * r, sl * r, cl * co * r, cl * so, sl, cl * co, co, 0f, -so, 1f, (float) (lon * r * uvScale), (float) (lat * r * uvScale));
            }
        }
        for (int y = 0; y < rings; y++) {
            for (int x = 0; x < seg; x++) {
                int a = base + y * (seg + 1) + x;
                int b = a + seg + 1;
                pb.tri(a, a + 1, b);
                pb.tri(a + 1, b + 1, b);
            }
        }
    }

    void domeAt(float x, float y, float z, float r, int seg, int rings, int mat) {
        push();
        translate(x, y, z);
        dome(r, seg, rings, mat);
        pop();
    }

    /** Torus around the Y axis centred at the local origin. */
    void torusY(float majorR, float minorR, int segMajor, int segMinor, int mat) {
        PB pb = pb(mat);
        int base = pb.vertexCount;
        for (int i = 0; i <= segMajor; i++) {
            double th = 2.0 * Math.PI * i / segMajor;
            float st = (float) Math.sin(th), ct = (float) Math.cos(th);
            for (int j = 0; j <= segMinor; j++) {
                double ph = 2.0 * Math.PI * j / segMinor;
                float sp = (float) Math.sin(ph), cp = (float) Math.cos(ph);
                float rr = majorR + minorR * cp;
                float nx = cp * st, ny = sp, nz = cp * ct;
                pb.vertex(xf, rr * st, minorR * sp, rr * ct, nx, ny, nz, ct, 0f, -st, 1f,
                        (float) (th * majorR * uvScale), (float) (ph * minorR * uvScale));
            }
        }
        for (int i = 0; i < segMajor; i++) {
            for (int j = 0; j < segMinor; j++) {
                int a = base + i * (segMinor + 1) + j;
                int b = a + segMinor + 1;
                pb.tri(a, b, a + 1);
                pb.tri(a + 1, b, b + 1);
            }
        }
    }

    void torusYAt(float x, float y, float z, float majorR, float minorR, int segMajor, int segMinor, int mat) {
        push();
        translate(x, y, z);
        torusY(majorR, minorR, segMajor, segMinor, mat);
        pop();
    }

    /** Noise-displaced ellipsoid rock/asteroid centred at the local origin. */
    void rock(float r, float squashY, int seed, int mat, int seg, int rings) {
        PB pb = pb(mat);
        int base = pb.vertexCount;
        for (int y = 0; y <= rings; y++) {
            double lat = -Math.PI / 2.0 + Math.PI * y / rings;
            float cl = (float) Math.cos(lat), sl = (float) Math.sin(lat);
            for (int x = 0; x <= seg; x++) {
                double lon = 2.0 * Math.PI * x / seg;
                float so = (float) Math.sin(lon), co = (float) Math.cos(lon);
                float dx = cl * so, dy = sl, dz = cl * co;
                float n1 = Noise.fbm3(dx * 1.6f + seed * 0.13f, dy * 1.6f, dz * 1.6f + seed * 0.07f, 4, 2f, 0.5f, seed);
                float n2 = Noise.fbm3(dx * 4.3f, dy * 4.3f + seed * 0.3f, dz * 4.3f, 3, 2.2f, 0.5f, seed + 17);
                float rr = r * (1f + 0.38f * n1 + 0.14f * n2);
                float px = dx * rr, py = dy * rr * squashY, pz = dz * rr;
                // Approximate normal from the displaced surface gradient via radial direction.
                float nx = dx, ny = dy / squashY, nz = dz;
                float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                nx /= nl; ny /= nl; nz /= nl;
                pb.vertex(xf, px, py, pz, nx, ny, nz, co, 0f, -so, 1f, (float) lon * r * uvScale * 0.5f, (float) lat * r * uvScale * 0.5f);
            }
        }
        for (int y = 0; y < rings; y++) {
            for (int x = 0; x < seg; x++) {
                int a = base + y * (seg + 1) + x;
                int b = a + seg + 1;
                pb.tri(a, a + 1, b);
                pb.tri(a + 1, b + 1, b);
            }
        }
    }

    void rockAt(float x, float y, float z, float r, float squashY, int seed, int mat, int seg, int rings) {
        push();
        translate(x, y, z);
        rock(r, squashY, seed, mat, seg, rings);
        pop();
    }

    // ------------------------------------------------------------------ output

    List<GlbWriter.Prim> build() {
        List<GlbWriter.Prim> out = new ArrayList<>();
        for (Map.Entry<Long, PB> e : groups.entrySet()) {
            PB g = e.getValue();
            if (g.vertexCount == 0) {
                continue;
            }
            GlbWriter.Prim p = new GlbWriter.Prim();
            p.positions = g.pos.toArray();
            p.normals = g.nrm.toArray();
            p.tangents = g.tan.toArray();
            p.uvs = g.uv.toArray();
            p.indices = g.idx.toArray();
            p.material = (int) (e.getKey() >>> 32);
            if (g.bone != null) {
                p.joints = g.joints.toArray();
                p.weights = g.weights.toArray();
            }
            out.add(p);
        }
        return out;
    }

    /** Transform a point by the current stack (helper for model builders placing lights/attachments). */
    Vector3 point(float x, float y, float z) {
        return new Vector3(x, y, z).mul(xf);
    }
}
