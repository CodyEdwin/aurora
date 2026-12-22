package com.codyedwin.aurora.android;

import android.os.Build;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import com.badlogic.gdx.Gdx;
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
        // Route relative mouse motion from the Android launcher into the engine's KBM input layer.
        MouseDeltaProviders.setAndroidProvider(mouseDelta);
        initialize(new StarfallGame(), config);
        hookView();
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
            view.setOnGenericMotionListener((v, event) -> {
                int action = event.getActionMasked();
                boolean mouseSource = event.isFromSource(InputDevice.SOURCE_MOUSE)
                        || event.getSource() == InputDevice.SOURCE_MOUSE
                        || event.getSource() == InputDevice.SOURCE_MOUSE_RELATIVE;
                if (mouseSource && (action == MotionEvent.ACTION_HOVER_MOVE || action == MotionEvent.ACTION_MOVE)) {
                    float dx = event.getAxisValue(MotionEvent.AXIS_RELATIVE_X);
                    float dy = event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y);
                    if (dx == 0f && dy == 0f) {
                        // Some devices report only absolute hover coordinates with a mouse; fall back to AXIS_X/Y deltas.
                        dx = event.getAxisValue(MotionEvent.AXIS_X);
                        dy = event.getAxisValue(MotionEvent.AXIS_Y);
                    }
                    if (dx != 0f || dy != 0f) {
                        mouseDelta.add(dx, dy);
                        MouseDeltaProviders.markMouseActivity();
                    }
                    return true;
                }
                if (mouseSource && (action == MotionEvent.ACTION_BUTTON_PRESS || action == MotionEvent.ACTION_BUTTON_RELEASE
                        || action == MotionEvent.ACTION_SCROLL)) {
                    MouseDeltaProviders.markMouseActivity();
                }
                return false;
            });
            // Pointer capture hides the cursor and turns hover movement into relative deltas. It is
            // requested when gameplay starts and released for menus (see applyCapture).
            MouseDeltaProviders.setCaptureController(capture -> Gdx.app.postRunnable(() -> {
                try {
                    if (capture) {
                        if (Build.VERSION.SDK_INT >= 26) {
                            view.requestPointerCapture();
                        }
                    } else {
                        if (Build.VERSION.SDK_INT >= 26) {
                            view.releasePointerCapture();
                        }
                    }
                } catch (RuntimeException ignored) {
                    // Pointer capture is best-effort; absolute mouse/touch input still works without it.
                }
            }));
        } catch (RuntimeException e) {
            // Never let optional input hooks break startup.
            Gdx.app.log("AuroraAndroid", "Pointer capture hook unavailable: " + e.getMessage());
        }
    }

}
