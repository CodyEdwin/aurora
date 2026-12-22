package com.codyedwin.aurora.gameplay.rpg;

import com.badlogic.gdx.math.Vector3;

/**
 * Flat serialisable save-game payload (JSON via {@link SaveCodec}). Kept as public fields so
 * LibGDX's reflection JSON serialiser round-trips it without custom serializers.
 */
public final class SaveData {
    public int version = 1;
    // Player transform.
    public float px, py, pz, yaw, pitch;
    // Stats.
    public int level, xp, skillPoints;
    public float health, maxHealth, shield, maxShield, energy, maxEnergy;
    // Weapon.
    public int ammoMagazine, ammoReserve;
    // Inventory (indexed by ItemType ordinal; ItemType has 5 entries).
    public int[] items = new int[ItemType.values().length];
    // Quests.
    public int questIndex;
    public int[][] questProgress = new int[0][];
    // World state.
    public String[] usedInteractables = new String[0];
    public String[] oreIds = new String[0];
    public float[] oreIntegrity = new float[0];
    public boolean[] enemyDead = new boolean[0];
    public float[] enemyHp = new float[0];
    public float playTime;
}
