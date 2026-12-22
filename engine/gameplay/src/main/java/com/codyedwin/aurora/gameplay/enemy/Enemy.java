package com.codyedwin.aurora.gameplay.enemy;

import com.badlogic.gdx.math.Vector3;

/** Mutable runtime state of one hostile unit (position, health, AI state, animation clip). */
public final class Enemy {
    public enum State {
        IDLE, ALERT, CHASE, ATTACK, HIT, DEAD
    }

    public final int id;
    public final EnemyType type;
    /** Feet position for ground units; centre position for hovering units. */
    public final Vector3 position = new Vector3();
    public final Vector3 spawnPosition = new Vector3();
    public float yawDeg;
    public float hp;
    public float maxHp;
    public State state = State.IDLE;
    public float stateTime;
    /** Name of the clip to play on the skeleton/model ("idle", "run", "attack", "hit", "death"). */
    public String animation = "idle";
    public float animationTime;
    public float animationSpeed = 1f;
    public float attackCooldown;
    public float hitFlash;
    public float deadAge;
    public boolean aggro;
    public boolean attackConnected;
    public boolean dropSpawned;
    /** Wisp orbit parameters. */
    public float orbitSign = 1f;
    public float orbitRadius = 9f;
    public float hoverPhase;
    public float boltFlash;
    public float meleeWindup = 0.42f;
    public float meleeDuration = 0.9f;

    public Enemy(int id, EnemyType type) {
        this.id = id;
        this.type = type;
        this.maxHp = type.maxHealth;
        this.hp = maxHp;
    }

    public boolean isDead() {
        return state == State.DEAD;
    }

    /** Horizontal distance to a world point. */
    public float horizontalDistanceTo(float x, float z) {
        float dx = position.x - x, dz = position.z - z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    /** Eye/aim point for line-of-sight checks and enemy projectiles. */
    public void aimPoint(Vector3 out) {
        if (type == EnemyType.WISP) {
            out.set(position);
        } else {
            out.set(position.x, position.y + 2.1f, position.z);
        }
    }
}
