package com.codyedwin.aurora.desktop;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.codyedwin.aurora.game.StarfallGame;

/** Desktop (LWJGL3) entry point. Full CLI handling arrives with the harness in task t14. */
public final class DesktopLauncher {
    private DesktopLauncher() {
    }

    public static void main(String[] args) {
        int width = 960;
        int height = 540;
        boolean headlessShot = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--width" -> { if (i + 1 < args.length) width = Integer.parseInt(args[++i]); }
                case "--height" -> { if (i + 1 < args.length) height = Integer.parseInt(args[++i]); }
                case "--shot" -> { if (i + 1 < args.length) { System.setProperty("starfall.shot", args[++i]); headlessShot = true; } }
                case "--frames" -> { if (i + 1 < args.length) System.setProperty("starfall.frames", args[++i]); }
                case "--view" -> { if (i + 1 < args.length) System.setProperty("starfall.view", args[++i]); }
                case "--quality" -> { if (i + 1 < args.length) System.setProperty("starfall.quality", args[++i]); }
                case "--noshadows" -> System.setProperty("starfall.noshadows", "1");
                case "--debugshadow" -> System.setProperty("starfall.debugshadow", "1");
                default -> { }
            }
        }
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Starfall: Helios Reach");
        config.setWindowedMode(width, height);
        config.setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3);
        config.setForegroundFPS(60);
        config.disableAudio(true);
        if (headlessShot) {
            config.setInitialVisible(false);
        }
        new Lwjgl3Application(new StarfallGame(), config);
    }
}
