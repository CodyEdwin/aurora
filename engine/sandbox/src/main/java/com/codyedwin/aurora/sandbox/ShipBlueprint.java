package com.codyedwin.aurora.sandbox;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Player-built modular ship on an integer grid (x = width, y = height, z = length). Placement and
 * removal pay/refund {@link Resource} costs (or are free in creative mode); validation checks
 * cockpit/engine presence, 6-neighbour connectivity to the cockpit and the power budget; derived
 * {@link Stats} drive the orbit flight simulation.
 */
public final class ShipBlueprint {
    public static final int MAX_MODULES = 120;
    public static final int GRID_LIMIT = 12;
    public static final int[] COCKPIT_POS = {0, 0, 0};

    public static final class Stats {
        public final float mass, thrust, maxSpeed, boostMult, turnRate, hull, shield, shieldRegen,
                weaponDamage, weaponRate, dps, powerProduced, powerUsed, powerMargin, jumpRangeLy;
        public final int cargo, modules, cannons, gravDrives, miners;

        Stats(float mass, float thrust, float hull, float shield, float shieldRegen, float weaponDamage,
              float weaponRate, float powerProduced, float powerUsed, int cargo, int modules, int cannons) {
            this(mass, thrust, hull, shield, shieldRegen, weaponDamage, weaponRate, powerProduced, powerUsed, cargo,
                    modules, cannons, 0, 0);
        }

        Stats(float mass, float thrust, float hull, float shield, float shieldRegen, float weaponDamage,
              float weaponRate, float powerProduced, float powerUsed, int cargo, int modules, int cannons,
              int gravDrives, int miners) {
            this.mass = Math.max(1f, mass);
            this.thrust = thrust;
            this.maxSpeed = Math.max(80f, Math.min(420f, 70f + (thrust / this.mass) * 55f));
            this.boostMult = 1.45f + Math.min(0.45f, thrust / (this.mass * 160f));
            this.turnRate = Math.max(35f, Math.min(115f, 118f - this.mass * 0.42f));
            this.hull = 60f + hull;
            this.shield = shield;
            this.shieldRegen = 2f + shieldRegen;
            this.weaponDamage = weaponDamage;
            this.weaponRate = weaponRate;
            this.dps = weaponDamage * weaponRate;
            this.powerProduced = powerProduced;
            this.powerUsed = powerUsed;
            this.powerMargin = powerProduced - powerUsed;
            this.cargo = cargo;
            this.modules = modules;
            this.cannons = cannons;
            this.gravDrives = gravDrives;
            this.miners = miners;
            this.jumpRangeLy = gravDrives <= 0 ? 0f : 12f + (gravDrives - 1) * 4f;
        }
    }

    public String name = "Pathfinder Mk I";
    /** Deterministic insertion-ordered grid: cell key "x,y,z" -> module. */
    private final LinkedHashMap<String, ShipModule> cells = new LinkedHashMap<>();

    public static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    public Map<String, ShipModule> cells() {
        return java.util.Collections.unmodifiableMap(cells);
    }

    /** Replaces this blueprint's cells and name with a copy of {@code src}. */
    public void copyFrom(ShipBlueprint src) {
        cells.clear();
        if (src == null) {
            return;
        }
        name = src.name;
        cells.putAll(src.cells);
    }

    public int moduleCount() {
        return cells.size();
    }

    public ShipModule at(int x, int y, int z) {
        return cells.get(key(x, y, z));
    }

    public boolean inBounds(int x, int y, int z) {
        return Math.abs(x) <= GRID_LIMIT && Math.abs(y) <= GRID_LIMIT && Math.abs(z) <= GRID_LIMIT;
    }

    /** True when the module can be afforded (creative = free). */
    public static boolean canAfford(ShipModule module, Resource.Pool pool, boolean creative) {
        if (creative) {
            return true;
        }
        if (pool == null) {
            return false;
        }
        for (Resource r : Resource.values()) {
            if (pool.count(r) < module.cost(r)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Places a module. Returns false when out of bounds, already occupied, over the module cap or
     * unaffordable. Only one cockpit is allowed (re-placing at the cockpit cell is rejected).
     */
    public boolean place(int x, int y, int z, ShipModule module, Resource.Pool pool, boolean creative) {
        if (module == null || !inBounds(x, y, z) || cells.size() >= MAX_MODULES) {
            return false;
        }
        String k = key(x, y, z);
        if (cells.containsKey(k)) {
            return false;
        }
        if (module == ShipModule.COCKPIT && count(ShipModule.COCKPIT) >= 1) {
            return false;
        }
        if (!canAfford(module, pool, creative)) {
            return false;
        }
        if (!creative && pool != null) {
            for (Resource r : Resource.values()) {
                pool.add(r, -module.cost(r));
            }
        }
        cells.put(k, module);
        return true;
    }

    /** Removes a module; refunds its full cost unless creative. Returns the removed module or null. */
    public ShipModule remove(int x, int y, int z, Resource.Pool pool, boolean creative) {
        ShipModule m = cells.remove(key(x, y, z));
        if (m != null && !creative && pool != null) {
            for (Resource r : Resource.values()) {
                pool.add(r, m.cost(r));
            }
        }
        return m;
    }

    public int count(ShipModule module) {
        int n = 0;
        for (ShipModule m : cells.values()) {
            if (m == module) {
                n++;
            }
        }
        return n;
    }

    /** Derived ship performance stats from all placed modules. */
    public Stats stats() {
        float mass = 0, thrust = 0, hull = 0, shield = 0, regen = 0, dmg = 0, rate = 0, produced = 0, used = 0;
        int cargo = 0, cannons = 0, gravDrives = 0, miners = 0;
        for (ShipModule m : cells.values()) {
            mass += m.mass;
            thrust += m.thrust;
            hull += m.hullBonus;
            shield += m.shieldBonus;
            regen += m.shieldRegen;
            if (m == ShipModule.CANNON) {
                cannons++;
                dmg = Math.max(dmg, m.weaponDamage);
                rate = Math.max(rate, m.weaponRate);
            }
            if (m == ShipModule.GRAV) {
                gravDrives++;
            }
            if (m == ShipModule.MINER) {
                miners++;
            }
            if (m.power < 0) {
                produced += -m.power;
            } else {
                used += m.power;
            }
            cargo += m.cargo;
        }
        if (cannons > 1) {
            dmg *= 1f + (cannons - 1) * 0.25f;
        }
        return new Stats(mass, thrust, hull, shield, regen, dmg, rate, produced, used, cargo, cells.size(), cannons,
                gravDrives, miners);
    }

    /** Effective jump range in light-years for a blueprint + reactor allocation (0 without a grav drive or GRAV power). */
    public static float jumpRangeLy(Stats stats, ShipPower power) {
        if (stats == null || power == null || stats.jumpRangeLy <= 0f) {
            return 0f;
        }
        return stats.jumpRangeLy * power.gravRangeMult();
    }

    /** Validation problems (empty list = flight-ready). */
    public List<String> validate() {
        List<String> issues = new ArrayList<>();
        if (cells.isEmpty()) {
            issues.add("Ship is empty");
            return issues;
        }
        if (count(ShipModule.COCKPIT) != 1) {
            issues.add("Needs exactly one Cockpit");
        }
        if (count(ShipModule.ENGINE) < 1) {
            issues.add("Needs at least one Ion Engine");
        }
        int cx = COCKPIT_POS[0], cy = COCKPIT_POS[1], cz = COCKPIT_POS[2];
        if (at(cx, cy, cz) == null) {
            // Locate the cockpit if placed elsewhere.
            cx = Integer.MIN_VALUE;
            for (Map.Entry<String, ShipModule> en : cells.entrySet()) {
                if (en.getValue() == ShipModule.COCKPIT) {
                    String[] p = en.getKey().split(",");
                    cx = Integer.parseInt(p[0]);
                    cy = Integer.parseInt(p[1]);
                    cz = Integer.parseInt(p[2]);
                    break;
                }
            }
        }
        if (cx != Integer.MIN_VALUE) {
            int reached = floodCount(cx, cy, cz);
            if (reached < cells.size()) {
                issues.add((cells.size() - reached) + " disconnected module(s)");
            }
        }
        Stats st = stats();
        if (st.powerMargin < 0f) {
            issues.add("Power deficit " + (int) st.powerMargin + " (" + (int) st.powerProduced + " produced / " + (int) st.powerUsed + " used)");
        }
        return issues;
    }

    public boolean isValid() {
        return validate().isEmpty();
    }

    private int floodCount(int sx, int sy, int sz) {
        ArrayDeque<int[]> q = new ArrayDeque<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        q.add(new int[] {sx, sy, sz});
        seen.add(key(sx, sy, sz));
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] d : dirs) {
                int nx = c[0] + d[0], ny = c[1] + d[1], nz = c[2] + d[2];
                String k = key(nx, ny, nz);
                if (seen.contains(k) || !cells.containsKey(k)) {
                    continue;
                }
                seen.add(k);
                q.add(new int[] {nx, ny, nz});
            }
        }
        return seen.size();
    }

    /** Deterministic text serialization: header + one "x,y,z=MODULE" line per cell. */
    public String serialize() {
        StringBuilder sb = new StringBuilder();
        sb.append("name=").append(name.replace("\n", " ").replace("|", "/")).append('\n');
        for (Map.Entry<String, ShipModule> en : cells.entrySet()) {
            sb.append(en.getKey()).append('=').append(en.getValue().name()).append('\n');
        }
        return sb.toString();
    }

    public static ShipBlueprint deserialize(String text) {
        ShipBlueprint bp = new ShipBlueprint();
        if (text == null) {
            return bp;
        }
        for (String line : text.split("\n")) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("name=")) {
                bp.name = line.substring(5);
            } else {
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String[] xyz = line.substring(0, eq).split(",");
                if (xyz.length != 3) {
                    continue;
                }
                try {
                    int x = Integer.parseInt(xyz[0]), y = Integer.parseInt(xyz[1]), z = Integer.parseInt(xyz[2]);
                    ShipModule m = ShipModule.valueOf(line.substring(eq + 1).trim());
                    if (bp.inBounds(x, y, z)) {
                        bp.cells.put(key(x, y, z), m);
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return bp;
    }

    /** Ready-to-fly starter ship (cockpit, hull, engine, power, cannon, shield) built for free. */
    public static ShipBlueprint starterShip() {
        ShipBlueprint bp = new ShipBlueprint();
        bp.name = "Aurora-7";
        bp.cells.put(key(0, 0, 0), ShipModule.COCKPIT);
        bp.cells.put(key(0, 0, 1), ShipModule.HULL);
        bp.cells.put(key(0, 0, -1), ShipModule.HULL);
        bp.cells.put(key(0, 0, 2), ShipModule.ENGINE);
        bp.cells.put(key(1, 0, 0), ShipModule.POWER);
        bp.cells.put(key(-1, 0, 0), ShipModule.SHIELD);
        bp.cells.put(key(1, 0, -1), ShipModule.CANNON);
        return bp;
    }

    /** Captured NPC raider skiff awarded by commandeering: twin cannons, twin reactors, heavy hull. */
    public static ShipBlueprint raiderSkiff() {
        ShipBlueprint bp = new ShipBlueprint();
        bp.name = "Corsair Skiff";
        bp.cells.put(key(0, 0, 0), ShipModule.COCKPIT);
        bp.cells.put(key(0, 0, 1), ShipModule.HULL);
        bp.cells.put(key(0, 0, -1), ShipModule.HULL);
        bp.cells.put(key(0, 1, -1), ShipModule.HULL);
        bp.cells.put(key(0, 0, -2), ShipModule.ENGINE);
        bp.cells.put(key(0, 1, 1), ShipModule.THRUSTER);
        bp.cells.put(key(1, 0, 0), ShipModule.POWER);
        bp.cells.put(key(-1, 0, 0), ShipModule.POWER);
        bp.cells.put(key(0, 1, 0), ShipModule.SHIELD);
        bp.cells.put(key(1, 0, -1), ShipModule.CANNON);
        bp.cells.put(key(-1, 0, -1), ShipModule.CANNON);
        return bp;
    }

    /** v1.1 ambient Helios Authority patrol cutter: fast interceptor with twin cannons. */
    public static ShipBlueprint patrolCutter() {
        ShipBlueprint bp = new ShipBlueprint();
        bp.name = "Patrol Cutter";
        bp.cells.put(key(0, 0, 0), ShipModule.COCKPIT);
        bp.cells.put(key(0, 0, 1), ShipModule.HULL);
        bp.cells.put(key(0, 0, -1), ShipModule.ENGINE);
        bp.cells.put(key(1, 0, 0), ShipModule.POWER);
        bp.cells.put(key(-1, 0, 0), ShipModule.POWER);
        bp.cells.put(key(0, 1, 0), ShipModule.SHIELD);
        bp.cells.put(key(1, 0, -1), ShipModule.CANNON);
        bp.cells.put(key(-1, 0, -1), ShipModule.CANNON);
        bp.cells.put(key(0, -1, 1), ShipModule.THRUSTER);
        return bp;
    }

    /** v1.1 independent mining barge: broad cargo hull with a belt mining laser. */
    public static ShipBlueprint minerBarge() {
        ShipBlueprint bp = new ShipBlueprint();
        bp.name = "Prospector Barge";
        bp.cells.put(key(0, 0, 0), ShipModule.COCKPIT);
        bp.cells.put(key(0, 0, 1), ShipModule.HULL);
        bp.cells.put(key(0, 0, -1), ShipModule.HULL);
        bp.cells.put(key(0, 0, -2), ShipModule.ENGINE);
        bp.cells.put(key(1, 0, 0), ShipModule.POWER);
        bp.cells.put(key(-1, 0, 0), ShipModule.POWER);
        bp.cells.put(key(0, 1, 0), ShipModule.SHIELD);
        bp.cells.put(key(0, -1, 0), ShipModule.CARGO);
        bp.cells.put(key(0, -1, 1), ShipModule.CARGO);
        bp.cells.put(key(1, 0, -1), ShipModule.MINER);
        return bp;
    }

    /** NPC trader hauler: two reactors, shields and a cargo hold (fills the cargo interior room). */
    public static ShipBlueprint traderHauler() {
        ShipBlueprint bp = new ShipBlueprint();
        bp.name = "Mule Hauler";
        bp.cells.put(key(0, 0, 0), ShipModule.COCKPIT);
        bp.cells.put(key(0, 0, 1), ShipModule.HULL);
        bp.cells.put(key(0, 0, -1), ShipModule.HULL);
        bp.cells.put(key(0, 0, -2), ShipModule.ENGINE);
        bp.cells.put(key(1, 0, 0), ShipModule.POWER);
        bp.cells.put(key(-1, 0, 0), ShipModule.POWER);
        bp.cells.put(key(0, 1, 0), ShipModule.SHIELD);
        bp.cells.put(key(0, -1, 0), ShipModule.CARGO);
        bp.cells.put(key(0, -1, 1), ShipModule.CARGO);
        bp.cells.put(key(0, -1, -1), ShipModule.CARGO);
        return bp;
    }
}
