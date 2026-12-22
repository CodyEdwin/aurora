package com.codyedwin.aurora.desktop;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.codyedwin.aurora.game.StarfallGame;

/**
 * Desktop (LWJGL3) entry point. Command-line flags become system properties read by
 * {@link StarfallGame}:
 * <ul>
 *   <li>{@code --view <name> --shot <png>} — world vista harness (no HUD)</li>
 *   <li>{@code --script <name> --shot <png>} — deterministic gameplay harness (title, hud, combat,
 *       scanner, inventory, pause, victory, death)</li>
 *   <li>{@code --width/--height <px> --frames <n> --quality MOBILE|LOW|MEDIUM|HIGH|ULTRA (default HIGH on desktop)}</li>
 *   <li>{@code --mute} — disable audio (also implied for harness runs so headless hosts stay quiet)</li>
 * </ul>
 */
public final class DesktopLauncher {
    private DesktopLauncher() {
    }

    public static void main(String[] args) {
        int width = 1280;
        int height = 720;
        boolean harness = false;
        boolean mute = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--width" -> { if (i + 1 < args.length) width = Integer.parseInt(args[++i]); }
                case "--height" -> { if (i + 1 < args.length) height = Integer.parseInt(args[++i]); }
                case "--shot" -> { if (i + 1 < args.length) { System.setProperty("starfall.shot", args[++i]); harness = true; } }
                case "--frames" -> { if (i + 1 < args.length) System.setProperty("starfall.frames", args[++i]); }
                case "--view" -> { if (i + 1 < args.length) System.setProperty("starfall.view", args[++i]); }
                case "--script" -> { if (i + 1 < args.length) { System.setProperty("starfall.script", args[++i]); } }
                case "--quality" -> { if (i + 1 < args.length) System.setProperty("starfall.quality", args[++i]); }
                case "--noshadows" -> System.setProperty("starfall.noshadows", "1");
                case "--debugshadow" -> System.setProperty("starfall.debugshadow", "1");
                case "--mute" -> mute = true;
                default -> { }
            }
        }
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Starfall: Helios Reach");
        config.setWindowedMode(width, height);
        config.setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3);
        config.setForegroundFPS(60);
        // Harness runs and --mute keep the audio device closed (headless CI hosts often have none).
        if (harness || mute || System.getenv("DISPLAY") == null) {
            config.disableAudio(true);
            System.setProperty("starfall.mute", "1");
        }
        if (harness) {
            config.setInitialVisible(false);
        }
        new Lwjgl3Application(new StarfallGame(), config);
    }
}
