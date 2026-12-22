package com.codyedwin.aurora.gameplay.enemy;

import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.core.math.Rng;
import com.codyedwin.aurora.gameplay.combat.HitResult;
import com.codyedwin.aurora.physics.CollisionWorld;
import com.codyedwin.aurora.world.WorldLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic AI simulation for Sentinel Frames and Wisp drones.
 *
 * <p>Sentinel state machine: IDLE -> ALERT (spot delay) -> CHASE (run to melee range) -> ATTACK
 * (windup, slam, recover) with HIT stagger and DEAD collapse. Wisp drones hover, orbit the player
 * at range and fire energy bolts. Damage/attack results are written to {@link Result} callbacks so
 * the owning simulation can apply player damage, XP, loot and events without the AI knowing about
 * RPG rules. No GL / Gdx dependencies.
 */
public final class EnemySystem {
    /** Callback for attacks that land on the player. */
    public interface AttackListener {
        void onAttack(Enemy enemy, float damage, boolean ranged, Vector3 origin);
    }

    private final List<Enemy> enemies = new ArrayList<>();
    private final Rng rng;
    private final Vector3 tmpA = new Vector3();
    private final Vector3 tmpB = new Vector3();
    private int nextId;

    public EnemySystem(Rng rng) {
        this.rng = rng;
    }

    public void clear() {
        enemies.clear();
        nextId = 0;
    }

    public List<Enemy> enemies() {
        return enemies;
    }

    public Enemy get(int index) {
        return enemies.get(index);
    }

    public int countAlive() {
        int n = 0;
        for (Enemy e : enemies) {
            if (!e.isDead()) n++;
        }
        return n;
    }

    /** Spawns one enemy at a world position and returns it. */
    public Enemy spawn(EnemyType type, float x, float y, float z, float yawDeg) {
        Enemy e = new Enemy(nextId++, type);
        e.position.set(x, y, z);
        e.spawnPosition.set(x, y, z);
        e.yawDeg = yawDeg;
        e.orbitSign = (nextId & 1) == 0 ? 1f : -1f;
        e.orbitRadius = 8.5f + rng.nextFloat() * 3f;
        e.hoverPhase = rng.nextFloat() * 6.28f;
        e.attackCooldown = 0.8f + rng.nextFloat() * 1.2f;
        e.animationTime = rng.nextFloat() * 2f;
        enemies.add(e);
        return e;
    }

    /** Spawns every enemy marker authored in the world layout (terrain height is sampled once). */
    public void spawnFromLayout(WorldLayout layout, java.util.function.BiFunction<Float, Float, Float> groundHeight) {
        for (WorldLayout.EnemySpawn s : layout.enemySpawns) {
            EnemyType type = s.kind.equals("wisp") ? EnemyType.WISP : EnemyType.SENTINEL;
            float y = groundHeight.apply(s.x, s.z);
            if (type == EnemyType.WISP) {
                y += type.hoverHeight;
            }
            spawn(type, s.x, y, s.z, s.yaw);
        }
    }

    // ------------------------------------------------------------------ damage & hit queries

    /**
     * Applies damage to an enemy. Returns true when this hit killed it (state becomes DEAD). The
     * caller awards XP/loot/quest progress and emits events.
     */
    public boolean damage(Enemy e, float amount, boolean crit) {
        if (e.isDead() || amount <= 0f) {
            return false;
        }
        e.hp -= amount;
        e.hitFlash = 1f;
        e.aggro = true;
        if (e.hp <= 0f) {
            e.hp = 0f;
            e.state = Enemy.State.DEAD;
            e.stateTime = 0f;
            e.deadAge = 0f;
            e.animation = "death";
            e.animationTime = 0f;
            e.animationSpeed = 1f / 1.5f;
            e.attackConnected = true;
            return true;
        }
        // Stagger unless mid-slam (armor during the wind-up keeps attacks threatening).
        if (e.state != Enemy.State.ATTACK) {
            e.state = Enemy.State.HIT;
            e.stateTime = 0f;
            e.animation = "hit";
            e.animationTime = 0f;
            e.animationSpeed = 1f / 0.4f;
        }
        return false;
    }

    /**
     * Closest enemy hit by a ray (Sentinel: vertical capsule; Wisp: sphere). Fills {@code out} and
     * returns the enemy index, or -1 when nothing was hit.
     */
    public int raycast(Vector3 origin, Vector3 dir, float maxDist, HitResult out) {
        int best = -1;
        float bestT = maxDist;
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (e.isDead()) {
                continue;
            }
            float t;
            boolean crit = false;
            if (e.type == EnemyType.WISP) {
                t = raySphere(origin, dir, e.position.x, e.position.y, e.position.z, e.type.radius);
            } else {
                // Capsule from shin height to shoulders; heads above 2.25 m count as weak points.
                float y0 = e.position.y + 0.15f, y1 = e.position.y + 2.45f;
                t = rayVerticalCapsule(origin, dir, e.position.x, e.position.z, y0, y1, e.type.radius + 0.08f);
                if (t >= 0f && origin.y + dir.y * t > e.position.y + 2.25f) {
                    crit = true;
                }
            }
            if (t >= 0f && t < bestT) {
                bestT = t;
                best = i;
                out.hit = true;
                out.kind = 2;
                out.t = t;
                out.index = i;
                out.crit = crit;
                out.point.set(origin).mulAdd(dir, t);
                tmpA.set(e.position.x - out.point.x, 0.05f, e.position.z - out.point.z).nor();
                out.normal.set(tmpA);
            }
        }
        return best;
    }

    private static float raySphere(Vector3 o, Vector3 d, float cx, float cy, float cz, float r) {
        float ox = o.x - cx, oy = o.y - cy, oz = o.z - cz;
        float b = ox * d.x + oy * d.y + oz * d.z;
        float c = ox * ox + oy * oy + oz * oz - r * r;
        float disc = b * b - c;
        if (disc < 0f) {
            return -1f;
        }
        float t = -b - (float) Math.sqrt(disc);
        return t >= 0f ? t : -1f;
    }

    /** Ray vs vertical capsule (axis-aligned cylinder with round caps approximated by the end heights). */
    private static float rayVerticalCapsule(Vector3 o, Vector3 d, float cx, float cz, float y0, float y1, float r) {
        float ox = o.x - cx, oz = o.z - cz;
        float a = d.x * d.x + d.z * d.z;
        if (a < 1e-8f) {
            // Vertical ray: hits when inside the cylinder footprint and crossing [y0, y1].
            if (ox * ox + oz * oz > r * r) {
                return -1f;
            }
            float t0 = (y0 - o.y) / d.y, t1 = (y1 - o.y) / d.y;
            float lo = Math.min(t0, t1), hi = Math.max(t0, t1);
            return hi >= 0f ? Math.max(lo, 0f) : -1f;
        }
        float b = 2f * (ox * d.x + oz * d.z);
        float c = ox * ox + oz * oz - r * r;
        float disc = b * b - 4f * a * c;
        if (disc < 0f) {
            return -1f;
        }
        float sq = (float) Math.sqrt(disc);
        float t = (-b - sq) / (2f * a);
        if (t < 0f) {
            return -1f;
        }
        float y = o.y + d.y * t;
        if (y < y0 || y > y1) {
            return -1f;
        }
        return t;
    }

    // ------------------------------------------------------------------ simulation

    /**
     * Advances every enemy.
     *
     * @param playerFeet   player feet position
     * @param playerEye    player eye position (line-of-sight target)
     * @param playerAlive  false when dead (enemies return to idle)
     * @param listener     receives landed enemy attacks
     * @param spottedOut   optional list filled with enemies that just alerted this frame (for SFX/HUD)
     */
    public void update(float dt, Vector3 playerFeet, Vector3 playerEye, boolean playerAlive, CollisionWorld world,
                       AttackListener listener, List<Enemy> spottedOut) {
        dt = Math.min(Math.max(dt, 0f), 0.05f);
        for (Enemy e : enemies) {
            float dx = playerFeet.x - e.position.x;
            float dz = playerFeet.z - e.position.z;
            float horiz = (float) Math.sqrt(dx * dx + dz * dz);
            e.hitFlash = Math.max(0f, e.hitFlash - dt * 4.5f);
            e.attackCooldown = Math.max(0f, e.attackCooldown - dt);
            e.boltFlash = Math.max(0f, e.boltFlash - dt * 5f);
            e.animationTime += dt * e.animationSpeed;

            if (e.state == Enemy.State.DEAD) {
                e.deadAge += dt;
                continue;
            }

            e.aimPoint(tmpA);
            float dist = tmpA.dst(playerEye);
            // Line-of-sight ray-marches the terrain; only pay for it when the player is close
            // enough for the result to matter (idle aggro range or wisp firing range). Far-away
            // enemies previously spent tens of milliseconds per frame in terrain.height().
            float losRange = Math.max(e.type.aggroRange, e.type.maxAttackRange) + 1f;
            boolean los = playerAlive && dist < losRange && world.lineOfSight(tmpA, playerEye);

            switch (e.state) {
                case IDLE -> {
                    e.animation = "idle";
                    e.animationSpeed = 1f;
                    if (playerAlive && dist < e.type.aggroRange && los) {
                        e.aggro = true;
                        if (e.type == EnemyType.WISP) {
                            beginChase(e);
                        } else {
                            setState(e, Enemy.State.ALERT, 0.55f, "idle");
                            if (spottedOut != null) {
                                spottedOut.add(e);
                            }
                        }
                    }
                }
                case ALERT -> {
                    e.stateTime += dt;
                    faceToward(e, dx, dz, dt, 9f);
                    if (e.stateTime >= 0.55f) {
                        beginChase(e);
                    }
                }
                case CHASE -> {
                    if (!playerAlive || dist > e.type.aggroRange * 1.9f) {
                        e.aggro = false;
                        setState(e, Enemy.State.IDLE, 0f, "idle");
                        break;
                    }
                    faceToward(e, dx, dz, dt, e.type == EnemyType.WISP ? 2.6f : 5f);
                    if (e.type == EnemyType.WISP) {
                        updateWisp(e, dt, playerFeet, playerEye, horiz, dist, los, world, listener);
                    } else {
                        updateSentinelChase(e, dt, dx, dz, horiz, world, world);
                    }
                }
                case ATTACK -> {
                    e.stateTime += dt;
                    if (!e.attackConnected && e.stateTime >= e.meleeWindup) {
                        e.attackConnected = true;
                        // Slam connects when the player is still inside the impact arc.
                        float fx = (float) Math.sin(Math.toRadians(e.yawDeg)), fz = -(float) Math.cos(Math.toRadians(e.yawDeg));
                        float dot = horiz > 1e-3f ? (dx * fx + dz * fz) / horiz : 1f;
                        if (playerAlive && horiz <= e.type.maxAttackRange && dot > 0.15f && Math.abs(playerFeet.y - e.position.y) < 2.5f) {
                            listener.onAttack(e, e.type.damage, false, tmpA);
                        }
                    }
                    if (e.stateTime >= e.meleeDuration) {
                        e.attackCooldown = e.type.attackCooldown;
                        beginChase(e);
                    }
                }
                case HIT -> {
                    e.stateTime += dt;
                    if (e.stateTime >= 0.28f) {
                        beginChase(e);
                    }
                }
                default -> {
                }
            }
            // Keep ground units glued to the terrain/box tops after movement. Stationary states
            // (IDLE/ALERT/ATTACK/HIT) do not move horizontally, so skip the height query.
            if (e.type == EnemyType.SENTINEL && e.state == Enemy.State.CHASE) {
                float g = world.groundHeight(e.position.x, e.position.z, e.position.y + 0.6f, e.type.radius, 0.95f);
                e.position.y = g;
            }
        }
    }

    private void updateSentinelChase(Enemy e, float dt, float dx, float dz, float horiz, CollisionWorld world, Object unused) {
        if (horiz <= e.type.attackRange && e.attackCooldown <= 0f) {
            setState(e, Enemy.State.ATTACK, 0f, "attack");
            e.animationSpeed = 1f / e.meleeDuration;
            e.attackConnected = false;
            return;
        }
        e.animation = "run";
        e.animationSpeed = 1.15f;
        if (horiz > e.type.attackRange * 0.9f && horiz > 1e-3f) {
            tmpB.set(e.position.x + dx / horiz * e.type.moveSpeed * dt, e.position.y, e.position.z + dz / horiz * e.type.moveSpeed * dt);
            // Resolve against building boxes so sentinels do not walk through walls.
            world.resolveHorizontal(tmpB, e.type.radius, e.type.height);
            e.position.x = tmpB.x;
            e.position.z = tmpB.z;
        }
    }

    private void updateWisp(Enemy e, float dt, Vector3 playerFeet, Vector3 playerEye, float horiz, float dist, boolean los,
                            CollisionWorld world, AttackListener listener) {
        // Orbit the player at a comfortable range, drifting back out if the player closes in.
        float angle = (float) Math.atan2(e.position.z - playerFeet.z, e.position.x - playerFeet.x);
        float wanted = e.orbitRadius;
        if (horiz < 5.5f) {
            wanted = 12f;
        } else if (horiz > 13f) {
            wanted = 6.5f;
        }
        float targetAngle = angle + e.orbitSign * 0.5f * dt * (horiz < 5.5f ? 2.0f : 1f);
        float tx = playerFeet.x + (float) Math.cos(targetAngle) * wanted;
        float tz = playerFeet.z + (float) Math.sin(targetAngle) * wanted;
        float mx = tx - e.position.x, mz = tz - e.position.z;
        float ml = (float) Math.sqrt(mx * mx + mz * mz);
        if (ml > 0.05f) {
            float step = Math.min(ml, e.type.moveSpeed * dt);
            tmpB.set(e.position.x + mx / ml * step, e.position.y, e.position.z + mz / ml * step);
            world.resolveHorizontal(tmpB, e.type.radius, 1.2f);
            // Keep wisps inside the world and above terrain/water.
            e.position.x = tmpB.x;
            e.position.z = tmpB.z;
        }
        float terrain = world.terrain().height(e.position.x, e.position.z);
        float bob = (float) Math.sin(e.animationTime * 2.1f + e.hoverPhase) * 0.18f;
        e.position.y = Math.max(terrain + e.type.hoverHeight + bob, com.codyedwin.aurora.world.TerrainField.WATER_LEVEL + 2.2f);
        e.animation = "idle";
        e.animationSpeed = 1f;
        if (los && dist < e.type.maxAttackRange && e.attackCooldown <= 0f) {
            e.attackCooldown = e.type.attackCooldown;
            e.boltFlash = 1f;
            e.aimPoint(tmpA);
            listener.onAttack(e, e.type.damage, true, tmpA);
        }
    }

    private static void beginChase(Enemy e) {
        e.state = Enemy.State.CHASE;
        e.stateTime = 0f;
        e.animation = e.type == EnemyType.WISP ? "idle" : "run";
        e.animationTime = 0f;
        e.animationSpeed = e.type == EnemyType.WISP ? 1f : 1.15f;
    }

    private static void setState(Enemy e, Enemy.State state, float time, String anim) {
        e.state = state;
        e.stateTime = time;
        e.animation = anim;
        e.animationTime = 0f;
        e.animationSpeed = 1f;
    }

    private static void faceToward(Enemy e, float dx, float dz, float dt, float rateDegPerSec) {
        if (dx * dx + dz * dz < 1e-4f) {
            return;
        }
        // yaw=0 faces -Z; yaw positive turns toward +X -> yaw = atan2(dx, -dz).
        float target = (float) Math.toDegrees(Math.atan2(dx, -dz));
        float delta = target - e.yawDeg;
        while (delta > 180f) delta -= 360f;
        while (delta < -180f) delta += 360f;
        float maxStep = rateDegPerSec * dt;
        e.yawDeg += com.codyedwin.aurora.core.math.Easing.clamp(delta, -maxStep, maxStep);
    }
}
