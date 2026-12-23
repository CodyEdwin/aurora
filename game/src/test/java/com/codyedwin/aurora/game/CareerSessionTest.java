package com.codyedwin.aurora.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.net.RelayServer;
import com.codyedwin.aurora.sandbox.Background;
import com.codyedwin.aurora.sandbox.CareerState;
import com.codyedwin.aurora.sandbox.Contract;
import com.codyedwin.aurora.sandbox.ContractType;
import com.codyedwin.aurora.sandbox.CrewStation;
import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

/**
 * v0.9 Paths &amp; Paychecks multiplayer: credits, backgrounds, contracts, contraband scans, crew
 * and the career clock stay host-authoritative and replicate through real snapshots.
 */
class CareerSessionTest {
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
    void localHostCareerCommandsAreValidatedAndClockAdvances() {
        SandboxSession host = new SandboxSession(null);
        try {
            host.startLocal("Alex", false);
            host.connectAsHost();
            int pid = host.localPlayerId();
            SandboxWorld w = host.world;
            SandboxWorld.Player p = w.players().get(pid);
            assertFalse(p.career.backgroundChosen);
            assertTrue(host.submitCommand("background:TRADER"));
            assertTrue(p.career.backgroundChosen);
            assertEquals(Background.TRADER, p.career.background);
            assertEquals(500, p.career.credits);
            assertFalse(host.submitCommand("background:PIRATE"), "background is chosen once");
            // Invalid / unaffordable / unknown commands are rejected without mutating credits.
            int credits = p.career.credits;
            assertFalse(host.submitCommand("buy:coolant,99"));
            assertFalse(host.submitCommand("sell:coolant,99"));
            assertFalse(host.submitCommand("fence:pulse_cell,1"));
            assertFalse(host.submitCommand("contract:accept,nope"));
            assertFalse(host.submitCommand("contract:claim,nope"));
            assertFalse(host.submitCommand("hire:99"));
            assertFalse(host.submitCommand("assign:999,GUNNER"));
            assertFalse(host.submitCommand("raid:1"));
            assertEquals(credits, p.career.credits);
            // Valid trade, survey, contract and crew flow.
            assertTrue(host.submitCommand("sell:coolant,1"));
            assertTrue(host.submitCommand("survey"));
            assertEquals(1, p.career.surveyData);
            String offer = null;
            for (Contract c : w.contractOffers(pid)) {
                if (c.type == ContractType.COLONY) {
                    offer = c.id;
                }
            }
            assertNotNull(offer);
            assertTrue(host.submitCommand("contract:accept," + offer));
            assertNotNull(p.career.contract(offer));
            assertTrue(host.submitCommand("hire:0"));
            int crewId = p.career.crew().values().iterator().next().id;
            assertTrue(host.submitCommand("assign:" + crewId + ",QUARTERMASTER"));
            assertEquals(CrewStation.QUARTERMASTER, p.career.crewById(crewId).station);
            // Host tick advances the career clock and charges wages.
            int before = p.career.credits;
            for (int i = 0; i < 1300; i++) {
                host.tick(0.05f, null, null);
            }
            assertTrue(w.worldTime >= 59f, "world clock after ticks: " + w.worldTime);
            assertTrue(p.career.credits < before, "wages charged after a full wage period");
            // Career snapshot view is a defensive copy.
            SharedOrbitLink.LocalState ls = host.localState();
            assertNotNull(ls.career);
            assertEquals(p.career.credits, ls.career.credits);
            int live = p.career.credits;
            ls.career.credits = -5;
            assertEquals(live, p.career.credits, "copy does not mutate world state");
            assertTrue(ls.tradeCargoCapacity >= SandboxWorld.BASE_CARGO_CAPACITY);
        } finally {
            host.close();
        }
    }

    @Test
    void relayReplicatesBackgroundContractsFencesCrewAndCheckpointsHostAuthoritatively() throws Exception {
        try (RelayServer relay = new RelayServer().start(0)) {
            String addr = "127.0.0.1:" + relay.port();
            SandboxSession host = new SandboxSession(null);
            SandboxSession guest = new SandboxSession(null);
            try {
                host.startHosting("Astrid", false, addr);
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
                // Guest picks Smuggler; host validates and the snapshot carries the package back.
                assertTrue(guest.submitCommand("background:SMUGGLER"));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    return gp != null && gp.career.backgroundChosen && gp.career.background == Background.SMUGGLER
                            && guest.world.players().get(gid).career.background == Background.SMUGGLER
                            && guest.world.players().get(gid).career.credits == Background.SMUGGLER.startingCredits;
                }, "background replicated host -> guest");
                assertEquals(400, host.world.players().get(gid).career.credits);
                assertEquals(2, host.world.players().get(gid).countItem(Item.SPICE));
                // Guest accepts a SMUGGLE contract and fences contraband on the host.
                String smuggleId = null;
                for (Contract c : host.world.contractOffers(gid)) {
                    if (c.type == ContractType.SMUGGLE) {
                        smuggleId = c.id;
                    }
                }
                assertNotNull(smuggleId);
                final String offerId = smuggleId;
                assertTrue(guest.submitCommand("contract:accept," + offerId));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    Contract hc = host.world.players().get(gid).career.contract(offerId);
                    Contract gc = guest.world.players().get(gid).career.contract(offerId);
                    return hc != null && gc != null && gc.title.equals(hc.title);
                }, "contract accepted and replicated");
                final int creditsBefore = host.world.players().get(gid).career.credits;
                assertTrue(guest.submitCommand("fence:spice,1"));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    Contract hc = gp.career.contract(offerId);
                    return gp.career.credits > creditsBefore && hc != null && hc.progress >= 1
                            && guest.localState().career.credits == gp.career.credits
                            && guest.world.players().get(gid).career.contract(offerId).progress >= 1;
                }, "fence + contract progress replicated");
                // Guest hires and assigns crew; both sides converge on the roster.
                assertTrue(guest.submitCommand("hire:0"));
                final int[] crewId = {-1};
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    if (gp.career.crew().isEmpty()) {
                        return false;
                    }
                    crewId[0] = gp.career.crew().keySet().iterator().next();
                    return guest.world.players().get(gid).career.crewById(crewId[0]) != null;
                }, "crew hire replicated");
                final int cid = crewId[0];
                assertTrue(cid > 0);
                assertTrue(guest.submitCommand("assign:" + cid + ",GUNNER"));
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    SandboxWorld.Player gp = host.world.players().get(gid);
                    SandboxWorld.Player gcp = guest.world.players().get(gid);
                    return gp.career.crewById(cid).station == CrewStation.GUNNER
                            && gcp.career.crewById(cid).station == CrewStation.GUNNER
                            && guest.localState().career.crewById(cid).station == CrewStation.GUNNER;
                }, "crew assignment replicated");
                // Tampered/invalid client commands are rejected by the host (no credit or crew changes).
                int hostCredits = host.world.players().get(gid).career.credits;
                int hostCrew = host.world.players().get(gid).career.crew().size();
                guest.submitCommand("buy:coolant,99");
                guest.submitCommand("contract:claim," + offerId); // not complete yet
                guest.submitCommand("fire:9999");
                guest.submitCommand("assign:" + cid + ",BOGUS");
                for (int i = 0; i < 4; i++) {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                }
                assertEquals(hostCredits, host.world.players().get(gid).career.credits);
                assertEquals(hostCrew, host.world.players().get(gid).career.crew().size());
                assertNotNull(host.world.players().get(gid).career.contract(offerId), "unfinished contract not claimed");
                assertTrue(host.world.players().get(gid).career.crewById(cid).station == CrewStation.GUNNER);
                // Smuggler background lowers checkpoint risk and shield cargo would lower it further.
                float risk = host.world.inspectionChance(gid);
                assertTrue(risk > 0f && risk < 0.95f);
                // Contraband checkpoint: guest runs the scanner through the host until caught; the
                // confiscation/fine outcome replicates to the guest snapshot and local state.
                host.world.players().get(gid).addItem(Item.STIMS, 2);
                boolean caught = false;
                for (int i = 0; i < 40 && !caught; i++) {
                    guest.submitCommand("checkpoint");
                    Thread.sleep(12);
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                    caught = host.world.players().get(gid).career.lastScanResult == CareerState.ScanResult.CAUGHT;
                }
                SandboxWorld.Player hgp = host.world.players().get(gid);
                assertTrue(caught, "repeated checkpoints should eventually catch contraband (scans="
                        + hgp.career.scanCount + " units=" + host.world.contrabandUnits(hgp)
                        + " chance=" + host.world.inspectionChance(gid) + " result=" + hgp.career.lastScanResult
                        + " msg=" + hgp.career.lastScanMessage + " time=" + host.world.worldTime + ")");
                final int scanCountAtCatch = host.world.players().get(gid).career.scanCount;
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    return guest.localState().career.lastScanResult == CareerState.ScanResult.CAUGHT
                            || guest.world.players().get(gid).career.scanCount >= scanCountAtCatch;
                }, "scan outcome replicated");
                assertEquals(0, host.world.contrabandUnits(host.world.players().get(gid)));
                assertEquals(host.world.players().get(gid).career.credits, guest.localState().career.credits);
                // Host clock advances contract rotation epoch and replicates it.
                int epoch0 = host.world.contractEpoch();
                for (int i = 0; i < 2410; i++) {
                    host.tick(0.25f, null, null);
                }
                host.tick(0.1f, null, null);
                await(() -> {
                    host.drainEvents();
                    host.tick(0.1f, null, null);
                    guest.drainEvents();
                    return guest.world.contractEpoch() > epoch0;
                }, "contract epoch replicated");
                assertTrue(host.world.contractEpoch() > epoch0);
            } finally {
                host.close();
                guest.close();
            }
        }
    }

}
