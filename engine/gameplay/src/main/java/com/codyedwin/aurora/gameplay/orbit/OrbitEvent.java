package com.codyedwin.aurora.gameplay.orbit;

/** One-shot event emitted by {@link OrbitSimulation} for audio, FX and HUD feedback. */
public final class OrbitEvent {
    public enum Type { SHOT, HIT_RAIDER, KILL, SHARED_HIT, ENEMY_SHOT, PLAYER_HIT, HIT_ASTEROID, HIT_STATION, DOCK, PLAYER_DIED }

    public Type type;
    public float x, y, z;
    public float nx, ny, nz;
    public float value;
    public int a, b;
    public String text;

    public static OrbitEvent at(Type type, float x, float y, float z) {
        OrbitEvent e = new OrbitEvent();
        e.type = type;
        e.x = x;
        e.y = y;
        e.z = z;
        return e;
    }
}
