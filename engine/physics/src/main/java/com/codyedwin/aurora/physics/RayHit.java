package com.codyedwin.aurora.physics;

import com.badlogic.gdx.math.Vector3;

/** Result of a world ray cast. */
public final class RayHit {
    public boolean hit;
    public float t;
    public final Vector3 point = new Vector3();
    public final Vector3 normal = new Vector3(0f, 1f, 0f);
    /** 0 = none, 1 = terrain, 2 = box. */
    public int kind;
    public int boxIndex = -1;

    public void reset() {
        hit = false;
        t = Float.MAX_VALUE;
        kind = 0;
        boxIndex = -1;
        normal.set(0f, 1f, 0f);
    }
}
