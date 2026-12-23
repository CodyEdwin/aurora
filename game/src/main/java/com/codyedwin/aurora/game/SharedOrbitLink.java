package com.codyedwin.aurora.game;

import com.codyedwin.aurora.gameplay.orbit.OrbitTarget;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import java.util.List;

/**
 * Bridge between an {@link OrbitSession} and a shared sandbox world. The sandbox implementation
 * (see {@link SandboxSession}) provides host-synchronised raider targets, remote player ships and
 * routes firing hits / orbit pose updates through the authoritative command channel.
 */
public interface SharedOrbitLink {
    /** One remote player ship currently flying in orbit (assembled from its blueprint by OrbitScene). */
    final class RemoteShip {
        public int ownerId;
        public String name = "";
        public float x, y, z, yawDeg, pitchDeg, rollDeg, throttle;
        public ShipBlueprint blueprint;
    }

    /**
     * Recomputes the shared raider positions/HP into {@code out} (cleared first). Called once per
     * frame before the simulation updates so aiming and HUD brackets use current targets.
     */
    void refreshTargets(List<OrbitTarget> out);

    /** Remote ships currently in orbit (never includes the local player's ship). */
    List<RemoteShip> remoteShips();

    /** Reports a local aim-cone hit on a shared raider; the host applies the damage. */
    void onSharedHit(int targetId, float damage);

    /** Uploads the local ship's orbital pose (host applies immediately; clients send a command). */
    void publishOrbitPose(float x, float y, float z, float yaw, float pitch, float roll, float throttle);

    /** Marks the local ship as launched into orbit (true) or docked back at the outpost (false). */
    void setInOrbit(boolean inOrbit);

    /** Host-authoritative shared kill counter for the HUD. */
    int sharedKills();

    /** Makes sure the local player has a flight-ready ship in the shared world (starter if none). */
    void ensureOrbitShip();
}
