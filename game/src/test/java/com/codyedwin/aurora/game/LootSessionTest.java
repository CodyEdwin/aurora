package com.codyedwin.aurora.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.net.RelayServer;
import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.ShipLoot;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

/**
 * v1.0 interior loot multiplayer: the host validates container searches (aboard, interior, reach,
 * single-use) and looted state + items replicate through real snapshots.
 */
class LootSessionTest {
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

    private static String interiorAt(float x, float z) {
        return String.format(Locale.ROOT, "interior:%.3f,%.3f,0,0", x, z);
    }

    @Test
    void localHostValidatesLootReachSingleUseAndLocalState() {
        SandboxSession host = new SandboxSession(null);
        try {
            host.startLocal("Alex", true);
            host.connectAsHost();
            int pid = host.localPlayerId();
            assertTrue(host.submitCommand("shipstarter"));
            assertTrue(host.submitCommand("craft:cargo_kit"));
            assertTrue(host.submitCommand("install:CARGO"));
            assertTrue(host.submitCommand(pose(0f, 10f, 120f)));
            SandboxWorld.Ship ship = host.world.playerShip(pid);
            assertNotNull(ship);
            SharedOrbitLink.LocalState outside = host.localState();
            assertTrue(outside.lootableShip, "own ship containers are lootable");
            assertTrue(outside.looted.isEmpty());
            // Not inside the ship, out of reach and unknown containers are all rejected by the host.
            assertFalse(host.submitCommand("loot:pilot_case"), "must be in the interior");
            assertTrue(host.submitCommand(interiorAt(2.2f, -1.5f)));
            assertFalse(host.submitCommand("loot:pilot_case"), "pilot's case is across the cockpit, out of reach");
            assertFalse(host.submitCommand("loot:no_such_box"));
            assertFalse(host.submitCommand("loot:"));
            assertTrue(ship.looted.isEmpty());
            // Walk to the pilot's case and search it.
            ShipLoot.ContainerKind k = ShipLoot.ContainerKind.PILOT_CASE;
            assertTrue(host.submitCommand(interiorAt(k.x, k.z)));
            List<ShipLoot.LootItem> expected = ShipLoot.items(ship.blueprint, ship.id, k);
            assertTrue(host.submitCommand("loot:pilot_case"));
            SandboxWorld.Player p = host.world.players().get(pid);
            for (ShipLoot.LootItem li : expected) {
                assertTrue(p.countItem(li.item) >= li.count, "looted " + li.item);
            }
            assertTrue(ship.looted.contains("pilot_case"));
            assertTrue(host.localState().looted.contains("pilot_case"), "local state exposes opened containers");
            assertEquals(1, host.localState().looted.size());
            // Second search is rejected and grants nothing; reach is still enforced for other boxes.
            int before = p.countItem(Item.PULSE_CELL);
            assertFalse(host.submitCommand("loot:pilot_case"), "single use");
            assertEquals(before, p.countItem(Item.PULSE_CELL));
            assertFalse(host.submitCommand("loot:toolbox"), "toolbox is in engineering, not the cockpit");
            // Cargo crate (requires the cargo bay we installed) works from its spot.
            ShipLoot.ContainerKind crate = ShipLoot.ContainerKind.CARGO_CRATE;
            assertTrue(host.submitCommand(interiorAt(crate.x, crate.z)));
            assertTrue(host.submitCommand("loot:cargo_crate"));
            assertEquals(2, host.localState().looted.size());
            // NPC ships are not player hulls: boarding one hides container prompts and rejects looting.
            // (Covered in cargo? here we simply confirm the host world snapshot persists the two ids.)
            String saved = host.world.save();
            assertTrue(saved.contains("L|" + ship.id + "|pilot_case,cargo_crate"));
        } finally {
            host.close();
        }
    }

    @Test
    void relayReplicatesLootSearchesAndRejectsTamperedRequests() throws Exception {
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
                assertTrue(guest.submitCommand("shipstarter"));
                assertTrue(guest.submitCommand("craft:cargo_kit"));
                assertTrue(guest.submitCommand("install:CARGO"));
                assertTrue(guest.submitCommand(pose(0f, 10f, 120f)));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Ship gs = host.world.playerShip(gid);
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    return gs != null && gs.inOrbit && gp != null && gp.seat == SandboxWorld.Seat.PILOT
                            && gs.blueprint.count(com.codyedwin.aurora.sandbox.ShipModule.CARGO) == 1;
                }, "guest ship with cargo bay launched");
                SandboxWorld.Ship hostShip = host.world.playerShip(gid);
                assertNotNull(hostShip);
                // Enter the interior and stand at the pilot's case (pose replicates before looting).
                ShipLoot.ContainerKind k = ShipLoot.ContainerKind.PILOT_CASE;
                assertTrue(guest.submitCommand(interiorAt(k.x, k.z)));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    return gp != null && gp.interior && Math.abs(gp.interiorX - k.x) < 0.05f
                            && guest.localState().lootableShip && guest.localState().looted.isEmpty();
                }, "interior pose replicated");
                // Tampered: out-of-reach toolbox and unknown ids are rejected and replicate nothing.
                guest.submitCommand("loot:toolbox");
                guest.submitCommand("loot:made_up");
                for (int i = 0; i < 4; i++) {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                }
                assertTrue(hostShip.looted.isEmpty(), "tampered requests rejected");
                // Valid search: host grants deterministic items; both clients see the opened container.
                List<ShipLoot.LootItem> expected = ShipLoot.items(hostShip.blueprint, hostShip.id, k);
                assertTrue(guest.submitCommand("loot:pilot_case"));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    return hostShip.looted.contains("pilot_case")
                            && guest.localState().looted.contains("pilot_case")
                            && guest.world.ships().get(hostShip.id) != null
                            && guest.world.ships().get(hostShip.id).looted.contains("pilot_case");
                }, "loot replicated host -> guest");
                for (ShipLoot.LootItem li : expected) {
                    assertTrue(host.world.players().get(gid).countItem(li.item) >= li.count, "guest received " + li.item);
                    assertTrue(guest.world.players().get(gid).countItem(li.item) >= li.count,
                            "looted item replicated to guest snapshot: " + li.item);
                }
                // Repeat search rejected: no extra items on either side.
                int pulse = host.world.players().get(gid).countItem(Item.PULSE_CELL);
                guest.submitCommand("loot:pilot_case");
                for (int i = 0; i < 3; i++) {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                }
                assertEquals(pulse, host.world.players().get(gid).countItem(Item.PULSE_CELL), "single-use enforced");
                // Walk on to the toolbox and cargo crate and open both.
                ShipLoot.ContainerKind toolbox = ShipLoot.ContainerKind.TOOLBOX;
                assertTrue(guest.submitCommand(interiorAt(toolbox.x, toolbox.z)));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    return gp != null && Math.abs(gp.interiorX - toolbox.x) < 0.05f && Math.abs(gp.interiorZ - toolbox.z) < 0.05f;
                }, "guest walked to the toolbox");
                assertTrue(guest.submitCommand("loot:toolbox"));
                ShipLoot.ContainerKind crate = ShipLoot.ContainerKind.CARGO_CRATE;
                assertTrue(guest.submitCommand(interiorAt(crate.x, crate.z)));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    return gp != null && Math.abs(gp.interiorX - crate.x) < 0.05f;
                }, "guest walked to the cargo crate");
                assertTrue(guest.submitCommand("loot:cargo_crate"));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    return hostShip.looted.size() == 3 && guest.localState().looted.size() == 3
                            && guest.world.ships().get(hostShip.id).looted.size() == 3;
                }, "all three containers replicated as looted");
                assertTrue(hostShip.looted.containsAll(List.of("pilot_case", "toolbox", "cargo_crate")));
                // Leaving the interior keeps the opened state in the replicated snapshot.
                assertTrue(guest.submitCommand("pilot"));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    return gp != null && !gp.interior && guest.world.ships().get(hostShip.id).looted.size() == 3;
                }, "loot state survives leaving the interior");
                assertFalse(host.world.players().get(gid).interior);
            } finally {
                host.close();
                guest.close();
            }
        }
    }
}
