package com.codyedwin.aurora.sandbox;

import com.codyedwin.aurora.core.math.Rng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * v1.0 interior loot: deterministic searchable containers that live inside a ship's generated
 * {@link ShipInteriorLayout} (pilot's case, cargo crate, crew locker, engineering toolbox). A
 * container exists when its room exists, and its contents are a pure function of the blueprint
 * name, the ship id and the container kind, so every peer and host validation agree without
 * storing the contents. Looted ids are tracked on {@link SandboxWorld.Ship} and persisted with an
 * optional {@code L|} snapshot row. Pure data: no GL, no Gdx.
 */
public final class ShipLoot {
    /** How close (metres) the walker must stand to open a container. */
    public static final float REACH = 2.4f;

    /** Container kinds, their room and their fixed spot on the deck (ship-local X/Z metres). */
    public enum ContainerKind {
        PILOT_CASE("pilot_case", "PILOT'S CASE", ShipInteriorLayout.RoomId.COCKPIT, -1.9f, -5.45f, 0f),
        CREW_LOCKER("crew_locker", "CREW LOCKER", ShipInteriorLayout.RoomId.CREW, -5.9f, 4.5f, 90f),
        CARGO_CRATE("cargo_crate", "CARGO CRATE", ShipInteriorLayout.RoomId.CARGO, 4.1f, 5.6f, 0f),
        TOOLBOX("toolbox", "ENGINEERING TOOLBOX", ShipInteriorLayout.RoomId.ENGINEERING, 2.0f, 11.8f, 0f);

        public final String id;
        public final String label;
        public final ShipInteriorLayout.RoomId room;
        public final float x, z, yawDeg;

        ContainerKind(String id, String label, ShipInteriorLayout.RoomId room, float x, float z, float yawDeg) {
            this.id = id;
            this.label = label;
            this.room = room;
            this.x = x;
            this.z = z;
            this.yawDeg = yawDeg;
        }
    }

    /** One deterministic loot stack inside a container. */
    public static final class LootItem {
        public final Item item;
        public final int count;

        public LootItem(Item item, int count) {
            this.item = item;
            this.count = Math.max(1, count);
        }
    }

    private static final Item[] RAW_POOL = {
            Item.COBALT_ORE, Item.CRYSTAL_SHARD, Item.REGOLITH, Item.SALVAGE, Item.ALIEN_FIBER, Item.ICE
    };

    private ShipLoot() {
    }

    private static Item[] componentPool() {
        return new Item[] {
                Item.CONTROL_CIRCUIT, Item.POWER_COUPLER, Item.THRUSTER_NOZZLE,
                Item.SHIELD_EMITTER, Item.CANNON_ASSEMBLY, Item.MINING_LASER_HEAD
        };
    }

    /** Containers present on this ship's deck (rooms absent from the layout have no container). */
    public static List<ContainerKind> containers(ShipInteriorLayout layout) {
        if (layout == null) {
            return Collections.emptyList();
        }
        List<ContainerKind> out = new ArrayList<>();
        for (ContainerKind k : ContainerKind.values()) {
            if (layout.hasRoom(k.room)) {
                out.add(k);
            }
        }
        return out;
    }

    public static ContainerKind find(ShipInteriorLayout layout, String id) {
        if (layout == null || id == null) {
            return null;
        }
        String want = id.trim();
        for (ContainerKind k : containers(layout)) {
            if (k.id.equals(want)) {
                return k;
            }
        }
        return null;
    }

    public static ContainerKind nearest(ShipInteriorLayout layout, float x, float z, float radius) {
        if (layout == null) {
            return null;
        }
        ContainerKind best = null;
        float bestD = radius * radius;
        for (ContainerKind k : containers(layout)) {
            float dx = k.x - x, dz = k.z - z;
            float d = dx * dx + dz * dz;
            if (d <= bestD) {
                bestD = d;
                best = k;
            }
        }
        return best;
    }

    public static float distanceTo(ContainerKind k, float x, float z) {
        if (k == null) {
            return Float.MAX_VALUE;
        }
        float dx = k.x - x, dz = k.z - z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * Deterministic contents of a container: same blueprint name + ship id + kind always yields
     * the same stacks (2 stacks, sometimes a third bonus stack). Pure function of its inputs.
     */
    public static List<LootItem> items(ShipBlueprint bp, int shipId, ContainerKind kind) {
        if (kind == null) {
            return Collections.emptyList();
        }
        String name = bp != null && bp.name != null ? bp.name : "";
        long seed = 0x5A17F007C0FFEEL ^ (shipId * 0x9E3779B97F4A7C15L) ^ ((long) kind.ordinal() * 0xBF58476D1CE4E5B9L)
                ^ (name.hashCode() * 0x94D049BB133111EBL);
        Rng rng = new Rng(seed);
        List<LootItem> out = new ArrayList<>();
        switch (kind) {
            case PILOT_CASE -> {
                add(out, Item.PULSE_CELL, rng.range(1, 3));
                add(out, Item.COOLANT, rng.range(1, 3));
                if (rng.chance(0.55f)) {
                    add(out, Item.CRYSTAL_SHARD, rng.range(1, 3));
                }
            }
            case CREW_LOCKER -> {
                add(out, Item.MED_VIALS, rng.range(1, 3));
                add(out, Item.COOLANT, rng.range(1, 3));
                if (rng.chance(0.6f)) {
                    add(out, Item.PULSE_CELL, 1);
                }
            }
            case CARGO_CRATE -> {
                Item[] raw = RAW_POOL;
                int a = rng.nextInt(raw.length);
                int b = (a + 1 + rng.nextInt(raw.length - 1)) % raw.length;
                add(out, raw[a], rng.range(2, 5));
                add(out, raw[b], rng.range(2, 5));
                if (rng.chance(0.5f)) {
                    add(out, rng.chance(0.5f) ? Item.HULL_PLATE : Item.CARBON_WEAVE, rng.range(1, 3));
                }
            }
            case TOOLBOX -> {
                Item[] comps = componentPool();
                int a = rng.nextInt(comps.length);
                int b = (a + 1 + rng.nextInt(comps.length - 1)) % comps.length;
                add(out, comps[a], rng.range(1, 3));
                add(out, comps[b], rng.range(1, 3));
                if (rng.chance(0.35f)) {
                    add(out, Item.CONTROL_CIRCUIT, 1);
                }
            }
            default -> {
            }
        }
        return out;
    }

    private static void add(List<LootItem> out, Item item, int count) {
        if (item == null || count <= 0) {
            return;
        }
        for (int i = 0; i < out.size(); i++) {
            if (out.get(i).item == item) {
                out.set(i, new LootItem(item, out.get(i).count + count));
                return;
            }
        }
        out.add(new LootItem(item, count));
    }

    /** Compact summary such as "2x Pulse Cell, 1x Reactor Coolant" for prompts/toasts. */
    public static String summary(List<LootItem> items) {
        if (items == null || items.isEmpty()) {
            return "empty";
        }
        StringBuilder sb = new StringBuilder();
        for (LootItem li : items) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(li.count).append("x ").append(li.item.displayName);
        }
        return sb.toString();
    }
}
