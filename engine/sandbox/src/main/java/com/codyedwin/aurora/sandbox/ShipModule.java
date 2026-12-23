package com.codyedwin.aurora.sandbox;

import java.util.EnumMap;
import java.util.Map;

/**
 * Catalog of ship modules placed on the shipyard grid. Costs are paid in mined resources
 * ({@link Resource}); stats feed {@link ShipBlueprint.Stats} and therefore the orbit flight model.
 */
public enum ShipModule {
    COCKPIT("Cockpit", 8f, 0f, 4f, 0f, 40f, 0f, 0f, 0f, 0, new int[] {6, 0, 0, 2}),
    HULL("Hull Plate", 4f, 0f, 0f, 0f, 30f, 0f, 0f, 0f, 0, new int[] {3, 0, 0, 2}),
    ENGINE("Ion Engine", 6f, 26f, 8f, 0f, 0f, 0f, 0f, 0f, 0, new int[] {4, 0, 1, 2}),
    THRUSTER("Maneuver Thruster", 3f, 14f, 5f, 0f, 0f, 0f, 0f, 0f, 0, new int[] {3, 0, 1, 0}),
    CANNON("Pulse Cannon", 4f, 0f, 6f, 0f, 5f, 0f, 14f, 7f, 0, new int[] {4, 1, 0, 0}),
    SHIELD("Deflector Shield", 5f, 0f, 8f, 0f, 0f, 35f, 0f, 0f, 0, new int[] {2, 1, 0, 2}),
    CARGO("Cargo Bay", 4f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 20, new int[] {3, 0, 0, 1}),
    MINER("Mining Laser", 3f, 0f, 5f, 0f, 0f, 0f, 0f, 0f, 0, new int[] {2, 1, 1, 0}),
    POWER("Fusion Reactor", 6f, 0f, -26f, 0f, 0f, 0f, 0f, 0f, 0, new int[] {4, 1, 2, 0}),
    GRAV("Grav Drive", 5f, 0f, 12f, 0f, 0f, 0f, 0f, 0f, 0, new int[] {4, 2, 1, 1}),
    SHIELD_CARGO("Shielded Cargo", 4f, 0f, 3f, 0f, 0f, 10f, 0f, 0f, 8, new int[] {3, 1, 0, 2});

    public final String displayName;
    public final float mass;
    public final float thrust;
    /** Positive = consumes power, negative = produces power. */
    public final float power;
    public final float shieldRegen;
    public final float hullBonus;
    public final float shieldBonus;
    public final float weaponDamage;
    public final float weaponRate;
    public final int cargo;
    private final int[] cost = new int[4];

    ShipModule(String displayName, float mass, float thrust, float power, float shieldRegen, float hullBonus,
               float shieldBonus, float weaponDamage, float weaponRate, int cargo, int[] cost) {
        this.displayName = displayName;
        this.mass = mass;
        this.thrust = thrust;
        this.power = power;
        this.shieldRegen = shieldRegen;
        this.hullBonus = hullBonus;
        this.shieldBonus = shieldBonus;
        this.weaponDamage = weaponDamage;
        this.weaponRate = weaponRate;
        this.cargo = cargo;
        System.arraycopy(cost, 0, this.cost, 0, 4);
    }

    public int cost(Resource r) {
        return cost[r.ordinal()];
    }

    public Map<Resource, Integer> costMap() {
        Map<Resource, Integer> m = new EnumMap<>(Resource.class);
        for (Resource r : Resource.values()) {
            if (cost[r.ordinal()] > 0) {
                m.put(r, cost[r.ordinal()]);
            }
        }
        return m;
    }
}
