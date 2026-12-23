package com.codyedwin.aurora.gameplay.orbit;

/**
 * Lightweight target view shared between the orbit HUD / firing logic and a multiplayer world
 * (see {@link OrbitSimulation#setExternalTargets}). In shared worlds the authoritative hit points
 * live in the host's {@code SandboxWorld}; the simulation only detects aim-cone hits and emits
 * {@link OrbitEvent.Type#SHARED_HIT}.
 */
public final class OrbitTarget {
    public int id;
    public float x, y, z;
    /** Facing heading in the flight convention (yaw 0 = -Z, positive = +X). */
    public float yawDeg;
    public float hp, maxHp = 42f;
    public boolean alive = true;

    public OrbitTarget(int id) {
        this.id = id;
    }
}
