package com.codyedwin.aurora.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

/** Perspective camera (right-handed, Y up, looking down -Z in view space). */
public final class Camera {
    public final Vector3 position = new Vector3(0f, 2f, 8f);
    public final Quaternion rotation = new Quaternion();
    public float fovDeg = 70f;
    public float near = 0.1f;
    public float far = 900f;
    public float aspect = 16f / 9f;

    public final Matrix4 view = new Matrix4();
    public final Matrix4 proj = new Matrix4();
    public final Matrix4 viewProj = new Matrix4();
    public final Matrix4 invViewProj = new Matrix4();
    public final Matrix4 invProj = new Matrix4();

    private final Vector3 tmp = new Vector3();

    /** Recomputes all matrices from the current position, rotation, fov and aspect. */
    public void update() {
        view.set(position, rotation).inv();
        proj.setToProjection(near, far, fovDeg, aspect);
        viewProj.set(proj).mul(view);
        invViewProj.set(viewProj).inv();
        invProj.set(proj).inv();
    }

    public Vector3 forward(Vector3 out) {
        return out.set(0f, 0f, -1f).mul(rotation);
    }

    public Vector3 right(Vector3 out) {
        return out.set(1f, 0f, 0f).mul(rotation);
    }

    public Vector3 up(Vector3 out) {
        return out.set(0f, 1f, 0f).mul(rotation);
    }

    /** Points the camera from {@code eye} toward {@code target}. */
    public void lookAt(Vector3 eye, Vector3 target, Vector3 up) {
        position.set(eye);
        tmp.set(target).sub(eye).nor();
        // LibGDX's setFromCross or lookAt: build rotation from basis (right, up, -forward).
        Vector3 f = tmp;
        Vector3 r = new Vector3(f).crs(up).nor();
        Vector3 u = new Vector3(r).crs(f).nor();
        Matrix4 m = new Matrix4();
        float[] basis = {r.x, r.y, r.z, 0f, u.x, u.y, u.z, 0f, -f.x, -f.y, -f.z, 0f, 0f, 0f, 0f, 1f};
        m.set(basis);
        rotation.setFromMatrix(m);
    }

    /** Sets the rotation from yaw (around Y, degrees) and pitch (around X, degrees). */
    public void setYawPitch(float yawDeg, float pitchDeg) {
        rotation.setEulerAngles(yawDeg, pitchDeg, 0f);
    }
}
