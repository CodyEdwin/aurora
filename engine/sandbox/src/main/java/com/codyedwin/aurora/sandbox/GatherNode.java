package com.codyedwin.aurora.sandbox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Deterministic hand-gathering nodes scattered around Helios Outpost's plateau (y = 6 m, within
 * the flat apron radius). Players walk up and press E to harvest a few raw resources; the host
 * puts that node on a 20 s respawn cooldown. The ring layout guarantees every raw item needed by
 * the opening recipes is reachable within a short walk from spawn.
 */
public final class GatherNode {
    public static final float GATHER_RADIUS = 3.4f;
    public static final float RESPAWN_SECONDS = 20f;
    public static final int YIELD = 3;

    public final int id;
    public final Item item;
    public final float x, y, z, yawDeg;
    public final String name;

    private GatherNode(int id, Item item, float x, float z, float yawDeg, String name) {
        this.id = id;
        this.item = item;
        this.x = x;
        this.y = 6.0f; // Helios Outpost plateau (TerrainField.OUTPOST_HEIGHT)
        this.z = z;
        this.yawDeg = yawDeg;
        this.name = name;
    }

    /** Deterministic factory for procedurally generated frontier-world nodes (same 6 m apron). */
    public static GatherNode create(int id, Item item, float x, float z, float yawDeg, String name) {
        return new GatherNode(id, item, x, z, yawDeg, name);
    }

    public static final List<GatherNode> NODES;

    static {
        List<GatherNode> n = new ArrayList<>();
        // Outer ring (radius ~36 m around the outpost at 0,22): 3 of each primary raw plus a fourth cobalt.
        add(n, Item.COBALT_ORE, 36f, 22f, "Cobalt Outcrop");
        add(n, Item.CRYSTAL_SHARD, 31f, 40f, "Crystal Cluster");
        add(n, Item.REGOLITH, 19f, 54f, "Regolith Mound");
        add(n, Item.SALVAGE, 2f, 58f, "Crash Salvage");
        add(n, Item.CRYSTAL_SHARD, -20f, 53f, "Crystal Cluster");
        add(n, Item.COBALT_ORE, -31f, 40f, "Cobalt Outcrop");
        add(n, Item.REGOLITH, -36f, 22f, "Regolith Mound");
        add(n, Item.SALVAGE, -31f, 4f, "Crash Salvage");
        add(n, Item.COBALT_ORE, -18f, -14f, "Cobalt Outcrop");
        add(n, Item.REGOLITH, 0f, -15f, "Regolith Mound");
        add(n, Item.SALVAGE, 19f, -13f, "Crash Salvage");
        add(n, Item.COBALT_ORE, 33f, 5f, "Cobalt Outcrop");
        // Inner ring (radius ~17 m): fibre shrubs and ice vents tucked between the outpost buildings.
        add(n, Item.ALIEN_FIBER, -6f, 39f, "Fiber Shrub");
        add(n, Item.ALIEN_FIBER, 9f, 42f, "Fiber Shrub");
        add(n, Item.ICE, -25f, 33f, "Ice Vent");
        add(n, Item.ICE, 27f, 43f, "Ice Vent");
        // Starter ring right behind spawn: one of each primary raw so the first recipe is seconds away.
        add(n, Item.COBALT_ORE, 15f, 37f, "Cobalt Outcrop");
        add(n, Item.CRYSTAL_SHARD, -2f, 45f, "Crystal Cluster");
        add(n, Item.REGOLITH, 3f, 36f, "Regolith Mound");
        add(n, Item.SALVAGE, 20f, 32f, "Crash Salvage");
        add(n, Item.ALIEN_FIBER, 10f, 33f, "Fiber Shrub");
        NODES = Collections.unmodifiableList(n);
    }

    private static void add(List<GatherNode> list, Item item, float x, float z, String name) {
        int id = list.size();
        list.add(new GatherNode(id, item, x, z, (id * 47f) % 360f, name));
    }

    public static GatherNode get(int id) {
        return id >= 0 && id < NODES.size() ? NODES.get(id) : null;
    }

    /** Nearest node to (x,z) within {@code maxDist} metres (ignoring respawn state), or null. */
    public static GatherNode nearest(float x, float z, float maxDist) {
        return nearest(NODES, x, z, maxDist);
    }

    /** Nearest node in a per-planet node list on the plateau apron, or null. */
    public static GatherNode nearest(List<GatherNode> nodes, float x, float z, float maxDist) {
        GatherNode best = null;
        if (nodes == null) {
            return null;
        }
        float bestD2 = maxDist * maxDist;
        for (GatherNode g : nodes) {
            float dx = g.x - x, dz = g.z - z;
            float d2 = dx * dx + dz * dz;
            if (d2 <= bestD2) {
                bestD2 = d2;
                best = g;
            }
        }
        return best;
    }
}
