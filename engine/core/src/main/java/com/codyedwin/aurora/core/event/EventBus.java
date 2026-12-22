package com.codyedwin.aurora.core.event;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Simple synchronous, type-keyed publish/subscribe bus. Listeners registered for a supertype also
 * receive events of subtypes, in registration order. Publishing is re-entrancy safe: events
 * published from a listener are delivered immediately to the current listener snapshot.
 */
public final class EventBus {
    private static final class Subscription {
        final Class<?> type;
        final Consumer<Object> consumer;

        Subscription(Class<?> type, Consumer<Object> consumer) {
            this.type = type;
            this.consumer = consumer;
        }
    }

    private final Map<Class<?>, List<Subscription>> byType = new HashMap<>();
    private final boolean deliverToSuperTypes;

    public EventBus() {
        this(false);
    }

    public EventBus(boolean deliverToSuperTypes) {
        this.deliverToSuperTypes = deliverToSuperTypes;
    }

    /** Subscribes to events that are exactly of the given runtime class (or any class when supertype delivery is enabled). */
    public <E> void subscribe(Class<E> type, Consumer<? super E> consumer) {
        @SuppressWarnings("unchecked")
        Consumer<Object> erased = (Consumer<Object>) consumer;
        byType.computeIfAbsent(type, k -> new ArrayList<>()).add(new Subscription(type, erased));
    }

    public <E> void unsubscribe(Class<E> type, Consumer<? super E> consumer) {
        List<Subscription> list = byType.get(type);
        if (list == null) {
            return;
        }
        list.removeIf(s -> s.consumer == consumer || s.consumer.equals(consumer));
        if (list.isEmpty()) {
            byType.remove(type);
        }
    }

    /** Publishes an event to all matching subscribers of its runtime class. */
    public void publish(Object event) {
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        if (!deliverToSuperTypes) {
            dispatch(event.getClass(), event);
            return;
        }
        dispatchHierarchy(event.getClass(), event, new java.util.HashSet<>());
    }

    private void dispatchHierarchy(Class<?> type, Object event, java.util.Set<Class<?>> visited) {
        if (type == null || !visited.add(type)) {
            return;
        }
        dispatch(type, event);
        dispatchHierarchy(type.getSuperclass(), event, visited);
        for (Class<?> iface : type.getInterfaces()) {
            dispatchHierarchy(iface, event, visited);
        }
    }

    private void dispatch(Class<?> type, Object event) {
        List<Subscription> list = byType.get(type);
        if (list == null || list.isEmpty()) {
            return;
        }
        // Copy so listeners can subscribe/unsubscribe while an event is being delivered.
        Subscription[] snapshot = list.toArray(new Subscription[0]);
        for (Subscription s : snapshot) {
            s.consumer.accept(event);
        }
    }

    public void clear() {
        byType.clear();
    }
}
