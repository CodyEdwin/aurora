package com.codyedwin.aurora.sandbox;

import com.codyedwin.aurora.core.math.Rng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Deterministic crew recruitment board at outposts/stations: four candidates per location and
 * rotation epoch, derived purely from the world seed and location. Candidates are returned as
 * {@link CrewMember} values with negative ids (offers); hiring assigns a positive roster id.
 */
public final class CrewMarket {
    public static final int OFFER_COUNT = 4;
    private static final String[] NAMES = {
            "Mara Voss", "Dex Okafor", "Juno Park", "Kael Reyes", "Sable Quinn", "Iris Tan",
            "Bram Holt", "Nia Calder", "Oren Pike", "Vale Strand", "Talia Rho", "Cass Moreno",
            "Wren Osei", "Harlan Vex", "Miko Sato", "Rhea Novak"
    };

    private CrewMarket() {
    }

    public static List<CrewMember> offers(long worldSeed, int systemId, int planetId, int epoch) {
        Rng rng = new Rng(CareerMath.hash(worldSeed, systemId * 257L + planetId, epoch * 31L + 4242L));
        int[] pool = new int[NAMES.length];
        for (int i = 0; i < pool.length; i++) {
            pool[i] = i;
        }
        // Partial Fisher-Yates shuffle for deterministic distinct names.
        for (int i = 0; i < OFFER_COUNT; i++) {
            int j = i + rng.nextInt(pool.length - i);
            int t = pool[i];
            pool[i] = pool[j];
            pool[j] = t;
        }
        int maxLevel = 1 + Math.min(2, (Math.max(0, epoch) + Math.max(0, planetId)) / 2);
        List<CrewMember> out = new ArrayList<>();
        for (int i = 0; i < OFFER_COUNT; i++) {
            CrewMember c = new CrewMember();
            c.id = -(i + 1);
            c.name = NAMES[pool[i]];
            c.level = 1 + rng.nextInt(maxLevel);
            c.station = CrewStation.UNASSIGNED;
            c.wage = 16 + c.level * 10;
            c.hireCost = 70 + c.level * 55;
            out.add(c);
        }
        return Collections.unmodifiableList(out);
    }
}
