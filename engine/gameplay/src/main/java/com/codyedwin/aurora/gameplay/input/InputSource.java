package com.codyedwin.aurora.gameplay.input;

/** Produces player intent into an {@link InputState} once per frame. */
@FunctionalInterface
public interface InputSource {
    /**
     * Polls the device and updates {@code state}. Implementations set held/pressed/released edges
     * and add look deltas; they must not call {@link InputState#endFrame()} (the simulation loop owns that).
     */
    void poll(InputState state, float dt);
}
