package com.codyedwin.aurora.core.math;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

/**
 * View frustum extracted from a view-projection matrix (Gribb-Hartmann plane extraction) with AABB,
 * sphere and point culling helpers.
 */
public final class Frustum {
    /** Six planes, each (nx, ny, nz, d) with normals pointing inside the frustum. */
    private final float[] planes = new float[24];
    private final Vector3 tmp = new Vector3();

    public Frustum() {
    }

    public Frustum(Matrix4 viewProjection) {
        set(viewProjection);
    }

    /** Extracts the frustum planes from a view-projection matrix. */
    public Frustum set(Matrix4 vp) {
        float[] m = vp.val;
        // Rows of the column-major matrix (row r, col c) = m[c * 4 + r]
        float r0x = m[0], r0y = m[4], r0z = m[8], r0w = m[12];
        float r1x = m[1], r1y = m[5], r1z = m[9], r1w = m[13];
        float r2x = m[2], r2y = m[6], r2z = m[10], r2w = m[14];
        float r3x = m[3], r3y = m[7], r3z = m[11], r3w = m[15];
        setPlane(0, r3x + r0x, r3y + r0y, r3z + r0z, r3w + r0w); // left
        setPlane(1, r3x - r0x, r3y - r0y, r3z - r0z, r3w - r0w); // right
        setPlane(2, r3x + r1x, r3y + r1y, r3z + r1z, r3w + r1w); // bottom
        setPlane(3, r3x - r1x, r3y - r1y, r3z - r1z, r3w - r1w); // top
        setPlane(4, r3x + r2x, r3y + r2y, r3z + r2z, r3w + r2w); // near
        setPlane(5, r3x - r2x, r3y - r2y, r3z - r2z, r3w - r2w); // far
        return this;
    }

    private void setPlane(int index, float a, float b, float c, float d) {
        float inv = 1f / (float) Math.sqrt(a * a + b * b + c * c);
        int o = index * 4;
        planes[o] = a * inv;
        planes[o + 1] = b * inv;
        planes[o + 2] = c * inv;
        planes[o + 3] = d * inv;
    }

    public float[] plane(int index) {
        return planes;
    }

    public float planeDistance(int index, float x, float y, float z) {
        int o = index * 4;
        return planes[o] * x + planes[o + 1] * y + planes[o + 2] * z + planes[o + 3];
    }

    public boolean containsPoint(float x, float y, float z) {
        for (int i = 0; i < 6; i++) {
            if (planeDistance(i, x, y, z) < 0f) {
                return false;
            }
        }
        return true;
    }

    public boolean intersectsSphere(float x, float y, float z, float radius) {
        for (int i = 0; i < 6; i++) {
            if (planeDistance(i, x, y, z) < -radius) {
                return false;
            }
        }
        return true;
    }

    public boolean intersectsSphere(Vector3 center, float radius) {
        return intersectsSphere(center.x, center.y, center.z, radius);
    }

    /** Conservative AABB test (false only when the box is fully outside at least one plane). */
    public boolean intersectsAabb(Aabb box) {
        for (int i = 0; i < 6; i++) {
            int o = i * 4;
            float nx = planes[o];
            float ny = planes[o + 1];
            float nz = planes[o + 2];
            // Positive vertex: the corner of the box furthest along the plane normal.
            float px = nx >= 0f ? box.maxX : box.minX;
            float py = ny >= 0f ? box.maxY : box.minY;
            float pz = nz >= 0f ? box.maxZ : box.minZ;
            tmp.set(px, py, pz);
            if (planeDistance(i, tmp.x, tmp.y, tmp.z) < 0f) {
                return false;
            }
        }
        return true;
    }
}
