package com.codyedwin.aurora.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.net.LobbyCode;
import com.codyedwin.aurora.net.RelayServer;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

/**
 * End-to-end multiplayer sandbox test through the real {@link SandboxSession} + Netty stack:
 * host registers with a relay, a client joins by passphrase, spawns and builds via commands, and
 * both sides converge on the replicated {@link SandboxWorld}.
 */
class SandboxSessionTest {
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

    @Test
    void addressesAndHostPortParsing() {
        assertEquals("192.168.2.5", SandboxSession.hostOf("192.168.2.5:7778"));
        assertEquals(7778, SandboxSession.portOf("192.168.2.5:7778", 7777));
        assertEquals(7777, SandboxSession.portOf("relay.example", 7777));
        assertEquals("relay.example", SandboxSession.hostOf("relay.example"));
        assertNotNull(SandboxSession.parseHostPort("host:1234", 7777));
        assertTrue(LobbyCode.normalize("sf-abcd-2345").matches("SF-[A-Z2-9]{4}-[A-Z2-9]{4}"));
    }

    @Test
    void hostStepsPropPhysicsAtRealTimeRate() {
        SandboxSession host = new SandboxSession(null);
        try {
            host.startLocal("Host", true);
            host.connectAsHost();
            assertTrue(host.submitCommand("spawn:cargo_container,3,8.0,5,0"));
            com.codyedwin.aurora.sandbox.SandboxWorld.Prop p = host.world.props().get(1);
            assertNotNull(p);
            for (int i = 0; i < 10; i++) {
                host.tick(0.05f, null, null); // 0.5 s total
            }
            // Free fall for 0.5 s at g=18 drops ~2.25 m; a half-rate 10 Hz step would only drop ~0.56 m.
            assertTrue(p.y < 6.2f, "prop y after 0.5 s = " + p.y);
            assertTrue(p.y > 5.0f, "prop y = " + p.y);
        } finally {
            host.close();
        }
    }

    @Test
    void sharedOrbitLinkSyncsShipsTargetsPoseAndHitsAcrossRelay() throws Exception {
        try (RelayServer relay = new RelayServer().start(0)) {
            String addr = "127.0.0.1:" + relay.port();
            SandboxSession host = new SandboxSession(null);
            SandboxSession guest = new SandboxSession(null);
            try {
                host.startHosting("Hostess", true, addr);
                await(() -> {
                    host.drainEvents();
                    return host.relayOnline;
                }, "host relay online");
                guest.startJoin("", true, addr, host.lobbyCode, "Guest");
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                    return guest.isConnected() && host.world.players().size() == 2 && guest.world.players().size() == 2;
                }, "guest joined");
                // v0.5: both players craft kits in the Field Fabricator and install a flight-ready ship.
                String[] kits = {"cockpit_kit", "engine_kit", "reactor_kit"};
                String[] systems = {"COCKPIT", "ENGINE", "POWER"};
                for (String kit : kits) {
                    host.craftRecipe(kit);
                    guest.craftRecipe(kit);
                }
                for (String system : systems) {
                    host.installModule(com.codyedwin.aurora.sandbox.ShipModule.valueOf(system));
                    guest.installModule(com.codyedwin.aurora.sandbox.ShipModule.valueOf(system));
                }
                await(() -> {
                    host.drainEvents();
                    return host.world.isFlightReady(guest.localPlayerId) && host.world.isFlightReady(host.localPlayerId);
                }, "crafted + installed ships ready on host");
                assertTrue(host.hasFlightReadyShip());
                // Replicate the ready ships to the guest before it publishes its pose.
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.world.isFlightReady(guest.localPlayerId) && guest.hasFlightReadyShip();
                }, "flight-ready ship replicated to guest");
                // Guest publishes an orbital pose; host marks the ship in orbit and learns the pose.
                guest.publishOrbitPose(12f, 34f, 56f, 90f, 5f, 0f, 0.75f);
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Ship s = host.world.playerShip(guest.localPlayerId);
                    return s != null && s.inOrbit && Math.abs(s.x - 12f) < 0.01f && Math.abs(s.throttle - 0.75f) < 0.01f;
                }, "guest orbit pose applied on host");
                host.publishOrbitPose(-20f, 15f, 80f, 10f, 2f, 0f, 0.4f);
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    SandboxWorld.Ship hs = guest.world.playerShip(host.localPlayerId);
                    SandboxWorld.Ship gs = guest.world.playerShip(guest.localPlayerId);
                    return hs != null && hs.inOrbit && Math.abs(hs.x + 20f) < 0.05f && gs != null && gs.inOrbit;
                }, "orbit snapshots replicated to guest");
                // Remote ship lists are symmetric: each side sees the other ship, not its own.
                await(() -> {
                    boolean hostSeesGuest = host.remoteShips().stream().anyMatch(rs -> rs.ownerId == guest.localPlayerId && rs.name.equals("Guest"));
                    boolean guestSeesHost = guest.remoteShips().stream().anyMatch(rs -> rs.ownerId == host.localPlayerId && rs.name.equals("Hostess"));
                    return hostSeesGuest && guestSeesHost;
                }, "remote ship views");
                // Shared raider targets exist with deterministic ids and positions.
                java.util.List<com.codyedwin.aurora.gameplay.orbit.OrbitTarget> hostTargets = new java.util.ArrayList<>();
                java.util.List<com.codyedwin.aurora.gameplay.orbit.OrbitTarget> guestTargets = new java.util.ArrayList<>();
                host.refreshTargets(hostTargets);
                guest.refreshTargets(guestTargets);
                // 4 relay-wing raiders + 2 NPC raider vessels (traders are dock contacts, not targets).
                assertEquals(6, hostTargets.size());
                assertEquals(6, guestTargets.size());
                assertEquals(1, hostTargets.get(0).id);
                assertTrue(hostTargets.get(0).alive);
                assertTrue(hostTargets.get(0).hp > 0f);
                assertTrue(hostTargets.stream().anyMatch(t -> t.id == SandboxWorld.NPC_TARGET_BASE + 3 && t.alive));
                assertTrue(hostTargets.stream().anyMatch(t -> t.id == SandboxWorld.NPC_TARGET_BASE + 4 && t.alive));
                assertTrue(hostTargets.stream().noneMatch(t -> t.id == SandboxWorld.NPC_TARGET_BASE + 1), "traders are not targets");
                // Guest hit is routed as a host command and replicated back (hp and kill counter).
                guest.onSharedHit(1, 14f);
                await(() -> {
                    host.drainEvents();
                    return host.world.orbitRaiders().get(1).hp <= 28f + 1e-3f;
                }, "shared hit applied on host");
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.world.orbitRaiders().get(1).hp <= 28f + 1e-3f;
                }, "raider hp replicated to guest");
                guest.onSharedHit(1, 500f);
                await(() -> {
                    host.drainEvents();
                    return !host.world.orbitRaiders().get(1).alive && host.sharedKills() == 1;
                }, "kill applied on host");
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return !guest.world.orbitRaiders().get(1).alive && guest.sharedKills() == 1;
                }, "kill replicated to guest");
                assertFalse(guest.world.applyOrbitHit(guest.localPlayerId, 1, 10f), "dead raider ignores further hits");
                // Docking clears the inOrbit flag on the host and replicates.
                guest.setInOrbit(false);
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Ship s = host.world.playerShip(guest.localPlayerId);
                    return s != null && !s.inOrbit;
                }, "guest dock applied on host");
            } finally {
                guest.close();
                host.close();
            }
        }
    }

    @Test
    void survivalGatherCraftPlaceAndInstallFlowAcrossRelay() throws Exception {
        try (RelayServer relay = new RelayServer().start(0)) {
            String addr = "127.0.0.1:" + relay.port();
            SandboxSession host = new SandboxSession(null);
            SandboxSession guest = new SandboxSession(null);
            try {
                host.startHosting("Hostess", false, addr); // survival world: nothing is free
                await(() -> {
                    host.drainEvents();
                    return host.relayOnline;
                }, "host relay registration");
                guest.startJoin("", true, addr, host.lobbyCode, "Guest");
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                    return guest.isConnected() && host.world.players().size() == 2 && guest.world.players().size() == 2;
                }, "guest joined survival world");
                int gid = guest.localPlayerId;
                assertFalse(host.world.creative);
                assertFalse(host.world.isFlightReady(gid), "no free starter ship in survival");
                guest.submitCommand("build:0,0,0,COCKPIT"); // client only sends; the host must reject it
                await(() -> {
                    host.drainEvents();
                    return host.world.playerShip(gid) == null || host.world.playerShip(gid).blueprint.moduleCount() == 0;
                }, "legacy grid build rejected in survival");
                // Gathering from spawn is rejected by the host; walking to a node makes it valid.
                guest.gatherNode(0);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    return host.world.players().get(gid).countItem(com.codyedwin.aurora.sandbox.Item.COBALT_ORE) == 0;
                }, "out-of-range gather rejected");
                com.codyedwin.aurora.sandbox.GatherNode n0 = com.codyedwin.aurora.sandbox.GatherNode.NODES.get(0);
                guest.submitCommand(String.format(java.util.Locale.ROOT, "move:%.2f,6.00,%.2f,0,0", n0.x + 0.5f, n0.z));
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    return gp != null && Math.abs(gp.x - (n0.x + 0.5f)) < 0.05f;
                }, "guest pose updated on host");
                guest.gatherNode(0);
                await(() -> {
                    host.drainEvents();
                    return host.world.players().get(gid).countItem(com.codyedwin.aurora.sandbox.Item.COBALT_ORE) == 3
                            && host.world.gatherCooldown(0) > 0f;
                }, "gather applied on host with cooldown");
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.world.players().get(gid).countItem(com.codyedwin.aurora.sandbox.Item.COBALT_ORE) == 3;
                }, "gather result replicated to guest");
                // Crafting consumes the gathered ore on the host and unlocks the next recipe.
                guest.craftRecipe("cobalt_ingot");
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    return gp.countItem(com.codyedwin.aurora.sandbox.Item.COBALT_INGOT) == 1
                            && gp.countItem(com.codyedwin.aurora.sandbox.Item.COBALT_ORE) == 1
                            && gp.crafted.contains("cobalt_ingot");
                }, "ingot crafted on host");
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.world.players().get(gid).crafted.contains("cobalt_ingot")
                            && guest.world.players().get(gid).countItem(com.codyedwin.aurora.sandbox.Item.COBALT_INGOT) == 1;
                }, "craft result replicated to guest");
                // Host-authoritative placement: seed a structure kit, place it, both sides see the structure.
                host.world.players().get(gid).addItem(com.codyedwin.aurora.sandbox.Item.FABRICATOR, 1);
                hostDirtyViaChat(host, guest);
                guest.placeStructure(com.codyedwin.aurora.sandbox.Item.FABRICATOR);
                await(() -> {
                    host.drainEvents();
                    return host.world.hasStructure(com.codyedwin.aurora.sandbox.StructureType.FABRICATOR);
                }, "Fabricator placed on host");
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.world.hasStructure(com.codyedwin.aurora.sandbox.StructureType.FABRICATOR);
                }, "Fabricator replicated to guest");
                // Ship assembly is locked until a Starbase Core is placed, then kits install a flyable ship.
                host.world.players().get(gid).addItem(com.codyedwin.aurora.sandbox.Item.STARBASE_CORE, 1);
                host.world.players().get(gid).addItem(com.codyedwin.aurora.sandbox.Item.COCKPIT_KIT, 1);
                host.world.players().get(gid).addItem(com.codyedwin.aurora.sandbox.Item.ENGINE_KIT, 1);
                host.world.players().get(gid).addItem(com.codyedwin.aurora.sandbox.Item.REACTOR_KIT, 1);
                guest.installModule(com.codyedwin.aurora.sandbox.ShipModule.COCKPIT);
                await(() -> {
                    host.drainEvents();
                    return host.world.installedCount(gid, com.codyedwin.aurora.sandbox.ShipModule.COCKPIT) == 0;
                }, "install rejected without a Starbase Core");
                guest.submitCommand("move:30.00,6.00,26.00,0,0");
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    return gp != null && Math.abs(gp.x - 30f) < 0.05f;
                }, "guest moved to a clear spot for the Starbase Core");
                guest.placeStructure(com.codyedwin.aurora.sandbox.Item.STARBASE_CORE);
                await(() -> {
                    host.drainEvents();
                    return host.world.hasStructure(com.codyedwin.aurora.sandbox.StructureType.STARBASE_CORE);
                }, "Starbase Core placed on host");
                guest.installModule(com.codyedwin.aurora.sandbox.ShipModule.COCKPIT);
                guest.installModule(com.codyedwin.aurora.sandbox.ShipModule.ENGINE);
                guest.installModule(com.codyedwin.aurora.sandbox.ShipModule.POWER);
                await(() -> {
                    host.drainEvents();
                    return host.world.isFlightReady(gid) && host.world.installedCount(gid, com.codyedwin.aurora.sandbox.ShipModule.POWER) == 1;
                }, "installed cockpit + engine + reactor make guest flight-ready on host");
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.world.isFlightReady(gid) && guest.hasFlightReadyShip();
                }, "flight-ready ship replicated to guest");
                // Duplicate reactor kit? Only one was granted, so a second install is rejected by kit validation.
                guest.installModule(com.codyedwin.aurora.sandbox.ShipModule.POWER);
                await(() -> {
                    host.drainEvents();
                    return host.world.installedCount(gid, com.codyedwin.aurora.sandbox.ShipModule.POWER) == 1;
                }, "second reactor rejected without a second kit");
            } finally {
                guest.close();
                host.close();
            }
        }
    }

    /** Forces a host snapshot broadcast by ticking past the 10 Hz interval with a dirty flag. */
    private static void hostDirtyViaChat(SandboxSession host, SandboxSession guest) {
        host.tick(0.11f, null, null);
        guest.drainEvents();
    }

    @Test
    void hostAndClientJoinViaRelaySyncSpawnBuildAndChat() throws Exception {
        try (RelayServer relay = new RelayServer().start(0)) {
            String addr = "127.0.0.1:" + relay.port();
            SandboxSession host = new SandboxSession(null);
            SandboxSession guest = new SandboxSession(null);
            try {
                host.startHosting("Hostess", true, addr);
                await(() -> {
                    host.drainEvents();
                    return host.relayOnline;
                }, "host relay registration");
                assertEquals(1, relay.lobbyCount());
                assertTrue(host.lobbyCode.matches("SF-[A-Z2-9]{4}-[A-Z2-9]{4}"), host.lobbyCode);
                guest.startJoin("", true, addr, host.lobbyCode, "Guest");
                await(() -> {
                    guest.drainEvents();
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    return guest.isConnected() && host.world.players().size() == 2 && guest.world.players().size() == 2;
                }, "guest joined + replicated roster");
                assertTrue(guest.world.players().containsKey(guest.localPlayerId));
                assertEquals(2, guest.world.players().size());
                assertEquals("Guest", guest.world.players().get(guest.localPlayerId).name);

                // Client spawns a prop via a host-authoritative command.
                assertTrue(guest.submitCommand("spawn:cargo_container,3,8,5,30"));
                await(() -> {
                    host.drainEvents();
                    return host.world.props().size() == 1;
                }, "host applied spawn command");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.world.props().size() == 1;
                }, "spawn snapshot reached client");
                assertEquals("cargo_container", guest.world.props().get(1).model);

                // Client builds ship modules; creative host world accepts for free.
                SandboxWorld.Player guestPlayer = host.world.players().get(guest.localPlayerId);
                int before = guestPlayer.resources.count(com.codyedwin.aurora.sandbox.Resource.COBALT);
                assertTrue(guest.submitCommand("build:0,0,0,COCKPIT"));
                assertTrue(guest.submitCommand("build:0,0,1,ENGINE"));
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Ship s = host.world.playerShip(guest.localPlayerId);
                    return s != null && s.blueprint.moduleCount() == 2;
                }, "host applied shipyard builds");
                assertEquals(before, guestPlayer.resources.count(com.codyedwin.aurora.sandbox.Resource.COBALT), "creative build is free");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    SandboxWorld.Ship s = guest.world.playerShip(guest.localPlayerId);
                    return s != null && s.blueprint.moduleCount() == 2;
                }, "ship snapshot reached client");
                assertTrue(host.submitCommand("spawn:habitat_dome,9,8,9,0"));
                await(() -> {
                    host.drainEvents();
                    return host.world.props().size() == 2;
                }, "host own command applied");

                // Chat is relayed from guest to host and echoed back to the client.
                guest.sendChat("hello from the guest");
                await(() -> {
                    host.drainEvents();
                    return host.chat().stream().anyMatch(l -> l.text.contains("Guest: hello from the guest"));
                }, "host received guest chat");
                await(() -> {
                    guest.drainEvents();
                    return guest.chat().stream().filter(l -> l.text.contains("hello from the guest")).count() >= 2;
                }, "guest received echoed chat");

                // Movement replication: the host applies guest move commands into its world.
                guest.submitCommand("move:12.5,7.25,-3.5,90,5");
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player p = host.world.players().get(guest.localPlayerId);
                    return p != null && Math.abs(p.x - 12.5f) < 0.01f && Math.abs(p.yawDeg - 90f) < 0.01f;
                }, "movement command applied on host");

                // Wrong passphrase is rejected without disturbing the running lobby.
                SandboxSession intruder = new SandboxSession(null);
                try {
                    intruder.startJoin("", true, addr, "SF-XXXX-YYYY", "Mallory");
                    await(() -> !intruder.isConnecting(), "intruder join finished");
                    assertFalse(intruder.isConnected());
                    assertTrue(intruder.error().toLowerCase().contains("code") || intruder.error().toLowerCase().contains("lobby"),
                            "reject reason: " + intruder.error());
                } finally {
                    intruder.close();
                }
                assertTrue(guest.isConnected(), "existing client still connected");
            } finally {
                guest.close();
                host.close();
            }
        }
    }

    @Test
    void livingShipInteriorDockingMultiCrewPowerTradeAndCommandeerAcrossRelay() throws Exception {
        try (RelayServer relay = new RelayServer().start(0)) {
            String addr = "127.0.0.1:" + relay.port();
            SandboxSession host = new SandboxSession(null);
            SandboxSession guest = new SandboxSession(null);
            try {
                host.startHosting("Hostess", true, addr);
                await(() -> {
                    host.drainEvents();
                    return host.relayOnline;
                }, "host relay online");
                guest.startJoin("", true, addr, host.lobbyCode, "Guest");
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                    return guest.isConnected() && host.world.players().size() == 2 && guest.world.players().size() == 2;
                }, "guest joined");
                // Creative starter ships for both sides (host-authoritative).
                assertTrue(host.submitCommand("shipstarter"));
                guest.submitCommand("shipstarter");
                await(() -> {
                    host.drainEvents();
                    return host.world.isFlightReady(host.localPlayerId) && host.world.isFlightReady(guest.localPlayerId);
                }, "both ships flight-ready on host");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.world.isFlightReady(guest.localPlayerId) && guest.hasFlightReadyShip();
                }, "guest ship replicated");
                // Both launch and publish nearby orbital poses.
                host.submitCommand("orbit:0,20,100,0,0,0,0.4");
                guest.submitCommand("orbit:30,20,100,0,0,0,0.4");
                host.tick(0.12f, null, null);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    return host.localState() != null && host.localState().aboardOwn
                            && host.localState().seat == SandboxWorld.Seat.PILOT
                            && guest.localState() != null && guest.localState().aboardOwn
                            && guest.localState().seat == SandboxWorld.Seat.PILOT;
                }, "both pilots seated");
                int guestId = guest.localPlayerId;
                int hostShipId = host.world.playerShip(host.localPlayerId).id;
                // Guest boards the host's ship as a passenger; host validates range and state.
                guest.requestBoard("ship," + host.localPlayerId);
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(guestId);
                    return gp != null && gp.aboardShipId == hostShipId && gp.seat == SandboxWorld.Seat.PASSENGER && gp.interior;
                }, "guest boarded host ship on host");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    SharedOrbitLink.LocalState st = guest.localState();
                    return st != null && !st.aboardOwn && st.aboardShipId == hostShipId
                            && st.seat == SandboxWorld.Seat.PASSENGER && st.interior && st.crew.size() == 2;
                }, "guest sees passenger/interior state and crew manifest");
                assertFalse(guest.localState().aboardOwn);
                assertEquals("Hostess", guest.localState().pilotName);
                assertEquals(2, guest.crewAboard(hostShipId).size());
                // Interior walking replicates; host clamps absurd positions to the walkable deck.
                guest.publishInterior(0f, 3.1f, 180f, 0f);
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(guestId);
                    return gp != null && Math.abs(gp.interiorX) < 0.05f && Math.abs(gp.interiorZ - 3.1f) < 0.05f;
                }, "guest interior pose applied on host");
                guest.submitCommand("interior:99,99,0,180");
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(guestId);
                    return gp != null && gp.interiorPitchDeg <= 62f + 1e-3f;
                }, "host clamped invalid interior pose");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    SharedOrbitLink.LocalState st = guest.localState();
                    SandboxWorld.Ship hs = guest.world.ships().get(hostShipId);
                    return st != null && st.interior && hs != null
                            && com.codyedwin.aurora.sandbox.ShipInteriorLayout.fromBlueprint(hs.blueprint).canStand(st.interiorX, st.interiorZ);
                }, "clamped interior pose replicated");
                // Host promotes guest to gunner; gunner fire is validated and replicated.
                host.submitCommand("gunner:" + guestId);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    return guest.localState() != null && guest.localState().seat == SandboxWorld.Seat.GUNNER;
                }, "gunner seat replicated to guest");
                // Move the host ship near raider 1 and fire the gunner turret through the host.
                float[] raiderPose = new float[4];
                SandboxWorld.orbitRaiderPose(host.world.orbitRaiders().get(1), host.world.orbitTime, raiderPose);
                host.publishOrbitPose(raiderPose[0], raiderPose[1], raiderPose[2] + 140f, 0f, 0f, 0f, 0.3f);
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    SharedOrbitLink.LocalState st = guest.localState();
                    return st != null && Math.abs(st.aboardZ - (raiderPose[2] + 140f)) < 6f;
                }, "host ship pose replicated for gunner");
                float[] targetPose = new float[4];
                SandboxWorld.orbitRaiderPose(host.world.orbitRaiders().get(1), host.world.orbitTime, targetPose);
                float dx = targetPose[0] - host.world.playerShip(host.localPlayerId).x;
                float dy = targetPose[1] - host.world.playerShip(host.localPlayerId).y;
                float dz = targetPose[2] - host.world.playerShip(host.localPlayerId).z;
                float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                guest.requestGunnerFire(dx / dl, dy / dl, dz / dl, 1);
                await(() -> {
                    host.drainEvents();
                    return host.world.orbitRaiders().get(1).hp < 42f;
                }, "gunner volley applied by host");
                float hpAfter = host.world.orbitRaiders().get(1).hp;
                guest.requestGunnerFire(dx / dl, dy / dl, dz / dl, 1);
                host.drainEvents();
                assertEquals(hpAfter, host.world.orbitRaiders().get(1).hp, 1e-3f, "host cooldown blocks rapid gunner fire");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return Math.abs(guest.world.orbitRaiders().get(1).hp - hpAfter) < 0.05f;
                }, "raider damage replicated to guest");
                // Power allocation command validation + snapshot sync.
                guest.submitCommand("power:3,2,2,1");
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Ship hs = host.world.playerShip(guestId);
                    return hs != null && hs.power().pips(com.codyedwin.aurora.sandbox.ShipPower.Channel.ENG) == 3
                            && hs.power().pips(com.codyedwin.aurora.sandbox.ShipPower.Channel.GRAV) == 1;
                }, "guest ship power applied on host");
                guest.submitCommand("power:4,4,4,4");
                host.drainEvents();
                assertEquals(3, host.world.playerShip(guestId).power().pips(com.codyedwin.aurora.sandbox.ShipPower.Channel.ENG),
                        "over-capacity power request rejected by host");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.sharedShipPower() != null
                            && guest.sharedShipPower().pips(com.codyedwin.aurora.sandbox.ShipPower.Channel.ENG) == 3;
                }, "power snapshot replicated to guest");
                // Guest leaves the host ship and returns to their own helm.
                guest.requestLeaveAboard();
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(guestId);
                    return gp != null && gp.seat == SandboxWorld.Seat.PILOT && gp.aboardShipId == host.world.playerShip(guestId).id;
                }, "guest returned to own helm on host");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.localState() != null && guest.localState().aboardOwn;
                }, "guest sees own helm again");
                // Trade with NPC trader 1: seed goods on the host, move guest's ship into range, submit trade.
                host.world.players().get(guestId).addItem(com.codyedwin.aurora.sandbox.Item.COBALT_ORE, 3);
                float[] trader = host.world.npcPose(1);
                guest.publishOrbitPose(trader[0] + 24f, trader[1], trader[2], 0f, 0f, 0f, 0.3f);
                host.tick(0.12f, null, null);
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(guestId);
                    SandboxWorld.Ship gs = host.world.playerShip(guestId);
                    return gp != null && gs != null && gs.inOrbit && gs.x > 10f;
                }, "guest near trader pose");
                guest.requestTrade(1, com.codyedwin.aurora.sandbox.TradeOffer.HULL_PLATE);
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(guestId);
                    return gp != null && gp.countItem(com.codyedwin.aurora.sandbox.Item.HULL_PLATE) == 1
                            && gp.countItem(com.codyedwin.aurora.sandbox.Item.COBALT_ORE) == 0;
                }, "NPC trade applied on host");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    SandboxWorld.Player gp = guest.world.players().get(guestId);
                    return gp != null && gp.countItem(com.codyedwin.aurora.sandbox.Item.HULL_PLATE) == 1;
                }, "trade result replicated to guest");
                // Capture NPC raider 3 and commandeer it into a new active ship for the guest.
                int oldShipId = host.world.playerShip(guestId).id;
                assertTrue(host.world.applyOrbitHit(guestId, SandboxWorld.NPC_TARGET_BASE + 3, 500f));
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.NpcShip r = host.world.npcShips().get(3);
                    return r != null && r.captured;
                }, "raider captured on host");
                float[] raiderNpc = host.world.npcPose(3);
                guest.publishOrbitPose(raiderNpc[0] + 20f, raiderNpc[1], raiderNpc[2], 0f, 0f, 0f, 0.3f);
                host.tick(0.12f, null, null);
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Ship gs = host.world.playerShip(guestId);
                    return gs != null && Math.abs(gs.x - (raiderNpc[0] + 20f)) < 2f;
                }, "guest in range of captured raider");
                guest.requestCommandeer(3);
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Ship gs = host.world.playerShip(guestId);
                    return gs != null && gs.id != oldShipId && gs.blueprint.count(com.codyedwin.aurora.sandbox.ShipModule.CANNON) == 2
                            && gs.inOrbit && host.world.npcShips().get(3).commandeeredBy == guestId;
                }, "captured raider commandeered on host");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    SandboxWorld.Player gp = guest.world.players().get(guestId);
                    return gp != null && gp.activeShipId != oldShipId
                            && guest.localState() != null && guest.localState().aboardOwn
                            && guest.world.playerShip(guestId).blueprint.count(com.codyedwin.aurora.sandbox.ShipModule.CANNON) == 2;
                }, "commandeered ship replicated to guest");
            } finally {
                guest.close();
                host.close();
            }
        }
    }

}
