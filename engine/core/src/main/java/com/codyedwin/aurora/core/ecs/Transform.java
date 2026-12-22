package com.codyedwin.aurora.core.ecs;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

/**
 * Local transform component plus cached world matrix. The world matrix is refreshed by
 * {@link TransformSystem} every frame; components read {@link #world} for rendering or physics.
 */
public final class Transform {
    public final Vector3 position = new Vector3();
    public final Quaternion rotation = new Quaternion();
    public final Vector3 scale = new Vector3(1f, 1f, 1f);

    /** Cached world-space matrix (valid after TransformSystem runs). */
    public final Matrix4 world = new Matrix4();
    /** Cached local matrix (valid after TransformSystem runs). */
    public final Matrix4 local = new Matrix4();
    /** Render layer / flags used by visibility and shadow passes. */
    public boolean castShadows = true;
    public boolean visible = true;

    public Transform setPosition(float x, float y, float z) {
        position.set(x, y, z);
        return this;
    }

    public Transform setRotationEuler(float pitchDeg, float yawDeg, float rollDeg) {
        rotation.setEulerAngles(yawDeg, pitchDeg, rollDeg);
        return this;
    }

    public Transform setRotation(Quaternion q) {
        rotation.set(q);
        return this;
    }

    public Transform setScale(float s) {
        scale.set(s, s, s);
        return this;
    }

    public Transform setScale(float x, float y, float z) {
        scale.set(x, y, z);
        return this;
    }

    public void computeLocal(Matrix4 out) {
        out.set(position, rotation, scale);
    }
}
