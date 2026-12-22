package com.codyedwin.aurora.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.core.ecs.ComponentType;
import com.codyedwin.aurora.core.ecs.Entity;
import com.codyedwin.aurora.core.ecs.Hierarchy;
import com.codyedwin.aurora.core.ecs.SnapshotIO;
import com.codyedwin.aurora.core.ecs.Transform;
import com.codyedwin.aurora.core.ecs.TransformSystem;
import com.codyedwin.aurora.core.ecs.World;
import com.codyedwin.aurora.core.event.EventBus;
import com.codyedwin.aurora.core.service.Services;
import com.codyedwin.aurora.core.time.FrameTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class CoreSubsystemsTest {
    static final class Stats {
        int level = 1;
        String name = "pathfinder";
        float[] values = {1f, 2f, 3f};
    }

    static final class Marker {
        boolean flag = true;
    }

    @Test
    void eventBusDispatchesByRuntimeTypeAndSupportsUnsubscribe() {
        EventBus bus = new EventBus();
        List<String> seen = new ArrayList<>();
        java.util.function.Consumer<Object> all = e -> seen.add("all:" + e);
        bus.subscribe(String.class, (String s) -> seen.add("str:" + s));
        bus.subscribe(Integer.class, (Integer i) -> seen.add("int:" + i));
        bus.publish("hello");
        bus.publish(42);
        bus.publish(3.5f);
        assertEquals(List.of("str:hello", "int:42"), seen);

        // Supertype-delivering bus also fires Object subscribers.
        EventBus superBus = new EventBus(true);
        superBus.subscribe(Object.class, all);
        superBus.subscribe(CharSequence.class, (CharSequence s) -> seen.add("cs:" + s));
        superBus.publish("x");
        assertEquals(List.of("str:hello", "int:42", "all:x", "cs:x"), seen);

        // Unsubscribe during delivery must not break the in-flight dispatch.
        EventBus local = new EventBus();
        AtomicInteger calls = new AtomicInteger();
        java.util.function.Consumer<String> second = s -> calls.addAndGet(10);
        java.util.function.Consumer<String> first = s -> {
            calls.incrementAndGet();
            local.unsubscribe(String.class, second);
        };
        local.subscribe(String.class, first);
        local.subscribe(String.class, second);
        local.publish("a");
        local.publish("b");
        assertEquals(12, calls.get()); // second listener ran once (10), first listener ran twice (2)
        assertThrows(IllegalArgumentException.class, () -> local.publish(null));
    }

    @Test
    void servicesResolveLazyAndParentFallback() {
        Services parent = new Services();
        Services child = new Services(parent);
        AtomicInteger created = new AtomicInteger();
        parent.registerLazy(StringBuilder.class, () -> {
            created.incrementAndGet();
            return new StringBuilder("lazy");
        });
        parent.register(Integer.class, 5);
        assertTrue(parent.has(StringBuilder.class));
        assertEquals(0, created.get());
        assertSame(parent.require(StringBuilder.class), parent.require(StringBuilder.class));
        assertEquals(1, created.get());
        assertEquals(5, child.require(Integer.class));
        child.register(Integer.class, 9);
        assertEquals(9, child.require(Integer.class));
        assertEquals(5, parent.require(Integer.class));
        assertFalse(child.has(Double.class));
        assertThrows(IllegalStateException.class, () -> child.require(Double.class));
    }

    @Test
    void frameTimeClampsScalesAndAccumulatesFixedSteps() {
        FrameTime time = new FrameTime(0.1f, 0.05f);
        assertEquals(0.1f, time.tick(0.5f), 1e-6f); // clamped to maxDelta
        time = new FrameTime(0.1f, 0.05f);
        for (int i = 0; i < 200; i++) {
            time.tick(0.05f);
        }
        assertEquals(20f, time.fps(), 0.5f);
        assertEquals(10f, time.elapsed(), 1e-3f);
        FrameTime fixed = new FrameTime(0.1f, 0.05f);
        fixed.setTimeScale(0.5f);
        assertEquals(0.025f, fixed.tick(0.05f), 1e-6f);
        assertEquals(0, fixed.consumeFixedSteps(10));
        fixed.tick(0.05f); // accumulator reaches exactly 0.05 in scaled time
        assertTrue(fixed.nextFixedStep());
        fixed.tick(10f);
        assertEquals(0.05f, fixed.delta(), 1e-6f); // clamped to 0.1 then scaled by 0.5
        fixed.tick(10f);
        fixed.tick(10f);
        assertEquals(1, fixed.consumeFixedSteps(1)); // capped: backlog is reduced to one fixed step
        assertTrue(fixed.nextFixedStep());
        assertFalse(fixed.nextFixedStep());
    }

    @Test
    void snapshotRoundTripPreservesComponents() {
        World world = new World();
        ComponentType<Stats> stats = world.register(Stats.class, Stats::new);
        ComponentType<Marker> marker = world.register(Marker.class, Marker::new);
        Entity a = world.create();
        Entity b = world.create();
        Stats sa = new Stats();
        sa.level = 7;
        sa.name = "vanguard";
        world.set(a, stats, sa);
        world.set(a, marker, new Marker());
        world.set(b, stats, new Stats());
        World oldWorld = world;

        String text = SnapshotIO.toJson(SnapshotIO.capture(world, stats, marker));
        SnapshotIO.WorldData parsed = SnapshotIO.fromJson(text);
        assertEquals(2, parsed.entities.size());

        World restored = new World();
        restored.register(Stats.class, Stats::new);
        restored.register(Marker.class, Marker::new);
        Map<Entity, Entity> remap = SnapshotIO.restore(restored, parsed);
        assertEquals(2, remap.size());
        Entity na = remap.get(a);
        Entity nb = remap.get(b);
        assertNotNull(na);
        assertNotNull(nb);
        assertEquals(7, restored.require(na, stats).level);
        assertEquals("vanguard", restored.require(na, stats).name);
        assertEquals(3, restored.require(na, stats).values.length);
        assertEquals(2f, restored.require(na, stats).values[1], 1e-6f);
        assertNotNull(restored.get(na, marker));
        assertEquals(1, restored.require(nb, stats).level);
        assertEquals(null, restored.get(nb, marker));
        // Original world is untouched.
        assertEquals(7, oldWorld.require(a, stats).level);
    }

    @Test
    void transformSystemComputesHierarchicalWorldMatrices() {
        World world = new World();
        ComponentType<Transform> transform = world.register(Transform.class, Transform::new);
        ComponentType<Hierarchy.Parent> parent = world.register(Hierarchy.Parent.class, Hierarchy.Parent::new);
        ComponentType<Hierarchy.Children> children = world.register(Hierarchy.Children.class, Hierarchy.Children::new);
        TransformSystem system = new TransformSystem(world);

        Entity root = world.create();
        world.set(root, transform, new Transform().setPosition(10, 0, 0));
        Entity child = world.create();
        world.set(child, transform, new Transform().setPosition(0, 5, 0).setScale(2f));
        world.set(child, parent, new Hierarchy.Parent(root));
        Entity grandChild = world.create();
        world.set(grandChild, transform, new Transform().setPosition(1, 0, 0));
        world.set(grandChild, parent, new Hierarchy.Parent(child));
        world.set(root, children, new Hierarchy.Children().add(child));

        system.update(world, 0.016f);
        Transform ct = world.require(child, transform);
        assertEquals(10f, ct.world.val[12], 1e-5f);
        assertEquals(5f, ct.world.val[13], 1e-5f);
        assertEquals(2f, ct.world.val[0], 1e-5f);
        Transform gct = world.require(grandChild, transform);
        // Grandchild inherits child's scale: local (1,0,0) -> world (10+2, 5, 0).
        assertEquals(12f, gct.world.val[12], 1e-5f);
        assertEquals(5f, gct.world.val[13], 1e-5f);

        // Moving the root before the next update refreshes the chain.
        world.require(root, transform).position.set(20, 0, 0);
        system.update(world, 0.016f);
        assertEquals(22f, world.require(grandChild, transform).world.val[12], 1e-5f);

        // Destroying the parent promotes the child to a root.
        world.destroy(child);
        system.update(world, 0.016f);
        assertEquals(1f, world.require(grandChild, transform).world.val[12], 1e-5f);
    }
}
