package com.codyedwin.aurora.gameplay.combat;

import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.InputState;

/**
 * VK-7 Pulse Rifle state machine: 24-round cell, 620 RPM hitscan trigger, spread bloom, recoil,
 * 1.6 s reload, ADS blend and a charged alt-fire shot. Holds no world state and performs no
 * raycasts - {@code SurfaceSimulation} queries {@link #wantFire()} / {@link #wantAlt()} and calls
 * {@link #consumeShot} / {@link #startReload}.
 */
public final class Weapon {
    public static final String NAME = "VK-7 Pulse Rifle";
    public static final int MAGAZINE_SIZE = 24;
    public static final float FIRE_INTERVAL = 60f / 620f;
    public static final float RELOAD_TIME = 1.55f;
    public static final float ALT_FIRE_INTERVAL = 1.25f;
    public static final int ALT_AMMO_COST = 4;
    public static final float BASE_DAMAGE = 26f;
    public static final float ALT_DAMAGE = 88f;
    public static final float HEADSHOT_MULTIPLIER = 1.6f;
    public static final float HIP_SPREAD = 0.38f;
    public static final float ADS_SPREAD = 0.07f;
    public static final float BLOOM_PER_SHOT = 0.26f;
    public static final float MAX_BLOOM = 3.4f;
    public static final float BLOOM_DECAY = 1.7f;
    public static final float RECOIL_PITCH = 0.62f;
    public static final float ALT_RECOIL_PITCH = 2.8f;
    public static final float RANGE = 110f;
    public static final float ADS_FOV = 46f;

    public int ammoInMagazine = MAGAZINE_SIZE;
    public int reserveAmmo = 96;
    public boolean reloading;
    public float reloadTimer;
    public float fireCooldown;
    public float altCooldown;
    public float bloom;
    /** 0 = hip fire, 1 = fully aiming down sights. */
    public float adsBlend;
    /** Set for one frame when the trigger is pulled on an empty cell. */
    public boolean dryFire;
    public long shotsFired;
    public long altShotsFired;
    public long reloads;

    /** Updates timers/ADS and returns true when the trigger is held and the weapon can act this frame. */
    public void update(float dt, InputState in, boolean canAct) {
        dt = Math.min(Math.max(dt, 0f), 0.05f);
        dryFire = false;
        fireCooldown = Math.max(0f, fireCooldown - dt);
        altCooldown = Math.max(0f, altCooldown - dt);
        bloom = Math.max(0f, bloom - BLOOM_DECAY * dt);
        boolean wantsAds = canAct && in.isHeld(GameAction.ADS) && !reloading;
        adsBlend = com.codyedwin.aurora.core.math.Easing.damp(adsBlend, wantsAds ? 1f : 0f, 11f, dt);
        if (reloading) {
            reloadTimer -= dt;
            if (reloadTimer <= 0f) {
                finishReload();
            }
        }
    }

    public boolean canFire() {
        return !reloading && fireCooldown <= 0f && ammoInMagazine > 0;
    }

    public boolean canAltFire() {
        return !reloading && altCooldown <= 0f && ammoInMagazine >= ALT_AMMO_COST;
    }

    /** True when the player is holding fire and the primary trigger is ready. */
    public boolean wantFire(InputState in, boolean canAct, boolean miningOverride) {
        return canAct && !miningOverride && in.isHeld(GameAction.FIRE) && !reloading && fireCooldown <= 0f && ammoInMagazine > 0;
    }

    /** True when the alt-fire button was pressed and the charged shot is ready. */
    public boolean wantAlt(InputState in, boolean canAct, boolean miningOverride) {
        return canAct && !miningOverride && in.wasPressed(GameAction.ALT_FIRE) && !reloading && altCooldown <= 0f && ammoInMagazine >= ALT_AMMO_COST;
    }

    /** Consumes ammunition and timers for a primary shot; returns the total spread cone (degrees). */
    public float consumePrimaryShot() {
        ammoInMagazine--;
        fireCooldown = FIRE_INTERVAL;
        shotsFired++;
        float spread = (float) Math.toRadians((HIP_SPREAD + (ADS_SPREAD - HIP_SPREAD) * adsBlend) + bloom + (crouchAccuracyBonus));
        bloom = Math.min(MAX_BLOOM, bloom + BLOOM_PER_SHOT);
        return Math.max(0.0005f, spread);
    }

    /** Crouching tightens the spread cone (set by the simulation each frame). */
    public float crouchAccuracyBonus;

    /** Consumes ammunition and timers for a charged alt shot; returns the spread cone (degrees). */
    public float consumeAltShot() {
        ammoInMagazine -= ALT_AMMO_COST;
        altCooldown = ALT_FIRE_INTERVAL;
        fireCooldown = Math.max(fireCooldown, 0.3f);
        altShotsFired++;
        return (float) Math.toRadians(0.12f + 0.2f * (1f - adsBlend));
    }

    public boolean needsReload(InputState in) {
        return !reloading && reserveAmmo > 0 && ammoInMagazine < MAGAZINE_SIZE && (in.wasPressed(GameAction.RELOAD) || (ammoInMagazine == 0 && in.isHeld(GameAction.FIRE)));
    }

    public boolean startReload() {
        if (reloading || reserveAmmo <= 0 || ammoInMagazine >= MAGAZINE_SIZE) {
            return false;
        }
        reloading = true;
        reloadTimer = RELOAD_TIME;
        reloads++;
        return true;
    }

    private void finishReload() {
        reloading = false;
        int need = MAGAZINE_SIZE - ammoInMagazine;
        int take = Math.min(need, reserveAmmo);
        ammoInMagazine += take;
        reserveAmmo -= take;
    }

    /** Adds ammo to the reserve (loot / pickups). Returns the amount actually added. */
    public int addReserve(int amount) {
        int add = Math.max(0, amount);
        reserveAmmo += add;
        return add;
    }

    /** Current spread cone in degrees for HUD crosshair sizing (cosmetic, no bloom randomness). */
    public float crosshairSpreadDegrees() {
        return (HIP_SPREAD + (ADS_SPREAD - HIP_SPREAD) * adsBlend) + bloom + crouchAccuracyBonus;
    }

    /** Reload progress 0..1 (1 = ready) for the HUD reload ring. */
    public float reloadProgress() {
        return reloading ? 1f - Math.max(0f, reloadTimer) / RELOAD_TIME : 1f;
    }

    public void reset() {
        ammoInMagazine = MAGAZINE_SIZE;
        reserveAmmo = 96;
        reloading = false;
        reloadTimer = 0f;
        fireCooldown = 0f;
        altCooldown = 0f;
        bloom = 0f;
        adsBlend = 0f;
        shotsFired = 0;
        altShotsFired = 0;
        reloads = 0;
        crouchAccuracyBonus = 0f;
    }
}
