package com.codyedwin.aurora.gameplay.input;

/**
 * Optional companion to {@link MouseDeltaProvider}: reports hardware mouse button state for
 * platforms that receive mouse buttons outside LibGDX's touch pipeline (Android pointer capture
 * delivers buttons through captured-pointer events). Buttons use LibGDX {@code Input.Buttons}
 * indices (0 = left, 1 = right, 2 = middle).
 */
public interface MouseButtons {
    /** True while the given hardware mouse button is held. */
    boolean isPressed(int button);
}
