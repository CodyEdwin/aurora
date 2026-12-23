package com.codyedwin.aurora.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.net.RelayServer;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

/**
 * v1.0 Fleet multiplayer: owned hulls and the host-validated ship switch work through local hosts
 * and real relay snapshots, and tampered client switches are rejected.
 */
class FleetSessionTest {
    private static void await(BooleanSupplier condition, String what) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 6000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(15);
        }
        throw new AssertionError("Timed out waiting for: " + what);
    }

    private static String pose(float x, float y, float z) {
        return String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.3", x, y, z);
    }

    /** Launches player 0's starter ship, disables raider 3 and commandeers it. Returns the original ship id. */
    private static int commandeerForHost(SandboxSession host, int pid) {
        int oldId = host.world.playerShip(pid).id;
        assertTrue(host.submitCommand(pose(0f, 10f, 120f)));
        float[] rp = host.world.npcPose(3);
        assertTrue(host.submitCommand(pose(rp[0] + 20f, rp[1], rp[2])));
        assertTrue(host.world.applyOrbitHit(pid, SandboxWorld.NPC_TARGET_BASE + 3, 500f));
        assertTrue(host.submitCommand("commandeer:3"));
        assertNotEquals(oldId, host.world.playerShip(pid).id);
        return oldId;
    }

    @Test
    void localHostValidatesFleetSwitchAndRefreshesLocalState() {
        SandboxSession host = new SandboxSession(null);
        try {
            host.startLocal("Alex", true);
            host.connectAsHost();
            int pid = host.localPlayerId();
            assertTrue(host.submitCommand("shipstarter"));
            int oldId = commandeerForHost(host, pid);
            int capturedId = host.world.playerShip(pid).id;

            // Local state exposes the fleet and the active hull the orbit helm follows.
            SharedOrbitLink.LocalState ls = host.localState();
            assertEquals(capturedId, ls.activeShipId);
            assertEquals(2, host.world.ownedShips(pid).size());
            assertEquals(capturedId, host.localActiveShipId());
            // Guide data rides the same snapshot for the orbit HUD objective card.
            assertEquals(com.codyedwin.aurora.sandbox.FieldGuide.nextLine(host.world, pid), ls.guideTitle);
            assertFalse(ls.guideProgress.isBlank());

            // Invalid / tampered switches are rejected without touching the active hull.
            assertFalse(host.submitCommand("ship:9999"));
            assertFalse(host.submitCommand("ship:abc"));
            assertFalse(host.submitCommand("ship:" + capturedId), "already active");
            assertEquals(capturedId, host.world.players().get(pid).activeShipId);

            // Host-validated switch changes the active ship and every derived view.
            assertTrue(host.submitCommand("ship:" + oldId));
            assertEquals(oldId, host.world.players().get(pid).activeShipId);
            assertEquals(oldId, host.localState().activeShipId);
            assertEquals(oldId, host.localActiveShipId());
            assertEquals(oldId, host.localShipBlueprint() != null ? host.world.playerShip(pid).id : -1);
            float[] blueprintPose = new float[7];
            assertTrue(host.localShipPose(blueprintPose));
            assertTrue(host.world.playerShip(pid).inOrbit);
            // Old hull stays owned and can be switched back to through the command channel.
            assertTrue(host.submitCommand("ship:" + capturedId));
            assertEquals(capturedId, host.world.players().get(pid).activeShipId);
            assertEquals(2, host.world.ownedShips(pid).size());
            assertNotNull(host.world.ships().get(oldId));
        } finally {
            host.close();
        }
    }

    @Test
    void relayReplicatesFleetSwitchHostAuthoritatively() throws Exception {
        try (RelayServer relay = new RelayServer().start(0)) {
            String addr = "127.0.0.1:" + relay.port();
            SandboxSession host = new SandboxSession(null);
            SandboxSession guest = new SandboxSession(null);
            try {
                host.startHosting("Astrid", true, addr);
                await(() -> {
                    host.drainEvents();
                    return host.relayOnline;
                }, "host relay online");
                guest.startJoin("", true, addr, host.lobbyCode, "Bo");
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                    return guest.isConnected() && host.world.players().size() == 2 && guest.world.players().size() == 2;
                }, "guest joined");
                int gid = guest.localPlayerId();
                // Host owns a hull too (it must never be switchable by the guest).
                assertTrue(host.submitCommand("shipstarter"));
                assertNotNull(host.world.playerShip(0));

                // Guest builds a ship, launches and commandeers a raider through the host.
                assertTrue(guest.submitCommand("shipstarter"));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    return gp != null && host.world.playerShip(gid) != null && guest.world.playerShip(gid) != null;
                }, "guest ship replicated");
                int oldId = host.world.playerShip(gid).id;
                assertTrue(guest.submitCommand(pose(0f, 10f, 120f)));
                float[] rp = host.world.npcPose(3);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    return host.world.players().get(gid).seat == SandboxWorld.Seat.PILOT
                            && Math.abs(host.world.playerShip(gid).x) < 1f;
                }, "guest launched into orbit");
                assertTrue(guest.submitCommand(pose(rp[0] + 20f, rp[1], rp[2])));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Ship gs = host.world.playerShip(gid);
                    return gs != null && Math.abs(gs.x - (rp[0] + 20f)) < 1f;
                }, "guest moved near the raider");
                assertTrue(host.world.applyOrbitHit(gid, SandboxWorld.NPC_TARGET_BASE + 3, 500f));
                assertTrue(guest.submitCommand("commandeer:3"));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    return host.world.playerShip(gid).id != oldId
                            && guest.localState().activeShipId == host.world.playerShip(gid).id;
                }, "commandeer replicated");
                int capturedId = host.world.playerShip(gid).id;

                // Tampered switches: unknown id, another player's hull, and the already-active hull.
                int hostShipId = host.world.playerShip(0).id;
                guest.submitCommand("ship:9999");
                guest.submitCommand("ship:" + hostShipId);
                guest.submitCommand("ship:" + capturedId);
                guest.submitCommand("ship:abc");
                for (int i = 0; i < 5; i++) {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                }
                assertEquals(capturedId, host.world.players().get(gid).activeShipId, "tampered switches rejected");
                assertEquals(0, host.world.playerShip(0).ownerId);

                // Valid client switch back to the original hull: host applies, guest snapshot follows.
                assertTrue(guest.submitCommand("ship:" + oldId));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Ship active = host.world.playerShip(gid);
                    SandboxWorld.Ship guestActive = guest.world.playerShip(gid);
                    return active != null && active.id == oldId
                            && guest.localState().activeShipId == oldId
                            && guestActive != null && guestActive.id == oldId
                            && guest.world.players().get(gid).activeShipId == oldId;
                }, "fleet switch replicated host -> guest");
                assertEquals(2, host.world.ownedShips(gid).size());
                assertEquals(2, guest.world.ownedShips(gid).size());
                // The parked raider skiff is still owned and visible to the guest.
                assertNotNull(host.world.ships().get(capturedId));
                assertEquals(SandboxWorld.Seat.PILOT, host.world.players().get(gid).seat);

                // Switching back again also replicates.
                assertTrue(guest.submitCommand("ship:" + capturedId));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    return host.world.playerShip(gid).id == capturedId
                            && guest.localState().activeShipId == capturedId;
                }, "second fleet switch replicated");
            } finally {
                host.close();
                guest.close();
            }
        }
    }
}
