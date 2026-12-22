package com.codyedwin.aurora.gameplay.interact;

import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.world.WorldLayout;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds the interactable the player is looking at (within reach and inside a generous view cone)
 * and tracks one-shot usage (relay restored, beacons planted, shrine attuned, ore nodes depleted).
 * Ore nodes stay "reusable" until the simulation marks them depleted.
 */
public final class InteractionSystem {
    public static final class Prompt {
        public WorldLayout.Interactable target;
        public float distance;
        public String label;
        public boolean usable;
        public float progress; // 0..1 for ore mining
    }

    private final WorldLayout layout;
    private final Set<String> used = new HashSet<>();
    private final Prompt scratch = new Prompt();

    public InteractionSystem(WorldLayout layout) {
        this.layout = layout;
    }

    public List<WorldLayout.Interactable> all() {
        return layout.interactables;
    }

    public boolean isUsed(String id) {
        return used.contains(id);
    }

    public void markUsed(String id) {
        used.add(id);
    }

    public void clearUsed() {
        used.clear();
    }

    public Set<String> usedSnapshot() {
        return new HashSet<>(used);
    }

    /**
     * Returns the best interactable in front of the player, or null. Used entries are skipped
     * (ore nodes become used when depleted, so a depleted node no longer prompts).
     */
    public Prompt find(Vector3 eye, Vector3 lookDir, float reachBonus) {
        WorldLayout.Interactable best = null;
        float bestScore = Float.MAX_VALUE;
        float bestDist = 0f;
        for (WorldLayout.Interactable it : layout.interactables) {
            if (used.contains(it.id)) {
                continue;
            }
            float dx = it.x - eye.x, dy = it.y - eye.y, dz = it.z - eye.z;
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float reach = it.radius + reachBonus + (it.kind.equals("ore") ? 3.2f : 0f);
            if (dist > reach || dist < 1e-4f) {
                continue;
            }
            float dot = (dx * lookDir.x + dy * lookDir.y + dz * lookDir.z) / dist;
            if (dot < 0.35f) {
                continue;
            }
            float score = dist * (1.6f - dot);
            if (score < bestScore) {
                bestScore = score;
                best = it;
                bestDist = dist;
            }
        }
        if (best == null) {
            return null;
        }
        scratch.target = best;
        scratch.distance = bestDist;
        scratch.label = best.label;
        scratch.usable = true;
        scratch.progress = 0f;
        return scratch;
    }

    /** Interactables for the compass/scanner HUD (id, kind, label, position). */
    public List<WorldLayout.Interactable> markers() {
        return new ArrayList<>(layout.interactables);
    }
}
