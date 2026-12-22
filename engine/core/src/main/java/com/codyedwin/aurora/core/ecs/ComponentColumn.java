package com.codyedwin.aurora.core.ecs;

import java.util.Arrays;

/** Dense component storage for one component type inside an {@link Archetype}. */
final class ComponentColumn {
    private Object[] data = new Object[16];

    Object get(int row) {
        return data[row];
    }

    void set(int row, Object value) {
        data[row] = value;
    }

    void clear(int row) {
        data[row] = null;
    }

    void swapRemove(int row, int last) {
        data[row] = data[last];
        data[last] = null;
    }

    void ensure(int capacity) {
        if (capacity > data.length) {
            data = Arrays.copyOf(data, Math.max(capacity, data.length * 2));
        }
    }
}
