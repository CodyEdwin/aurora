package com.codyedwin.aurora.sandbox;

import com.codyedwin.aurora.core.math.Rng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic contract board generator. Offers for a location and rotation epoch are a pure
 * function of (world seed, system, planet, epoch) so every peer and every replay sees the same six
 * contracts. Epochs advance with the host world clock ({@link SandboxWorld#ROTATION_SECONDS}).
 */
public final class ContractBoard {
    private ContractBoard() {
    }

    /** Deterministic rotation length in seconds of host world time. */
    public static final float ROTATION_SECONDS = 600f;

    /**
     * Builds the current offer list for one location and epoch: one contract per archetype, in
     * {@link ContractType} declaration order. Difficulty and rewards scale with epoch and body.
     */
    public static List<Contract> offers(long worldSeed, int systemId, int planetId, int epoch,
                                        String systemName, String planetName) {
        List<Contract> out = new ArrayList<>();
        String sys = systemName == null || systemName.isBlank() ? "Helios" : systemName;
        String body = planetName == null || planetName.isBlank() ? "Vesper" : planetName;
        int tier = 1 + Math.floorMod(epoch, 3) + Math.min(2, Math.floorMod(systemId + planetId, 3));
        for (ContractType type : ContractType.values()) {
            Rng rng = new Rng(CareerMath.hash(worldSeed, systemId * 131L + planetId, epoch * 17L + type.ordinal()));
            Contract c = new Contract();
            c.id = type.id() + "-" + systemId + "-" + planetId + "-" + epoch + "-" + type.ordinal();
            c.type = type;
            c.faction = type.faction;
            c.targetKey = type.targetKey;
            c.epoch = epoch;
            c.systemId = systemId;
            c.planetId = planetId;
            c.status = Contract.Status.OFFERED;
            c.targetCount = switch (type) {
                case BOUNTY -> 2 + rng.nextInt(2) + (tier - 1) / 2;
                case SMUGGLE -> 2 + rng.nextInt(2) + (tier - 1) / 2;
                case SURVEY -> 1 + rng.nextInt(2) + (tier - 1) / 3;
                case TRADE -> 4 + rng.nextInt(4) + (tier - 1);
                case RAID -> 1 + rng.nextInt(2) + (tier - 1) / 3;
                case COLONY -> 2 + rng.nextInt(3) + (tier - 1) / 2;
            };
            float swing = 0.85f + rng.nextFloat() * 0.30f;
            c.rewardCredits = Math.max(20, Math.round(type.baseReward * swing * (1f + 0.25f * (tier - 1)) / 5f) * 5);
            c.rewardRep = Math.min(14, 4 + tier * 2);
            switch (type) {
                case BOUNTY -> {
                    c.rewardItem = Item.PULSE_CELL;
                    c.rewardItemCount = 1;
                    c.title = "Bounty: Raider Captains";
                    c.description = "Hunt " + c.targetCount + " raiders near " + sys + " - or board and capture them for double credit.";
                }
                case SMUGGLE -> {
                    c.rewardItem = Item.SPICE;
                    c.rewardItemCount = 1;
                    c.title = "Smuggle: Blackwake Run";
                    c.description = "Fence " + c.targetCount + " units of contraband on the black market without getting caught.";
                }
                case SURVEY -> {
                    c.rewardItem = Item.COOLANT;
                    c.rewardItemCount = 1;
                    c.title = "Survey: " + body + " Reach";
                    c.description = "Scan " + c.targetCount + " world" + (c.targetCount == 1 ? "" : "s") + " with your survey suite for the Free Traders.";
                }
                case TRADE -> {
                    c.rewardItem = Item.MED_VIALS;
                    c.rewardItemCount = 1;
                    c.title = "Trade: " + body + " Freight";
                    c.description = "Buy low and sell " + c.targetCount + " units of legal goods at outpost markets.";
                }
                case RAID -> {
                    c.rewardItem = Item.STIMS;
                    c.rewardItemCount = 1;
                    c.title = "Raid: " + sys + " Shipping Lanes";
                    c.description = "Raid " + c.targetCount + " Free Trader hauler" + (c.targetCount == 1 ? "" : "s") + " in orbit and fence the loot.";
                }
                case COLONY -> {
                    c.rewardItem = Item.HULL_PLATE;
                    c.rewardItemCount = 2;
                    c.title = "Colony: Settle " + body;
                    c.description = "Place structures, upgrade your outpost or hire crew " + c.targetCount + " times to grow " + body + ".";
                }
            }
            c.title = clean(c.title);
            c.description = clean(c.description);
            out.add(c);
        }
        return Collections.unmodifiableList(out);
    }

    /** Finds an offer by id in a generated list, or null. */
    public static Contract find(List<Contract> offers, String id) {
        if (offers == null || id == null) {
            return null;
        }
        for (Contract c : offers) {
            if (c.id.equals(id)) {
                return c;
            }
        }
        return null;
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace("|", "/").replace("\n", " ").trim();
    }

    /** Human-readable time until the board rotates again, e.g. "07:30". */
    public static String rotationCountdown(float worldTime) {
        float period = ROTATION_SECONDS;
        float left = period - (worldTime - (float) Math.floor(worldTime / period) * period);
        int secs = (int) Math.ceil(Math.max(0f, left));
        return String.format(Locale.ROOT, "%02d:%02d", secs / 60, secs % 60);
    }
}
