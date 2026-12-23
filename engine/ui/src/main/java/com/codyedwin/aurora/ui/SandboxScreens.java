package com.codyedwin.aurora.ui;

import java.util.List;

/**
 * Menus for the multiplayer sandbox front-end: main menu, host lobby (join code, roster, relay /
 * direct status), join lobby (passphrase entry + LAN-discovered lobbies) and direct connect.
 * Layout uses the shared 1280x720 design scale ({@code s = h / 720}) from {@link Screens}.
 */
public final class SandboxScreens {
    public static final String[] MAIN_ITEMS = {
            "CONTINUE SANDBOX", "SINGLE-PLAYER SANDBOX", "HOST GAME (MULTIPLAYER)", "JOIN LOBBY", "DIRECT CONNECT", "QUIT"
    };
    public static final int MAIN_CONTINUE = 0, MAIN_SINGLE = 1, MAIN_HOST = 2, MAIN_JOIN = 3, MAIN_DIRECT = 4, MAIN_QUIT = 5;

    private SandboxScreens() {
    }

    private static void panel(UiBatch b, float x, float y, float w, float h, float alpha) {
        b.rect(x, y, w, h, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], alpha);
        b.frame(x, y, w, h, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.32f);
    }

    /** Vertical pitch between main-menu rows (design pixels at 720p); fits six rows above the footer. */
    public static final float MAIN_MENU_SPACING = 46f;

    /** Menu items are anchored around {@code h * 0.5f + centerYOffset * s} instead of the pause panel centre. */
    public static float menuItemY(int index, int count, float h, float s, float centerYOffset) {
        float total = count * MAIN_MENU_SPACING * s;
        float start = h * 0.5f + centerYOffset * s - total * 0.5f;
        return start + index * MAIN_MENU_SPACING * s;
    }

    /**
     * Whether a main-menu row can be activated: CONTINUE SANDBOX is only usable when a readable
     * save snapshot exists, every other row is always enabled.
     */
    public static boolean mainItemEnabled(int index, boolean hasSave) {
        return index >= 0 && index < MAIN_ITEMS.length && (index != MAIN_CONTINUE || hasSave);
    }

    /** Hit test for the main menu items (matches {@link #drawMainMenu} geometry exactly). */
    public static int mainItemAt(float mx, float my, float w, float h, float s) {
        float x0 = MAIN_MENU_X * s;
        float bw = MAIN_MENU_W * s;
        float bh = MAIN_MENU_ITEM_H * s;
        for (int i = 0; i < MAIN_ITEMS.length; i++) {
            float y = menuItemY(i, MAIN_ITEMS.length, h, s, MAIN_MENU_CENTER_Y);
            if (mx >= x0 && mx <= x0 + bw && my >= y && my <= y + bh) {
                return i;
            }
        }
        return -1;
    }

    public static final float MAIN_MENU_CENTER_Y = 180f;
    public static final float MAIN_MENU_ITEM_H = 40f;
    /** Left-column menu geometry (shared by drawing and hit-testing — they once drifted apart). */
    public static final float MAIN_MENU_X = 64f;
    public static final float MAIN_MENU_W = 390f;

    /** Main menu over the live title vista: brand block, sandbox menu and feature cards. */
    public static void drawMainMenu(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s, int selection,
                                    float time, String footer) {
        drawMainMenu(b, bold, font, w, h, s, selection, time, footer, true);
    }

    /**
     * Main menu with awareness of the sandbox save slot: when {@code hasSave} is false the
     * CONTINUE SANDBOX row is dimmed and marked "(no save)".
     */
    public static void drawMainMenu(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s, int selection,
                                    float time, String footer, boolean hasSave) {
        b.rect(0f, 0f, w * 0.56f, h, 0.015f, 0.025f, 0.045f, 0.58f);
        b.rect(0f, 0f, w * 0.28f, h, 0.015f, 0.025f, 0.045f, 0.3f);
        float x = 64f * s;
        float y = h * 0.245f;
        b.rect(x, y - 14f * s, 44f * s, 3f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        bold.draw(b, "STARFALL", x - 4f * s, y, 2.0f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        float hy = y + bold.cellH * 2.0f * s - 6f * s;
        bold.draw(b, "H E L I O S   R E A C H", x + 2f * s, hy, 0.56f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        font.draw(b, "Multiplayer sandbox in a Starfield universe - host anywhere, build ships, share worlds", x + 2f * s,
                hy + 50f * s, 0.33f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 1f);
        // Menu list (centred vertically around a fixed anchor below the brand block).
        for (int i = 0; i < MAIN_ITEMS.length; i++) {
            float ix = MAIN_MENU_X * s;
            float iy = menuItemY(i, MAIN_ITEMS.length, h, s, MAIN_MENU_CENTER_Y);
            float bw = MAIN_MENU_W * s;
            float bh = MAIN_MENU_ITEM_H * s;
            boolean sel = i == selection;
            b.rect(ix, iy, bw, bh, sel ? Palette.ACCENT[0] : Palette.PANEL[0], sel ? Palette.ACCENT[1] : Palette.PANEL[1],
                    sel ? Palette.ACCENT[2] : Palette.PANEL[2], sel ? 0.24f : 0.62f);
            b.frame(ix, iy, bw, bh, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], sel ? 0.95f : 0.3f);
            if (sel) {
                b.rect(ix, iy, 5f * s, bh, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
            }
            float sc = 0.37f * s;
            boolean enabled = mainItemEnabled(i, hasSave);
            float textAlpha = enabled ? (sel ? 1f : 0.82f) : 0.38f;
            bold.draw(b, MAIN_ITEMS[i], ix + 24f * s, iy + (bh - bold.cellH * sc) * 0.5f, sc,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], textAlpha);
            if (i == MAIN_CONTINUE) {
                float tagW = bw - 24f * s;
                font.drawRight(b, hasSave ? "saves/sandbox_slot1.txt" : "no save", ix + tagW, iy + (bh - font.cellH * 0.22f * s) * 0.5f,
                        0.22f * s, enabled ? Palette.ACCENT[0] : Palette.DIM[0], enabled ? Palette.ACCENT[1] : Palette.DIM[1],
                        enabled ? Palette.ACCENT[2] : Palette.DIM[2], enabled ? 0.85f : 0.45f);
            }
        }
        // Feature card on the right over the vista (wrapped text stays inside the card at any scale).
        float cardW = 316f * s;
        float fx = w - cardW - 34f * s, fy = h * 0.24f;
        panel(b, fx, fy, cardW, 392f * s, 0.55f);
        bold.draw(b, "SANDBOX PROTOCOL", fx + 18f * s, fy + 16f * s, 0.36f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
        String[][] lines = {
                {"HOST ANYWHERE", "Join codes via relay, LAN or direct."},
                {"SHIPYARD", "Mine resources, build modular ships."},
                {"TOOLGUN", "Spawn props, blast them, build together."},
                {"SHARED ORBIT", "Fly together, shared raiders, live ship."},
                {"SHARED WORLD", "Deterministic seed, host-authoritative."}
        };
        float ly = fy + 62f * s;
        for (String[] line : lines) {
            bold.draw(b, line[0], fx + 18f * s, ly, 0.28f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
            font.draw(b, line[1], fx + 18f * s, ly + 24f * s, 0.24f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
            ly += 62f * s;
        }
        float pulseY = h - 26f * s;
        font.drawCentered(b, footer == null || footer.isEmpty()
                ? "W/S or Mouse to select  |  Enter / Click to confirm  |  Android touch supported"
                : footer, w * 0.5f, pulseY, 0.28f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        font.drawRight(b, "AURORA ENGINE " + Screens.ENGINE_VERSION, w - 26f * s, 20f * s, 0.3f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
    }

    /** Host lobby: big join code, relay/direct details, world settings and live roster. */
    public static void drawHostLobby(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                                     String code, String relayInfo, boolean relayOnline, int directPort,
                                     String worldName, boolean creative, List<String> roster, String status) {
        b.rect(0f, 0f, w, h, 0.01f, 0.02f, 0.035f, 0.78f);
        float pw = 780f * s, ph = 520f * s;
        float px = w * 0.5f - pw * 0.5f, py = h * 0.5f - ph * 0.5f;
        panel(b, px, py, pw, ph, 0.82f);
        bold.draw(b, "HOSTING SANDBOX", px + 30f * s, py + 22f * s, 0.52f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        font.draw(b, "\"" + worldName + "\"  |  " + (creative ? "CREATIVE (free build)" : "SURVIVAL (mine resources)"), px + 30f * s, py + 76f * s, 0.3f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 1f);
        // Join code card.
        b.rect(px + 30f * s, py + 112f * s, pw - 60f * s, 96f * s, 0.06f, 0.1f, 0.14f, 0.85f);
        b.frame(px + 30f * s, py + 112f * s, pw - 60f * s, 96f * s, 1.5f, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.65f);
        font.draw(b, "JOIN CODE - share with friends", px + 48f * s, py + 122f * s, 0.26f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
        bold.draw(b, code, px + 48f * s, py + 152f * s, 0.8f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
        font.draw(b, relayOnline ? "RELAY ONLINE  " + relayInfo : "DIRECT / LAN ONLY  port " + directPort + "  (" + relayInfo + ")",
                px + 420f * s, py + 166f * s, 0.28f * s,
                relayOnline ? Palette.GREEN[0] : Palette.AMBER[0], relayOnline ? Palette.GREEN[1] : Palette.AMBER[1],
                relayOnline ? Palette.GREEN[2] : Palette.AMBER[2], 0.95f);
        // Roster.
        bold.draw(b, "CREW  " + roster.size(), px + 30f * s, py + 238f * s, 0.34f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        for (int i = 0; i < Math.min(roster.size(), 8); i++) {
            float ry = py + 282f * s + i * 30f * s;
            b.rect(px + 30f * s, ry, pw - 60f * s, 26f * s, 0.07f, 0.1f, 0.14f, 0.6f);
            bold.draw(b, roster.get(i), px + 44f * s, ry + 3f * s, 0.29f * s, i == 0 ? Palette.GOLD[0] : Palette.TEXT[0],
                    i == 0 ? Palette.GOLD[1] : Palette.TEXT[1], i == 0 ? Palette.GOLD[2] : Palette.TEXT[2], 0.95f);
        }
        if (roster.isEmpty()) {
            font.draw(b, "Waiting for players to join with JOIN LOBBY + this code...", px + 44f * s, py + 290f * s, 0.3f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        }
        font.drawCentered(b, "ENTER - start  |  C - creative/survival  |  R - new code  |  L - load save  |  ESC - back",
                w * 0.5f, py + ph - 66f * s, 0.28f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        if (status != null && !status.isEmpty()) {
            font.drawCentered(b, status, w * 0.5f, py + ph - 34f * s, 0.28f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
        }
    }

    /** Join lobby: passphrase entry + LAN-discovered lobbies list; shows a spinner while connecting. */
    public static void drawJoinLobby(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                                     String codeEntry, String bufferStatus, List<String> lanLabels, int lanSelection,
                                     boolean connecting, String status, float time) {
        b.rect(0f, 0f, w, h, 0.01f, 0.02f, 0.035f, 0.78f);
        float pw = 720f * s, ph = 500f * s;
        float px = w * 0.5f - pw * 0.5f, py = h * 0.5f - ph * 0.5f;
        panel(b, px, py, pw, ph, 0.82f);
        bold.draw(b, "JOIN LOBBY", px + 30f * s, py + 22f * s, 0.52f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        font.draw(b, "Type the host's SF-XXXX-XXXX code, or pick a LAN lobby below.", px + 30f * s, py + 76f * s, 0.29f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 1f);
        // Code box.
        float bx = px + 30f * s, by = py + 112f * s, bw = pw - 60f * s, bh = 68f * s;
        b.rect(bx, by, bw, bh, 0.06f, 0.09f, 0.13f, 0.9f);
        b.frame(bx, by, bw, bh, 2f, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.75f);
        font.draw(b, "PASSPHRASE", bx + 16f * s, by + 8f * s, 0.24f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        String shown = codeEntry == null ? "" : codeEntry;
        boolean blink = (int) (time * 2f) % 2 == 0;
        bold.draw(b, shown + (blink ? "_" : " "), bx + 16f * s, by + 28f * s, 0.56f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        font.drawRight(b, bufferStatus == null ? "" : bufferStatus, bx + bw - 14f * s, by + 30f * s, 0.28f * s,
                Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
        // LAN list.
        bold.draw(b, "LAN LOBBIES", px + 30f * s, py + 206f * s, 0.34f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        if (lanLabels == null || lanLabels.isEmpty()) {
            font.draw(b, "No LAN lobbies found yet. Start a host on the same Wi-Fi, or use a join code via relay/direct.",
                    px + 30f * s, py + 250f * s, 0.28f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        } else {
            for (int i = 0; i < Math.min(lanLabels.size(), 5); i++) {
                float ly = py + 246f * s + i * 38f * s;
                boolean sel = i == lanSelection;
                b.rect(px + 30f * s, ly, pw - 60f * s, 32f * s, sel ? Palette.ACCENT[0] : Palette.PANEL[0], sel ? Palette.ACCENT[1] : Palette.PANEL[1],
                        sel ? Palette.ACCENT[2] : Palette.PANEL[2], sel ? 0.22f : 0.55f);
                b.frame(px + 30f * s, ly, pw - 60f * s, 32f * s, 1f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], sel ? 0.9f : 0.25f);
                font.draw(b, lanLabels.get(i), px + 44f * s, ly + 6f * s, 0.28f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], sel ? 1f : 0.85f);
            }
        }
        if (connecting) {
            b.rect(px, py, pw, ph, 0.01f, 0.02f, 0.035f, 0.72f);
            float dots = (int) (time * 3f) % 4;
            bold.drawCentered(b, "CONNECTING" + ".".repeat((int) dots), w * 0.5f, py + ph * 0.45f, 0.62f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
            font.drawCentered(b, "Negotiating lobby handshake...", w * 0.5f, py + ph * 0.45f + 64f * s, 0.3f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        }
        font.drawCentered(b, "Type code  |  BACKSPACE delete  |  W/S select LAN  |  ENTER join  |  ESC back", w * 0.5f, py + ph - 62f * s,
                0.27f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.88f);
        if (status != null && !status.isEmpty()) {
            font.drawCentered(b, status, w * 0.5f, py + ph - 32f * s, 0.28f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
        }
    }

    /** Direct connect: address (ip:port) and passphrase fields; Tab switches focus. */
    public static void drawDirectConnect(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                                         String address, String code, int focusField, String status, boolean connecting, float time) {
        b.rect(0f, 0f, w, h, 0.01f, 0.02f, 0.035f, 0.78f);
        float pw = 660f * s, ph = 380f * s;
        float px = w * 0.5f - pw * 0.5f, py = h * 0.5f - ph * 0.5f;
        panel(b, px, py, pw, ph, 0.82f);
        bold.draw(b, "DIRECT CONNECT", px + 30f * s, py + 22f * s, 0.52f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        font.draw(b, "Host on your network or with a forwarded port. Port defaults to 7778.", px + 30f * s, py + 76f * s, 0.28f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 1f);
        boolean blink = (int) (time * 2f) % 2 == 0;
        for (int f = 0; f < 2; f++) {
            float fy = py + 120f * s + f * 88f * s;
            boolean focus = focusField == f;
            b.rect(px + 30f * s, fy, pw - 60f * s, 64f * s, 0.06f, 0.09f, 0.13f, 0.9f);
            b.frame(px + 30f * s, fy, pw - 60f * s, 64f * s, 2f, focus ? Palette.ACCENT[0] : Palette.DIM[0], focus ? Palette.ACCENT[1] : Palette.DIM[1],
                    focus ? Palette.ACCENT[2] : Palette.DIM[2], focus ? 0.9f : 0.3f);
            font.draw(b, f == 0 ? "HOST ADDRESS (ip:port)" : "PASSPHRASE (SF-XXXX-XXXX)", px + 46f * s, fy + 6f * s, 0.24f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            String val = f == 0 ? (address == null ? "" : address) : (code == null ? "" : code);
            bold.draw(b, val + (focus && blink ? "_" : " "), px + 46f * s, fy + 26f * s, 0.46f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        }
        if (connecting) {
            bold.drawCentered(b, "CONNECTING...", w * 0.5f, py + ph - 104f * s, 0.42f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        }
        font.drawCentered(b, "Type  |  TAB switch field  |  ENTER connect  |  ESC back", w * 0.5f, py + ph - 58f * s, 0.28f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.88f);
        if (status != null && !status.isEmpty()) {
            font.drawCentered(b, status, w * 0.5f, py + ph - 30f * s, 0.28f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
        }
    }
}
