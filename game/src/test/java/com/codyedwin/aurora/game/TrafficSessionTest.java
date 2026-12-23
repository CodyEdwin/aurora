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
import com.codyedwin.aurora.sandbox.Traffic;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

/**
 * v1.1 Living Frontier multiplayer integration: host-authoritative traffic hails, replicated
 * comms state (seed/clock/cooldown/message/price) and rig selection through the real session stack.
 */
class TrafficSessionTest {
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

    private static Traffic.Contact contact(SandboxWorld world, int systemId, int planetId, Traffic.Kind kind) {
        for (Traffic.Contact c : Traffic.contactsFor(world.universe(), systemId, planetId, world.seed)) {
            if (c.kind == kind) {
                return c;
            }
        }
        throw new AssertionError("missing contact " + kind);
    }

    @Test
    void localHostTrafficHailAndRigSelectionFlowThroughSandboxSession() {
        SandboxSession host = new SandboxSession(null);
        try {
            host.startLocal("Alex", true);
            host.connectAsHost();
            // Outpost rigs: craft/place an extractor + solar, then select the secondary resource.
            assertTrue(host.submitCommand("move:10.00,6.00,12.80,0,0"));
            assertTrue(host.submitCommand("craft:extractor"));
            assertTrue(host.submitCommand("place:EXTRACTOR"));
            assertTrue(host.submitCommand("move:20.00,6.00,12.80,0,0"));
            assertTrue(host.submitCommand("craft:solar_array"));
            assertTrue(host.submitCommand("place:SOLAR_ARRAY"));
            assertEquals(1, host.world.structureCountOnPlanet(StructureType.EXTRACTOR, 0, 0));
            SandboxWorld.Structure rig = host.world.extractorRigs(0, 0).get(0);
            Planet vesper = host.world.universe().startPlanet();
            Item second = vesper.resourceProfile().get(1);
            assertTrue(host.submitCommand("rig:" + rig.id + "," + second.id()));
            assertEquals(second, host.world.rigResource(rig));
            assertTrue(host.world.stepOutposts(120f));
            assertTrue(host.world.planetBase(0, 0).buffer > 0);
            // Launch near the station lane and hail a contact through the real SharedOrbitLink bridge.
            assertTrue(host.submitCommand("shipstarter"));
            host.publishOrbitPose(0f, 10f, 120f, 0f, 0f, 0f, 0.2f);
            host.world.players().get(0).career.earn(500);
            host.world.orbitTime = 0f;
            SharedOrbitLink.LocalState st = host.localState();
            assertNotNull(st);
            assertEquals(host.world.seed, st.worldSeed);
            assertTrue(st.orbitTime >= 0f);
            Traffic.Contact raider = contact(host.world, 0, 0, Traffic.Kind.RAIDER);
            int toll = host.world.trafficPrice(0, raider.id);
            assertEquals(toll, st.trafficPrice[raider.id]);
            int beforeCredits = host.world.players().get(0).career.credits;
            host.requestHail(raider.id, Traffic.Action.PAY_TOLL);
            st = host.localState();
            assertTrue(st.trafficMessage.startsWith("TOLL PAID"), st.trafficMessage);
            assertEquals(beforeCredits - toll, host.world.players().get(0).career.credits);
            assertEquals(SandboxWorld.TRAFFIC_TOLL_COOLDOWN, st.trafficCooldown[raider.id], 1e-3f);
            assertEquals(SandboxWorld.TRAFFIC_TOLL_COOLDOWN, host.world.trafficCooldown(0, raider.id), 1e-3f);
            // Another contact on the same lane has its own independent channel.
            Traffic.Contact trader = contact(host.world, 0, 0, Traffic.Kind.TRADER);
            host.world.players().get(0).career.credits = 500;
            host.requestHail(trader.id, Traffic.Action.TRADE);
            st = host.localState();
            assertTrue(st.trafficMessage.startsWith("TRADED"), st.trafficMessage);
            assertTrue(st.trafficCooldown[trader.id] > 0f);
            assertFalse(host.world.trafficMessage(0).isEmpty());
        } finally {
            host.close();
        }
    }

    @Test
    void relayReplicatesGuestTrafficHailCooldownAndMessage() throws Exception {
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
                assertTrue(host.submitCommand("shipstarter"));
                // Guest's starter ship is created by the host's creative command channel.
                assertTrue(guest.submitCommand("shipstarter"));
                guest.publishOrbitPose(5f, 10f, 120f, 0f, 0f, 0f, 0.2f);
                host.publishOrbitPose(0f, 10f, 120f, 0f, 0f, 0f, 0.2f);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    guest.tick(0.1f, null, null);
                    SandboxWorld.Ship gs = host.world.playerShip(guest.localPlayerId);
                    SandboxWorld.Ship hs = host.world.playerShip(host.localPlayerId);
                    return gs != null && hs != null && gs.inOrbit && hs.inOrbit
                            && guest.localState() != null && guest.localState().systemId == 0;
                }, "both ships in orbit");
                int guestId = guest.localPlayerId;
                // Fund the guest on the authoritative host and hail a miner (price 24..45).
                host.world.players().get(guestId).career.earn(500);
                Traffic.Contact miner = contact(host.world, 0, 0, Traffic.Kind.MINER);
                int price = host.world.trafficPrice(guestId, miner.id);
                assertTrue(price > 0 && price <= 46);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                    return guest.localState() != null && guest.localState().trafficPrice[miner.id] == price;
                }, "guest receives traffic prices");
                guest.requestHail(miner.id, Traffic.Action.BUY_ORE);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    guest.tick(0.1f, null, null);
                    SharedOrbitLink.LocalState gs = guest.localState();
                    return gs != null && gs.trafficMessage.startsWith("BOUGHT") && gs.trafficCooldown[miner.id] > 0f;
                }, "guest hail replicated");
                SharedOrbitLink.LocalState gs = guest.localState();
                assertTrue(gs.trafficMessage.contains("FOR " + price + " CR"), gs.trafficMessage);
                assertEquals(SandboxWorld.TRAFFIC_COOLDOWN, gs.trafficCooldown[miner.id], 0.5f);
                assertEquals(500 - price, host.world.players().get(guestId).career.credits);
                assertEquals(3, host.world.players().get(guestId).countItem(miner.goods));
                assertEquals(host.world.players().get(guestId).career.credits, guest.world.players().get(guestId).career.credits);
                assertEquals(3, guest.world.players().get(guestId).countItem(miner.goods));
                assertEquals(host.world.trafficMessage(guestId), gs.trafficMessage);
                // A second hail during the cooldown is rejected by the host and the message replicates.
                guest.requestHail(miner.id, Traffic.Action.BUY_ORE);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    guest.tick(0.1f, null, null);
                    SharedOrbitLink.LocalState s = guest.localState();
                    return s != null && s.trafficMessage.startsWith("CHANNEL BUSY");
                }, "cooldown rejection replicated");
                assertEquals(500 - price, host.world.players().get(guestId).career.credits, "no double charge");
                // Defying a raider replicates the ambush timer and message.
                Traffic.Contact raider = contact(host.world, 0, 0, Traffic.Kind.RAIDER);
                guest.requestHail(raider.id, Traffic.Action.DEFY);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    guest.tick(0.1f, null, null);
                    SharedOrbitLink.LocalState s = guest.localState();
                    return s != null && s.trafficMessage.startsWith("CORSAIRS SCRAMBLED") && s.trafficAmbush > 0f;
                }, "ambush replicated");
                assertEquals(SandboxWorld.TRAFFIC_AMBUSH_SECONDS, host.world.trafficAmbushTimer(guestId), 0.6f);
                assertTrue(guest.localState().trafficAmbush > 0f);
                // Outpost rig selection is host-validated over the command channel too (surface only).
                assertTrue(guest.submitCommand("orbitdock"));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    guest.tick(0.1f, null, null);
                    SandboxWorld.Ship landedShip = host.world.playerShip(guest.localPlayerId);
                    return landedShip != null && !landedShip.inOrbit;
                }, "guest landed");
                assertTrue(host.submitCommand(String.format(Locale.ROOT, "move:10.00,6.00,12.80,0,0")));
                assertTrue(host.submitCommand("craft:extractor"));
                assertTrue(host.submitCommand("place:EXTRACTOR"));
                SandboxWorld.Structure rig = host.world.extractorRigs(0, 0).get(0);
                guest.submitCommand("rig:" + rig.id + "," + host.world.universe().startPlanet().resourceProfile().get(2).id());
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    guest.tick(0.1f, null, null);
                    SandboxWorld.Structure gRig = guest.world.structures().get(rig.id);
                    return gRig != null && guest.world.rigResource(gRig) == host.world.rigResource(rig);
                }, "rig selection replicated");
            } finally {
                host.close();
                guest.close();
            }
        }
    }
}
