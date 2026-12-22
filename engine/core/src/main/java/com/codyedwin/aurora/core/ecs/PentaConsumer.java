package com.codyedwin.aurora.core.ecs;

/** Callback for typed ECS queries: entity plus four components. */
@FunctionalInterface
public interface PentaConsumer<A, B, C, D> {
    void accept(Entity entity, A a, B b, C c, D d);
}
