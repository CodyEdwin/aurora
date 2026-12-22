package com.codyedwin.aurora.gameplay.rpg;

/**
 * RPG character sheet: level/XP, health, regenerating shield and energy. Pure state + rules;
 * regeneration delays use a short "recently hurt/used" timer so combat feels deliberate.
 */
public final class PlayerStats {
    public static final float BASE_HEALTH = 100f;
    public static final float BASE_SHIELD = 60f;
    public static final float BASE_ENERGY = 100f;
    private static final float SHIELD_REGEN_DELAY = 4.0f;
    private static final float SHIELD_REGEN_RATE = 26f;
    private static final float ENERGY_REGEN_DELAY = 0.8f;
    private static final float ENERGY_REGEN_RATE = 30f;

    public int level = 1;
    public int xp = 0;
    public int skillPoints = 0;
    public float health = BASE_HEALTH;
    public float maxHealth = BASE_HEALTH;
    public float shield = BASE_SHIELD;
    public float maxShield = BASE_SHIELD;
    public float energy = BASE_ENERGY;
    public float maxEnergy = BASE_ENERGY;
    public float shieldRegenDelay;
    public float energyRegenDelay;
    public float damageTakenTotal;
    public float lastDamageAmount;

    /** XP required to advance from {@code level} to {@code level + 1}. */
    public static int xpForLevel(int level) {
        return 100 + (level - 1) * 90;
    }

    public int xpToNext() {
        return xpForLevel(level);
    }

    public boolean isDead() {
        return health <= 0f;
    }

    /** Applies damage to shield then health. Returns the amount of health actually lost. */
    public float damage(float amount) {
        if (amount <= 0f || isDead()) {
            return 0f;
        }
        lastDamageAmount = amount;
        damageTakenTotal += amount;
        shieldRegenDelay = SHIELD_REGEN_DELAY;
        float remaining = amount;
        if (shield > 0f) {
            float absorbed = Math.min(shield, remaining);
            shield -= absorbed;
            remaining -= absorbed;
        }
        float healthLost = Math.min(health, remaining);
        health -= healthLost;
        if (health < 0f) {
            health = 0f;
        }
        return healthLost;
    }

    public void heal(float amount) {
        health = Math.min(maxHealth, health + Math.max(0f, amount));
    }

    public boolean spendEnergy(float amount) {
        if (energy < amount) {
            return false;
        }
        energy -= amount;
        energyRegenDelay = ENERGY_REGEN_DELAY;
        return true;
    }

    public void restoreEnergy(float amount) {
        energy = Math.min(maxEnergy, energy + Math.max(0f, amount));
    }

    /**
     * Awards XP and applies level-ups (each level: +12 health, +6 shield, +8 energy, full restore,
     * +1 skill point).
     *
     * @return number of levels gained
     */
    public int addXp(int amount) {
        if (amount <= 0) {
            return 0;
        }
        xp += amount;
        int gained = 0;
        while (xp >= xpForLevel(level)) {
            xp -= xpForLevel(level);
            level++;
            gained++;
            maxHealth += 12f;
            maxShield += 6f;
            maxEnergy += 8f;
            skillPoints++;
            health = maxHealth;
            shield = maxShield;
            energy = maxEnergy;
        }
        return gained;
    }

    public void update(float dt) {
        if (isDead()) {
            return;
        }
        shieldRegenDelay = Math.max(0f, shieldRegenDelay - dt);
        if (shieldRegenDelay <= 0f && shield < maxShield) {
            shield = Math.min(maxShield, shield + SHIELD_REGEN_RATE * dt);
        }
        energyRegenDelay = Math.max(0f, energyRegenDelay - dt);
        if (energyRegenDelay <= 0f && energy < maxEnergy) {
            energy = Math.min(maxEnergy, energy + ENERGY_REGEN_RATE * dt);
        }
    }

    public void reset() {
        level = 1;
        xp = 0;
        skillPoints = 0;
        maxHealth = BASE_HEALTH;
        maxShield = BASE_SHIELD;
        maxEnergy = BASE_ENERGY;
        health = maxHealth;
        shield = maxShield;
        energy = maxEnergy;
        shieldRegenDelay = 0f;
        energyRegenDelay = 0f;
        damageTakenTotal = 0f;
        lastDamageAmount = 0f;
    }
}
