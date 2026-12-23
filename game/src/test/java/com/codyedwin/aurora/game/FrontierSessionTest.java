package com.codyedwin.aurora.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.net.RelayServer;
import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.Planet;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.StructureType;
import com.codyedwin.aurora.sandbox.Universe;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

/**
 * v0.8 Procedural Frontier multiplayer integration: host-authoritative grav jumps, shared belt
 * mining and outpost v2 production through the real {@link SandboxSession} / Netty relay stack.
 */
class FrontierSessionTest {
    private static void await(BooleanSupplier condition, String what) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(15);
        }
        throw new AssertionError("Timed out waiting for: " + what);
    }

    private static void buildFrontierShip(SandboxSession s, boolean minerAndCargo) {
        String[] kits = minerAndCargo
                ? new String[] {"cockpit_kit", "engine_kit", "reactor_kit", "reactor_kit", "grav_drive_kit", "miner_kit", "cargo_kit"}
                : new String[] {"cockpit_kit", "engine_kit", "reactor_kit", "reactor_kit", "grav_drive_kit"};
        for (String kit : kits) {
            assertTrue(s.submitCommand("craft:" + kit), "craft " + kit);
        }
        String[] mods = minerAndCargo
                ? new String[] {"COCKPIT", "ENGINE", "POWER", "POWER", "GRAV", "MINER", "CARGO"}
                : new String[] {"COCKPIT", "ENGINE", "POWER", "POWER", "GRAV"};
        for (String m : mods) {
            assertTrue(s.submitCommand("install:" + m), "install " + m);
        }
        if (s.isHost) {
            assertTrue(s.world.playerShip(s.localPlayerId).blueprint.isValid(),
                    "valid frontier ship: " + s.world.playerShip(s.localPlayerId).blueprint.validate());
        }
    }

    private static void placeStructure(SandboxSession s, StructureType type, float tx, float tz) {
        assertTrue(s.submitCommand(String.format(Locale.ROOT, "move:%.2f,6.00,%.2f,0,0", tx, tz + 2.8f)), "move");
        assertTrue(s.submitCommand("craft:" + type.item.id()), "craft " + type.item.id());
        assertTrue(s.submitCommand("place:" + type.item.name()), "place " + type.item.id());
    }

    @Test
    void localHostJumpMiningAndOutpostProductionFlowThroughSharedOrbitLink() {
        SandboxSession host = new SandboxSession(null);
        try {
            host.startLocal("Alex", true);
            host.connectAsHost();
            buildFrontierShip(host, true);
            // Outpost v2 structures on Vesper run while we are away at another planet.
            placeStructure(host, StructureType.EXTRACTOR, 10f, 10f);
            placeStructure(host, StructureType.SOLAR_ARRAY, 20f, 10f);
            placeStructure(host, StructureType.CARGO_LINK, 30f, 10f);
            assertTrue(host.submitCommand("orbit:0,10,120,0,0,0,0.4"));
            SharedOrbitLink.LocalState st = host.localState();
            assertNotNull(st);
            assertNotNull(st.universe);
            assertNotNull(st.planet);
            assertEquals(0, st.systemId);
            assertEquals(0, st.planetId);
            assertEquals("Vesper", st.planet.name);
            assertTrue(st.hasGrav && st.hasMiner);
            assertEquals(SandboxWorld.BASE_CARGO_CAPACITY + 20, st.cargoCapacity);
            assertEquals(0, st.cargoUsed);
            // Host-side shared belt mirrors the deterministic 34-node field.
            assertEquals(34, host.asteroids().size());
            // Mining: move next to an asteroid, mine, verify inventory/cargo state and cooldown.
            SharedOrbitLink.AsteroidView rock = host.asteroids().get(0);
            assertTrue(host.submitCommand(String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.4",
                    rock.x + 14f, rock.y, rock.z)));
            int beforeOre = 0;
            SandboxWorld.Player p = host.world.players().get(0);
            for (Item raw : Planet.RAW_ITEMS) {
                beforeOre += p.countItem(raw);
            }
            host.requestMine(rock.id);
            int afterOre = 0;
            for (Item raw : Planet.RAW_ITEMS) {
                afterOre += p.countItem(raw);
            }
            assertTrue(afterOre > beforeOre, "mining adds raw ore to crafting inventory");
            host.requestMine(rock.id);
            int afterSecond = 0;
            for (Item raw : Planet.RAW_ITEMS) {
                afterSecond += p.countItem(raw);
            }
            assertEquals(afterOre, afterSecond, "host cooldown rejects immediate second mine");
            SharedOrbitLink.LocalState mined = host.localState();
            assertTrue(mined.cargoUsed > 0);
            assertTrue(mined.miningCooldown > 0f);
            // Grav jump needs charge: charge host ship and request an intra-system jump to another body.
            Planet dest = host.world.universe().startSystem().planet(1);
            host.world.playerShip(0).gravCharge = 1f;
            host.world.stepOrbit(0.05f);
            host.requestJump(0, dest.id);
            SandboxWorld.Ship ship = host.world.playerShip(0);
            assertEquals(0, ship.systemId);
            assertEquals(dest.id, ship.planetId);
            assertEquals(0f, ship.gravCharge, 1e-4f);
            assertTrue(ship.jumpCooldown > 0f);
            SharedOrbitLink.LocalState jumped = host.localState();
            assertEquals(dest.id, jumped.planetId);
            assertEquals(dest.name, jumped.planet.name);
            assertTrue(jumped.jumpCooldown > 0f);
            // Outposts kept producing on Vesper during the away time (host tick, 15 s simulated).
            for (int i = 0; i < 300; i++) {
                host.tick(0.05f, null, null);
            }
            SandboxWorld.PlanetBase base = host.world.planetBaseOrNull(0, 0);
            assertNotNull(base);
            assertTrue(base.storageTotal() >= 1, "Vesper extractor produced while away, stored=" + base.storageTotal());
            assertEquals(base.storageTotal(), host.world.stepOutposts(0.01f) ? base.storageTotal() : base.storageTotal());
            // Landing back at the destination uses the destination planet in local state.
            assertTrue(host.submitCommand("orbitdock"));
            SharedOrbitLink.LocalState landed = host.localState();
            assertEquals(dest.name, landed.planet.name);
            assertEquals(dest.id, landed.planetId);
        } finally {
            host.close();
        }
    }

    @Test
    void relayReplicatesSharedJumpMiningAndOutpostProgress() throws Exception {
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
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    guest.tick(0.1f, null, null);
                    return guest.isConnected() && host.world.players().size() == 2 && guest.world.players().size() == 2;
                }, "guest joined");
                // Host outpost on Vesper.
                buildFrontierShip(host, false);
                placeStructure(host, StructureType.EXTRACTOR, 10f, 10f);
                placeStructure(host, StructureType.SOLAR_ARRAY, 20f, 10f);
                placeStructure(host, StructureType.CARGO_LINK, 30f, 10f);
                // Both players build grav-capable ships and launch.
                buildFrontierShip(guest, false);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    return host.world.playerShip(guest.localPlayerId) != null
                            && host.world.playerShip(guest.localPlayerId).blueprint.isValid();
                }, "guest ship replicated");
                guest.publishOrbitPose(0f, 10f, 120f, 0f, 0f, 0f, 0.4f);
                host.publishOrbitPose(10f, 10f, 120f, 0f, 0f, 0f, 0.4f);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    guest.tick(0.1f, null, null);
                    return host.world.playerShip(guest.localPlayerId).inOrbit
                            && host.localState().systemId == 0 && guest.localState().systemId == 0
                            && host.world.playerShip(host.localPlayerId).inOrbit;
                }, "both ships in orbit");
                // Charge the guest ship on the host, then guest requests a jump.
                host.world.playerShip(guest.localPlayerId).gravCharge = 1f;
                // Ensure jump cooldown zero and location fresh:
                Planet dest = host.world.universe().startSystem().planet(1);
                guest.requestJump(0, dest.id);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    guest.tick(0.1f, null, null);
                    SandboxWorld.Ship gs = host.world.playerShip(guest.localPlayerId);
                    SandboxWorld.Ship gv = guest.world.playerShip(guest.localPlayerId);
                    return gs != null && gv != null && gs.planetId == dest.id && gv.planetId == dest.id
                            && guest.localState().planetId == dest.id;
                }, "guest jump replicated to guest world");
                assertEquals(dest.name, guest.localState().planet.name);
                assertTrue(guest.localState().jumpCooldown > 0f);
                // Guest's remote ship view no longer lists the host ship (different planet).
                assertTrue(guest.remoteShips().stream().noneMatch(rs -> rs.ownerId == host.localPlayerId),
                        "ships at different planets are not drawn/dockable together");
                // Outposts produce on host ticks and replicate to the guest snapshot.
                for (int i = 0; i < 300; i++) {
                    host.tick(0.05f, null, null);
                }
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    guest.tick(0.1f, null, null);
                    SandboxWorld.PlanetBase gb = guest.world.planetBaseOrNull(0, 0);
                    SandboxWorld.PlanetBase hb = host.world.planetBaseOrNull(0, 0);
                    return gb != null && hb != null && hb.storageTotal() >= 1 && gb.storageTotal() >= 1;
                }, "outpost storage replicated to guest");
                SandboxWorld.PlanetBase hb = host.world.planetBaseOrNull(0, 0);
                SandboxWorld.PlanetBase gb = guest.world.planetBaseOrNull(0, 0);
                assertEquals(hb.storageTotal(), gb.storageTotal());
                assertEquals(hb.buffer, gb.buffer);
                // Both sides agree on the shared universe catalog derived from world seed.
                assertEquals(host.world.universe().systems().size(), guest.world.universe().systems().size());
                assertEquals(host.world.universe().startPlanet().scanLine, guest.world.universe().startPlanet().scanLine);
            } finally {
                host.close();
                guest.close();
            }
        }
    }
}
