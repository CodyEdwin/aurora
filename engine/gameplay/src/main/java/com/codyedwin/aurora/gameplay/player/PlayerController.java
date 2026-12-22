package com.codyedwin.aurora.gameplay.player;

import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.core.math.Easing;
import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.physics.CollisionWorld;

/**
 * First-person character controller: yaw/pitch look, accelerated walk/sprint/crouch movement,
 * jumping, thruster dash, capsule-vs-world collision (terrain + OBB boxes with step-up) and view
 * modifiers (head bob, landing dip, FOV kick) that the presentation layer reads.
 *
 * <p>Pure simulation code (no GL / no Gdx.app) so it can run identically in tests, headless
 * harness scripts and the live game.
 */
public final class PlayerController {
    public static final float RADIUS = 0.42f;
    public static final float STAND_HEIGHT = 1.8f;
    public static final float CROUCH_HEIGHT = 1.15f;
    public static final float EYE_STAND = 1.68f;
    public static final float EYE_CROUCH = 1.02f;
    public static final float WALK_SPEED = 5.4f;
    public static final float SPRINT_SPEED = 8.2f;
    public static final float CROUCH_SPEED = 2.9f;
    public static final float GROUND_ACCEL = 58f;
    public static final float AIR_STEER = 0.42f;
    public static final float GRAVITY = 22f;
    public static final float JUMP_VELOCITY = 7.4f;
    public static final float DASH_SPEED = 16.5f;
    public static final float DASH_TIME = 0.16f;
    public static final float DASH_COOLDOWN = 1.15f;
    public static final float DASH_ENERGY_COST = 18f;
    public static final float STEP_HEIGHT = 0.55f;

    /** Feet position in world space. */
    public final Vector3 position = new Vector3();
    public final Vector3 velocity = new Vector3();
    /** Degrees: 0 looks toward -Z (north), positive turns right (toward +X). */
    public float yawDeg;
    /** Degrees: positive looks up, clamped to +-86. */
    public float pitchDeg;

    public boolean onGround;
    public float crouchBlend;
    public boolean crouching;
    public boolean sprinting;
    public float dashTimer;
    public float dashCooldown;
    private float dashDirX, dashDirZ;
    public float bobPhase;
    public float bobAmount;
    public float landDip;
    /** Accumulated FOV kick in degrees from sprinting/dashing (smoothly decays). */
    public float fovKick;
    /** Additive recoil offset (degrees) applied by the camera and decaying quickly. */
    public float recoilPitch, recoilYaw;
    /** True on the frame a jump was started (for SFX/events). */
    public boolean jumpedThisFrame;
    /** Downward speed at the moment of the most recent landing (0 when none this frame). */
    public float landedImpact;
    /** Distance walked since the last footstep event (simulation emits footstep audio/FX). */
    public float stepDistance;
    private boolean wasOnGround;
    private float stepPhase;

    public PlayerController() {
    }

    public void teleport(float x, float y, float z, float yaw, float pitch) {
        position.set(x, y, z);
        velocity.setZero();
        yawDeg = yaw;
        pitchDeg = pitch;
        onGround = true;
        crouchBlend = 0f;
        crouching = false;
        dashTimer = 0f;
        dashCooldown = 0f;
        landDip = 0f;
        landDipVel = 0f;
        bobPhase = 0f;
        fovKick = 0f;
        recoilPitch = 0f;
        recoilYaw = 0f;
    }

    private float landDipVel;

    /** Current capsule height (blends smoothly between standing and crouched). */
    public float height() {
        return Easing.lerp(STAND_HEIGHT, CROUCH_HEIGHT, crouchBlend);
    }

    /** Eye height above the feet including crouch blend, head bob and landing dip. */
    public float eyeHeight() {
        return Easing.lerp(EYE_STAND, EYE_CROUCH, crouchBlend) + (float) Math.sin(bobPhase * 2f) * bobAmount - landDip * 0.16f;
    }

    /** Horizontal camera-right bob offset (metres). */
    public float bobSide() {
        return (float) Math.cos(bobPhase) * bobAmount * 0.55f;
    }

    /** Writes the eye position into {@code out}. */
    public void eye(Vector3 out) {
        out.set(position.x, position.y + eyeHeight(), position.z);
    }

    /** Writes the normalised look direction (including recoil) into {@code out}. */
    public void lookDirection(Vector3 out) {
        float yaw = (float) Math.toRadians(yawDeg + recoilYaw);
        float pitch = (float) Math.toRadians(Easing.clamp(pitchDeg + recoilPitch, -88f, 88f));
        float cp = (float) Math.cos(pitch);
        out.set((float) Math.sin(yaw) * cp, (float) Math.sin(pitch), -(float) Math.cos(yaw) * cp);
    }

    /** Flat forward vector on the XZ plane (ignores pitch). */
    public void flatForward(Vector3 out) {
        float yaw = (float) Math.toRadians(yawDeg);
        out.set((float) Math.sin(yaw), 0f, -(float) Math.cos(yaw));
    }

    /** Starts a thruster dash in the current movement direction (or forward when idle). Returns false if cooling down. */
    public boolean startDash(InputState in) {
        if (dashCooldown > 0f || dashTimer > 0f) {
            return false;
        }
        float yaw = (float) Math.toRadians(yawDeg);
        float fx = (float) Math.sin(yaw), fz = -(float) Math.cos(yaw);
        float rx = (float) Math.cos(yaw), rz = (float) Math.sin(yaw);
        float dx = fx * in.moveY + rx * in.moveX;
        float dz = fz * in.moveY + rz * in.moveX;
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        if (len < 0.05f) {
            dx = fx;
            dz = fz;
            len = 1f;
        }
        dashDirX = dx / len;
        dashDirZ = dz / len;
        dashTimer = DASH_TIME;
        dashCooldown = DASH_COOLDOWN;
        return true;
    }

    /** Adds weapon recoil (applied to the camera as an additive offset that recovers over time). */
    public void addRecoil(float pitchDegrees, float yawDegrees) {
        recoilPitch += pitchDegrees;
        recoilYaw += yawDegrees;
    }

    /**
     * Advances the controller one step.
     *
     * @param allowSprint   false while aiming down sights or in menus
     * @param speedScale    movement modifier (e.g. 0.62 while ADS, 0 while dead/frozen)
     * @param allowInput    false when the player is dead/frozen (gravity and damping still apply)
     */
    public void update(float dt, InputState in, CollisionWorld world, boolean allowSprint, float speedScale, boolean allowInput) {
        dt = Math.min(Math.max(dt, 0f), 0.05f);
        jumpedThisFrame = false;
        landedImpact = 0f;
        wasOnGround = onGround;

        // ---- look ----
        if (allowInput) {
            yawDeg += (float) Math.toDegrees(in.lookDeltaX);
            pitchDeg = Easing.clamp(pitchDeg + (float) Math.toDegrees(in.lookDeltaY), -86f, 86f);
            if (yawDeg > 360f) yawDeg -= 360f;
            if (yawDeg < -360f) yawDeg += 360f;
        }
        // Recoil recovery (fast exponential return).
        float rec = Easing.dampFactor(9f, dt);
        recoilPitch += (0f - recoilPitch) * rec;
        recoilYaw += (0f - recoilYaw) * rec;

        // ---- crouch blend ----
        boolean wantCrouch = allowInput && in.isHeld(GameAction.CROUCH);
        crouchBlend = Easing.moveToward(crouchBlend, wantCrouch ? 1f : 0f, dt * 7.5f);
        crouching = crouchBlend > 0.5f;

        // ---- dash timers ----
        dashCooldown = Math.max(0f, dashCooldown - dt);
        if (dashTimer > 0f) {
            dashTimer = Math.max(0f, dashTimer - dt);
        }

        // ---- wish direction ----
        float yaw = (float) Math.toRadians(yawDeg);
        float fx = (float) Math.sin(yaw), fz = -(float) Math.cos(yaw);
        float rx = (float) Math.cos(yaw), rz = (float) Math.sin(yaw);
        float mx = allowInput ? in.moveX : 0f;
        float my = allowInput ? in.moveY : 0f;
        float wishX = fx * my + rx * mx;
        float wishZ = fz * my + rz * mx;
        float wishLen = (float) Math.sqrt(wishX * wishX + wishZ * wishZ);
        if (wishLen > 1f) {
            wishX /= wishLen;
            wishZ /= wishLen;
            wishLen = 1f;
        }
        sprinting = allowInput && allowSprint && in.isHeld(GameAction.SPRINT) && my > 0.35f && !crouching && onGround && dashTimer <= 0f;
        float targetSpeed = crouching ? CROUCH_SPEED : sprinting ? SPRINT_SPEED : WALK_SPEED;
        targetSpeed *= Math.max(0f, speedScale);

        // ---- horizontal velocity ----
        if (dashTimer > 0f) {
            velocity.x = dashDirX * DASH_SPEED;
            velocity.z = dashDirZ * DASH_SPEED;
        } else {
            float tvx = wishX * targetSpeed;
            float tvz = wishZ * targetSpeed;
            float accel = onGround ? GROUND_ACCEL : GROUND_ACCEL * AIR_STEER;
            velocity.x = moveToward(velocity.x, tvx, accel * dt);
            velocity.z = moveToward(velocity.z, tvz, accel * dt);
        }

        // ---- jump ----
        if (allowInput && in.wasPressed(GameAction.JUMP) && onGround && dashTimer <= 0f) {
            velocity.y = JUMP_VELOCITY;
            onGround = false;
            jumpedThisFrame = true;
        }
        velocity.y -= GRAVITY * dt;

        // ---- horizontal move + capsule-vs-box resolve (with step-up) ----
        position.x += velocity.x * dt;
        position.z += velocity.z * dt;
        boolean blocked = world.resolveHorizontal(position, RADIUS, height());
        if (blocked && dashTimer > 0f) {
            dashTimer = 0f; // cancel the dash when slamming into geometry
        }

        // ---- vertical move + ground snap ----
        position.y += velocity.y * dt;
        float ground = world.groundHeight(position.x, position.z, position.y, RADIUS, STEP_HEIGHT);
        float snap = (wasOnGround && velocity.y <= 0f) ? 0.45f : 0f;
        if (position.y <= ground + snap && velocity.y <= 0f) {
            if (!wasOnGround && velocity.y < -4f) {
                landedImpact = -velocity.y;
                landDip = Math.min(1f, (-velocity.y - 4f) / 12f);
            }
            position.y = ground;
            velocity.y = 0f;
            onGround = true;
        } else {
            onGround = false;
        }

        // ---- view modifiers ----
        float hs = (float) Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        float targetBob = (onGround && hs > 0.6f && dashTimer <= 0f) ? (sprinting ? 0.058f : crouching ? 0.022f : 0.036f) : 0f;
        bobAmount = Easing.damp(bobAmount, targetBob, 9f, dt);
        if (onGround && hs > 0.6f) {
            bobPhase += dt * (sprinting ? 12.6f : crouching ? 7.0f : 9.4f) * Math.min(1.35f, hs / WALK_SPEED);
            stepPhase += dt * Math.min(2.2f, hs / WALK_SPEED);
            stepDistance += hs * dt;
        } else {
            bobPhase += dt * 0.5f;
        }
        // Landing dip spring (critically damped-ish).
        landDipVel += (-landDip * 90f - landDipVel * 14f) * dt;
        landDip = Math.max(-0.2f, landDip + landDipVel * dt);
        float targetKick = dashTimer > 0f ? 8f : sprinting ? 3.5f : 0f;
        fovKick = Easing.damp(fovKick, targetKick, 8f, dt);
        if (recoilPitch > 0.0001f) {
            // Nudge the real pitch slightly toward the recoil target so sustained fire climbs a little.
            float nudge = Math.min(recoilPitch, 0.6f) * Math.min(1f, dt * 4f);
            pitchDeg = Easing.clamp(pitchDeg + nudge, -86f, 86f);
            recoilPitch -= nudge;
        }
    }

    public float stepPhase() {
        return stepPhase;
    }

    private static float moveToward(float current, float target, float maxDelta) {
        float d = target - current;
        if (Math.abs(d) <= maxDelta) {
            return target;
        }
        return current + Math.signum(d) * maxDelta;
    }
}
