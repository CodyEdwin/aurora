package com.codyedwin.aurora.gameplay.orbit;

import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.core.math.Easing;
import com.codyedwin.aurora.core.math.Rng;
import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipPower;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure-logic Vesper Orbit flight &amp; combat simulation (no GL / Gdx.app so it runs identically in
 * tests, the scripted harness and the live game).
 *
 * <p>Arcade flight model: yaw/pitch follow mouse look deltas, A/D rolls, W/S sets throttle
 * (60..280 m/s), Shift boosts for 1.8x speed while draining boost energy. LMB fires twin pulse
 * cannons with a wide aim cone (hitscan at the nearest raider in the forward cone). Raiders chase
 * and fire back, asteroids damage + push the ship out, and an "Aurora-7 launch corridor" dock
 * beacon near the planet lets the player return to the surface.
 */
public final class OrbitSimulation {
    public static final float ARENA_RADIUS = 1400f;
    public static final float FIRE_RANGE = 600f;
    public static final float AIM_COS = 0.985f; // ~10 degree assist cone
    public static final float DOCK_RADIUS = 55f;
    public static final float PLANET_RADIUS = 2400f;
    public static final Vector3 PLANET_CENTER = new Vector3(0f, -2560f, 0f);
    public static final Vector3 STATION_POS = new Vector3(0f, 40f, -420f);
    public static final Vector3 DOCK_POS = new Vector3(0f, 20f, 150f);

    public static final class Asteroid {
        public final Vector3 position = new Vector3();
        public float radius;
        public float scale;
        public float yawDeg;
    }

    public static final class Raider {
        public int id;
        public final Vector3 position = new Vector3();
        public float yawDeg;
        public float hp, maxHp = 42f;
        public int state; // 0 patrol, 1 attack, 2 dead
        public float fireCooldown;
        public float respawnTimer;
        public float phase;
    }

    // ---- ship state (limits derived from the built ShipBlueprint, scaled by ShipPower) ----
    public final ShipBlueprint blueprint;
    public final String shipName;
    public final float minSpeed, turnRate;
    /** Effective values after reactor power allocation (equal to the blueprint base at default power). */
    public float maxSpeed, boostMult, shieldRegen, shotDamage, fireCooldownTime, maxShield;
    public final float baseMaxSpeed, baseBoostMult, baseShieldRegen, baseShotDamage, baseFireCooldownTime, baseMaxShield;
    public final float maxHull;
    public final int cannons;
    /** Reactor power allocation for the local ship (balanced default = identity balance). */
    public ShipPower power;
    /** Grav-drive charge 0..1; fills at the GRAV channel rate and gates v0.8 jumps. */
    public float gravCharge;
    /** True while the pilot has left the seat to walk the interior: the ship coasts hands-off. */
    public boolean interior;
    public final Vector3 position = new Vector3();
    public final Vector3 velocity = new Vector3();
    public float yawDeg, pitchDeg, rollDeg;
    public float throttle = 0.35f;
    public float speed;
    public float boostEnergy = 100f;
    public boolean boosting;
    public float hull, shield;
    public float fireCooldown;
    public float hitCooldown;
    public float damageTimer;
    public int kills;
    public int shotsFired;
    public boolean alive = true;
    public boolean dockRequested;
    public float time;

    public final List<Asteroid> asteroids = new ArrayList<>();
    public final List<Raider> raiders = new ArrayList<>();
    /** When non-null the simulation flies in shared-world mode: firing reports SHARED_HIT events. */
    private List<OrbitTarget> externalTargets;
    private final List<OrbitEvent> events = new ArrayList<>();
    private Rng rng;
    private final long seed;
    private final Vector3 tmp = new Vector3();

    /** Defaults to the free starter ship (Aurora-7) so tests and demos work without a shipyard. */
    public OrbitSimulation(long seed) {
        this(seed, ShipBlueprint.starterShip());
    }

    /** Flies a player-built ship: blueprint stats define speed, hull, shield, weapons and handling. */
    public OrbitSimulation(long seed, ShipBlueprint blueprint) {
        this.seed = seed;
        ShipBlueprint source = blueprint != null && blueprint.moduleCount() > 0 ? blueprint : ShipBlueprint.starterShip();
        this.blueprint = ShipBlueprint.deserialize(source.serialize());
        this.shipName = this.blueprint.name;
        ShipBlueprint.Stats st = this.blueprint.stats();
        this.baseMaxSpeed = st.maxSpeed;
        this.baseBoostMult = st.boostMult;
        this.baseShieldRegen = st.shieldRegen;
        this.baseShotDamage = st.weaponDamage;
        this.baseMaxShield = st.shield;
        this.baseFireCooldownTime = st.weaponRate > 0f ? Math.max(0.07f, 1f / st.weaponRate) : 0f;
        this.maxSpeed = baseMaxSpeed;
        this.minSpeed = Math.max(40f, baseMaxSpeed * 0.28f);
        this.boostMult = baseBoostMult;
        this.turnRate = st.turnRate;
        this.maxHull = st.hull;
        this.maxShield = baseMaxShield;
        this.shieldRegen = baseShieldRegen;
        this.shotDamage = baseShotDamage;
        this.cannons = st.cannons;
        this.fireCooldownTime = baseFireCooldownTime;
        this.power = ShipPower.forBlueprint(this.blueprint);
        this.maxShield = baseMaxShield;
        buildField();
        reset();
        applyPower();
    }

    /** Replaces the reactor allocation (e.g. synced from the shared world) and re-applies effects. */
    public void setPower(ShipPower allocation) {
        this.power = allocation == null ? ShipPower.forBlueprint(blueprint) : allocation.copy();
        applyPower();
    }

    /** Adjusts one reactor channel locally; returns true when pips changed. */
    public boolean adjustPower(ShipPower.Channel channel, int delta) {
        if (power == null || !power.adjust(channel, delta)) {
            return false;
        }
        applyPower();
        return true;
    }

    /** True when the weapons channel has power (0 WPN pips take cannons offline). */
    public boolean weaponsOnline() {
        return power != null && power.weaponsOnline() && cannons > 0;
    }

    /** True once the grav drive has finished charging. */
    public boolean gravReady() {
        return gravCharge >= 1f;
    }

    /** Recomputes effective stats from the current power allocation. */
    private void applyPower() {
        if (power == null) {
            power = ShipPower.forBlueprint(blueprint);
        }
        float oldMaxShield = maxShield;
        maxSpeed = baseMaxSpeed * power.speedMult();
        boostMult = baseBoostMult * power.boostMult();
        shieldRegen = baseShieldRegen * power.shieldRegenMult();
        shotDamage = baseShotDamage * power.damageMult();
        if (baseFireCooldownTime > 0f && power.weaponsOnline()) {
            fireCooldownTime = baseFireCooldownTime / power.fireRateMult();
        } else {
            fireCooldownTime = baseFireCooldownTime;
        }
        maxShield = baseMaxShield * power.shieldCapacityMult();
        if (shield > maxShield) {
            shield = maxShield;
        }
    }

    /** Deterministic asteroid + raider layout (regenerated only once per instance). */
    private void buildField() {
        Rng r = new Rng(seed ^ 0x51A7BEEFL);
        asteroids.clear();
        for (int i = 0; i < 34; i++) {
            Asteroid a = new Asteroid();
            float ang = r.range(0f, (float) Math.PI * 2f);
            float rad = r.range(120f, 760f);
            float y = r.range(-90f, 130f);
            a.position.set((float) Math.cos(ang) * rad, y, -160f + (float) Math.sin(ang) * rad);
            // Keep the launch corridor and station clear.
            if (a.position.dst(DOCK_POS) < 95f || a.position.dst(STATION_POS) < 140f) {
                a.position.add(0f, 60f, -120f);
            }
            a.radius = r.range(5f, 18f);
            a.scale = a.radius / 7f;
            a.yawDeg = r.range(0f, 360f);
            asteroids.add(a);
        }
    }

    public void reset() {
        rng = new Rng(seed);
        position.set(0f, 10f, 120f);
        velocity.set(0f, 0f, 0f);
        yawDeg = 0f;
        pitchDeg = 0f;
        rollDeg = 0f;
        throttle = 0.35f;
        applyPower();
        speed = minSpeed + throttle * (maxSpeed - minSpeed);
        boostEnergy = 100f;
        boosting = false;
        hull = maxHull;
        shield = maxShield;
        fireCooldown = 0f;
        hitCooldown = 0f;
        damageTimer = 0f;
        kills = 0;
        shotsFired = 0;
        alive = true;
        dockRequested = false;
        time = 0f;
        gravCharge = 0f;
        interior = false;
        events.clear();
        raiders.clear();
        Rng r = new Rng(seed ^ 0x0BB17AL);
        for (int i = 0; i < 4; i++) {
            Raider rd = new Raider();
            rd.id = i;
            float ang = (float) (i * Math.PI * 0.5 + 0.6);
            float rad = 240f + i * 55f;
            rd.position.set((float) Math.cos(ang) * rad, 20f + i * 12f, -260f + (float) Math.sin(ang) * rad);
            rd.yawDeg = 0f;
            rd.hp = rd.maxHp;
            rd.state = 0;
            rd.fireCooldown = 0.8f + r.range(0f, 0.8f);
            rd.phase = r.range(0f, 6.28f);
            raiders.add(rd);
        }
        orientVelocity();
    }

    /** World-space forward direction from yaw/pitch (yaw 0 = -Z, positive yaw = right/+X). */
    public Vector3 forward(Vector3 out) {
        float yaw = (float) Math.toRadians(yawDeg);
        float pitch = (float) Math.toRadians(pitchDeg);
        float cp = (float) Math.cos(pitch);
        return out.set((float) (Math.sin(yaw) * cp), (float) Math.sin(pitch), (float) (-Math.cos(yaw) * cp));
    }

    public List<OrbitEvent> events() {
        return events;
    }

    /**
     * Enables shared-world mode: the host's authoritative target views replace the internal raider
     * wing for aiming/HUD, firing only emits {@link OrbitEvent.Type#SHARED_HIT} (no local damage or
     * raider attacks). Pass null to restore the standalone single-player raider simulation.
     */
    public void setExternalTargets(List<OrbitTarget> targets) {
        this.externalTargets = targets;
    }

    public boolean usesExternalTargets() {
        return externalTargets != null;
    }

    private void emit(OrbitEvent e) {
        events.add(e);
    }

    private void orientVelocity() {
        forward(tmp);
        velocity.set(tmp).scl(speed);
    }

    /** Advances flight, weapons, raiders and field collisions by dt seconds. */
    public void update(float dt, InputState in) {
        dt = Math.min(Math.max(dt, 0f), 0.05f);
        events.clear();
        dockRequested = false;
        if (!alive) {
            return;
        }
        time += dt;
        // ---- reactor power effects: grav-drive charge builds at the GRAV channel rate ----
        if (power != null && gravCharge < 1f && power.gravRatePerSec() > 0f) {
            gravCharge = Math.min(1f, gravCharge + power.gravRatePerSec() * dt);
        }
        boolean walking = interior;
        // ---- steering (heavier ships turn slower via blueprint turnRate; hands-off while walking) ----
        float steer = turnRate / 102f;
        if (!walking) {
            yawDeg += (float) Math.toDegrees(in.lookDeltaX) * steer;
            pitchDeg = Easing.clamp(pitchDeg + (float) Math.toDegrees(in.lookDeltaY) * steer, -70f, 70f);
            float rollAxis = (in.isHeld(GameAction.MOVE_RIGHT) ? 1f : 0f) - (in.isHeld(GameAction.MOVE_LEFT) ? 1f : 0f);
            rollDeg += rollAxis * 95f * steer * dt;
            rollDeg = Easing.damp(rollDeg, rollAxis * 38f, 4f, dt);
        }
        // ---- shield regeneration after 4 s without damage ----
        damageTimer += dt;
        if (damageTimer > 4f && maxShield > 0f && shield < maxShield && shieldRegen > 0f) {
            shield = Math.min(maxShield, shield + shieldRegen * dt);
        }
        // ---- throttle + boost (the ship coasts at its current velocity while the pilot walks) ----
        if (!walking) {
            float thrAxis = (in.isHeld(GameAction.MOVE_FORWARD) ? 1f : 0f) - (in.isHeld(GameAction.MOVE_BACK) ? 1f : 0f);
            throttle = Easing.clamp(throttle + thrAxis * 0.85f * dt, 0f, 1f);
            boosting = in.isHeld(GameAction.SPRINT) && boostEnergy > 0.5f;
            if (boosting) {
                boostEnergy = Math.max(0f, boostEnergy - 26f * power.boostDrainMult() * dt);
            } else {
                boostEnergy = Math.min(100f, boostEnergy + 13f * dt);
            }
            float targetSpeed = (minSpeed + throttle * (maxSpeed - minSpeed)) * (boosting ? boostMult : 1f);
            speed = Easing.damp(speed, targetSpeed, boosting ? 3.5f : 2.2f, dt);
        } else {
            boosting = false;
        }
        forward(tmp);
        velocity.set(tmp).scl(speed);
        position.mulAdd(velocity, dt);
        // ---- arena boundary (soft wall) ----
        float r = position.len();
        if (r > ARENA_RADIUS) {
            position.scl(ARENA_RADIUS / r);
            speed = Math.min(speed, minSpeed);
        }
        // ---- asteroid collisions ----
        fireCooldown = Math.max(0f, fireCooldown - dt);
        hitCooldown = Math.max(0f, hitCooldown - dt);
        for (Asteroid a : asteroids) {
            float min = a.radius + 4.5f;
            float d2 = position.dst2(a.position);
            if (d2 < min * min) {
                tmp.set(position).sub(a.position).nor();
                position.set(a.position).mulAdd(tmp, min);
                if (hitCooldown <= 0f) {
                    hitCooldown = 1.2f;
                    damage(10f);
                    OrbitEvent ev = OrbitEvent.at(OrbitEvent.Type.HIT_ASTEROID, a.position.x, a.position.y, a.position.z);
                    ev.nx = tmp.x;
                    ev.ny = tmp.y;
                    ev.nz = tmp.z;
                    emit(ev);
                }
            }
        }
        // ---- weapons (offline with 0 WPN pips or while walking the interior) ----
        if (!walking && weaponsOnline() && in.isHeld(GameAction.FIRE) && fireCooldown <= 0f) {
            fireCooldown = fireCooldownTime;
            fireCannons();
        }
        // ---- raiders ----
        if (externalTargets == null) {
            for (Raider rd : raiders) {
                updateRaider(rd, dt);
            }
        }
        // ---- docking (only at the helm; walking the interior never triggers the outpost dock) ----
        if (!walking && in.wasPressed(GameAction.INTERACT) && position.dst(DOCK_POS) <= DOCK_RADIUS) {
            dockRequested = true;
            emit(OrbitEvent.at(OrbitEvent.Type.DOCK, position.x, position.y, position.z));
        }
        if (!alive) {
            emit(OrbitEvent.at(OrbitEvent.Type.PLAYER_DIED, position.x, position.y, position.z));
        }
    }

    private void fireCannons() {
        shotsFired++;
        forward(tmp);
        OrbitEvent shot = OrbitEvent.at(OrbitEvent.Type.SHOT, position.x, position.y, position.z);
        shot.nx = tmp.x;
        shot.ny = tmp.y;
        shot.nz = tmp.z;
        emit(shot);
        if (externalTargets != null) {
            fireAtSharedTargets(tmp);
            return;
        }
        Raider best = null;
        float bestT = FIRE_RANGE;
        for (Raider rd : raiders) {
            if (rd.state == 2) {
                continue;
            }
            float tx = rd.position.x - position.x, ty = rd.position.y - position.y, tz = rd.position.z - position.z;
            float dist = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (dist < 1e-3f || dist > FIRE_RANGE) {
                continue;
            }
            float dot = (tx * tmp.x + ty * tmp.y + tz * tmp.z) / dist;
            if (dot >= AIM_COS && dist < bestT) {
                bestT = dist;
                best = rd;
            }
        }
        if (best != null) {
            // ShipBlueprint.Stats already folds the multi-cannon bonus into shotDamage/dps; split it
            // across the cannon bank for each volley (a full volley at weaponRate delivers stats.dps).
            best.hp -= shotDamage / Math.max(1, cannons);
            OrbitEvent hit = OrbitEvent.at(OrbitEvent.Type.HIT_RAIDER, best.position.x, best.position.y, best.position.z);
            hit.a = best.id;
            emit(hit);
            if (best.hp <= 0f) {
                best.hp = 0f;
                best.state = 2;
                best.respawnTimer = 14f;
                kills++;
                OrbitEvent kill = OrbitEvent.at(OrbitEvent.Type.KILL, best.position.x, best.position.y, best.position.z);
                kill.a = best.id;
                emit(kill);
            }
        } else {
            // Missed raiders: still ping asteroids near the shot line for feedback.
            for (Asteroid a : asteroids) {
                float tx = a.position.x - position.x, ty = a.position.y - position.y, tz = a.position.z - position.z;
                float dist = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                if (dist > FIRE_RANGE || dist < 1e-3f) {
                    continue;
                }
                float dot = (tx * tmp.x + ty * tmp.y + tz * tmp.z) / dist;
                if (dot > 0.995f) {
                    OrbitEvent hit = OrbitEvent.at(OrbitEvent.Type.HIT_ASTEROID, a.position.x, a.position.y, a.position.z);
                    emit(hit);
                    break;
                }
            }
        }
    }

    /** Shared-world firing: report the nearest target inside the aim cone; the host applies damage. */
    private void fireAtSharedTargets(Vector3 fwd) {
        OrbitTarget best = null;
        float bestT = FIRE_RANGE;
        for (OrbitTarget t : externalTargets) {
            if (!t.alive) {
                continue;
            }
            float tx = t.x - position.x, ty = t.y - position.y, tz = t.z - position.z;
            float dist = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (dist < 1e-3f || dist > FIRE_RANGE) {
                continue;
            }
            float dot = (tx * fwd.x + ty * fwd.y + tz * fwd.z) / dist;
            if (dot >= AIM_COS && dist < bestT) {
                bestT = dist;
                best = t;
            }
        }
        if (best != null) {
            OrbitEvent hit = OrbitEvent.at(OrbitEvent.Type.SHARED_HIT, best.x, best.y, best.z);
            hit.a = best.id;
            hit.value = shotDamage / Math.max(1, cannons);
            emit(hit);
            return;
        }
        // No target in the cone: still ping asteroids close to the shot line for feedback.
        for (Asteroid a : asteroids) {
            float tx = a.position.x - position.x, ty = a.position.y - position.y, tz = a.position.z - position.z;
            float dist = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (dist > FIRE_RANGE || dist < 1e-3f) {
                continue;
            }
            float dot = (tx * fwd.x + ty * fwd.y + tz * fwd.z) / dist;
            if (dot > 0.995f) {
                OrbitEvent hit = OrbitEvent.at(OrbitEvent.Type.HIT_ASTEROID, a.position.x, a.position.y, a.position.z);
                emit(hit);
                break;
            }
        }
    }

    private void updateRaider(Raider rd, float dt) {
        if (rd.state == 2) {
            rd.respawnTimer -= dt;
            if (rd.respawnTimer <= 0f) {
                rd.state = 0;
                rd.hp = rd.maxHp;
                float ang = rng.range(0f, 6.2831853f);
                float rad = 420f + rng.range(0f, 180f);
                rd.position.set((float) Math.cos(ang) * rad, rng.range(-40f, 90f), -300f + (float) Math.sin(ang) * rad);
                rd.fireCooldown = 1.5f;
            }
            return;
        }
        float dx = position.x - rd.position.x, dy = position.y - rd.position.y, dz = position.z - rd.position.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        rd.yawDeg = (float) Math.toDegrees(Math.atan2(dx, -dz));
        if (dist > 520f) {
            rd.state = 0;
        } else if (dist < 420f) {
            rd.state = 1;
        }
        // Patrol around the relay station or chase the player.
        float speed = rd.state == 1 ? 52f : 28f;
        float tx = rd.state == 1 ? position.x : STATION_POS.x + (float) Math.cos(time * 0.25f + rd.phase) * 180f;
        float ty = rd.state == 1 ? position.y : STATION_POS.y + (float) Math.sin(time * 0.4f + rd.phase) * 30f;
        float tz = rd.state == 1 ? position.z : STATION_POS.z + (float) Math.sin(time * 0.25f + rd.phase) * 150f;
        float mx = tx - rd.position.x, my = ty - rd.position.y, mz = tz - rd.position.z;
        float ml = (float) Math.sqrt(mx * mx + my * my + mz * mz);
        if (rd.state == 1 && ml < 95f) {
            ml = 0f; // hold attack range
        }
        if (ml > 1e-3f) {
            float step = Math.min(ml, speed * dt);
            rd.position.x += mx / ml * step;
            rd.position.y += my / ml * step;
            rd.position.z += mz / ml * step;
        }
        rd.fireCooldown = Math.max(0f, rd.fireCooldown - dt);
        if (rd.state == 1 && dist < 320f && rd.fireCooldown <= 0f) {
            rd.fireCooldown = 1.7f;
            OrbitEvent shot = OrbitEvent.at(OrbitEvent.Type.ENEMY_SHOT, rd.position.x, rd.position.y, rd.position.z);
            shot.a = rd.id;
            shot.nx = rd.position.x - position.x;
            shot.ny = rd.position.y - position.y;
            shot.nz = rd.position.z - position.z;
            emit(shot);
            damage(7f);
            OrbitEvent hit = OrbitEvent.at(OrbitEvent.Type.PLAYER_HIT, position.x, position.y, position.z);
            hit.value = 7f;
            emit(hit);
        }
    }

    /** Applies damage through shield first, then hull. */
    public void damage(float amount) {
        if (amount <= 0f || !alive) {
            return;
        }
        damageTimer = 0f;
        float left = amount;
        if (shield > 0f) {
            float absorbed = Math.min(shield, left);
            shield -= absorbed;
            left -= absorbed;
        }
        if (left > 0f) {
            hull = Math.max(0f, hull - left);
        }
        if (hull <= 0f) {
            alive = false;
        }
    }
}
