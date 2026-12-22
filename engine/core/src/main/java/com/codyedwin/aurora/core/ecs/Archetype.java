package com.codyedwin.aurora.core.ecs;

import java.util.Arrays;

/**
 * A table of entities sharing the exact same set of component types. Components are stored in
 * dense columns (structure-of-arrays) so queries iterate contiguously.
 */
final class Archetype {
    final int[] typeIds;
    final ComponentType<?>[] types;
    final ComponentColumn[] columns;
    int[] entityIds = new int[16];
    int size;

    Archetype(int[] typeIds, ComponentType<?>[] types) {
        this.typeIds = typeIds;
        this.types = types;
        this.columns = new ComponentColumn[types.length];
        for (int i = 0; i < types.length; i++) {
            columns[i] = new ComponentColumn();
        }
    }

    int columnIndex(int typeId) {
        return Arrays.binarySearch(typeIds, typeId);
    }

    boolean has(int typeId) {
        return Arrays.binarySearch(typeIds, typeId) >= 0;
    }

    void ensureCapacity(int capacity) {
        if (capacity > entityIds.length) {
            int next = Math.max(capacity, entityIds.length * 2);
            entityIds = Arrays.copyOf(entityIds, next);
        }
        for (ComponentColumn column : columns) {
            column.ensure(capacity);
        }
    }

    /** Appends raw storage slots for a new row; returns the row index. */
    int appendRow(int entityId) {
        ensureCapacity(size + 1);
        int row = size++;
        entityIds[row] = entityId;
        return row;
    }

    /** Removes a row by swapping the last row into its place; returns the id of the moved entity or -1. */
    int swapRemoveRow(int row) {
        int last = --size;
        int movedEntityId = -1;
        if (row != last) {
            movedEntityId = entityIds[last];
            entityIds[row] = movedEntityId;
            for (ComponentColumn column : columns) {
                column.swapRemove(row, last);
            }
        } else {
            for (ComponentColumn column : columns) {
                column.clear(last);
            }
        }
        entityIds[last] = -1;
        return movedEntityId;
    }
}
