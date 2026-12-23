package com.codyedwin.aurora.sandbox;

import com.codyedwin.aurora.core.math.Rng;

/**
 * v0.9 deterministic outpost/station market. Legal trade goods have per-location price factors
 * (seeded by world seed + location + item) so buying low at one settlement and selling high at
 * another is profitable. Contraband cannot be bought openly; it is fenced on the black market.
 * All effective prices fold in faction standing, background, use-based skills and crew bonuses.
 */
public final class Market {
    private static final Item[] TRADEABLE = {Item.COOLANT, Item.MED_VIALS, Item.SPICE, Item.STIMS};

    private Market() {
    }

    public static Item[] tradeable() {
        return TRADEABLE.clone();
    }

    public static boolean isTradeable(Item item) {
        return item != null && (item == Item.COOLANT || item == Item.MED_VIALS || item == Item.SPICE || item == Item.STIMS);
    }

    public static boolean isContraband(Item item) {
        return item == Item.SPICE || item == Item.STIMS;
    }

    public static int basePrice(Item item) {
        if (item == null) {
            return 0;
        }
        return switch (item) {
            case COOLANT -> 28;
            case MED_VIALS -> 36;
            case SPICE -> 90;
            case STIMS -> 70;
            default -> 0;
        };
    }

    /** Deterministic per-item price factor at a location: 0.70 .. 1.40. */
    public static float locationFactor(long worldSeed, int systemId, int planetId, Item item) {
        if (item == null) {
            return 1f;
        }
        Rng rng = new Rng(CareerMath.hash(worldSeed, systemId * 313L + planetId, 9000L + item.ordinal()));
        return 0.70f + rng.nextFloat() * 0.70f;
    }

    /** Price to buy one legal good at the location (0 when not openly traded). */
    public static int buyPrice(SandboxWorld world, int playerId, int systemId, int planetId, Item item) {
        if (world == null || !isTradeable(item) || isContraband(item)) {
            return 0;
        }
        SandboxWorld.Player p = world.players().get(playerId);
        if (p == null) {
            return 0;
        }
        CareerState c = p.career;
        float standing = Faction.standingMult(c.rep(Faction.FREE_TRADERS));
        // Better standing = better deal: lower buy prices, higher sell prices.
        float mult = 1.15f * locationFactor(world.seed, systemId, planetId, item) * (2f - standing)
                * c.background.marketBuyMult * c.tradeBuyMult();
        return Math.max(1, Math.round(basePrice(item) * mult));
    }

    /** Price received for selling one legal good at the location (0 for contraband). */
    public static int sellPrice(SandboxWorld world, int playerId, int systemId, int planetId, Item item) {
        if (world == null || !isTradeable(item) || isContraband(item)) {
            return 0;
        }
        SandboxWorld.Player p = world.players().get(playerId);
        if (p == null) {
            return 0;
        }
        CareerState c = p.career;
        float standing = Faction.standingMult(c.rep(Faction.FREE_TRADERS));
        float mult = 0.85f * locationFactor(world.seed, systemId, planetId, item) * standing
                * c.background.marketSellMult * c.tradeSellMult() * c.quartermasterSellMult();
        return Math.max(1, Math.round(basePrice(item) * mult));
    }

    /** Black-market fence price for one good (contraband or looted freight). */
    public static int fencePrice(SandboxWorld world, int playerId, int systemId, int planetId, Item item) {
        if (world == null || !isTradeable(item)) {
            return 0;
        }
        SandboxWorld.Player p = world.players().get(playerId);
        if (p == null) {
            return 0;
        }
        CareerState c = p.career;
        float standing = Faction.standingMult(c.rep(Faction.BLACKWAKE));
        float mult = 0.65f * locationFactor(world.seed, systemId, planetId, item) * standing
                * c.background.fenceMult * c.fenceSkillMult();
        return Math.max(1, Math.round(basePrice(item) * mult));
    }

    /** Price for one unit of survey data sold to the Free Traders board. */
    public static int surveyDataPrice(SandboxWorld world, int playerId) {
        if (world == null || !world.players().containsKey(playerId)) {
            return 0;
        }
        CareerState c = world.players().get(playerId).career;
        float standing = Faction.standingMult(c.rep(Faction.FREE_TRADERS));
        float mult = standing * c.background.surveySellMult * c.surveySellMult() * c.surveyorSellMult();
        return Math.max(1, Math.round(45f * mult));
    }
}
