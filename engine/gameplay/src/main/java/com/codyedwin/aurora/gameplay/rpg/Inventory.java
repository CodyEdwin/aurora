package com.codyedwin.aurora.gameplay.rpg;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/** Simple stack-based inventory keyed by {@link ItemType}. */
public final class Inventory {
    private final EnumMap<ItemType, Integer> counts = new EnumMap<>(ItemType.class);

    public int add(ItemType type, int amount) {
        if (amount <= 0) {
            return 0;
        }
        int next = counts.getOrDefault(type, 0) + amount;
        counts.put(type, next);
        return amount;
    }

    /** Removes up to {@code amount}; returns how many were actually removed. */
    public int remove(ItemType type, int amount) {
        int have = counts.getOrDefault(type, 0);
        int take = Math.min(have, Math.max(0, amount));
        if (take <= 0) {
            return 0;
        }
        int left = have - take;
        if (left == 0) {
            counts.remove(type);
        } else {
            counts.put(type, left);
        }
        return take;
    }

    public int count(ItemType type) {
        return counts.getOrDefault(type, 0);
    }

    public int distinctItems() {
        return counts.size();
    }

    public Map<ItemType, Integer> snapshot() {
        return Collections.unmodifiableMap(new EnumMap<>(counts));
    }

    public void set(ItemType type, int amount) {
        if (amount <= 0) {
            counts.remove(type);
        } else {
            counts.put(type, amount);
        }
    }

    public void clear() {
        counts.clear();
    }
}
