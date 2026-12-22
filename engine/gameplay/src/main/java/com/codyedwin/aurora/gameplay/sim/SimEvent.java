package com.codyedwin.aurora.gameplay.sim;

/**
 * One-shot simulation event consumed by the presentation layer (FX, audio, HUD). Events are plain
 * mutable objects owned by the simulation and valid only until the next update; consumers copy
 * whatever they need. Fields are interpreted per {@link Type}:
 * <ul>
 *   <li>SHOT/ALT_SHOT: x,y,z = muzzle, nx,ny,nz = aim direction, value = spread degrees</li>
 *   <li>HIT_WORLD: x,y,z = impact, nx,ny,nz = surface normal, a = 1 when an ore node was struck</li>
 *   <li>HIT_ENEMY: x,y,z = impact, value = damage, a = enemy index, b = 1 when critical</li>
 *   <li>ENEMY_DIED: position, a = enemy type ordinal, b = enemy index</li>
 *   <li>ENEMY_ATTACK: x,y,z = attack origin, value = damage, a = 1 ranged / 0 miss, b = enemy index</li>
 *   <li>PLAYER_HIT: position = player eye, value = damage, a = 1 ranged</li>
 *   <li>PICKUP: position, a = item ordinal, value = amount</li>
 *   <li>MINE_TICK: position of the ore node, value = remaining integrity 0..1</li>
 *   <li>INTERACT/QUEST_UPDATE: text = human readable message</li>
 *   <li>LEVEL_UP: a = new level; FOOTSTEP/JUMP/LAND/DASH: position + value (impact speed)</li>
 * </ul>
 */
public final class SimEvent {
    public enum Type {
        SHOT, ALT_SHOT, DRY_FIRE, RELOAD_START, RELOAD_END,
        HIT_WORLD, HIT_ENEMY, ENEMY_DIED, ENEMY_ATTACK, ENEMY_SPOT,
        PLAYER_HIT, PLAYER_DIED, PICKUP,
        MINE_TICK, ORE_DEPLETED, INTERACT,
        QUEST_UPDATE, LEVEL_UP, VICTORY,
        JUMP, LAND, DASH, FOOTSTEP
    }

    public Type type;
    public float x, y, z;
    public float nx, ny, nz;
    public float value;
    public int a, b;
    public String text;

    public static SimEvent at(Type type, float x, float y, float z) {
        SimEvent e = new SimEvent();
        e.type = type;
        e.x = x;
        e.y = y;
        e.z = z;
        return e;
    }

    public static SimEvent text(Type type, String text) {
        SimEvent e = new SimEvent();
        e.type = type;
        e.text = text;
        return e;
    }
}
