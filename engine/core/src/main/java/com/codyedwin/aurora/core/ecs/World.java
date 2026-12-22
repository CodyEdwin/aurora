package com.codyedwin.aurora.core.ecs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Archetype-based Entity-Component-System world.
 *
 * <p>Entities are numeric slots with generation counters. Components are registered as typed
 * {@link ComponentType} handles; entities sharing the same component set are stored together in an
 * {@link Archetype} table so queries iterate dense columns without per-entity maps.
 *
 * <p><b>Iteration contract:</b> callbacks passed to {@code forEach*} must not create entities, add
 * or remove components, or destroy entities directly. {@link #destroy(Entity)} inside a callback is
 * queued and applied when the outermost iteration finishes; other structural changes throw
 * {@link IllegalStateException}. Mutating component fields in place is always allowed.
 */
public final class World {
    private static final class EntityRecord {
        int generation;
        boolean alive;
        Archetype archetype;
        int row;
    }

    private static final class ArchetypeKey {
        final int[] ids;
        final int hash;

        ArchetypeKey(int[] ids) {
            this.ids = ids;
            this.hash = Arrays.hashCode(ids);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ArchetypeKey other && hash == other.hash && Arrays.equals(ids, other.ids);
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }

    private final List<ComponentType<?>> typesById = new ArrayList<>();
    private final Map<Class<?>, ComponentType<?>> typesByClass = new HashMap<>();
    private final Map<ArchetypeKey, Archetype> archetypes = new HashMap<>();
    private final Map<ArchetypeKey, Archetype[]> queryCache = new HashMap<>();
    private final Archetype emptyArchetype;

    private EntityRecord[] records = new EntityRecord[64];
    private int recordHighWater;
    private int[] freeIds = new int[32];
    private int freeCount;
    private int aliveCount;
    private int modifying;
    private List<Entity> pendingDestroy;
    private long structuralChanges;

    public World() {
        emptyArchetype = new Archetype(new int[0], new ComponentType<?>[0]);
        archetypes.put(new ArchetypeKey(new int[0]), emptyArchetype);
    }

    // ------------------------------------------------------------------ component types

    /** Registers a component class using its public no-arg constructor. */
    public <T> ComponentType<T> register(Class<T> type) {
        return register(type, () -> {
            try {
                var ctor = type.getDeclaredConstructor();
                ctor.setAccessible(true);
                return ctor.newInstance();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Component " + type.getName() + " needs a no-arg constructor or explicit factory", e);
            }
        });
    }

    /** Registers a component class with an explicit factory (default instance when added by type). */
    public <T> ComponentType<T> register(Class<T> type, Supplier<T> factory) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(factory, "factory");
        ComponentType<?> existing = typesByClass.get(type);
        if (existing != null) {
            @SuppressWarnings("unchecked")
            ComponentType<T> cast = (ComponentType<T>) existing;
            return cast;
        }
        ComponentType<T> created = new ComponentType<>(typesById.size(), type, factory);
        typesById.add(created);
        typesByClass.put(type, created);
        return created;
    }

    /** Looks up an already registered type, or registers it via its no-arg constructor. */
    public <T> ComponentType<T> type(Class<T> type) {
        ComponentType<?> existing = typesByClass.get(type);
        if (existing != null) {
            @SuppressWarnings("unchecked")
            ComponentType<T> cast = (ComponentType<T>) existing;
            return cast;
        }
        return register(type);
    }

    public int registeredTypeCount() {
        return typesById.size();
    }

    /** All component types registered in this world (in registration order). */
    public List<ComponentType<?>> registeredTypes() {
        return java.util.Collections.unmodifiableList(typesById);
    }

    // ------------------------------------------------------------------ entity lifecycle

    /** Creates a new entity with no components. */
    public Entity create() {
        ensureStructuralAllowed("create");
        int id;
        if (freeCount > 0) {
            id = freeIds[--freeCount];
        } else {
            id = recordHighWater++;
            ensureRecordCapacity(recordHighWater);
        }
        EntityRecord rec = record(id);
        rec.alive = true;
        rec.archetype = emptyArchetype;
        int row = emptyArchetype.appendRow(id);
        rec.row = row;
        aliveCount++;
        structuralChanges++;
        return new Entity(id, rec.generation);
    }

    public boolean isAlive(Entity entity) {
        if (entity == null || entity.id < 0 || entity.id >= recordHighWater) {
            return false;
        }
        EntityRecord rec = record(entity.id);
        return rec.alive && rec.generation == entity.generation;
    }

    /** Destroys an entity immediately, or defers the destruction when called inside a query callback. */
    public void destroy(Entity entity) {
        if (!isAlive(entity)) {
            return;
        }
        if (modifying > 0) {
            if (pendingDestroy == null) {
                pendingDestroy = new ArrayList<>();
            }
            pendingDestroy.add(entity);
            return;
        }
        destroyNow(entity);
    }

    private void destroyNow(Entity entity) {
        EntityRecord rec = record(entity.id);
        Archetype arch = rec.archetype;
        int moved = arch.swapRemoveRow(rec.row);
        if (moved >= 0) {
            record(moved).row = rec.row;
        }
        rec.alive = false;
        rec.archetype = null;
        rec.row = -1;
        rec.generation = rec.generation == Integer.MAX_VALUE ? 0 : rec.generation + 1;
        if (freeCount == freeIds.length) {
            freeIds = Arrays.copyOf(freeIds, freeIds.length * 2);
        }
        freeIds[freeCount++] = entity.id;
        aliveCount--;
        structuralChanges++;
    }

    /** Applies queued destructions; called automatically at the end of a top-level iteration. */
    public void flush() {
        if (modifying > 0 || pendingDestroy == null) {
            return;
        }
        List<Entity> queued = pendingDestroy;
        pendingDestroy = null;
        for (Entity e : queued) {
            if (isAlive(e)) {
                destroyNow(e);
            }
        }
    }

    public int entityCount() {
        return aliveCount;
    }

    public long structuralChanges() {
        return structuralChanges;
    }

    // ------------------------------------------------------------------ component access

    /** Sets (adds or replaces) a component value on the entity. */
    public <T> void set(Entity entity, ComponentType<T> type, T value) {
        EntityRecord rec = requireAlive(entity);
        Archetype arch = rec.archetype;
        int col = arch.columnIndex(type.id());
        if (col >= 0) {
            arch.columns[col].set(rec.row, value);
            return;
        }
        ensureStructuralAllowed("add component " + type);
        Archetype target = transition(arch, type.id());
        int newCol = target.columnIndex(type.id());
        moveEntity(entity.id, rec, target, newCol, value);
        structuralChanges++;
    }

    /** Adds a component created by the type's registered factory; returns the instance. */
    public <T> T add(Entity entity, ComponentType<T> type) {
        T value = type.create();
        set(entity, type, value);
        return value;
    }

    /** Returns the component value, or null when the entity is dead or lacks the component. */
    @SuppressWarnings("unchecked")
    public <T> T get(Entity entity, ComponentType<T> type) {
        if (!isAlive(entity)) {
            return null;
        }
        EntityRecord rec = record(entity.id);
        int col = rec.archetype.columnIndex(type.id());
        if (col < 0) {
            return null;
        }
        return (T) rec.archetype.columns[col].get(rec.row);
    }

    /** Returns the component or throws if the entity does not have it. */
    public <T> T require(Entity entity, ComponentType<T> type) {
        T value = get(entity, type);
        if (value == null) {
            throw new IllegalStateException("Entity " + entity + " has no component " + type);
        }
        return value;
    }

    public boolean has(Entity entity, ComponentType<?> type) {
        if (!isAlive(entity)) {
            return false;
        }
        return record(entity.id).archetype.has(type.id());
    }

    /** Removes a component from the entity; returns the removed value or null if absent. */
    @SuppressWarnings("unchecked")
    public <T> T remove(Entity entity, ComponentType<T> type) {
        EntityRecord rec = requireAlive(entity);
        Archetype arch = rec.archetype;
        int col = arch.columnIndex(type.id());
        if (col < 0) {
            return null;
        }
        ensureStructuralAllowed("remove component " + type);
        Object removed = arch.columns[col].get(rec.row);
        int[] newIds = new int[arch.typeIds.length - 1];
        for (int i = 0, j = 0; i < arch.typeIds.length; i++) {
            if (arch.typeIds[i] != type.id()) {
                newIds[j++] = arch.typeIds[i];
            }
        }
        Archetype target = archetypeFor(newIds);
        moveEntity(entity.id, rec, target, -1, null);
        structuralChanges++;
        return (T) removed;
    }

    private void moveEntity(int entityId, EntityRecord rec, Archetype target, int newColumn, Object newValue) {
        Archetype old = rec.archetype;
        int oldRow = rec.row;
        int newRow = target.appendRow(entityId);
        for (int i = 0; i < old.columns.length; i++) {
            int targetCol = target.columnIndex(old.typeIds[i]);
            if (targetCol >= 0) {
                target.columns[targetCol].set(newRow, old.columns[i].get(oldRow));
            }
        }
        if (newColumn >= 0) {
            target.columns[newColumn].set(newRow, newValue);
        }
        int moved = old.swapRemoveRow(oldRow);
        if (moved >= 0) {
            record(moved).row = oldRow;
        }
        rec.archetype = target;
        rec.row = newRow;
    }

    // ------------------------------------------------------------------ queries

    /** Typed single-component iteration. */
    public <A> void forEach(ComponentType<A> t1, BiConsumer<Entity, A> fn) {
        Archetype[] list = matching(t1);
        modifying++;
        try {
            for (Archetype arch : list) {
                int c1 = arch.columnIndex(t1.id());
                ComponentColumn col1 = arch.columns[c1];
                int n = arch.size;
                for (int row = 0; row < n; row++) {
                    int id = arch.entityIds[row];
                    fn.accept(new Entity(id, records[id].generation), cast(col1.get(row)));
                }
            }
        } finally {
            endIteration();
        }
    }

    public <A, B> void forEach(ComponentType<A> t1, ComponentType<B> t2, TriConsumer<A, B> fn) {
        Archetype[] list = matching(t1, t2);
        modifying++;
        try {
            for (Archetype arch : list) {
                ComponentColumn col1 = arch.columns[arch.columnIndex(t1.id())];
                ComponentColumn col2 = arch.columns[arch.columnIndex(t2.id())];
                int n = arch.size;
                for (int row = 0; row < n; row++) {
                    int id = arch.entityIds[row];
                    fn.accept(new Entity(id, records[id].generation), cast(col1.get(row)), cast(col2.get(row)));
                }
            }
        } finally {
            endIteration();
        }
    }

    public <A, B, C> void forEach(ComponentType<A> t1, ComponentType<B> t2, ComponentType<C> t3, QuadConsumer<A, B, C> fn) {
        Archetype[] list = matching(t1, t2, t3);
        modifying++;
        try {
            for (Archetype arch : list) {
                ComponentColumn col1 = arch.columns[arch.columnIndex(t1.id())];
                ComponentColumn col2 = arch.columns[arch.columnIndex(t2.id())];
                ComponentColumn col3 = arch.columns[arch.columnIndex(t3.id())];
                int n = arch.size;
                for (int row = 0; row < n; row++) {
                    int id = arch.entityIds[row];
                    fn.accept(new Entity(id, records[id].generation), cast(col1.get(row)), cast(col2.get(row)), cast(col3.get(row)));
                }
            }
        } finally {
            endIteration();
        }
    }

    public <A, B, C, D> void forEach(ComponentType<A> t1, ComponentType<B> t2, ComponentType<C> t3, ComponentType<D> t4,
                                      PentaConsumer<A, B, C, D> fn) {
        Archetype[] list = matching(t1, t2, t3, t4);
        modifying++;
        try {
            for (Archetype arch : list) {
                ComponentColumn col1 = arch.columns[arch.columnIndex(t1.id())];
                ComponentColumn col2 = arch.columns[arch.columnIndex(t2.id())];
                ComponentColumn col3 = arch.columns[arch.columnIndex(t3.id())];
                ComponentColumn col4 = arch.columns[arch.columnIndex(t4.id())];
                int n = arch.size;
                for (int row = 0; row < n; row++) {
                    int id = arch.entityIds[row];
                    fn.accept(new Entity(id, records[id].generation), cast(col1.get(row)), cast(col2.get(row)), cast(col3.get(row)), cast(col4.get(row)));
                }
            }
        } finally {
            endIteration();
        }
    }

    public void forEachEntity(Consumer<Entity> fn) {
        modifying++;
        try {
            for (Archetype arch : archetypes.values()) {
                int n = arch.size;
                for (int row = 0; row < n; row++) {
                    int id = arch.entityIds[row];
                    fn.accept(new Entity(id, records[id].generation));
                }
            }
        } finally {
            endIteration();
        }
    }

    /** Number of entities that have all given components. */
    @SafeVarargs
    public final int count(ComponentType<?>... types) {
        int total = 0;
        for (Archetype arch : matching(types)) {
            total += arch.size;
        }
        return total;
    }

    /** First entity with all given components, or null. */
    @SafeVarargs
    public final Entity first(ComponentType<?>... types) {
        for (Archetype arch : matching(types)) {
            if (arch.size > 0) {
                int id = arch.entityIds[0];
                return new Entity(id, records[id].generation);
            }
        }
        return null;
    }

    /** Snapshot list of entities having all given components (safe to modify the world afterwards). */
    @SafeVarargs
    public final List<Entity> collect(ComponentType<?>... types) {
        List<Entity> result = new ArrayList<>(count(types));
        for (Archetype arch : matching(types)) {
            int n = arch.size;
            for (int row = 0; row < n; row++) {
                int id = arch.entityIds[row];
                result.add(new Entity(id, records[id].generation));
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ internals

    @SuppressWarnings("unchecked")
    private static <T> T cast(Object o) {
        return (T) o;
    }

    private void endIteration() {
        modifying--;
        if (modifying == 0) {
            flush();
        }
    }

    private void ensureStructuralAllowed(String what) {
        if (modifying > 0) {
            throw new IllegalStateException("ECS structural change during iteration: " + what
                    + " (destroy is deferred automatically; other changes must happen outside queries)");
        }
    }

    private EntityRecord requireAlive(Entity entity) {
        if (!isAlive(entity)) {
            throw new IllegalArgumentException("Entity is not alive in this world: " + entity);
        }
        return record(entity.id);
    }

    private EntityRecord record(int id) {
        EntityRecord rec = records[id];
        if (rec == null) {
            rec = new EntityRecord();
            rec.row = -1;
            records[id] = rec;
        }
        return rec;
    }

    private void ensureRecordCapacity(int capacity) {
        if (capacity > records.length) {
            records = Arrays.copyOf(records, Math.max(capacity, records.length * 2));
        }
    }

    private Archetype transition(Archetype from, int addTypeId) {
        if (from.has(addTypeId)) {
            return from;
        }
        int[] ids = new int[from.typeIds.length + 1];
        int pos = 0;
        while (pos < from.typeIds.length && from.typeIds[pos] < addTypeId) {
            ids[pos] = from.typeIds[pos];
            pos++;
        }
        ids[pos] = addTypeId;
        System.arraycopy(from.typeIds, pos, ids, pos + 1, from.typeIds.length - pos);
        return archetypeFor(ids);
    }

    @SuppressWarnings("unchecked")
    private Archetype archetypeFor(int[] sortedIds) {
        ArchetypeKey key = new ArchetypeKey(sortedIds);
        Archetype existing = archetypes.get(key);
        if (existing != null) {
            return existing;
        }
        ComponentType<?>[] types = new ComponentType<?>[sortedIds.length];
        for (int i = 0; i < sortedIds.length; i++) {
            types[i] = typesById.get(sortedIds[i]);
        }
        Archetype created = new Archetype(sortedIds, types);
        archetypes.put(key, created);
        // A newly created archetype may match queries that were cached earlier as empty sets.
        queryCache.clear();
        return created;
    }

    private Archetype[] matching(ComponentType<?>... types) {
        int[] ids = new int[types.length];
        for (int i = 0; i < types.length; i++) {
            ids[i] = types[i].id();
        }
        Arrays.sort(ids);
        ArchetypeKey key = new ArchetypeKey(ids);
        Archetype[] cached = queryCache.get(key);
        if (cached != null) {
            return cached;
        }
        List<Archetype> found = new ArrayList<>();
        for (Archetype arch : archetypes.values()) {
            boolean ok = true;
            for (int id : ids) {
                if (!arch.has(id)) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                found.add(arch);
            }
        }
        Archetype[] result = found.toArray(new Archetype[0]);
        queryCache.put(key, result);
        return result;
    }
}
