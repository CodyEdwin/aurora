package com.codyedwin.aurora.gameplay.input;

/**
 * Platform hook for relative mouse motion that LibGDX does not expose on Android: the Android
 * launcher registers a provider that consumes {@code MotionEvent.AXIS_RELATIVE_X/Y} while pointer
 * capture is active. On desktop this stays null and {@link GdxInputSource} falls back to GLFW's
 * captured-cursor deltas.
 */
public final class MouseDeltaProviders {
    /** Lets the platform launcher request/release pointer capture on its UI thread. */
    @FunctionalInterface
    public interface CaptureController {
        void setCapture(boolean capture);
    }

    private static volatile MouseDeltaProvider androidProvider;
    private static volatile CaptureController captureController;
    private static volatile long lastMouseEventNanos;

    private MouseDeltaProviders() {
    }

    public static void setCaptureController(CaptureController controller) {
        captureController = controller;
    }

    public static void requestCapture(boolean capture) {
        CaptureController c = captureController;
        if (c != null) {
            c.setCapture(capture);
        }
    }

    public static void setAndroidProvider(MouseDeltaProvider provider) {
        androidProvider = provider;
    }

    public static MouseDeltaProvider androidProvider() {
        return androidProvider;
    }

    /** Called by platform mouse listeners so the game can tell fresh hardware-mouse input from touch. */
    public static void markMouseActivity() {
        lastMouseEventNanos = System.nanoTime();
    }

    public static boolean mouseActiveWithin(double seconds) {
        return System.nanoTime() - lastMouseEventNanos < (long) (seconds * 1e9);
    }
}
