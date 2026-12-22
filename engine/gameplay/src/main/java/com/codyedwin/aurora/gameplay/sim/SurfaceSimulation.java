package com.codyedwin.aurora.gameplay.sim;

import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.core.math.Easing;
import com.codyedwin.aurora.core.math.Rng;
import com.codyedwin.aurora.gameplay.combat.HitResult;
import com.codyedwin.aurora.gameplay.combat.Weapon;
import com.codyedwin.aurora.gameplay.enemy.Enemy;
import com.codyedwin.aurora.gameplay.enemy.EnemySystem;
import com.codyedwin.aurora.gameplay.enemy.EnemyType;
import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.gameplay.interact.InteractionSystem;
import com.codyedwin.aurora.gameplay.player.PlayerController;
import com.codyedwin.aurora.gameplay.rpg.Inventory;
import com.codyedwin.aurora.gameplay.rpg.ItemType;
import com.codyedwin.aurora.gameplay.rpg.PlayerStats;
import com.codyedwin.aurora.gameplay.rpg.QuestLog;
import com.codyedwin.aurora.gameplay.rpg.SaveData;
import com.codyedwin.aurora.physics.CollisionWorld;
import com.codyedwin.aurora.physics.RayHit;
import com.codyedwin.aurora.world.TerrainField;
import com.codyedwin.aurora.world.WorldLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Headless, deterministic simulation of the on-foot Vesper Frontier loop. Owns the player
 * controller, VK-7 rifle, enemy AI, RPG state, interaction/mining logic and loot pickups, and
 * reports everything that happens as {@link SimEvent}s so rendering, audio and UI stay decoupled.
 *
 * <p>Update contract: call {@link #update(float, InputState)} once per fixed step with the frame's
 * input, then consume {@link #events()} and call {@code input.endFrame()}. No GL or Gdx.app state
 * is touched, so tests and the screenshot harness drive the exact same code as the live game.
 */
public final class SurfaceSimulation {
    public enum Mode {
        PLAYING, DEAD, VICTORY
    }

    public static final float MINING_TIME = 2.8f;
    public static final float MINING_REACH = 6.5f;
    public static final float PICKUP_MAGNET_RANGE = 4.6f;
    public static final float PICKUP_COLLECT_RANGE = 1.05f;
    public static final float STEP_DISTANCE = 2.1f;
    public static final float XP_RELAY = 20f;
    public static final float XP_BEACON = 25f;
    public static final float XP_SHRINE = 35f;
    public static final float XP_ORE_DEPOSIT = 12f;

    /** A collectible dropped by enemies. */
    public static final class Pickup {
        public ItemType type;
        public int amount;
        public final Vector3 position = new Vector3();
        public float age;
        public float phase;
        public boolean taken;
    }

    public final CollisionWorld collision;
    public final WorldLayout layout;
    public final TerrainField terrain;
    public final PlayerController player = new PlayerController();
    public final Weapon weapon = new Weapon();
    public final PlayerStats stats = new PlayerStats();
    public final Inventory inventory = new Inventory();
    public final QuestLog quests = new QuestLog();
    public final EnemySystem enemies;
    public final InteractionSystem interactions;
    public final Rng rng;
    public final List<Pickup> pickups = new ArrayList<>();
    private final List<SimEvent> events = new ArrayList<>();
    private final List<Enemy> spottedThisFrame = new ArrayList<>();

    public Mode mode = Mode.PLAYING;
    /** Set once the player dismisses the victory screen so the victory event does not re-fire. */
    public boolean victoryAcknowledged;
    public float time;
    public float playTime;

    // ---- transient presentation-facing state (refreshed every update) ----
    public boolean scannerActive;
    public float scannerBlend;
    public boolean mining;
    /** Set for one update when the player interacts with the Aurora-7 to launch into orbit. */
    public boolean launchRequested;
    public String miningTargetId = "";
    public float miningBeamTimer;
    /** HUD prompt state copied from the interaction query. */
    public boolean promptVisible;
    public String promptLabel = "";
    public String promptKind = "";
    public String promptTargetId = "";
    public float promptDistance;
    public float promptProgress;
    public float lastHitMarkerAge = 99f;
    public boolean lastHitCrit;
    public float damageFlash;
    public float pickupFlash;
    public float hitFlashOnKill;
    public final Vector3 lastHitPoint = new Vector3();

    // ---- internal scratch ----
    private final Vector3 eye = new Vector3();
    private final Vector3 lookDir = new Vector3();
    private final Vector3 tmp = new Vector3();
    private final Vector3 tmpRight = new Vector3();
    private final Vector3 tmpUp = new Vector3();
    private final HitResult worldHit = new HitResult();
    private final HitResult enemyHit = new HitResult();
    private final RayHit rayHit = new RayHit();
    private final Map<String, Float> oreIntegrity = new HashMap<>();

    public SurfaceSimulation(CollisionWorld collision, WorldLayout layout, Rng rng) {
        this.collision = collision;
        this.layout = layout;
        this.terrain = layout.terrain;
        this.rng = rng;
        this.enemies = new EnemySystem(rng.fork(0xBEEF));
        this.interactions = new InteractionSystem(layout);
        reset();
    }

    /** Resets the whole session to the initial spawn state (new game). */
    public void reset() {
        float spawnY = terrain.height(layout.spawnX, layout.spawnZ);
        player.teleport(layout.spawnX, spawnY, layout.spawnZ, layout.spawnYawDeg, -2f);
        weapon.reset();
        stats.reset();
        inventory.clear();
        quests.reset();
        interactions.clearUsed();
        enemies.clear();
        enemies.spawnFromLayout(layout, terrain::height);
        pickups.clear();
        oreIntegrity.clear();
        rng.reseed(0xA0B0A);
        events.clear();
        mode = Mode.PLAYING;
        victoryAcknowledged = false;
        time = 0f;
        playTime = 0f;
        scannerActive = false;
        scannerBlend = 0f;
        mining = false;
        promptVisible = false;
        lastHitMarkerAge = 99f;
        damageFlash = 0f;
        pickupFlash = 0f;
        hitFlashOnKill = 0f;
    }

    /** Dismisses the victory state so the player can keep exploring (quests stay complete). */
    public void acknowledgeVictory() {
        victoryAcknowledged = true;
        if (mode == Mode.VICTORY) {
            mode = Mode.PLAYING;
        }
    }

    /** Events produced by the most recent {@link #update} call (valid until the next update). */
    public List<SimEvent> events() {
        return events;
    }

    private void emit(SimEvent event) {
        events.add(event);
    }

    // ------------------------------------------------------------------ main step

    // Instrumentation: CPU split of the last update() call in nanoseconds (on-device telemetry).
    public long perfPlayerNs, perfPromptNs, perfEnemyNs, perfOtherNs;

    /** Advances the simulation by {@code dt} seconds using the given player intent. */
    public void update(float dt, InputState in) {
        long tPerfStart = System.nanoTime();
        dt = Math.min(Math.max(dt, 0f), 0.05f);
        events.clear();
        spottedThisFrame.clear();
        launchRequested = false;
        time += dt;
        lastHitMarkerAge += dt;
        damageFlash = Math.max(0f, damageFlash - dt * 1.9f);
        pickupFlash = Math.max(0f, pickupFlash - dt * 2.5f);
        hitFlashOnKill = Math.max(0f, hitFlashOnKill - dt * 2.2f);

        boolean alive = mode == Mode.PLAYING;
        if (alive) {
            playTime += dt;
        }

        // ---- player look + movement ----
        player.eye(eye);
        player.lookDirection(lookDir);
        float speedScale = alive ? 1f - 0.38f * weapon.adsBlend : 0f;
        player.update(dt, in, collision, alive && weapon.adsBlend < 0.5f, speedScale, alive);
        player.eye(eye);
        player.lookDirection(lookDir);
        if (player.jumpedThisFrame) {
            emit(SimEvent.at(SimEvent.Type.JUMP, player.position.x, player.position.y, player.position.z));
        }
        if (player.landedImpact > 6f) {
            SimEvent e = SimEvent.at(SimEvent.Type.LAND, player.position.x, player.position.y, player.position.z);
            e.value = player.landedImpact;
            emit(e);
        }
        // Footstep cadence.
        if (player.stepDistance >= STEP_DISTANCE) {
            player.stepDistance -= STEP_DISTANCE;
            if (player.onGround) {
                emit(SimEvent.at(SimEvent.Type.FOOTSTEP, player.position.x, player.position.y, player.position.z));
            }
        }
        // Thruster dash (costs energy, dispenses with aim-down-sights).
        if (alive && in.wasPressed(GameAction.DASH) && player.dashCooldown <= 0f && player.dashTimer <= 0f
                && stats.spendEnergy(PlayerController.DASH_ENERGY_COST) && player.startDash(in)) {
            SimEvent e = SimEvent.at(SimEvent.Type.DASH, player.position.x, player.position.y, player.position.z);
            e.nx = player.velocity.x;
            e.ny = player.velocity.y;
            e.nz = player.velocity.z;
            emit(e);
        }

        perfPlayerNs = System.nanoTime() - tPerfStart;
        long tPrompt = System.nanoTime();
        // ---- scanner, interaction prompt ----
        scannerActive = alive && in.isHeld(GameAction.SCANNER);
        scannerBlend = Easing.damp(scannerBlend, scannerActive ? 1f : 0f, 10f, dt);
        InteractionSystem.Prompt prompt = alive ? interactions.find(eye, lookDir, scannerActive ? 1.2f : 0f) : null;
        updatePromptState(prompt);

        // ---- weapon timers, reload handling, mining cutter, firing ----
        boolean wasReloading = weapon.reloading;
        weapon.crouchAccuracyBonus = player.crouching ? -0.14f : 0f;
        weapon.update(dt, in, alive);
        if (wasReloading && !weapon.reloading) {
            emit(SimEvent.text(SimEvent.Type.RELOAD_END, "VK-7 reloaded"));
        }
        mining = false;
        miningBeamTimer = Math.max(0f, miningBeamTimer - dt);
        if (alive && prompt != null && prompt.target.kind.equals("ore") && prompt.distance <= MINING_REACH && in.isHeld(GameAction.FIRE)) {
            updateMining(prompt, dt);
        } else if (alive && weapon.needsReload(in)) {
            if (weapon.startReload()) {
                emit(SimEvent.text(SimEvent.Type.RELOAD_START, "Reloading VK-7"));
            }
        }
        if (alive && !mining) {
            if (weapon.wantAlt(in, true, false)) {
                float spread = weapon.consumeAltShot();
                fireRay(spread, true);
                player.addRecoil(Weapon.ALT_RECOIL_PITCH, rng.signed() * 0.5f);
            } else if (weapon.wantFire(in, true, false)) {
                float spread = weapon.consumePrimaryShot();
                fireRay(spread, false);
                player.addRecoil(Weapon.RECOIL_PITCH * (0.85f + 0.35f * rng.nextFloat()) * (1f - 0.35f * weapon.adsBlend), rng.signed() * 0.22f);
            } else if (in.isHeld(GameAction.FIRE) && !weapon.reloading && weapon.fireCooldown <= 0f && weapon.ammoInMagazine == 0) {
                if (weapon.reserveAmmo <= 0) {
                    emit(SimEvent.text(SimEvent.Type.DRY_FIRE, "No cells"));
                    weapon.fireCooldown = 0.35f;
                } else if (weapon.startReload()) {
                    emit(SimEvent.text(SimEvent.Type.RELOAD_START, "Reloading VK-7"));
                }
            }
        }

        // ---- interaction key ----
        if (alive && prompt != null && in.wasPressed(GameAction.INTERACT) && !prompt.target.kind.equals("ore")) {
            useInteractable(prompt);
        }

        perfPromptNs = System.nanoTime() - tPrompt;
        long tEnemy = System.nanoTime();
        // ---- enemies ----
        EnemySystem.AttackListener attacks = (enemy, damage, ranged, origin) -> onEnemyAttack(enemy, damage, ranged, origin);
        enemies.update(dt, player.position, eye, alive, collision, attacks, spottedThisFrame);
        for (Enemy e : spottedThisFrame) {
            SimEvent ev = SimEvent.at(SimEvent.Type.ENEMY_SPOT, e.position.x, e.position.y, e.position.z);
            ev.a = e.id;
            emit(ev);
        }

        perfEnemyNs = System.nanoTime() - tEnemy;
        long tOther = System.nanoTime();
        // ---- pickups ----
        updatePickups(dt);

        // ---- stats regeneration + death/victory transitions ----
        stats.update(dt);
        if (alive && stats.isDead()) {
            mode = Mode.DEAD;
            emit(SimEvent.at(SimEvent.Type.PLAYER_DIED, eye.x, eye.y, eye.z));
        }
        if (mode == Mode.PLAYING && quests.allCompleted() && !victoryAcknowledged) {
            mode = Mode.VICTORY;
            emit(SimEvent.text(SimEvent.Type.VICTORY, "Vesper Frontier secured"));
        }
        perfOtherNs = System.nanoTime() - tOther;
    }

    // ------------------------------------------------------------------ prompt / mining / interaction

    private void updatePromptState(InteractionSystem.Prompt prompt) {
        if (prompt == null) {
            promptVisible = false;
            return;
        }
        promptVisible = true;
        promptLabel = prompt.label;
        promptKind = prompt.target.kind;
        promptTargetId = prompt.target.id;
        promptDistance = prompt.distance;
        float integ = oreIntegrity.getOrDefault(prompt.target.id, 1f);
        promptProgress = prompt.target.kind.equals("ore") ? 1f - integ : 1f;
    }

    /** Current integrity (1 = full, 0 = depleted) of an ore interactable. */
    public float oreIntegrity(String id) {
        return oreIntegrity.getOrDefault(id, 1f);
    }

    private void updateMining(InteractionSystem.Prompt prompt, float dt) {
        mining = true;
        String id = prompt.target.id;
        float integ = Math.max(0f, oreIntegrity.getOrDefault(id, 1f) - dt / MINING_TIME);
        oreIntegrity.put(id, integ);
        miningTargetId = id;
        if (miningBeamTimer <= 0f) {
            miningBeamTimer = 0.11f;
            SimEvent tick = SimEvent.at(SimEvent.Type.MINE_TICK, prompt.target.x, prompt.target.y, prompt.target.z);
            tick.value = integ;
            emit(tick);
            lastHitPoint.set(prompt.target.x, prompt.target.y, prompt.target.z);
        }
        if (integ <= 0f) {
            interactions.markUsed(id);
            oreIntegrity.remove(id);
            SimEvent done = SimEvent.at(SimEvent.Type.ORE_DEPLETED, prompt.target.x, prompt.target.y, prompt.target.z);
            done.text = "Cobalt deposit depleted";
            emit(done);
            int amount = 2 + rng.nextInt(2);
            inventory.add(ItemType.COBALT, amount);
            pickupFlash = 0.6f;
            emit(SimEvent.text(SimEvent.Type.QUEST_UPDATE, "+" + amount + " Cobalt Crystal"));
            grantXp((int) XP_ORE_DEPOSIT);
            notifyQuest("ore", 1);
        }
    }

    private void useInteractable(InteractionSystem.Prompt prompt) {
        String id = prompt.target.id;
        String kind = prompt.target.kind;
        switch (kind) {
            case "terminal" -> {
                interactions.markUsed(id);
                SimEvent ev = SimEvent.text(SimEvent.Type.INTERACT, "Comms relay restored - signal locked");
                emit(ev);
                grantXp((int) XP_RELAY);
                notifyQuest("relay", 1);
            }
            case "beacon" -> {
                interactions.markUsed(id);
                SimEvent ev = SimEvent.text(SimEvent.Type.INTERACT, prompt.target.label + " - survey ping planted");
                emit(ev);
                grantXp((int) XP_BEACON);
                notifyQuest(id, 1);
            }
            case "shrine" -> {
                interactions.markUsed(id);
                emit(SimEvent.text(SimEvent.Type.INTERACT, "The monoliths answer - resonance attuned"));
                grantXp((int) XP_SHRINE);
                notifyQuest("shrine", 1);
            }
            case "ship" -> {
                launchRequested = true;
                emit(SimEvent.text(SimEvent.Type.INTERACT, "Aurora-7 preflight checks pass - launching to orbit"));
            }
            default -> {
            }
        }
    }

    private void grantXp(int amount) {
        int before = stats.level;
        int gained = stats.addXp(amount);
        if (gained > 0) {
            handleLevelGainFrom(before, gained);
        }
    }

    private void handleLevelGainFrom(int previousLevel, int gained) {
        for (int i = 0; i < gained; i++) {
            int newLevel = previousLevel + 1 + i;
            SimEvent ev = SimEvent.text(SimEvent.Type.LEVEL_UP, "Level " + newLevel + " - Pathfinder rank up");
            ev.a = newLevel;
            emit(ev);
        }
    }

    private void notifyQuest(String key, int amount) {
        List<QuestLog.Update> updates = quests.notify(key, amount);
        for (QuestLog.Update u : updates) {
            if (u.questCompleted) {
                SimEvent ev = SimEvent.text(SimEvent.Type.QUEST_UPDATE, "Quest complete: " + u.questTitle + "  (+" + u.rewardXp + " XP)");
                emit(ev);
                grantXp(u.rewardXp);
            } else {
                SimEvent ev = SimEvent.text(SimEvent.Type.QUEST_UPDATE, u.questTitle + " - " + u.progress + "/" + u.target);
                emit(ev);
            }
        }
    }

    // ------------------------------------------------------------------ weapon ray casts

    /** Fires a hitscan ray with spread from the player's eye along the look direction. */
    private void fireRay(float spreadRadians, boolean alt) {
        SimEvent shot = SimEvent.at(alt ? SimEvent.Type.ALT_SHOT : SimEvent.Type.SHOT, eye.x, eye.y, eye.z);
        // Build an orthonormal basis around the look direction and offset inside the spread cone.
        tmpRight.set(lookDir).crs(Vector3.Y);
        if (tmpRight.len2() < 1e-6f) {
            tmpRight.set(1f, 0f, 0f);
        }
        tmpRight.nor();
        tmpUp.set(tmpRight).crs(lookDir).nor();
        float angle = rng.nextFloat() * 6.2831853f;
        float radius = (float) Math.sqrt(rng.nextFloat()) * spreadRadians;
        Vector3 dir = new Vector3(lookDir).mulAdd(tmpRight, (float) Math.cos(angle) * radius).mulAdd(tmpUp, (float) Math.sin(angle) * radius).nor();
        shot.nx = dir.x;
        shot.ny = dir.y;
        shot.nz = dir.z;
        shot.value = (float) Math.toDegrees(spreadRadians);
        emit(shot);

        // Nearest hit across world geometry, enemies and ore nodes.
        float maxDist = Weapon.RANGE;
        worldHit.reset();
        enemyHit.reset();
        boolean world = collision.raycast(eye, dir, maxDist, rayHit);
        if (world) {
            worldHit.hit = true;
            worldHit.kind = 1;
            worldHit.t = rayHit.t;
            worldHit.point.set(rayHit.point);
            worldHit.normal.set(rayHit.normal);
        }
        float limit = world ? rayHit.t : maxDist;
        int enemyIndex = enemies.raycast(eye, dir, limit, enemyHit);
        // Ore formations can be chipped by bullets (spark + chip, no resource yield).
        int oreIndex = -1;
        float oreT = limit;
        for (int i = 0; i < layout.oreNodes.size(); i++) {
            WorldLayout.Prop ore = layout.oreNodes.get(i);
            float t = raySphere(eye, dir, ore.x, ore.y + 1.3f, ore.z, 1.7f);
            if (t >= 0f && t < oreT) {
                oreT = t;
                oreIndex = i;
            }
        }
        if (enemyIndex >= 0 && enemyHit.t <= (world ? rayHit.t : Float.MAX_VALUE)) {
            Enemy target = enemies.get(enemyIndex);
            float base = alt ? Weapon.ALT_DAMAGE : Weapon.BASE_DAMAGE;
            float dmg = base * (enemyHit.crit ? Weapon.HEADSHOT_MULTIPLIER : 1f);
            boolean died = enemies.damage(target, dmg, enemyHit.crit);
            SimEvent hit = SimEvent.at(SimEvent.Type.HIT_ENEMY, enemyHit.point.x, enemyHit.point.y, enemyHit.point.z);
            hit.nx = enemyHit.normal.x;
            hit.ny = enemyHit.normal.y;
            hit.nz = enemyHit.normal.z;
            hit.value = dmg;
            hit.a = target.id;
            hit.b = enemyHit.crit ? 1 : 0;
            emit(hit);
            lastHitMarkerAge = 0f;
            lastHitCrit = enemyHit.crit;
            lastHitPoint.set(enemyHit.point);
            if (died) {
                onEnemyKilled(target, enemyIndex);
            }
        } else if (oreIndex >= 0) {
            WorldLayout.Prop ore = layout.oreNodes.get(oreIndex);
            SimEvent hit = SimEvent.at(SimEvent.Type.HIT_WORLD, eye.x + dir.x * oreT, eye.y + dir.y * oreT, eye.z + dir.z * oreT);
            hit.nx = -dir.x;
            hit.ny = -dir.y;
            hit.nz = -dir.z;
            hit.a = 1;
            emit(hit);
        } else if (world) {
            SimEvent hit = SimEvent.at(SimEvent.Type.HIT_WORLD, rayHit.point.x, rayHit.point.y, rayHit.point.z);
            hit.nx = rayHit.normal.x;
            hit.ny = rayHit.normal.y;
            hit.nz = rayHit.normal.z;
            hit.a = 0;
            emit(hit);
        }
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

    private void onEnemyKilled(Enemy target, int index) {
        hitFlashOnKill = 1f;
        int before = stats.level;
        int gained = stats.addXp(target.type.xpReward);
        SimEvent died = SimEvent.at(SimEvent.Type.ENEMY_DIED, target.position.x, target.position.y, target.position.z);
        died.a = target.type.ordinal();
        died.b = target.id;
        died.value = target.type.xpReward;
        emit(died);
        if (gained > 0) {
            handleLevelGainFrom(before, gained);
        }
        // Loot showers.
        if (target.type == EnemyType.SENTINEL) {
            spawnPickup(ItemType.COBALT, 1 + rng.nextInt(2), target.position.x, target.position.y + 1.2f, target.position.z);
            if (rng.chance(0.55f)) {
                spawnPickup(ItemType.CELL, 2, target.position.x + 0.5f, target.position.y + 1.1f, target.position.z - 0.4f);
            }
            if (rng.chance(0.4f)) {
                spawnPickup(ItemType.PLATING, 1, target.position.x - 0.5f, target.position.y + 1.1f, target.position.z + 0.4f);
            }
            notifyQuest("sentinel", 1);
        } else {
            spawnPickup(ItemType.CRYSTAL_CORE, 1, target.position.x, target.position.y, target.position.z);
            if (rng.chance(0.5f)) {
                spawnPickup(ItemType.CELL, 2, target.position.x + 0.4f, target.position.y, target.position.z + 0.4f);
            }
        }
    }

    private void spawnPickup(ItemType type, int amount, float x, float y, float z) {
        Pickup p = new Pickup();
        p.type = type;
        p.amount = amount;
        p.position.set(x, y, z);
        p.age = 0f;
        p.phase = rng.nextFloat() * 6.2831853f;
        pickups.add(p);
    }

    private void updatePickups(float dt) {
        float px = player.position.x, py = player.position.y + 0.9f, pz = player.position.z;
        for (int i = pickups.size() - 1; i >= 0; i--) {
            Pickup p = pickups.get(i);
            p.age += dt;
            float dx = px - p.position.x, dy = py - p.position.y, dz = pz - p.position.z;
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (mode == Mode.PLAYING && p.age > 0.35f && dist < PICKUP_MAGNET_RANGE) {
                float pull = Math.min(1f, 9.5f * dt / Math.max(dist, 0.25f));
                p.position.x += dx * pull;
                p.position.y += dy * pull;
                p.position.z += dz * pull;
                if (dist < PICKUP_COLLECT_RANGE) {
                    collectPickup(p);
                    pickups.remove(i);
                }
            }
        }
    }

    private void collectPickup(Pickup p) {
        p.taken = true;
        pickupFlash = 0.8f;
        switch (p.type) {
            case CELL -> weapon.addReserve(6 * p.amount);
            case MEDGEL -> stats.heal(45f);
            default -> inventory.add(p.type, p.amount);
        }
        SimEvent ev = SimEvent.at(SimEvent.Type.PICKUP, p.position.x, p.position.y, p.position.z);
        ev.a = p.type.ordinal();
        ev.value = p.amount;
        ev.text = "+" + p.amount + " " + p.type.displayName;
        emit(ev);
    }

    // ------------------------------------------------------------------ enemy attacks

    private void onEnemyAttack(Enemy enemy, float damage, boolean ranged, Vector3 origin) {
        if (mode != Mode.PLAYING) {
            return;
        }
        SimEvent attack = SimEvent.at(ranged ? SimEvent.Type.ENEMY_ATTACK : SimEvent.Type.ENEMY_ATTACK, origin.x, origin.y, origin.z);
        attack.value = damage;
        attack.a = ranged ? 1 : 0;
        attack.b = enemy.id;
        // Ranged bolts are hitscan projectiles that can be blocked by cover.
        if (ranged) {
            tmp.set(eye).sub(origin);
            float len = tmp.len();
            if (len > 0.01f) {
                tmp.scl(1f / len);
                if (collision.raycast(origin, tmp, len - 0.3f, rayHit)) {
                    attack.a = 0; // blocked by the world
                    attack.x = rayHit.point.x;
                    attack.y = rayHit.point.y;
                    attack.z = rayHit.point.z;
                    emit(attack);
                    return;
                }
            }
        }
        emit(attack);
        float applied = damage * (1f - 0.35f * scannerBlend * 0f); // reserved for future shield buffs
        float healthLost = stats.damage(applied);
        damageFlash = Math.min(1f, damageFlash + 0.55f + healthLost * 0.02f);
        SimEvent hit = SimEvent.at(SimEvent.Type.PLAYER_HIT, eye.x, eye.y, eye.z);
        hit.value = applied;
        hit.a = ranged ? 1 : 0;
        hit.b = enemy.id;
        emit(hit);
        if (stats.isDead()) {
            mode = Mode.DEAD;
            emit(SimEvent.at(SimEvent.Type.PLAYER_DIED, eye.x, eye.y, eye.z));
        }
    }

    // ------------------------------------------------------------------ save / load

    /** Captures the full session state into a flat, JSON-serialisable payload. */
    public SaveData captureSave() {
        SaveData d = new SaveData();
        d.px = player.position.x;
        d.py = player.position.y;
        d.pz = player.position.z;
        d.yaw = player.yawDeg;
        d.pitch = player.pitchDeg;
        d.level = stats.level;
        d.xp = stats.xp;
        d.skillPoints = stats.skillPoints;
        d.health = stats.health;
        d.maxHealth = stats.maxHealth;
        d.shield = stats.shield;
        d.maxShield = stats.maxShield;
        d.energy = stats.energy;
        d.maxEnergy = stats.maxEnergy;
        d.ammoMagazine = weapon.ammoInMagazine;
        d.ammoReserve = weapon.reserveAmmo;
        d.items = new int[ItemType.values().length];
        for (ItemType t : ItemType.values()) {
            d.items[t.ordinal()] = inventory.count(t);
        }
        d.questIndex = quests.activeIndex();
        List<QuestLog.Quest> qs = quests.quests();
        d.questProgress = new int[qs.size()][];
        for (int i = 0; i < qs.size(); i++) {
            List<QuestLog.Objective> objs = qs.get(i).objectives;
            d.questProgress[i] = new int[objs.size()];
            for (int j = 0; j < objs.size(); j++) {
                d.questProgress[i][j] = objs.get(j).progress;
            }
        }
        Set<String> used = interactions.usedSnapshot();
        d.usedInteractables = used.toArray(new String[0]);
        d.oreIds = oreIntegrity.keySet().toArray(new String[0]);
        d.oreIntegrity = new float[d.oreIds.length];
        for (int i = 0; i < d.oreIds.length; i++) {
            d.oreIntegrity[i] = oreIntegrity.get(d.oreIds[i]);
        }
        List<Enemy> es = enemies.enemies();
        d.enemyDead = new boolean[es.size()];
        d.enemyHp = new float[es.size()];
        for (int i = 0; i < es.size(); i++) {
            d.enemyDead[i] = es.get(i).isDead();
            d.enemyHp[i] = es.get(i).hp;
        }
        d.playTime = playTime;
        return d;
    }

    /** Restores the session from a payload produced by {@link #captureSave()}. */
    public void applySave(SaveData d) {
        reset();
        player.teleport(d.px, d.py, d.pz, d.yaw, d.pitch);
        stats.level = d.level;
        stats.xp = d.xp;
        stats.skillPoints = d.skillPoints;
        stats.maxHealth = d.maxHealth;
        stats.maxShield = d.maxShield;
        stats.maxEnergy = d.maxEnergy;
        stats.health = d.health;
        stats.shield = d.shield;
        stats.energy = d.energy;
        weapon.ammoInMagazine = d.ammoMagazine;
        weapon.reserveAmmo = d.ammoReserve;
        for (ItemType t : ItemType.values()) {
            if (t.ordinal() < d.items.length) {
                inventory.set(t, d.items[t.ordinal()]);
            }
        }
        quests.restore(d.questIndex, d.questProgress);
        for (String id : d.usedInteractables) {
            interactions.markUsed(id);
        }
        for (int i = 0; i < d.oreIds.length; i++) {
            oreIntegrity.put(d.oreIds[i], d.oreIntegrity[i]);
        }
        List<Enemy> es = enemies.enemies();
        for (int i = 0; i < es.size() && i < d.enemyDead.length; i++) {
            Enemy e = es.get(i);
            e.hp = d.enemyHp[i];
            if (d.enemyDead[i]) {
                e.hp = 0f;
                e.state = Enemy.State.DEAD;
                e.deadAge = 999f;
                e.animation = "death";
                e.dropSpawned = true;
            }
        }
        playTime = d.playTime;
        mode = stats.isDead() ? Mode.DEAD : quests.allCompleted() ? Mode.VICTORY : Mode.PLAYING;
    }

    // ------------------------------------------------------------------ bot / harness helpers

    /**
     * Drives the input state as a simple combat bot for the screenshot harness: walks toward a
     * target point, optionally aims at an enemy and fires. Deterministic and headless. Returns true
     * once the bot is within {@code arriveRadius} of the target.
     */
    public boolean driveBot(InputState in, float targetX, float targetZ, float arriveRadius, int aimEnemyId, boolean fire) {
        float dx = targetX - player.position.x, dz = targetZ - player.position.z;
        float dist = (float) Math.sqrt(dx * dx + dz * dz);
        in.setMove(0f, 0f);
        if (dist > arriveRadius) {
            float desiredYaw = (float) Math.toDegrees(Math.atan2(dx, -dz));
            float delta = desiredYaw - player.yawDeg;
            while (delta > 180f) delta -= 360f;
            while (delta < -180f) delta += 360f;
            in.addLook((float) Math.toRadians(delta) * 0.35f, 0f);
            in.setMove(0f, 1f);
        } else {
            Enemy target = findEnemyById(aimEnemyId);
            if (target != null && !target.isDead()) {
                target.aimPoint(tmp);
                float ddx = tmp.x - eye.x, ddy = tmp.y - eye.y, ddz = tmp.z - eye.z;
                float dl = (float) Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
                float desiredYaw = (float) Math.toDegrees(Math.atan2(ddx, -ddz));
                float desiredPitch = (float) Math.toDegrees(Math.asin(Math.max(-1f, Math.min(1f, ddy / Math.max(dl, 1e-4f)))));
                float dy = desiredYaw - player.yawDeg;
                while (dy > 180f) dy -= 360f;
                while (dy < -180f) dy += 360f;
                float dp = desiredPitch - player.pitchDeg;
                float gain = Math.min(1f, 12f * Math.max(0.016f, 1f / 60f));
                in.addLook((float) Math.toRadians(dy) * gain, (float) Math.toRadians(dp) * gain);
                if (fire && Math.abs(dy) < 3f && Math.abs(dp) < 3f) {
                    in.press(GameAction.FIRE);
                }
            }
        }
        return dist <= arriveRadius;
    }

    /** Finds an enemy by its stable id (or null). */
    public Enemy findEnemyById(int id) {
        for (Enemy e : enemies.enemies()) {
            if (e.id == id) {
                return e;
            }
        }
        return null;
    }

    /** First living enemy within {@code range} of the player (for bot aiming). */
    public Enemy nearestLivingEnemy(float range) {
        Enemy best = null;
        float bestD = range * range;
        for (Enemy e : enemies.enemies()) {
            if (e.isDead()) continue;
            float dx = e.position.x - player.position.x, dz = e.position.z - player.position.z;
            float d = dx * dx + dz * dz;
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }
}
