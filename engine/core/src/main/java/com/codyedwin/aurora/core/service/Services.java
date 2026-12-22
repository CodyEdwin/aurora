package com.codyedwin.aurora.core.service;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Minimal typed service registry used to decouple engine subsystems from game code. */
public final class Services {
    private final Map<Class<?>, Object> instances = new HashMap<>();
    private final Services parent;

    public Services() {
        this(null);
    }

    /** Creates a child registry that falls back to the parent for unknown services (useful per-scene scopes). */
    public Services(Services parent) {
        this.parent = parent;
    }

    public <T> Services register(Class<T> type, T instance) {
        if (type == null || instance == null) {
            throw new IllegalArgumentException("type and instance are required");
        }
        instances.put(type, instance);
        return this;
    }

    public <T> Services registerLazy(Class<T> type, Supplier<T> supplier) {
        instances.put(type, new LazyService<>(supplier));
        return this;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(Class<T> type) {
        Object value = instances.get(type);
        if (value == null && parent != null) {
            return parent.get(type);
        }
        if (value == null) {
            return null;
        }
        if (value instanceof LazyService<?> lazy) {
            value = lazy.resolve();
            instances.put(type, value);
        }
        return (T) value;
    }

    public <T> T require(Class<T> type) {
        T value = get(type);
        if (value == null) {
            throw new IllegalStateException("No service registered for " + type.getName());
        }
        return value;
    }

    public <T> boolean has(Class<T> type) {
        return instances.containsKey(type) || (parent != null && parent.has(type));
    }

    public <T> void remove(Class<T> type) {
        instances.remove(type);
    }

    public void clear() {
        instances.clear();
    }

    private static final class LazyService<T> {
        private Supplier<T> supplier;
        private T value;

        LazyService(Supplier<T> supplier) {
            this.supplier = supplier;
        }

        T resolve() {
            if (value == null) {
                value = supplier.get();
                supplier = null;
            }
            return value;
        }
    }
}
