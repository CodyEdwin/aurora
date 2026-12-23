package com.codyedwin.aurora.sandbox;

/**
 * Pure first-person walker inside a {@link ShipInteriorLayout}: yaw/pitch look, WASD movement
 * relative to view yaw, axis-separated collision sliding against the walkable union and current
 * room tracking. No GL/Gdx dependencies so it runs in tests, the harness and Android identically.
 */
public final class InteriorWalker {
    public static final float WALK_SPEED = 2.8f;
    public static final float SPRINT_MULT = 1.45f;
    public static final float MAX_PITCH = 62f;
    /** Look sensitivity in degrees per radian of mouse delta (matches first-person feel). */
    public static final float LOOK_DEG_PER_RAD = 62f;

    private ShipInteriorLayout layout;
    public float x, z, yawDeg, pitchDeg;
    public ShipInteriorLayout.RoomId room = ShipInteriorLayout.RoomId.COCKPIT;
    public float distanceWalked;

    public InteriorWalker(ShipInteriorLayout layout) {
        reset(layout);
    }

    public ShipInteriorLayout layout() {
        return layout;
    }

    /** Places the walker at the cockpit standing spot facing the canopy. */
    public void reset(ShipInteriorLayout newLayout) {
        this.layout = newLayout;
        placeAtStand(newLayout);
    }

    public void placeAtStand(ShipInteriorLayout l) {
        if (l == null) {
            return;
        }
        this.layout = l;
        x = l.standX;
        z = l.standZ;
        yawDeg = l.standYawDeg;
        pitchDeg = 0f;
        room = l.roomAt(x, z);
    }

    /** Teleports to the pilot seat spot (used before switching back to flight). */
    public void placeAtPilotSeat() {
        if (layout == null) {
            return;
        }
        x = layout.pilotX;
        z = layout.pilotZ;
        yawDeg = layout.pilotYawDeg;
        pitchDeg = 0f;
        room = ShipInteriorLayout.RoomId.COCKPIT;
    }

    /** Snaps to a replicated or scripted pose, clamped into the walkable deck. */
    public void setPose(float px, float pz, float yaw, float pitch) {
        if (layout == null) {
            return;
        }
        float[] c = layout.clamp(px, pz);
        x = c[0];
        z = c[1];
        yawDeg = yaw;
        pitchDeg = Math.max(-MAX_PITCH, Math.min(MAX_PITCH, pitch));
        room = layout.roomAt(x, z);
    }

    /**
     * Advances look and movement. {@code forward} is +1 forward / -1 back, {@code strafe} is +1
     * right / -1 left, {@code lookDeltaX/Y} are radians (same convention as InputState), and
     * {@code sprint} enables the sprint multiplier.
     */
    public void update(float dt, float forward, float strafe, float lookDeltaX, float lookDeltaY,
                       boolean sprint) {
        if (layout == null) {
            return;
        }
        dt = Math.min(Math.max(dt, 0f), 0.1f);
        yawDeg += (float) Math.toDegrees(lookDeltaX) * LOOK_DEG_PER_RAD;
        pitchDeg = Math.max(-MAX_PITCH, Math.min(MAX_PITCH,
                pitchDeg + (float) Math.toDegrees(lookDeltaY) * LOOK_DEG_PER_RAD));
        float len = (float) Math.sqrt(forward * forward + strafe * strafe);
        if (len > 1f) {
            forward /= len;
            strafe /= len;
        }
        if (len <= 1e-4f) {
            return;
        }
        float speed = WALK_SPEED * (sprint ? SPRINT_MULT : 1f);
        float yaw = (float) Math.toRadians(yawDeg);
        // Forward at yaw 0 is -Z; positive yaw turns right (+X). Same convention as orbit flight.
        float fx = (float) Math.sin(yaw), fz = -(float) Math.cos(yaw);
        float rx = (float) Math.cos(yaw), rz = (float) Math.sin(yaw);
        float mx = (fx * forward + rx * strafe) * speed * dt;
        float mz = (fz * forward + rz * strafe) * speed * dt;
        float ox = x, oz = z;
        // Axis-separated movement gives natural wall sliding around doorways and consoles.
        if (layout.canStand(x + mx, z)) {
            x += mx;
        }
        if (layout.canStand(x, z + mz)) {
            z += mz;
        }
        // Safety fallback: if a replicated pose somehow left the deck, pull it back in.
        if (!layout.canStand(x, z)) {
            float[] c = layout.clamp(x, z);
            x = c[0];
            z = c[1];
        }
        float dx = x - ox, dz = z - oz;
        distanceWalked += (float) Math.sqrt(dx * dx + dz * dz);
        room = layout.roomAt(x, z);
    }

    /** Forward direction in ship-local coordinates (for the camera). */
    public float forwardX() {
        return (float) Math.sin(Math.toRadians(yawDeg));
    }

    public float forwardY() {
        return (float) Math.sin(Math.toRadians(pitchDeg));
    }

    public float forwardZ() {
        return -(float) Math.cos(Math.toRadians(yawDeg)) * (float) Math.cos(Math.toRadians(pitchDeg));
    }

    /** Nearest interactable station within {@code radius} metres (pilot seat, gunner seat, console). */
    public ShipInteriorLayout.Station nearestStation(float radius) {
        return layout == null ? null : layout.nearestStation(x, z, radius);
    }
}
