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

    /**
     * Orients the camera from gameplay yaw/pitch/roll (degrees). Convention matches the gameplay
     * controller: yaw 0 looks toward -Z (north), positive yaw turns right (toward +X), positive
     * pitch looks up, positive roll tilts clockwise when viewed from behind.
     */
    public void setLookOrientation(float yawDeg, float pitchDeg, float rollDeg) {
        float yaw = (float) Math.toRadians(yawDeg);
        float pitch = (float) Math.toRadians(pitchDeg);
        float roll = (float) Math.toRadians(rollDeg);
        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw);
        float sp = (float) Math.sin(pitch), cp = (float) Math.cos(pitch);
        // forward = (sin(yaw)cos(pitch), sin(pitch), -cos(yaw)cos(pitch)).
        float fx = sy * cp, fy = sp, fz = -cy * cp;
        // right = flat right vector (cos(yaw), 0, sin(yaw)); up = right x forward.
        float rx = cy, ry = 0f, rz = sy;
        float ux = ry * fz - rz * fy;
        float uy = rz * fx - rx * fz;
        float uz = rx * fy - ry * fx;
        // Apply roll: rotate right/up around forward.
        float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
        float r2x = rx * cr + ux * sr, r2y = ry * cr + uy * sr, r2z = rz * cr + uz * sr;
        float u2x = ux * cr - rx * sr, u2y = uy * cr - ry * sr, u2z = uz * cr - rz * sr;
        // View-space axes in world space: x = right, y = up, z = -forward (camera looks down -Z).
        float[] basis = {
                r2x, r2y, r2z, 0f,
                u2x, u2y, u2z, 0f,
                -fx, -fy, -fz, 0f,
                0f, 0f, 0f, 1f};
        tmpRotationMatrix.set(basis);
        rotation.setFromMatrix(tmpRotationMatrix);
    }

    private final Matrix4 tmpRotationMatrix = new Matrix4();
}
