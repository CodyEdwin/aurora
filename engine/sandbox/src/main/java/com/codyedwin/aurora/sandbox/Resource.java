package com.codyedwin.aurora.sandbox;

/** Crafting resources gathered on planets (mirrors the gameplay ItemType names). */
public enum Resource {
    COBALT, CRYSTAL_CORE, CELL, PLATING;

    /** Small mutable-per-player store; used by pure sandbox logic and mirrored by game inventory. */
    public interface Pool {
        int count(Resource resource);
        void add(Resource resource, int delta);
    }

    /** Fixed-array pool with a starter kit for tests / offline sandbox. */
    public static final class SimplePool implements Pool {
        private final int[] amounts = new int[values().length];

        public SimplePool(int cobalt, int crystal, int cell, int plating) {
            amounts[COBALT.ordinal()] = cobalt;
            amounts[CRYSTAL_CORE.ordinal()] = crystal;
            amounts[CELL.ordinal()] = cell;
            amounts[PLATING.ordinal()] = plating;
        }

        @Override
        public int count(Resource r) {
            return amounts[r.ordinal()];
        }

        @Override
        public void add(Resource r, int delta) {
            amounts[r.ordinal()] = Math.max(0, amounts[r.ordinal()] + delta);
        }

        public int[] raw() {
            return amounts;
        }

        public void setRaw(int[] values) {
            System.arraycopy(values, 0, amounts, 0, amounts.length);
        }
    }
}
