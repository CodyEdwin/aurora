package com.codyedwin.aurora.android;

import android.os.Build;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.badlogic.gdx.backends.android.AndroidGraphics;
import com.codyedwin.aurora.game.StarfallGame;
import com.codyedwin.aurora.gameplay.input.MouseDeltaProviders;

/**
 * Android entry point for Starfall: Helios Reach.
 *
 * <ul>
 *   <li>GLES 3.0 context ({@code useGL30}) — the renderer only uses GLES-3.0-safe calls.</li>
 *   <li>Immersive landscape, rendered under display cutouts, audio enabled (procedural SFX).</li>
 *   <li>Hardware keyboard + mouse are the primary controls. After {@code initialize()} the
 *       GLSurfaceView gets an {@code OnGenericMotionListener} that forwards relative mouse axes
 *       ({@code AXIS_RELATIVE_X/Y}, available while pointer capture is held) into
 *       {@link AndroidMouseDelta}, and exposes a capture controller so the game can request or
 *       release pointer capture when entering/leaving gameplay.</li>
 *   <li>Touch input is handled by LibGDX's normal input path and forwarded by the game's
 *       {@code InputProcessor} into the on-screen overlay when no mouse is active.</li>
 * </ul>
 */
public class Launcher extends AndroidApplication {
    private final AndroidMouseDelta mouseDelta = new AndroidMouseDelta();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
        config.useGL30 = true;
        config.useImmersiveMode = true;
        config.renderUnderCutout = true;
        config.useAccelerometer = false;
        config.useCompass = false;
        config.useGyroscope = false;
        // Audio stays enabled; the engine's AudioSystem degrades to no-ops if the device has no output.
        config.disableAudio = false;
        // Keep the screen on while playing.
        config.useWakelock = true;
        // Route relative mouse motion + captured mouse buttons into the engine's KBM input layer.
        MouseDeltaProviders.setAndroidProvider(mouseDelta);
        initialize(new StarfallGame(), config);
        applyEdgeToEdge();
        hookView();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            // Some OEMs reset cutout/inset attributes when focus returns from a notification shade.
            applyEdgeToEdge();
        }
    }

    /**
     * Extends the window edge-to-edge into the display cutout and under system bars. LibGDX 1.14's
     * {@code renderUnderCutout} only sets {@code layoutInDisplayCutoutMode} for API 28..34 and is a
     * no-op on Android 15+ (API 35+), which left the landscape surface shortened by the 70 px
     * camera cutout (a black strip on one side). Setting the mode + decor-fits here works on
     * Android 16 too; {@link #hideSystemBars()} then hides the transient bars via the modern API.
     */
    private void applyEdgeToEdge() {
        try {
            Window window = getWindow();
            if (Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false);
            }
            WindowManager.LayoutParams lp = window.getAttributes();
            if (Build.VERSION.SDK_INT >= 30) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            } else if (Build.VERSION.SDK_INT >= 28) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            window.setAttributes(lp);
        } catch (RuntimeException e) {
            Gdx.app.log("AuroraAndroid", "Edge-to-edge setup failed: " + e.getMessage());
        }
        hideSystemBars();
    }

    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                WindowInsetsController controller = getWindow().getInsetsController();
                if (controller != null) {
                    controller.hide(WindowInsets.Type.systemBars());
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } catch (RuntimeException ignored) {
                // Immersive flags set by LibGDX still apply as a fallback.
            }
        }
    }

    /** Maps an Android MotionEvent button constant to a LibGDX Input.Buttons index (-1 if unknown). */
    private static int toLibGdxButton(int androidButton) {
        return switch (androidButton) {
            case MotionEvent.BUTTON_PRIMARY -> Input.Buttons.LEFT;
            case MotionEvent.BUTTON_SECONDARY -> Input.Buttons.RIGHT;
            case MotionEvent.BUTTON_TERTIARY -> Input.Buttons.MIDDLE;
            case MotionEvent.BUTTON_BACK -> Input.Buttons.BACK;
            case MotionEvent.BUTTON_FORWARD -> Input.Buttons.FORWARD;
            default -> -1;
        };
    }

    /** Syncs the engine button bitset from a MotionEvent button-state bitmask. */
    private void syncButtons(int buttonState) {
        for (int[] pair : BUTTON_PAIRS) {
            mouseDelta.setButton(pair[1], (buttonState & pair[0]) != 0);
        }
    }

    private static final int[][] BUTTON_PAIRS = {
            {MotionEvent.BUTTON_PRIMARY, Input.Buttons.LEFT},
            {MotionEvent.BUTTON_SECONDARY, Input.Buttons.RIGHT},
            {MotionEvent.BUTTON_TERTIARY, Input.Buttons.MIDDLE},
            {MotionEvent.BUTTON_BACK, Input.Buttons.BACK},
            {MotionEvent.BUTTON_FORWARD, Input.Buttons.FORWARD},
    };

    private float lastHoverX, lastHoverY;
    private boolean hasHover;
    private boolean loggedCapturedEvent;

    /**
     * Converts a mouse motion event into relative look deltas. Captured events carry
     * AXIS_RELATIVE_X/Y (with getX/getY as a relative fallback); uncaptured hover events are
     * absolute, so consecutive AXIS_X/Y positions are differenced (first hover is discarded to
     * avoid a camera jump when the pointer enters the window).
     */
    private void handleMouseMove(MotionEvent event, boolean captured) {
        float dx = event.getAxisValue(MotionEvent.AXIS_RELATIVE_X);
        float dy = event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y);
        if (dx == 0f && dy == 0f) {
            if (captured) {
                dx = event.getX();
                dy = event.getY();
            } else {
                float x = event.getAxisValue(MotionEvent.AXIS_X);
                float y = event.getAxisValue(MotionEvent.AXIS_Y);
                if (hasHover) {
                    dx = x - lastHoverX;
                    dy = y - lastHoverY;
                }
                lastHoverX = x;
                lastHoverY = y;
                hasHover = true;
            }
        }
        if (dx != 0f || dy != 0f) {
            mouseDelta.add(dx, dy);
            MouseDeltaProviders.markMouseActivity();
        }
    }

    /** Handles pointer-captured mouse events (API 26+): relative look + button transitions. */
    private void handleCapturedEvent(MotionEvent event) {
        if (!loggedCapturedEvent) {
            loggedCapturedEvent = true;
            Gdx.app.log("AuroraAndroid", "Captured pointer events active (source=0x" + Integer.toHexString(event.getSource()) + ")");
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE, MotionEvent.ACTION_HOVER_MOVE -> {
                syncButtons(event.getButtonState());
                handleMouseMove(event, true);
            }
            case MotionEvent.ACTION_BUTTON_PRESS -> {
                int b = toLibGdxButton(event.getActionButton());
                if (b >= 0) {
                    mouseDelta.setButton(b, true);
                }
                syncButtons(event.getButtonState());
                MouseDeltaProviders.markMouseActivity();
            }
            case MotionEvent.ACTION_BUTTON_RELEASE -> {
                int b = toLibGdxButton(event.getActionButton());
                if (b >= 0) {
                    mouseDelta.setButton(b, false);
                }
                syncButtons(event.getButtonState());
                MouseDeltaProviders.markMouseActivity();
            }
            case MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP -> {
                syncButtons(event.getButtonState());
                MouseDeltaProviders.markMouseActivity();
            }
            default -> {
            }
        }
    }

    private void hookView() {
        try {
            if (!(getGraphics() instanceof AndroidGraphics graphics)) {
                return;
            }
            View view = graphics.getView();
            view.setFocusable(true);
            view.setFocusableInTouchMode(true);
            view.requestFocus();
            // Hover / non-captured mouse motion (cursor visible, or pointer capture unavailable):
            // differences absolute coordinates so the camera still turns with a hardware mouse.
            view.setOnGenericMotionListener((v, event) -> {
                int action = event.getActionMasked();
                boolean mouseSource = event.isFromSource(InputDevice.SOURCE_MOUSE)
                        || event.getSource() == InputDevice.SOURCE_MOUSE
                        || event.getSource() == InputDevice.SOURCE_MOUSE_RELATIVE;
                if (mouseSource && (action == MotionEvent.ACTION_HOVER_MOVE || action == MotionEvent.ACTION_MOVE)) {
                    if (v.hasPointerCapture()) {
                        // Captured events are delivered to OnCapturedPointerListener instead.
                        return true;
                    }
                    handleMouseMove(event, false);
                    return true;
                }
                if (action == MotionEvent.ACTION_HOVER_ENTER) {
                    hasHover = false;
                    return false;
                }
                if (action == MotionEvent.ACTION_HOVER_EXIT) {
                    hasHover = false;
                    return false;
                }
                if (mouseSource && (action == MotionEvent.ACTION_BUTTON_PRESS || action == MotionEvent.ACTION_BUTTON_RELEASE)) {
                    // Uncaptured hardware-mouse clicks (pointer capture unavailable) still drive
                    // the mouse-button layer; touch pointers never reach this mouse-source branch.
                    int b = toLibGdxButton(event.getActionButton());
                    if (b >= 0) {
                        mouseDelta.setButton(b, action == MotionEvent.ACTION_BUTTON_PRESS);
                    }
                    syncButtons(event.getButtonState());
                    MouseDeltaProviders.markMouseActivity();
                    return true;
                }
                if (mouseSource && action == MotionEvent.ACTION_SCROLL) {
                    MouseDeltaProviders.markMouseActivity();
                }
                return false;
            });
            if (Build.VERSION.SDK_INT >= 26) {
                // While pointer capture is held Android delivers ALL mouse events here (not to
                // OnGenericMotionListener and not to LibGDX's touch pipeline). Without this
                // listener captured mouse look and buttons were silently dropped.
                view.setOnCapturedPointerListener((v, event) -> {
                    handleCapturedEvent(event);
                    return true;
                });
            }
            // Pointer capture hides the cursor and turns mouse motion into unbounded relative
            // deltas. It is requested when gameplay starts and released for menus.
            MouseDeltaProviders.setCaptureController(capture -> Gdx.app.postRunnable(() -> {
                try {
                    if (capture) {
                        if (Build.VERSION.SDK_INT >= 26) {
                            loggedCapturedEvent = false;
                            view.requestPointerCapture();
                            Gdx.app.log("AuroraAndroid", "Pointer capture requested (held=" + view.hasPointerCapture() + ")");
                        }
                    } else {
                        mouseDelta.clearButtons();
                        mouseDelta.clear();
                        hasHover = false;
                        if (Build.VERSION.SDK_INT >= 26 && view.hasPointerCapture()) {
                            view.releasePointerCapture();
                        }
                    }
                } catch (RuntimeException e) {
                    // Pointer capture is best-effort; uncaptured hover handling above still works.
                    Gdx.app.log("AuroraAndroid", "Pointer capture failed: " + e.getMessage());
                }
            }));
        } catch (RuntimeException e) {
            // Never let optional input hooks break startup.
            Gdx.app.log("AuroraAndroid", "Pointer capture hook unavailable: " + e.getMessage());
        }
    }

}
