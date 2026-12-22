package com.codyedwin.aurora.gameplay.combat;

import com.badlogic.gdx.math.Vector3;

/** Result of a weapon / mining / scanner ray query. Reused by {@link WeaponSystem} to avoid garbage. */
public final class HitResult {
    /** 0 none, 1 world, 2 enemy, 3 ore node. */
    public int kind;
    public boolean hit;
    public float t;
    public final Vector3 point = new Vector3();
    public final Vector3 normal = new Vector3(0f, 1f, 0f);
    /** Index into the owning system: enemy index or ore-node index (-1 for world hits). */
    public int index = -1;
    /** True when the hit was a weak-point (Wisp core / Sentinel head). */
    public boolean crit;

    public void reset() {
        kind = 0;
        hit = false;
        t = Float.MAX_VALUE;
        index = -1;
        crit = false;
        normal.set(0f, 1f, 0f);
    }
}
