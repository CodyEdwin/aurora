package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** v1.0 fleet roster: owned hulls, host-validated ship switching, persistence and legacy saves. */
class FleetTest {
    private static SandboxWorld fleetWorld(String... names) {
        SandboxWorld w = new SandboxWorld("Fleet Test", 1867L, true);
        w.hostId = 0;
        w.join(0, names.length > 0 ? names[0] : "Alex");
        for (int i = 1; i < names.length; i++) {
            w.join(i, names[i]);
        }
        for (int i = 0; i < names.length; i++) {
            assertTrue(w.applyCommand(i, "shipstarter"), "starter ship for " + i);
        }
        return w;
    }

    private static String pose(float x, float y, float z, float thr) {
        return String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,%.2f", x, y, z, thr);
    }

    /** Launches, disables raider 3 and commandeers it. Returns the original ship's id. */
    private static int commandeerRaider(SandboxWorld w) {
        int oldId = w.playerShip(0).id;
        assertTrue(w.applyCommand(0, pose(0f, 10f, 120f, 0.3f)), "launch");
        float[] rp = w.npcPose(3);
        assertTrue(w.applyCommand(0, pose(rp[0] + 20f, rp[1], rp[2], 0.3f)));
        assertTrue(w.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + 3, 500f));
        assertTrue(w.applyCommand(0, "commandeer:3"), "commandeer the captured raider");
        assertNotEquals(oldId, w.playerShip(0).id);
        return oldId;
    }

    @Test
    void ownedShipsSwitchInOrbitAndSurviveSnapshotRoundTrip() {
        SandboxWorld w = fleetWorld("Alex");
        assertEquals(1, w.ownedShips(0).size());
        int oldId = commandeerRaider(w);
        List<SandboxWorld.Ship> fleet = w.ownedShips(0);
        assertEquals(2, fleet.size());
        assertTrue(fleet.get(0).id < fleet.get(1).id, "fleet ordered by id");
        int capturedId = w.playerShip(0).id;
        assertEquals(oldId, fleet.get(0).id);
        assertEquals(capturedId, fleet.get(1).id);
        assertEquals(capturedId, w.players().get(0).activeShipId);
        assertTrue(w.ownedShips(1).isEmpty(), "other players own nothing");

        // Switching to the currently active hull is rejected with a clear reason.
        assertEquals("Already the active vessel", w.switchShipBlockReason(0, capturedId));
        assertFalse(w.switchShip(0, capturedId));

        // Swap back to the original Aurora while flying: it relaunches beside the captured skiff.
        SandboxWorld.Ship captured = w.ships().get(capturedId);
        float cx = captured.x, cy = captured.y, cz = captured.z;
        assertNull(w.switchShipBlockReason(0, oldId), "in-orbit swap is valid");
        assertTrue(w.applyCommand(0, "ship:" + oldId));
        SandboxWorld.Player p = w.players().get(0);
        SandboxWorld.Ship old = w.playerShip(0);
        assertEquals(oldId, old.id);
        assertEquals(oldId, p.activeShipId);
        assertEquals(oldId, p.aboardShipId);
        assertEquals(SandboxWorld.Seat.PILOT, p.seat);
        assertFalse(p.interior);
        assertTrue(old.inOrbit);
        assertEquals(cx + 26f, old.x, 0.01f);
        assertEquals(cy + 4f, old.y, 0.01f);
        assertEquals(cz + 26f, old.z, 0.01f);
        assertEquals(0f, captured.throttle, 1e-4f, "old hull throttles down once parked");
        assertTrue(captured.inOrbit, "the hull you leave stays in orbit, still owned");
        assertTrue(old.blueprint.isValid());
        assertTrue(w.applyCommand(0, "ship:" + capturedId), "and back again");

        // Snapshot round-trip preserves the fleet and the active selection exactly.
        String saved = w.save();
        SandboxWorld loaded = SandboxWorld.load(saved);
        assertEquals(2, loaded.ownedShips(0).size());
        assertEquals(capturedId, loaded.players().get(0).activeShipId);
        assertEquals(capturedId, loaded.playerShip(0).id);
        assertEquals(oldId, loaded.ownedShips(0).get(0).id);
        assertEquals(saved, loaded.save());
        // A v0.9 save (no new rows at all) with two hulls still normalizes the active ship.
        SandboxWorld legacy = SandboxWorld.load(saved);
        assertEquals(2, legacy.ownedShips(0).size());
        assertTrue(legacy.switchShip(0, oldId));
    }

    @Test
    void switchRejectsInvalidUnownedAndIllegalStates() {
        SandboxWorld w = fleetWorld("Alex", "Blake");
        int oldId = commandeerRaider(w);
        int capturedId = w.playerShip(0).id;
        SandboxWorld.Player p = w.players().get(0);

        // Unknown ids and malformed commands.
        assertFalse(w.applyCommand(0, "ship:9999"));
        assertFalse(w.applyCommand(0, "ship:abc"));
        assertFalse(w.applyCommand(0, "ship:"));
        assertEquals("That hull is not yours", w.switchShipBlockReason(0, 9999));
        // Another player's hull is never yours.
        int blakeShip = w.playerShip(1).id;
        assertEquals("That hull is not yours", w.switchShipBlockReason(0, blakeShip));
        assertFalse(w.switchShip(0, blakeShip));
        assertFalse(w.switchShip(1, oldId));
        assertFalse(w.switchShip(99, oldId));

        // Interior: step back to the pilot seat first.
        assertTrue(w.applyCommand(0, "interior:0,-4,0,0"));
        assertTrue(p.interior);
        assertEquals("Return to the pilot seat or step outside first", w.switchShipBlockReason(0, oldId));
        assertFalse(w.switchShip(0, oldId));
        assertTrue(w.applyCommand(0, "pilot"));
        assertFalse(p.interior);

        // Aboard another vessel (an NPC trader here): step off that ship first.
        float[] tp = w.npcPose(1);
        assertTrue(w.applyCommand(0, pose(tp[0] + 20f, tp[1], tp[2], 0.2f)));
        assertTrue(w.applyCommand(0, "board:npc,1"), "board the trader");
        assertTrue(p.aboardShipId < 0);
        assertEquals("Step off the other vessel first", w.switchShipBlockReason(0, oldId));
        assertFalse(w.applyCommand(0, "ship:" + oldId));
        assertTrue(w.applyCommand(0, "leaveaboard"));

        // Back at our own helm the switch works again.
        assertEquals(capturedId, p.activeShipId);
        assertTrue(w.applyCommand(0, "ship:" + oldId));
        assertEquals(oldId, p.activeShipId);
    }

    @Test
    void onFootSwitchChangesActiveHullForShipyardAndLaunch() {
        SandboxWorld w = fleetWorld("Alex");
        int oldId = commandeerRaider(w);
        int capturedId = w.playerShip(0).id;
        assertTrue(w.applyCommand(0, "orbitdock"), "land at the outpost");
        SandboxWorld.Player p = w.players().get(0);
        assertEquals(SandboxWorld.Seat.NONE, p.seat);
        assertEquals(0, p.aboardShipId);
        assertFalse(w.playerShip(0).inOrbit);
        assertTrue(w.switchShip(0, oldId));
        assertEquals(oldId, p.activeShipId);
        assertEquals(0, p.aboardShipId);
        assertEquals(SandboxWorld.Seat.NONE, p.seat);
        assertFalse(p.interior);
        assertEquals(oldId, w.playerShip(0).id);
        // Launching now puts the newly selected hull in orbit.
        assertTrue(w.applyCommand(0, pose(0f, 10f, 120f, 0.3f)));
        assertTrue(w.ships().get(oldId).inOrbit);
        assertFalse(w.ships().get(capturedId).inOrbit, "the parked skiff stays at the pad");
        assertNotNull(w.ships().get(capturedId));

        // Legacy saves written before the fleet existed keep working: hulls are already persisted.
        String saved = w.save();
        SandboxWorld loaded = SandboxWorld.load(saved);
        assertEquals(2, loaded.ownedShips(0).size());
        assertEquals(oldId, loaded.playerShip(0).id);
        assertEquals(saved, loaded.save());
    }
}
