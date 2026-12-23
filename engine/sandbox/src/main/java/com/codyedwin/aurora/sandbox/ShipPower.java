package com.codyedwin.aurora.sandbox;

import java.util.Locale;

/**
 * Starfield-style reactor power allocation across four ship systems: ENG (engines), WPN (weapons),
 * SHD (shields) and GRAV (grav drive). Reactor surplus grants a total pip capacity; each channel
 * holds 0..{@link #MAX_PER_CHANNEL} pips. The balanced default ({@code 2,2,2,2}) is the identity
 * calibration: every multiplier is exactly 1.0 so existing v0.6 flight balance is unchanged until
 * the player actually redirects power.
 */
public final class ShipPower {
    public enum Channel {
        ENG("ENG", "ENGINES", "Thrust & boost"),
        WPN("WPN", "WEAPONS", "Fire rate & damage"),
        SHD("SHD", "SHIELDS", "Capacity & recharge"),
        GRAV("GRAV", "GRAV DRIVE", "Jump charge rate");

        public final String code;
        public final String title;
        public final String blurb;

        Channel(String code, String title, String blurb) {
            this.code = code;
            this.title = title;
            this.blurb = blurb;
        }
    }

    public static final int BASE_CAPACITY = 8;
    public static final int BONUS_CAP = 4;
    public static final int MAX_PER_CHANNEL = 4;
    public static final int DEFAULT_PIPS = 2;

    private int capacity;
    private final int[] pips = new int[4];

    /**
     * Creates a normalized allocation: each channel clamped to 0..4 and total usage clamped to
     * {@code capacity} (excess is trimmed from GRAV toward ENG deterministically).
     */
    public ShipPower(int capacity, int eng, int wpn, int shd, int grav) {
        this.capacity = Math.max(0, Math.min(24, capacity));
        pips[0] = clampPip(eng);
        pips[1] = clampPip(wpn);
        pips[2] = clampPip(shd);
        pips[3] = clampPip(grav);
        trimToCapacity();
    }

    public static int clampPip(int v) {
        return Math.max(0, Math.min(MAX_PER_CHANNEL, v));
    }

    /** Pip capacity from a blueprint's reactor surplus (base 8 + up to 4 reserve pips). */
    public static int capacityFor(ShipBlueprint.Stats stats) {
        if (stats == null) {
            return BASE_CAPACITY;
        }
        int bonus = (int) Math.floor(Math.max(0f, stats.powerMargin) / 12f);
        return BASE_CAPACITY + Math.max(0, Math.min(BONUS_CAP, bonus));
    }

    /** Balanced default allocation (identity multipliers) for a blueprint. */
    public static ShipPower forBlueprint(ShipBlueprint bp) {
        int cap = bp == null ? BASE_CAPACITY : capacityFor(bp.stats());
        return new ShipPower(cap, DEFAULT_PIPS, DEFAULT_PIPS, DEFAULT_PIPS, DEFAULT_PIPS);
    }

    /** Parses the compact "eng,wpn,shd,grav" form; malformed input falls back to defaults. */
    public static ShipPower parse(String text, int capacity) {
        if (text == null || text.isBlank()) {
            return new ShipPower(capacity, DEFAULT_PIPS, DEFAULT_PIPS, DEFAULT_PIPS, DEFAULT_PIPS);
        }
        String[] p = text.trim().split(",");
        if (p.length < 4) {
            return new ShipPower(capacity, DEFAULT_PIPS, DEFAULT_PIPS, DEFAULT_PIPS, DEFAULT_PIPS);
        }
        try {
            return new ShipPower(capacity, Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()),
                    Integer.parseInt(p[2].trim()), Integer.parseInt(p[3].trim()));
        } catch (NumberFormatException e) {
            return new ShipPower(capacity, DEFAULT_PIPS, DEFAULT_PIPS, DEFAULT_PIPS, DEFAULT_PIPS);
        }
    }

    public ShipPower copy() {
        return new ShipPower(capacity, pips[0], pips[1], pips[2], pips[3]);
    }

    public int capacity() {
        return capacity;
    }

    public int pips(Channel c) {
        return pips[c.ordinal()];
    }

    public int pips(int index) {
        return pips[Math.max(0, Math.min(3, index))];
    }

    public int totalUsed() {
        return pips[0] + pips[1] + pips[2] + pips[3];
    }

    public int free() {
        return Math.max(0, capacity - totalUsed());
    }

    /** Replaces the capacity (e.g. after installing another reactor) and trims excess usage. */
    public void setCapacity(int newCapacity) {
        this.capacity = Math.max(0, Math.min(24, newCapacity));
        trimToCapacity();
    }

    public boolean canIncrease(Channel c) {
        int i = c.ordinal();
        return pips[i] < MAX_PER_CHANNEL && totalUsed() < capacity;
    }

    public boolean canDecrease(Channel c) {
        return pips[c.ordinal()] > 0;
    }

    /** Moves one pip on a channel; returns true when the allocation changed. */
    public boolean adjust(Channel c, int delta) {
        int i = c.ordinal();
        int old = pips[i];
        if (delta > 0) {
            int room = Math.min(MAX_PER_CHANNEL - pips[i], capacity - totalUsed());
            pips[i] += Math.min(delta, Math.max(0, room));
        } else if (delta < 0) {
            pips[i] = Math.max(0, pips[i] + delta);
        }
        return pips[i] != old;
    }

    /** Sets one channel (clamped, trimming other channels if needed). */
    public boolean setPips(Channel c, int value) {
        int i = c.ordinal();
        int old = pips[i];
        pips[i] = clampPip(value);
        if (totalUsed() > capacity) {
            // Trim other channels first (GRAV back toward ENG), then this channel as a last resort.
            for (int k = 3; k >= 0 && totalUsed() > capacity; k--) {
                if (k == i) {
                    continue;
                }
                int excess = totalUsed() - capacity;
                int cut = Math.min(excess, pips[k]);
                pips[k] -= cut;
            }
            if (totalUsed() > capacity) {
                pips[i] -= totalUsed() - capacity;
            }
        }
        return pips[i] != old;
    }

    /** Applies a raw allocation from the wire/local controls; returns true when valid + accepted. */
    public boolean applyRaw(int eng, int wpn, int shd, int grav) {
        if (eng < 0 || wpn < 0 || shd < 0 || grav < 0
                || eng > MAX_PER_CHANNEL || wpn > MAX_PER_CHANNEL || shd > MAX_PER_CHANNEL || grav > MAX_PER_CHANNEL) {
            return false;
        }
        if (eng + wpn + shd + grav > capacity) {
            return false;
        }
        boolean changed = pips[0] != eng || pips[1] != wpn || pips[2] != shd || pips[3] != grav;
        pips[0] = eng;
        pips[1] = wpn;
        pips[2] = shd;
        pips[3] = grav;
        return changed;
    }

    private void trimToCapacity() {
        for (int k = 3; k >= 0 && totalUsed() > capacity; k--) {
            int excess = totalUsed() - capacity;
            pips[k] = Math.max(0, pips[k] - excess);
        }
    }

    // ---- Derived effects (all identity at the balanced default 2/2/2/2) ----

    /** Top-speed multiplier: 0 pips = 0.88x, 2 = 1.00x, 4 = 1.12x. */
    public float speedMult() {
        return 1f + (pips[0] - DEFAULT_PIPS) * 0.06f;
    }

    /** Boost multiplier: 0 pips = 0.90x, 2 = 1.00x, 4 = 1.10x. */
    public float boostMult() {
        return 1f + (pips[0] - DEFAULT_PIPS) * 0.05f;
    }

    /** Boost energy drain multiplier: 0 pips = 1.12x, 2 = 1.00x, 4 = 0.88x. */
    public float boostDrainMult() {
        return 1f - (pips[0] - DEFAULT_PIPS) * 0.06f;
    }

    /** True when weapons have at least one pip (0 pips = cannons offline). */
    public boolean weaponsOnline() {
        return pips[1] > 0;
    }

    /** Fire cooldown multiplier divisor: 1 pip = 0.90x, 2 = 1.00x, 3 = 1.10x, 4 = 1.20x. */
    public float fireRateMult() {
        if (!weaponsOnline()) {
            return 0f;
        }
        return 1f + (pips[1] - DEFAULT_PIPS) * 0.10f;
    }

    /** Shot damage multiplier: 1 pip = 0.92x, 2 = 1.00x, 3 = 1.08x, 4 = 1.16x. */
    public float damageMult() {
        if (!weaponsOnline()) {
            return 0f;
        }
        return 1f + (pips[1] - DEFAULT_PIPS) * 0.08f;
    }

    /** Shield capacity multiplier; 0 pips takes shields offline (0). */
    public float shieldCapacityMult() {
        if (pips[2] <= 0) {
            return 0f;
        }
        return 1f + (pips[2] - DEFAULT_PIPS) * 0.10f;
    }

    /** Shield regeneration multiplier; 0 pips takes shields offline (0). */
    public float shieldRegenMult() {
        if (pips[2] <= 0) {
            return 0f;
        }
        return 1f + (pips[2] - DEFAULT_PIPS) * 0.15f;
    }

    /** Grav-drive charge fraction gained per second (0 pips = not charging, 2 = 0.08/s). */
    public float gravRatePerSec() {
        int g = pips[3];
        if (g <= 0) {
            return 0f;
        }
        return 0.045f + (g - 1) * 0.035f;
    }

    /** Grav-drive jump range multiplier from GRAV pips (0 pips offline, 2 = 1.00x identity, 4 = 1.15x). */
    public float gravRangeMult() {
        if (pips[3] <= 0) {
            return 0f;
        }
        return 1f + (pips[3] - DEFAULT_PIPS) * 0.075f;
    }

    /** Seconds to full grav charge at the current allocation (Float.POSITIVE_INFINITY when offline). */
    public float gravChargeSeconds() {
        float r = gravRatePerSec();
        return r <= 0f ? Float.POSITIVE_INFINITY : 1f / r;
    }

    public String serialize() {
        return pips[0] + "," + pips[1] + "," + pips[2] + "," + pips[3];
    }

    public String summary() {
        return String.format(Locale.ROOT, "ENG %d  WPN %d  SHD %d  GRAV %d  (%d/%d)",
                pips[0], pips[1], pips[2], pips[3], totalUsed(), capacity);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof ShipPower p)) {
            return false;
        }
        return capacity == p.capacity && pips[0] == p.pips[0] && pips[1] == p.pips[1]
                && pips[2] == p.pips[2] && pips[3] == p.pips[3];
    }

    @Override
    public int hashCode() {
        return ((capacity * 31 + pips[0]) * 31 + pips[1]) * 31 * 31 + pips[2] * 31 + pips[3];
    }
}
