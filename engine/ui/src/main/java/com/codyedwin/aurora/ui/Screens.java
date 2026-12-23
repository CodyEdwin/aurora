package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.gameplay.rpg.ItemType;
import com.codyedwin.aurora.gameplay.rpg.PlayerStats;
import com.codyedwin.aurora.gameplay.rpg.QuestLog;
import com.codyedwin.aurora.gameplay.sim.SurfaceSimulation;
import java.util.List;
import java.util.Map;

/**
 * Full-screen menu drawing: title, pause, inventory/character sheet, death and victory. All layout
 * is expressed in 1280x720 design pixels scaled by {@code s} (viewportHeight / 720) so the same
 * code renders correctly on phones in landscape and on desktop. Menu hit boxes are exported so
 * mouse/touch selection uses identical geometry to what is drawn.
 */
public final class Screens {
    /** Displayed engine version label (keep in sync with the Gradle version on release bumps). */
    public static final String ENGINE_VERSION = "v1.0.1";
    public static final String[] PAUSE_ITEMS = {"RESUME", "GRAPHICS", "LOOK SENSITIVITY", "SAVE GAME", "QUIT TO TITLE"};
    public static final int PAUSE_RESUME = 0, PAUSE_GRAPHICS = 1, PAUSE_LOOK = 2, PAUSE_SAVE = 3, PAUSE_QUIT = 4;

    /** Builds the visible pause-menu labels with the live graphics preset and look sensitivity filled in. */
    public static String[] pauseItemLabels(String graphicsPreset, float lookSensitivity) {
        String[] labels = PAUSE_ITEMS.clone();
        labels[PAUSE_GRAPHICS] = "GRAPHICS: " + graphicsPreset;
        labels[PAUSE_LOOK] = "LOOK SENSITIVITY: " + formatLookSensitivity(lookSensitivity);
        return labels;
    }

    /** Two-decimal-free sensitivity label, e.g. "1.0x", "0.75x". */
    public static String formatLookSensitivity(float sensitivity) {
        if (Math.abs(sensitivity - Math.round(sensitivity)) < 0.001f) {
            return String.format(java.util.Locale.ROOT, "%.1fx", sensitivity);
        }
        return String.format(java.util.Locale.ROOT, "%.2fx", sensitivity);
    }

    /** Label for one pause-menu row (used by draw + tests). */
    public static String pauseItemLabel(int index, String graphicsPreset, float lookSensitivity) {
        return switch (index) {
            case PAUSE_GRAPHICS -> "GRAPHICS: " + graphicsPreset;
            case PAUSE_LOOK -> "LOOK SENSITIVITY: " + formatLookSensitivity(lookSensitivity);
            default -> PAUSE_ITEMS[index];
        };
    }

    private Screens() {
    }

    // ------------------------------------------------------------------ menu geometry

    public static float menuItemW(float s) {
        return 420f * s;
    }

    public static float menuItemH(float s) {
        return 58f * s;
    }

    public static float menuItemX(float w, float s) {
        return w * 0.5f - menuItemW(s) * 0.5f;
    }

    public static float menuItemY(int index, int count, float h, float s) {
        // Five-row menus (the pause menu) use a tighter pitch so the rows clear the footer hints.
        float spacing = count > 4 ? 62f : 74f;
        float total = count * spacing * s;
        float start = h * 0.5f - total * 0.5f + (count > 4 ? 8f : 40f) * s;
        return start + index * spacing * s;
    }

    /** Returns the menu index under a pointer position, or -1. */
    public static int menuItemAt(float mx, float my, float w, float h, float s, int count) {
        float x = menuItemX(w, s);
        float bw = menuItemW(s);
        float bh = menuItemH(s);
        for (int i = 0; i < count; i++) {
            float y = menuItemY(i, count, h, s);
            if (mx >= x && mx <= x + bw && my >= y && my <= y + bh) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ drawing primitives

    private static void panel(UiBatch b, float x, float y, float w, float h, float alpha) {
        b.rect(x, y, w, h, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], alpha);
        b.frame(x, y, w, h, Math.max(1f, 1.5f), Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.35f);
    }

    private static void drawMenuList(UiBatch b, FontAtlas bold, float w, float h, float s, String[] items, int selection) {
        for (int i = 0; i < items.length; i++) {
            float x = menuItemX(w, s);
            float y = menuItemY(i, items.length, h, s);
            float bw = menuItemW(s);
            float bh = menuItemH(s);
            boolean sel = i == selection;
            b.rect(x, y, bw, bh, sel ? Palette.ACCENT[0] : Palette.PANEL[0], sel ? Palette.ACCENT[1] : Palette.PANEL[1],
                    sel ? Palette.ACCENT[2] : Palette.PANEL[2], sel ? 0.22f : 0.62f);
            b.frame(x, y, bw, bh, Math.max(1f, 1.5f), Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], sel ? 0.95f : 0.3f);
            if (sel) {
                b.rect(x, y, 5f * s, bh, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
            }
            float scale = 0.5f * s;
            float ty = y + (bh - bold.cellH * scale) * 0.5f;
            bold.draw(b, items[i], x + 28f * s, ty, scale, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], sel ? 1f : 0.82f);
        }
    }

    private static void statRow(UiBatch b, FontAtlas font, float x, float y, float s, String label, String value) {
        font.draw(b, label, x, y, 0.36f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 1f);
        font.drawRight(b, value, x + 300f * s, y, 0.36f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
    }

    // ------------------------------------------------------------------ title

    public static void drawTitle(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s, float time, boolean showMenu) {
        // Cinematic left-side scrim keeps the title legible over the live vista.
        b.rect(0f, 0f, w * 0.62f, h, 0.015f, 0.025f, 0.045f, 0.5f);
        b.rect(0f, 0f, w * 0.3f, h, 0.015f, 0.025f, 0.045f, 0.3f);
        float x = 64f * s;
        float y = h * 0.26f;
        b.rect(x, y - 14f * s, 44f * s, 3f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        bold.draw(b, "STARFALL", x - 4f * s, y, 2.15f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        float hy = y + bold.cellH * 2.15f * s - 6f * s;
        bold.draw(b, "H E L I O S   R E A C H", x + 2f * s, hy, 0.62f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        font.draw(b, "Vesper Frontier - a Starfield-inspired open-world RPG slice", x + 2f * s, hy + 52f * s, 0.38f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 1f);
        font.draw(b, "Aurora Engine  |  deferred HDR PBR renderer  |  Java + LibGDX  |  Android-first", x + 2f * s, hy + 92f * s, 0.32f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        if (showMenu) {
            float pulse = 0.65f + 0.35f * (float) Math.sin(time * 3.2f);
            String prompt = "PRESS ENTER  OR  CLICK  TO DEPLOY";
            float ps = 0.46f * s;
            float pw = bold.width(prompt, ps);
            float px = x + 2f * s;
            float py = h * 0.68f;
            b.rect(px - 14f * s, py - 8f * s, pw + 28f * s, bold.cellH * ps + 12f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.12f + 0.1f * pulse);
            b.frame(px - 14f * s, py - 8f * s, pw + 28f * s, bold.cellH * ps + 12f * s, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.5f * pulse + 0.3f);
            bold.draw(b, prompt, px, py, ps, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.75f + 0.25f * pulse);
            font.draw(b, "WASD move | Mouse look | LMB fire | RMB aim | R reload | F charge | Q scanner | E use | Space jump | X dash | Tab inventory",
                    x + 2f * s, h * 0.68f + 62f * s, 0.305f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            font.draw(b, "Android: hardware keyboard + mouse supported (click to capture) | touch overlay available",
                    x + 2f * s, h * 0.68f + 94f * s, 0.305f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.7f);
        }
        font.draw(b, "Pause menu: GRAPHICS cycles quality live (MOBILE / LOW / MEDIUM / HIGH / ULTRA)", x + 2f * s, h * 0.68f + 126f * s,
                0.305f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.75f);
        font.drawRight(b, "AURORA ENGINE " + ENGINE_VERSION, w - 26f * s, 22f * s, 0.32f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
    }

    // ------------------------------------------------------------------ pause

    public static void drawPause(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s, int selection,
                                 String graphicsPreset, float lookSensitivity) {
        b.rect(0f, 0f, w, h, 0.01f, 0.02f, 0.035f, 0.62f);
        float pw = 560f * s;
        float ph = 500f * s;
        panel(b, w * 0.5f - pw * 0.5f, h * 0.5f - ph * 0.5f, pw, ph, 0.72f);
        bold.drawCentered(b, "PAUSED", w * 0.5f, h * 0.5f - ph * 0.5f + 24f * s, 0.72f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        drawMenuList(b, bold, w, h, s, pauseItemLabels(graphicsPreset, lookSensitivity), selection);
        font.drawCentered(b, "GRAPHICS: Enter / Click cycles  |  LOOK: Left / Right or click cycles", w * 0.5f, h * 0.5f + ph * 0.5f - 58f * s,
                0.27f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.78f);
        font.drawCentered(b, "W / S  or  Mouse  |  Enter / Click to select  |  Esc to resume", w * 0.5f, h * 0.5f + ph * 0.5f - 30f * s,
                0.3f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
    }

    // ------------------------------------------------------------------ inventory / character

    public static void drawInventory(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s, SurfaceSimulation sim) {
        b.rect(0f, 0f, w, h, 0.01f, 0.02f, 0.035f, 0.7f);
        float pw = 980f * s;
        float ph = 588f * s;
        float px = w * 0.5f - pw * 0.5f;
        float py = h * 0.5f - ph * 0.5f;
        panel(b, px, py, pw, ph, 0.82f);
        bold.draw(b, "PATHFINDER", px + 30f * s, py + 22f * s, 0.62f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        bold.draw(b, "LV " + sim.stats.level, px + pw - 150f * s, py + 24f * s, 0.52f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
        // XP bar under the header.
        float xpFrac = sim.stats.xp / (float) Math.max(1, sim.stats.xpToNext());
        b.rect(px + 30f * s, py + 82f * s, pw - 60f * s, 5f * s, 0.12f, 0.16f, 0.2f, 0.9f);
        b.rect(px + 30f * s, py + 82f * s, (pw - 60f * s) * xpFrac, 5f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        float colL = px + 34f * s;
        float colR = px + pw * 0.52f;
        float y = py + 112f * s;
        font.draw(b, "STATUS", colL, y, 0.34f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        y += 44f * s;
        statRow(b, font, colL, y, s, "Health", String.format(java.util.Locale.ROOT, "%.0f / %.0f", sim.stats.health, sim.stats.maxHealth)); y += 36f * s;
        statRow(b, font, colL, y, s, "Shield", String.format(java.util.Locale.ROOT, "%.0f / %.0f", sim.stats.shield, sim.stats.maxShield)); y += 36f * s;
        statRow(b, font, colL, y, s, "Energy", String.format(java.util.Locale.ROOT, "%.0f / %.0f", sim.stats.energy, sim.stats.maxEnergy)); y += 36f * s;
        statRow(b, font, colL, y, s, "Skill points", String.valueOf(sim.stats.skillPoints)); y += 36f * s;
        statRow(b, font, colL, y, s, "XP", sim.stats.xp + " / " + sim.stats.xpToNext()); y += 36f * s;
        statRow(b, font, colL, y, s, "Play time", String.format(java.util.Locale.ROOT, "%d:%02d", (int) sim.playTime / 60, (int) sim.playTime % 60)); y += 36f * s;
        statRow(b, font, colL, y, s, "Region", sim.terrain.regionAt(sim.player.position.x, sim.player.position.z).displayName);
        y += 58f * s;
        font.draw(b, "WEAPON", colL, y, 0.34f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        y += 42f * s;
        bold.draw(b, "VK-7 PULSE RIFLE", colL, y, 0.42f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        y += 58f * s;
        statRow(b, font, colL, y, s, "Cell", sim.weapon.ammoInMagazine + " / " + sim.weapon.reserveAmmo); y += 36f * s;
        statRow(b, font, colL, y, s, "Damage", "26  (crit x1.6, charge 88)"); y += 36f * s;
        statRow(b, font, colL, y, s, "Fire rate", "620 RPM");

        // Right column: inventory.
        y = py + 112f * s;
        font.draw(b, "INVENTORY", colR, y, 0.34f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        y += 46f * s;
        Map<ItemType, Integer> items = sim.inventory.snapshot();
        if (items.isEmpty()) {
            font.draw(b, "Empty - mine cobalt or defeat Sentinels to collect loot.", colR, y, 0.33f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        }
        for (Map.Entry<ItemType, Integer> en : items.entrySet()) {
            b.rect(colR - 8f * s, y - 4f * s, pw * 0.44f, 70f * s, 0.08f, 0.11f, 0.15f, 0.7f);
            float[] ic = itemColor(en.getKey());
            b.rect(colR - 8f * s, y - 4f * s, 4f * s, 70f * s, ic[0], ic[1], ic[2], 1f);
            bold.draw(b, en.getKey().displayName, colR + 8f * s, y, 0.38f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
            bold.drawRight(b, "x" + en.getValue(), colR + pw * 0.43f, y, 0.42f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
            List<String> desc = TextUtil.wrap(font, en.getKey().description, 0.28f * s, pw * 0.4f);
            if (!desc.isEmpty()) {
                font.draw(b, desc.get(0), colR + 8f * s, y + 36f * s, 0.28f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
            }
            y += 78f * s;
        }
        // Quest summary at the bottom of the right column.
        QuestLog.Quest q = sim.quests.activeQuest();
        float qy = py + ph - 118f * s;
        b.rect(colR - 8f * s, qy - 8f * s, pw * 0.44f, 86f * s, 0.08f, 0.11f, 0.15f, 0.6f);
        font.draw(b, "ACTIVE QUEST", colR, qy, 0.3f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        bold.draw(b, q == null ? "All quests complete" : q.title, colR, qy + 32f * s, 0.38f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
        if (q != null) {
            font.draw(b, q.objectives.get(0).description, colR, qy + 72f * s, 0.27f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        }
        font.drawCentered(b, "TAB / ESC - close", w * 0.5f, py + ph - 38f * s, 0.3f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
    }

    private static float[] itemColor(ItemType type) {
        return switch (type) {
            case COBALT -> new float[] {0.3f, 0.82f, 0.96f};
            case CRYSTAL_CORE -> new float[] {0.68f, 0.55f, 1.0f};
            case CELL -> new float[] {1.0f, 0.7f, 0.3f};
            case MEDGEL -> new float[] {0.45f, 0.92f, 0.55f};
            case PLATING -> new float[] {0.7f, 0.74f, 0.8f};
        };
    }

    // ------------------------------------------------------------------ death & victory

    public static void drawDeath(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s, SurfaceSimulation sim) {
        b.rect(0f, 0f, w, h, 0.12f, 0.01f, 0.015f, 0.72f);
        bold.drawCentered(b, "SIGNAL LOST", w * 0.5f, h * 0.3f, 1.35f * s, Palette.RED[0], Palette.RED[1], Palette.RED[2], 1f);
        font.drawCentered(b, "Pathfinder vitals flatlined on Vesper. The outpost beacon is still pinging.", w * 0.5f, h * 0.3f + 124f * s, 0.42f * s,
                Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
        String stats = "Level " + sim.stats.level + "  |  Quests completed " + completedQuests(sim) + "/" + sim.quests.quests().size()
                + "  |  Cobalt " + sim.inventory.count(ItemType.COBALT) + "  |  Time " + String.format(java.util.Locale.ROOT, "%d:%02d", (int) sim.playTime / 60, (int) sim.playTime % 60);
        font.drawCentered(b, stats, w * 0.5f, h * 0.3f + 196f * s, 0.38f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 1f);
        float pulse = 0.65f + 0.35f * (float) Math.sin(sim.time * 3.4f);
        bold.drawCentered(b, "ENTER - REDEPLOY AT HELIOS OUTPOST", w * 0.5f, h * 0.66f, 0.5f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], pulse);
    }

    public static void drawVictory(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s, SurfaceSimulation sim) {
        b.rect(0f, 0f, w, h, 0.01f, 0.03f, 0.05f, 0.68f);
        panel(b, w * 0.5f - 430f * s, h * 0.2f, 860f * s, h * 0.6f, 0.8f);
        bold.drawCentered(b, "VESPER FRONTIER SECURED", w * 0.5f, h * 0.2f + 34f * s, 0.9f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
        font.drawCentered(b, "The relay sings, the monoliths are quiet, and the Sentinel wardens are scrap.", w * 0.5f, h * 0.2f + 130f * s, 0.4f * s,
                Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
        String stats = "Level " + sim.stats.level + "  |  Time " + String.format(java.util.Locale.ROOT, "%d:%02d", (int) sim.playTime / 60, (int) sim.playTime % 60)
                + "  |  Cobalt " + sim.inventory.count(ItemType.COBALT) + "  |  Cores " + sim.inventory.count(ItemType.CRYSTAL_CORE);
        font.drawCentered(b, stats, w * 0.5f, h * 0.2f + 190f * s, 0.4f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        font.drawCentered(b, "Next milestone: board the Aurora-7 and launch into Vesper Orbit (v0.3).", w * 0.5f, h * 0.2f + 252f * s, 0.36f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 1f);
        float pulse = 0.65f + 0.35f * (float) Math.sin(sim.time * 3.4f);
        bold.drawCentered(b, "ENTER - KEEP EXPLORING", w * 0.5f, h * 0.2f + 330f * s, 0.5f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], pulse);
    }

    private static int completedQuests(SurfaceSimulation sim) {
        int n = 0;
        for (QuestLog.Quest q : sim.quests.quests()) {
            if (q.completed) n++;
        }
        return n;
    }
}
