package com.codyedwin.aurora.game;

import com.codyedwin.aurora.gameplay.orbit.OrbitTarget;
import com.codyedwin.aurora.sandbox.Planet;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipPower;
import com.codyedwin.aurora.sandbox.TradeOffer;
import com.codyedwin.aurora.sandbox.Traffic;
import com.codyedwin.aurora.sandbox.Universe;
import java.util.ArrayList;
import java.util.List;

/**
 * Bridge between an {@link OrbitSession} and a shared sandbox world. The sandbox implementation
 * (see {@link SandboxSession}) provides host-synchronised raider/NPC targets, remote player ships,
 * crew/interior state, docking and power commands routed through the authoritative command channel.
 */
public interface SharedOrbitLink {
    /** One remote player ship currently flying in orbit (assembled from its blueprint by OrbitScene). */
    final class RemoteShip {
        public int ownerId;
        public int shipId;
        public String name = "";
        public float x, y, z, yawDeg, pitchDeg, rollDeg, throttle;
        public ShipBlueprint blueprint;
        public int crewCount = 1;
        public String pilotName = "";
    }

    /** One deterministic NPC trader/raider vessel in shared orbit. */
    final class NpcView {
        public int id;
        public String name = "";
        public boolean trader;
        public float x, y, z, yawDeg;
        public float hp, maxHp;
        public boolean captured;
        public int commandeeredBy = -1;
    }

    /** One player aboard a ship (for the crew manifest and interior avatars). */
    final class CrewMember {
        public int playerId;
        public String name = "";
        public SandboxWorld.Seat seat = SandboxWorld.Seat.NONE;
        public boolean interior;
        public float x, z, yawDeg, pitchDeg;
    }

    /** One shared asteroid-belt node (host-authoritative remaining/depleted state). */
    final class AsteroidView {
        public int id;
        public float x, y, z, radius;
        public String resource = "";
        public boolean alive;
    }

    /** Host-authoritative snapshot of the local player's ship/crew/interior/location state. */
    final class LocalState {
        public int playerId;
        public int activeShipId;
        public int aboardShipId;
        public SandboxWorld.Seat seat = SandboxWorld.Seat.NONE;
        public boolean interior;
        public float interiorX, interiorZ, interiorYawDeg, interiorPitchDeg;
        /** v0.8 Procedural Frontier location, universe catalog and ship resources. */
        public Universe universe;
        public Planet planet;
        public int systemId, planetId;
        public float gravCharge, jumpCooldown, miningCooldown;
        public int cargoUsed, cargoCapacity;
        public boolean hasMiner, hasGrav;
        public float shipX, shipY, shipZ, shipYawDeg, shipPitchDeg, shipRollDeg, shipThrottle;
        /** True while the local player is aboard their own ship (flying or walking). */
        public boolean aboardOwn = true;
        public String aboardName = "";
        public String pilotName = "";
        public ShipBlueprint aboardBlueprint;
        /** Pose of a boarded ship/NPC (valid when aboardOwn is false). */
        public float aboardX, aboardY, aboardZ, aboardYawDeg, aboardPitchDeg, aboardRollDeg;
        public int nearbyGuestPlayerId = -1;
        public String nearbyGuestName = "";
        public boolean[] tradeAffordable = new boolean[TradeOffer.values().length];
        public final List<CrewMember> crew = new ArrayList<>();
        /** v0.9 host-authoritative career snapshot (credits, background, contracts, skills, crew). */
        public com.codyedwin.aurora.sandbox.CareerState career = new com.codyedwin.aurora.sandbox.CareerState();
        public float contrabandRisk;
        public int tradeCargoUsed, tradeCargoCapacity;
        public String activeContractLine = "";
        /** v1.0 Field Guide next objective (derived host-side from the shared world). */
        public String guideTitle = "";
        public String guideKey = "";
        public String guideProgress = "";
        /** v1.0 interior loot: container ids already emptied on the ship the player is inside. */
        public boolean lootableShip;
        public final java.util.Set<String> looted = new java.util.LinkedHashSet<>();
        /** v1.1 Living Frontier: world seed, shared orbit clock and traffic comms state. */
        public long worldSeed;
        public float orbitTime;
        public String trafficMessage = "";
        public float trafficAmbush;
        public final float[] trafficCooldown = new float[Traffic.CONTACT_COUNT + 1];
        public final int[] trafficPrice = new int[Traffic.CONTACT_COUNT + 1];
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

    // ---------------------------------------------------------------- v0.7 Living Ship hooks

    /** Recomputes NPC trader/raider poses and state into {@code out}. */
    default void refreshNpcs(List<NpcView> out) {
        out.clear();
    }

    /** v1.0: asks the host to search a ship-interior loot container (host validates reach/state). */
    default void requestLoot(String containerId) {
    }

    /** Host-authoritative state of the local player (aboard, crew, interior, nearby guest). */
    default LocalState localState() {
        return null;
    }

    /** Crew members currently aboard the given ship/NPC id (same encoding as aboardShipId). */
    default List<CrewMember> crewAboard(int aboardId) {
        return new ArrayList<>();
    }

    /** Replicates the local player's interior pose (host clamps to the walkable deck). */
    default void publishInterior(float x, float z, float yaw, float pitch) {
    }

    /** Requests a reactor power allocation for the local player's active ship. */
    default void publishPower(ShipPower power) {
    }

    /** Host-authoritative power allocation of the local player's active ship (null if none). */
    default ShipPower sharedShipPower() {
        return null;
    }

    /** Boards another player's ship ("ship,<ownerId>") or an NPC ("npc,<id>"). */
    default void requestBoard(String targetKey) {
    }

    /** Owner invites a nearby pilot aboard ("come aboard"). */
    default void requestComeAboard(int playerId) {
    }

    /** Leaves another player's ship / NPC and returns to your own helm. */
    default void requestLeaveAboard() {
    }

    /** Returns to the pilot seat of your own ship from its interior. */
    default void requestPilotSeat() {
    }

    /** Owner toggles a passenger between PASSENGER and GUNNER. */
    default void requestGunner(int playerId) {
    }

    /** Passenger takes/leaves the gunner seat aboard another player's ship. */
    default void requestSitGunner() {
    }

    /** Trades a deterministic offer with an NPC trader in range. */
    default void requestTrade(int npcId, TradeOffer offer) {
    }

    /** Commandeers a captured raider as the local player's new active ship. */
    default void requestCommandeer(int npcId) {
    }

    /** Gunner volley: camera forward direction and chosen shared/NPC target id. */
    default void requestGunnerFire(float dx, float dy, float dz, int targetId) {
    }

    default int localPlayerId() {
        return -1;
    }

    // ---------------------------------------------------------------- v0.8 Procedural Frontier hooks

    /** Shared asteroid belt of the local ship's current star system (host-authoritative). */
    default List<AsteroidView> asteroids() {
        return new ArrayList<>();
    }

    /** Requests a host-validated grav jump to a destination body. */
    default void requestJump(int systemId, int planetId) {
    }

    /** Requests a host-validated mining laser shot at a belt asteroid. */
    default void requestMine(int asteroidId) {
    }

    // ---------------------------------------------------------------- v1.1 Living Frontier hooks

    /** Requests a host-validated comms hail action on an ambient traffic contact. */
    default void requestHail(int contactId, Traffic.Action action) {
    }
}
