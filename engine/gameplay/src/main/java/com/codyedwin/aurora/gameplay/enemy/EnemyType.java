package com.codyedwin.aurora.gameplay.enemy;

/** Archetype stats and model/rig description for hostile units. */
public enum EnemyType {
    /** Skinned bipedal combat frame: alerts, closes distance and slams. */
    SENTINEL("Sentinel Frame", "sentinel_frame", 110f, 3.5f, 18f, 3.1f, 4.3f, 1.7f, 27f, 0.6f, 2.95f, 0f, 35),
    /** Hovering drone: keeps its distance, strafes and fires energy bolts. */
    WISP("Wisp Drone", "wisp_drone", 48f, 4.8f, 10f, 15f, 18f, 2.1f, 31f, 0.62f, 1.25f, 2.15f, 20);

    public final String displayName;
    public final String model;
    public final float maxHealth;
    public final float moveSpeed;
    public final float damage;
    public final float attackRange;
    public final float maxAttackRange;
    public final float attackCooldown;
    public final float aggroRange;
    public final float radius;
    public final float height;
    /** Height of the unit's centre above the terrain (0 for ground units whose position is at the feet). */
    public final float hoverHeight;
    public final int xpReward;

    EnemyType(String displayName, String model, float maxHealth, float moveSpeed, float damage, float attackRange,
              float maxAttackRange, float attackCooldown, float aggroRange, float radius, float height, float hoverHeight, int xpReward) {
        this.displayName = displayName;
        this.model = model;
        this.maxHealth = maxHealth;
        this.moveSpeed = moveSpeed;
        this.damage = damage;
        this.attackRange = attackRange;
        this.maxAttackRange = maxAttackRange;
        this.attackCooldown = attackCooldown;
        this.aggroRange = aggroRange;
        this.radius = radius;
        this.height = height;
        this.hoverHeight = hoverHeight;
        this.xpReward = xpReward;
    }
}
