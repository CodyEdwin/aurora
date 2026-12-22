package com.codyedwin.aurora.physics;

/** Oriented box collider (yaw rotation around Y) used for buildings, props and the starship. */
public final class Obb {
    public final float cx;
    public final float cy;
    public final float cz;
    public final float hx;
    public final float hy;
    public final float hz;
    /** Yaw rotation in radians (box local +Z rotated toward +X for positive yaw). */
    public final float yaw;
    public final float cos;
    public final float sin;
    public String tag = "";

    public Obb(float cx, float cy, float cz, float sx, float sy, float sz, float yawDeg) {
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        this.hx = sx * 0.5f;
        this.hy = sy * 0.5f;
        this.hz = sz * 0.5f;
        this.yaw = (float) Math.toRadians(yawDeg);
        this.cos = (float) Math.cos(yaw);
        this.sin = (float) Math.sin(yaw);
    }

    public float minY() {
        return cy - hy;
    }

    public float maxY() {
        return cy + hy;
    }

    /** Converts a world-space XZ point into box-local coordinates (x right, z forward). */
    public void toLocal(float x, float z, float[] out) {
        float dx = x - cx;
        float dz = z - cz;
        // Rotation by -yaw: rotateY(yaw) maps local +Z to (sin(yaw), cos(yaw)); inverse maps world delta.
        out[0] = dx * cos - dz * sin;
        out[1] = dx * sin + dz * cos;
    }

    public void toWorld(float lx, float lz, float[] out) {
        out[0] = cx + lx * cos + lz * sin;
        out[1] = cz - lx * sin + lz * cos;
    }
}
