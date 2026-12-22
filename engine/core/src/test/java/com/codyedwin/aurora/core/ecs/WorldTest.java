package com.codyedwin.aurora.core.ecs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WorldTest {
    static final class Position {
        float x;
        float y;

        Position() {
        }

        Position(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    static final class Velocity {
        float dx;
        float dy;

        Velocity() {
        }

        Velocity(float dx, float dy) {
            this.dx = dx;
            this.dy = dy;
        }
    }

    static final class Health {
        int hp = 100;
    }

    static final class Name {
        String value = "";
    }

    @Test
    void createSetGetRemoveLifecycle() {
        World world = new World();
        ComponentType<Position> pos = world.register(Position.class, () -> new Position());
        ComponentType<Velocity> vel = world.type(Velocity.class);
        ComponentType<Health> health = world.register(Health.class, Health::new);
        ComponentType<Name> name = world.type(Name.class);

        Entity a = world.create();
        Entity b = world.create();
        assertTrue(world.isAlive(a));
        assertEquals(2, world.entityCount());

        world.set(a, pos, new Position(1, 2));
        world.set(a, vel, new Velocity(3, 4));
        world.set(b, pos, new Position(5, 6));
        assertSame(pos, world.type(Position.class));
        assertEquals(2, world.count(pos));
        assertEquals(1, world.count(pos, vel));
        assertEquals(0, world.count(pos, health));

        // Cache invalidation: a new archetype created after queries were cached must still be found.
        Entity c = world.create();
        world.set(c, pos, new Position(9, 9));
        world.set(c, health, new Health());
        assertEquals(3, world.count(pos));
        assertEquals(1, world.count(pos, health));

        Health removed = world.remove(c, health);
        assertNotNull(removed);
        assertFalse(world.has(c, health));
        assertTrue(world.has(c, pos));
        assertNull(world.get(c, health));

        world.destroy(a);
        assertFalse(world.isAlive(a));
        assertEquals(2, world.entityCount());
        assertEquals(2, world.count(pos));
        // Slot reuse must bump the generation so the old handle stays invalid.
        Entity d = world.create();
        assertEquals(a.id, d.id);
        assertFalse(world.isAlive(a));
        assertTrue(world.isAlive(d));
        assertFalse(world.has(d, pos));
    }

    @Test
    void swapRemoveKeepsRemainingEntitiesIntact() {
        World world = new World();
        ComponentType<Position> pos = world.register(Position.class, () -> new Position());
        ComponentType<Name> name = world.type(Name.class);
        List<Entity> entities = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            Entity e = world.create();
            world.set(e, pos, new Position(i, i * 2));
            world.set(e, name, new Name());
            world.get(e, name).value = "e" + i;
            entities.add(e);
        }
        // Destroy in an interleaved pattern to force many swap-removes.
        for (int i = 0; i < 50; i += 3) {
            world.destroy(entities.get(i));
        }
        for (int i = 0; i < 50; i++) {
            Entity e = entities.get(i);
            if (i % 3 == 0) {
                assertFalse(world.isAlive(e));
                assertNull(world.get(e, pos));
            } else {
                assertTrue(world.isAlive(e));
                assertEquals("e" + i, world.get(e, name).value);
                assertEquals(i, world.get(e, pos).x);
            }
        }
        assertEquals(33, world.count(pos, name));
    }

    @Test
    void queriesVisitAllMatchingEntitiesWithCorrectComponents() {
        World world = new World();
        ComponentType<Position> pos = world.register(Position.class, () -> new Position());
        ComponentType<Velocity> vel = world.type(Velocity.class);
        ComponentType<Health> health = world.register(Health.class, Health::new);
        ComponentType<Name> name = world.type(Name.class);
        for (int i = 0; i < 10; i++) {
            Entity e = world.create();
            world.set(e, pos, new Position(i, 0));
            if (i % 2 == 0) {
                world.set(e, vel, new Velocity(-i, 1));
            }
            if (i % 3 == 0 && i % 2 != 0) {
                world.set(e, health, new Health());
            }
            if (i == 5) {
                world.set(e, vel, new Velocity(100, 100));
                world.set(e, health, new Health());
                world.get(e, health).hp = 7;
            }
        }
        float[] sumX = {0};
        int[] count = {0};
        world.forEach(pos, (e, p) -> {
            sumX[0] += p.x;
            count[0]++;
        });
        assertEquals(10, count[0]);
        assertEquals(45f, sumX[0], 1e-4f);

        float[] moved = {0};
        world.forEach(pos, vel, (e, p, v) -> moved[0] += v.dx);
        // even i (0,2,4,6,8) give -i, plus entity 5 has vel 100
        assertEquals(-(0 + 2 + 4 + 6 + 8) + 100f, moved[0], 1e-4f);

        int[] combined = {0};
        world.forEach(pos, vel, health, (e, p, v, h) -> {
            assertEquals(7, h.hp);
            assertEquals(5f, p.x);
            assertEquals(100f, v.dx);
            combined[0]++;
        });
        assertEquals(1, combined[0]);

        int[] four = {0};
        world.set(world.first(pos, vel, health), name, new Name());
        world.forEach(pos, vel, health, name, (e, p, v, h, n) -> four[0]++);
        assertEquals(1, four[0]);

        assertNotNull(world.first(pos, health));
        assertEquals(10, world.collect(pos).size());
    }

    @Test
    void destroyInsideIterationIsDeferredAndAppliedAtTheEnd() {
        World world = new World();
        ComponentType<Position> pos = world.register(Position.class, () -> new Position());
        for (int i = 0; i < 5; i++) {
            Entity e = world.create();
            world.set(e, pos, new Position(i, 0));
        }
        List<Entity> victims = world.collect(pos);
        world.forEach(pos, (e, p) -> {
            if (p.x % 2 == 0) {
                world.destroy(e);
                // Still alive while iterating.
                assertTrue(world.isAlive(e));
            }
        });
        assertEquals(2, world.count(pos));
        for (Entity e : victims) {
            assertEquals(e.id % 2 != 0, world.isAlive(e));
        }
    }

    @Test
    void structuralChangesDuringIterationThrow() {
        World world = new World();
        ComponentType<Position> pos = world.register(Position.class, () -> new Position());
        ComponentType<Velocity> vel = world.type(Velocity.class);
        world.set(world.create(), pos, new Position());
        assertThrows(IllegalStateException.class, () -> world.forEach(pos, (e, p) -> world.create()));
        assertThrows(IllegalStateException.class, () -> world.forEach(pos, (e, p) -> world.set(e, vel, new Velocity())));
        // After the failed iteration the world remains usable.
        Entity e2 = world.create();
        world.set(e2, pos, new Position(2, 2));
        assertEquals(2, world.count(pos));
    }

    @Test
    void runnerExecutesSystemsInOrderAndFlushes() {
        World world = new World();
        List<String> order = new ArrayList<>();
        WorldRunner runner = new WorldRunner(world);
        runner.add((w, dt) -> order.add("a" + dt));
        runner.add((w, dt) -> order.add("b" + dt));
        runner.update(0.5f);
        assertEquals(List.of("a0.5", "b0.5"), order);
    }

    @Test
    void usingStaleEntityHandleThrows() {
        World world = new World();
        ComponentType<Position> pos = world.register(Position.class, () -> new Position());
        Entity e = world.create();
        world.destroy(e);
        assertNull(world.get(e, pos));
        assertFalse(world.has(e, pos));
        assertThrows(IllegalArgumentException.class, () -> world.set(e, pos, new Position()));
    }
}
