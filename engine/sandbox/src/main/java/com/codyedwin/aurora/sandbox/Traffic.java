package com.codyedwin.aurora.sandbox;

import com.codyedwin.aurora.core.math.Rng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * v1.1 Living Frontier ambient traffic: five deterministic contacts fly seeded orbital lanes in
 * every world's orbit — a Free Traders hauler, a Helios Authority patrol cutter, an independent
 * mining barge, a Blackwake smuggler and a corsair raider. Positions are a pure function of the
 * world seed, location and shared orbital clock, so host and clients see identical lanes; all
 * hailing outcomes are host-validated by {@link SandboxWorld}.
 */
public final class Traffic {
    public enum Kind {
        TRADER("Trader", Faction.FREE_TRADERS),
        PATROL("Patrol", Faction.HELIOS_AUTHORITY),
        MINER("Miner", Faction.FREE_TRADERS),
        SMUGGLER("Smuggler", Faction.BLACKWAKE),
        RAIDER("Raider", Faction.BLACKWAKE);

        public final String label;
        public final Faction faction;

        Kind(String label, Faction faction) {
            this.label = label;
            this.faction = faction;
        }
    }

    /** Host-validated comms actions exposed by traffic contacts. */
    public enum Action {
        TRADE("trade", "TRADE"),
        SCAN("scan", "SUBMIT TO SCAN"),
        BUY_ORE("buy_ore", "BUY ORE"),
        BUY_CONTRABAND("buy_contraband", "BUY CONTRABAND"),
        PAY_TOLL("pay_toll", "PAY TOLL"),
        DEFY("defy", "DEFY CORSAIRS");

        public final String id;
        public final String label;

        Action(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public static Action parse(String id) {
            if (id == null) {
                return null;
            }
            String norm = id.trim().toLowerCase(Locale.ROOT);
            for (Action a : values()) {
                if (a.id.equals(norm) || a.name().equalsIgnoreCase(norm)) {
                    return a;
                }
            }
            return null;
        }
    }

    /** One deterministic ambient vessel in a world's orbit. */
    public static final class Contact {
        public int id;
        public Kind kind;
        public Faction faction;
        public String name = "";
        public String callSign = "";
        public String shipName = "";
        public String hailLine = "";
        /** Offered good (trader/miner/smuggler), or null for patrol/raider. */
        public Item goods;
        public int itemCount;
        /** Fixed credit price for miner/smuggler/raider offers (0 = market-priced trader crate). */
        public int basePrice;
        public float phase, radius, altitude, angularSpeed;
        private ShipBlueprint blueprint;

        public String roleLabel() {
            return kind.label.toUpperCase(Locale.ROOT);
        }

        /** Distinguishes the contact in the tight HUD markers and comms list. */
        public String tag() {
            return callSign + "  " + kind.label.toUpperCase(Locale.ROOT);
        }

        /** Cached blueprint used to draw the contact's hull in orbit. */
        public ShipBlueprint blueprint() {
            if (blueprint == null) {
                blueprint = switch (kind) {
                    case TRADER -> ShipBlueprint.traderHauler();
                    case PATROL -> ShipBlueprint.patrolCutter();
                    case MINER -> ShipBlueprint.minerBarge();
                    case SMUGGLER, RAIDER -> ShipBlueprint.raiderSkiff();
                };
                blueprint.name = shipName;
            }
            return blueprint;
        }

        public Action primaryAction() {
            return switch (kind) {
                case TRADER -> Action.TRADE;
                case PATROL -> Action.SCAN;
                case MINER -> Action.BUY_ORE;
                case SMUGGLER -> Action.BUY_CONTRABAND;
                case RAIDER -> Action.PAY_TOLL;
            };
        }

        public Action altAction() {
            return kind == Kind.RAIDER ? Action.DEFY : null;
        }

        /** True when the action is a direct purchase/toll that needs credits. */
        public boolean isPaidAction(Action a) {
            if (a == Action.TRADE) {
                return goods != null;
            }
            return a == Action.BUY_ORE || a == Action.BUY_CONTRABAND || a == Action.PAY_TOLL;
        }
    }

    public static final int CONTACT_COUNT = 5;
    /** Comms reach across the whole orbital arena. */
    public static final float HAIL_RANGE = 1400f;

    private static final String[] TRADER_NAMES = {"Meridian Hauler", "Orion Freight", "Solace Cargo", "Vesper Courier"};
    private static final String[] PATROL_NAMES = {"Cutter Vigil", "Cutter Bastion", "Cutter Halcyon", "Cutter Sentinel"};
    private static final String[] MINER_NAMES = {"Prospector Dust Devil", "Prospector Deep Vein", "Rig Sable", "Rig Lantern"};
    private static final String[] SMUGGLER_NAMES = {"Runner Quiet Ledger", "Runner Night Cart", "Runner Velvet", "Runner Pale Horse"};
    private static final String[] RAIDER_NAMES = {"Corsair Red Maw", "Marauder Black Tide", "Reaver Bone Lantern", "Corsair Iron Debt"};

    private Traffic() {
    }

    /** Deterministic contacts for the orbit of {@code planetId} in {@code systemId}. */
    public static List<Contact> contactsFor(Universe u, int systemId, int planetId, long worldSeed) {
        Rng rng = new Rng(CareerMath.hash(worldSeed, systemId * 7919L + planetId, 5500L));
        List<Contact> out = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            Contact c = new Contact();
            c.id = kind.ordinal() + 1;
            c.kind = kind;
            c.faction = kind.faction;
            c.phase = rng.range(0f, 6.2831853f);
            c.radius = 170f + c.id * 46f + rng.range(0f, 24f);
            c.altitude = 14f + c.id * 8f + rng.range(0f, 10f);
            float speed = 0.034f + c.id * 0.006f + rng.range(0f, 0.006f);
            c.angularSpeed = (c.id % 2 == 0 ? -1f : 1f) * speed;
            switch (kind) {
                case TRADER -> {
                    c.name = pick(TRADER_NAMES, rng);
                    c.callSign = "FT-" + rng.range(100, 1000);
                    c.shipName = "Mule Hauler";
                    Item[] legal = {Item.COOLANT, Item.MED_VIALS};
                    c.goods = legal[rng.range(0, legal.length)];
                    c.itemCount = 2;
                    c.hailLine = "Independent hauler running the inner lane. Legal cargo, fair prices, no questions about your hold.";
                }
                case PATROL -> {
                    c.name = pick(PATROL_NAMES, rng);
                    c.callSign = "HA-" + rng.range(100, 1000);
                    c.shipName = "Patrol Cutter";
                    c.hailLine = "Helios Authority lane patrol. Submit to a voluntary customs scan or keep your lane clear.";
                }
                case MINER -> {
                    c.name = pick(MINER_NAMES, rng);
                    c.callSign = "FT-" + rng.range(100, 1000);
                    c.shipName = "Prospector Barge";
                    Item[] raw = {Item.COBALT_ORE, Item.CRYSTAL_SHARD, Item.ICE, Item.REGOLITH, Item.SALVAGE, Item.ALIEN_FIBER};
                    c.goods = raw[rng.range(0, raw.length)];
                    c.itemCount = 3;
                    c.basePrice = 24 + rng.range(0, 22);
                    c.hailLine = "Barge fresh off the belt. Raw ore by the scoop, cheaper than any outpost exchange.";
                }
                case SMUGGLER -> {
                    c.name = pick(SMUGGLER_NAMES, rng);
                    c.callSign = "BW-" + rng.range(100, 1000);
                    c.shipName = "Shadow Runner";
                    Item[] contraband = {Item.SPICE, Item.STIMS};
                    c.goods = contraband[rng.range(0, contraband.length)];
                    c.itemCount = 1;
                    c.basePrice = Math.round(Market.basePrice(c.goods) * (1.08f + rng.range(0f, 0.16f)));
                    c.hailLine = "Quiet channel, no registry. Contraband moves fast if your hold is shielded and your credits are clean.";
                }
                case RAIDER -> {
                    c.name = pick(RAIDER_NAMES, rng);
                    c.callSign = "CS-" + rng.range(100, 1000);
                    c.shipName = "Corsair Skiff";
                    c.basePrice = 55 + rng.range(0, 55);
                    c.hailLine = "Corsair hail: pay the lane toll or we scramble the wing. Your choice, pilot.";
                }
                default -> {
                }
            }
            out.add(c);
        }
        return Collections.unmodifiableList(out);
    }

    private static String pick(String[] pool, Rng rng) {
        return pool[rng.range(0, pool.length)];
    }

    /** Deterministic orbital pose (x, y, z, yawDeg) of a contact at shared orbital time t. */
    public static void orbitPose(Contact c, float t, float[] out) {
        float ang = t * c.angularSpeed + c.phase;
        float x = SandboxWorld.ORBIT_STATION_X + (float) Math.cos(ang) * c.radius;
        float y = SandboxWorld.ORBIT_STATION_Y + c.altitude + (float) Math.sin(t * 0.23f + c.phase) * 7f;
        float z = SandboxWorld.ORBIT_STATION_Z + (float) Math.sin(ang) * c.radius;
        // Tangent direction; flip with lane rotation so contacts face where they fly.
        float sign = c.angularSpeed >= 0f ? 1f : -1f;
        float tx = -sign * (float) Math.sin(ang), tz = sign * (float) Math.cos(ang);
        float yaw = (float) Math.toDegrees(Math.atan2(tx, -tz));
        out[0] = x;
        out[1] = y;
        out[2] = z;
        out[3] = yaw;
    }

    /** Human-readable one-line offer for the comms panel; {@code price} is the effective credit cost. */
    public static String offerSummary(Contact c, int price) {
        if (c == null) {
            return "";
        }
        return switch (c.kind) {
            case TRADER -> String.format(Locale.ROOT, "%d CR FOR %dx %s  |  FREE TRADERS PRICE",
                    price, c.itemCount, c.goods.displayName.toUpperCase(Locale.ROOT));
            case PATROL -> "VOLUNTARY SCAN  |  NO FEE  |  CLEAN PASS EARNS AUTHORITY STANDING";
            case MINER -> String.format(Locale.ROOT, "%d CR FOR %dx %s  |  CRAFTING STOCK",
                    price, c.itemCount, c.goods.displayName.toUpperCase(Locale.ROOT));
            case SMUGGLER -> String.format(Locale.ROOT, "%d CR FOR %dx %s  |  CONTRABAND - SCAN RISK UP",
                    price, c.itemCount, c.goods.displayName.toUpperCase(Locale.ROOT));
            case RAIDER -> String.format(Locale.ROOT, "TOLL %d CR  |  OR DEFY AND SCRAMBLE THE WING", price);
        };
    }
}
