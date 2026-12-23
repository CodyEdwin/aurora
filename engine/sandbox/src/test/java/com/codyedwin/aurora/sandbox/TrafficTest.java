package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** v1.1 Living Frontier: deterministic traffic lanes, comms validation and hailing outcomes. */
class TrafficTest {
    private static SandboxWorld orbitWorld() {
        SandboxWorld w = new SandboxWorld("Traffic Test", 1867L, true);
        w.hostId = 0;
        w.join(0, "Alex");
        assertTrue(w.applyCommand(0, "shipstarter"));
        assertTrue(w.applyCommand(0, "orbit:0,10,120,0,0,0,0.3"));
        w.players().get(0).career.earn(1000);
        return w;
    }

    private static void advanceOrbit(SandboxWorld w, float seconds) {
        float left = seconds;
        while (left > 0f) {
            float step = Math.min(0.2f, left);
            w.stepOrbit(step);
            left -= step;
        }
    }

    private static Traffic.Contact contactOf(SandboxWorld w, Traffic.Kind kind) {
        for (Traffic.Contact c : w.trafficForPlayer(0)) {
            if (c.kind == kind) {
                return c;
            }
        }
        throw new AssertionError("missing contact " + kind);
    }

    @Test
    void contactsAreDeterministicSeededAndCoverEveryRole() {
        Universe u = Universe.fromSeed(1867L);
        List<Traffic.Contact> a = Traffic.contactsFor(u, 0, 0, 1867L);
        List<Traffic.Contact> b = Traffic.contactsFor(u, 0, 0, 1867L);
        assertEquals(Traffic.CONTACT_COUNT, a.size());
        Set<Traffic.Kind> kinds = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (int i = 0; i < a.size(); i++) {
            Traffic.Contact c = a.get(i);
            Traffic.Contact d = b.get(i);
            assertEquals(c.id, d.id);
            assertEquals(c.kind, d.kind);
            assertEquals(c.name, d.name);
            assertEquals(c.callSign, d.callSign);
            assertEquals(c.goods, d.goods);
            assertEquals(c.basePrice, d.basePrice);
            assertTrue(kinds.add(c.kind));
            assertTrue(names.add(c.name), "names are unique within a lane");
            assertEquals(c.kind.faction, c.faction);
            assertNotNull(c.primaryAction());
            assertEquals(c.id, c.kind.ordinal() + 1);
            if (c.kind == Traffic.Kind.TRADER || c.kind == Traffic.Kind.SMUGGLER) {
                assertNotNull(c.goods);
            }
            if (c.kind == Traffic.Kind.TRADER) {
                assertTrue(!Market.isContraband(c.goods), "traders sell legal cargo only");
                assertEquals(2, c.itemCount);
            }
            if (c.kind == Traffic.Kind.MINER) {
                assertTrue(c.goods.category == Item.Category.RAW, "miners sell raw ore");
                assertEquals(3, c.itemCount);
            }
            if (c.kind == Traffic.Kind.SMUGGLER) {
                assertTrue(Market.isContraband(c.goods), "smugglers sell contraband");
                assertEquals(1, c.itemCount);
            }
            if (c.kind == Traffic.Kind.RAIDER) {
                assertEquals(Traffic.Action.PAY_TOLL, c.primaryAction());
                assertEquals(Traffic.Action.DEFY, c.altAction());
                assertNull(c.goods);
            }
            assertNotNull(c.blueprint());
            assertTrue(c.blueprint().moduleCount() > 0);
        }
        assertEquals(Traffic.CONTACT_COUNT, kinds.size());
        // Different location or seed changes the lane's callsigns/names/goods but stays deterministic.
        List<Traffic.Contact> otherPlanet = Traffic.contactsFor(u, 0, 1, 1867L);
        boolean differs = false;
        for (int i = 0; i < otherPlanet.size(); i++) {
            differs |= !otherPlanet.get(i).name.equals(a.get(i).name) || otherPlanet.get(i).basePrice != a.get(i).basePrice;
        }
        assertTrue(differs, "lane traffic varies by body");
        // Pose is a deterministic orbit lane with a finite tangent heading.
        float[] p0 = new float[4], p1 = new float[4], p2 = new float[4];
        Traffic.orbitPose(a.get(0), 0f, p0);
        Traffic.orbitPose(a.get(0), 10f, p1);
        Traffic.orbitPose(a.get(0), 0f, p2);
        assertArrayEquals(p0, p2);
        assertFalse(Math.abs(p0[0] - p1[0]) < 1e-3f && Math.abs(p0[2] - p1[2]) < 1e-3f, "contact moves along its lane");
        assertTrue(Float.isFinite(p0[3]));
        assertTrue(Math.abs(Math.sqrt((p0[0] - SandboxWorld.ORBIT_STATION_X) * (p0[0] - SandboxWorld.ORBIT_STATION_X)
                + (p0[2] - SandboxWorld.ORBIT_STATION_Z) * (p0[2] - SandboxWorld.ORBIT_STATION_Z)) - a.get(0).radius) < 1e-2f);
        assertTrue(Traffic.Action.parse("buy_ore") == Traffic.Action.BUY_ORE);
        assertNull(Traffic.Action.parse("nope"));
    }

    private static void assertArrayEquals(float[] a, float[] b) {
        assertEquals(a.length, b.length);
        for (int i = 0; i < a.length; i++) {
            assertEquals(a[i], b[i], 1e-5f);
        }
    }

    @Test
    void hailingRequiresPilotingAnOrbitingShipInRange() {
        SandboxWorld w = new SandboxWorld("Hail Test", 1867L, true);
        w.hostId = 0;
        w.join(0, "Alex");
        assertEquals("Launch to orbit first", w.hailBlockReason(0, 1));
        assertFalse(w.hailTraffic(0, 1, Traffic.Action.TRADE));
        assertTrue(w.applyCommand(0, "shipstarter"));
        assertTrue(w.applyCommand(0, "orbit:0,10,120,0,0,0,0.3"));
        assertNull(w.hailBlockReason(0, 1));
        assertEquals("Unknown contact", w.hailBlockReason(0, 99));
        // Walking the deck gives up the helm and the comms channel.
        assertTrue(w.applyCommand(0, "interior:0,-2.5,0,0"));
        assertEquals("Take the pilot seat to hail", w.hailBlockReason(0, 1));
        assertTrue(w.applyCommand(0, "pilot"));
        // Far side of the arena is outside the comms envelope.
        assertTrue(w.applyCommand(0, "orbit:2500,10,500,0,0,0,0.3"));
        String block = w.hailBlockReason(0, 1);
        assertNotNull(block);
        assertTrue(block.startsWith("OUT OF COMMS RANGE"), block);
        // Back in range: invalid actions are rejected without spending a cooldown.
        assertTrue(w.applyCommand(0, "orbit:0,10,120,0,0,0,0.3"));
        assertFalse(w.hailTraffic(0, 1, Traffic.Action.DEFY));
        assertEquals(0f, w.trafficCooldown(0, 1));
    }

    @Test
    void traderSellsLegalCargoWithCargoAndCreditChecks() {
        SandboxWorld w = orbitWorld();
        SandboxWorld.Player p = w.players().get(0);
        Traffic.Contact trader = contactOf(w, Traffic.Kind.TRADER);
        int price = w.trafficPrice(0, trader.id);
        assertEquals(2 * Market.buyPrice(w, 0, 0, 0, trader.goods), price);
        int credits = p.career.credits;
        int rep = p.career.rep(Faction.FREE_TRADERS);
        assertTrue(w.applyCommand(0, "hail:" + trader.id + ",trade"));
        assertEquals(credits - price, p.career.credits);
        assertEquals(2, p.countItem(trader.goods));
        assertEquals(rep + 1, p.career.rep(Faction.FREE_TRADERS));
        assertTrue(w.trafficMessage(0).startsWith("TRADED: +2 "), w.trafficMessage(0));
        assertTrue(w.trafficCooldown(0, trader.id) > 0f);
        // Cooldown blocks immediate repeats.
        assertEquals(1, w.trafficCooldown(0, trader.id) > 0f ? 1 : 0);
        String busy = w.hailBlockReason(0, trader.id);
        assertNotNull(busy);
        assertTrue(busy.startsWith("CHANNEL BUSY"), busy);
        assertFalse(w.hailTraffic(0, trader.id, Traffic.Action.TRADE));
        assertTrue(w.trafficMessage(0).startsWith("CHANNEL BUSY"));
        // Once the orbit clock clears the cooldown, an empty wallet is rejected with a reason.
        advanceOrbit(w, SandboxWorld.TRAFFIC_COOLDOWN + 1f);
        assertEquals(0f, w.trafficCooldown(0, trader.id));
        p.career.credits = 0;
        assertFalse(w.hailTraffic(0, trader.id, Traffic.Action.TRADE));
        assertTrue(w.trafficMessage(0).startsWith("REJECTED - NEED"), w.trafficMessage(0));
        // Full trade hold is also rejected.
        p.career.credits = 10000;
        for (int i = 0; i < w.cargoCapacity(0) + 2; i++) {
            p.addItem(Item.COOLANT, 1);
        }
        assertFalse(w.hailTraffic(0, trader.id, Traffic.Action.TRADE));
        assertTrue(w.trafficMessage(0).contains("CARGO HOLD FULL"), w.trafficMessage(0));
    }

    @Test
    void patrolRunsVoluntaryScanWithCleanStandingAndContrabandConsequences() {
        SandboxWorld w = orbitWorld();
        SandboxWorld.Player p = w.players().get(0);
        Traffic.Contact patrol = contactOf(w, Traffic.Kind.PATROL);
        int repBefore = p.career.rep(Faction.HELIOS_AUTHORITY);
        assertTrue(w.hailTraffic(0, patrol.id, Traffic.Action.SCAN));
        assertEquals(CareerState.ScanResult.CLEAN, p.career.lastScanResult);
        assertTrue(w.trafficMessage(0).startsWith("PATROL SCAN: CHECKPOINT CLEAR"), w.trafficMessage(0));
        assertEquals(repBefore + 2, p.career.rep(Faction.HELIOS_AUTHORITY));
        assertEquals(0, w.trafficPrice(0, patrol.id));
        // Contraband aboard: the scan is deterministic and either confiscates or lets it slip.
        advanceOrbit(w, SandboxWorld.TRAFFIC_COOLDOWN + 1f);
        p.career.credits = 500;
        p.addItem(Item.SPICE, 2);
        assertTrue(w.hailTraffic(0, patrol.id, Traffic.Action.SCAN));
        assertTrue(p.career.lastScanResult == CareerState.ScanResult.CAUGHT
                || p.career.lastScanResult == CareerState.ScanResult.PASSED);
        assertTrue(w.trafficMessage(0).startsWith("PATROL SCAN: "), w.trafficMessage(0));
        if (p.career.lastScanResult == CareerState.ScanResult.CAUGHT) {
            assertEquals(0, p.countItem(Item.SPICE));
            assertEquals(500 - 2 * SandboxWorld.SCAN_FINE_PER_UNIT, p.career.credits);
        } else {
            assertEquals(2, p.countItem(Item.SPICE));
        }
    }

    @Test
    void minerAndSmugglerSellTheirGoodsThroughTheCommsChannel() {
        SandboxWorld w = orbitWorld();
        SandboxWorld.Player p = w.players().get(0);
        Traffic.Contact miner = contactOf(w, Traffic.Kind.MINER);
        Traffic.Contact smuggler = contactOf(w, Traffic.Kind.SMUGGLER);
        int minerPrice = w.trafficPrice(0, miner.id);
        assertEquals(miner.basePrice, minerPrice);
        int credits = p.career.credits;
        int rawBefore = p.countItem(miner.goods);
        assertTrue(w.hailTraffic(0, miner.id, Traffic.Action.BUY_ORE));
        assertEquals(credits - minerPrice, p.career.credits);
        assertEquals(rawBefore + 3, p.countItem(miner.goods));
        assertTrue(w.trafficMessage(0).startsWith("BOUGHT: +3 "), w.trafficMessage(0));
        // Smuggler deal needs a cargo slot and credits; the contraband shows up in scan risk.
        int smugglerPrice = w.trafficPrice(0, smuggler.id);
        assertEquals(smuggler.basePrice, smugglerPrice);
        credits = p.career.credits;
        int contrabandBefore = p.countItem(smuggler.goods);
        assertTrue(w.hailTraffic(0, smuggler.id, Traffic.Action.BUY_CONTRABAND));
        assertEquals(credits - smugglerPrice, p.career.credits);
        assertEquals(contrabandBefore + 1, p.countItem(smuggler.goods));
        assertTrue(w.trafficMessage(0).contains("SCAN RISK UP"), w.trafficMessage(0));
        assertTrue(w.inspectionChance(0) > 0f);
        // Insufficient credits is reported without taking anything.
        advanceOrbit(w, SandboxWorld.TRAFFIC_COOLDOWN + 1f);
        p.career.credits = 1;
        assertFalse(w.hailTraffic(0, miner.id, Traffic.Action.BUY_ORE));
        assertTrue(w.trafficMessage(0).startsWith("REJECTED - NEED"), w.trafficMessage(0));
        assertEquals(1, p.career.credits);
    }

    @Test
    void raiderTollOrDefyLaunchesAmbushWithKillBounty() {
        SandboxWorld w = orbitWorld();
        SandboxWorld.Player p = w.players().get(0);
        Traffic.Contact raider = contactOf(w, Traffic.Kind.RAIDER);
        int toll = w.trafficPrice(0, raider.id);
        assertEquals(raider.basePrice, toll);
        int credits = p.career.credits;
        int rep = p.career.rep(Faction.BLACKWAKE);
        assertTrue(w.applyCommand(0, "hail:" + raider.id + ",pay_toll"));
        assertEquals(credits - toll, p.career.credits);
        assertEquals(rep + 1, p.career.rep(Faction.BLACKWAKE));
        assertTrue(w.trafficMessage(0).startsWith("TOLL PAID"), w.trafficMessage(0));
        assertEquals(SandboxWorld.TRAFFIC_TOLL_COOLDOWN, w.trafficCooldown(0, raider.id), 1e-4f);
        assertEquals(0f, w.trafficAmbushTimer(0));
        // Defying after cooldown scrambles every corsair and turns kills into bounty credits.
        advanceOrbit(w, SandboxWorld.TRAFFIC_TOLL_COOLDOWN + 1f);
        for (SandboxWorld.OrbitRaider r : w.orbitRaiders().values()) {
            r.alive = false;
            r.hp = 0f;
            r.respawnTimer = 99f;
        }
        int authorityBefore = p.career.rep(Faction.HELIOS_AUTHORITY);
        assertTrue(w.hailTraffic(0, raider.id, Traffic.Action.DEFY));
        assertEquals(SandboxWorld.TRAFFIC_AMBUSH_SECONDS, w.trafficAmbushTimer(0), 1e-4f);
        assertTrue(w.trafficMessage(0).startsWith("CORSAIRS SCRAMBLED"), w.trafficMessage(0));
        assertEquals(authorityBefore + 3, p.career.rep(Faction.HELIOS_AUTHORITY));
        for (SandboxWorld.OrbitRaider r : w.orbitRaiders().values()) {
            assertTrue(r.alive, "all corsairs scrambled");
            assertEquals(r.maxHp, r.hp, 1e-4f);
            assertEquals(0f, r.respawnTimer);
        }
        int beforeKill = p.career.credits;
        int targetId = w.orbitRaiders().keySet().iterator().next();
        assertTrue(w.applyOrbitHit(0, targetId, 500f));
        assertEquals(beforeKill + SandboxWorld.TRAFFIC_AMBUSH_KILL_CREDITS, p.career.credits);
        assertTrue(w.log().stream().anyMatch(l -> l.startsWith("ambushkill:0:" + targetId + ":")));
        // Ambush and cooldown expire on the shared orbit clock.
        advanceOrbit(w, SandboxWorld.TRAFFIC_AMBUSH_SECONDS + 1f);
        assertEquals(0f, w.trafficAmbushTimer(0));
        assertEquals(0f, w.trafficCooldown(0, raider.id));
        // With no credits the toll is rejected and no cooldown is consumed.
        p.career.credits = 0;
        assertFalse(w.hailTraffic(0, raider.id, Traffic.Action.PAY_TOLL));
        assertTrue(w.trafficMessage(0).startsWith("REJECTED - NEED"), w.trafficMessage(0));
        assertEquals(0f, w.trafficCooldown(0, raider.id));
    }

    @Test
    void transientTrafficStateRoundTripsThroughSharedSnapshots() {
        SandboxWorld w = orbitWorld();
        Traffic.Contact trader = contactOf(w, Traffic.Kind.TRADER);
        Traffic.Contact raider = contactOf(w, Traffic.Kind.RAIDER);
        assertTrue(w.hailTraffic(0, trader.id, Traffic.Action.TRADE));
        assertTrue(w.hailTraffic(0, raider.id, Traffic.Action.DEFY));
        float traderCd = w.trafficCooldown(0, trader.id);
        float raiderCd = w.trafficCooldown(0, raider.id);
        assertTrue(traderCd > 0f && raiderCd > traderCd);
        String saved = w.save();
        assertTrue(saved.contains("J|0|"), "ambush + message row present");
        assertTrue(saved.contains("X|0:0:0:"), "cooldown rows present");
        SandboxWorld loaded = SandboxWorld.load(saved);
        assertEquals(saved, loaded.save(), "v1.1 traffic snapshot round-trip is deterministic");
        assertEquals(w.trafficMessage(0), loaded.trafficMessage(0));
        assertEquals(traderCd, loaded.trafficCooldown(0, trader.id), 1e-4f);
        assertEquals(raiderCd, loaded.trafficCooldown(0, raider.id), 1e-4f);
        assertEquals(SandboxWorld.TRAFFIC_AMBUSH_SECONDS, loaded.trafficAmbushTimer(0), 1e-4f);
        advanceOrbit(loaded, 1f);
        assertEquals(traderCd - 1f, loaded.trafficCooldown(0, trader.id), 1e-3f);
        assertEquals(SandboxWorld.TRAFFIC_AMBUSH_SECONDS - 1f, loaded.trafficAmbushTimer(0), 1e-3f);
        // Legacy snapshots without J|/X| rows simply start with a clear channel.
        StringBuilder legacy = new StringBuilder();
        for (String line : saved.split("\n")) {
            if (!line.startsWith("J|") && !line.startsWith("X|")) {
                legacy.append(line).append('\n');
            }
        }
        SandboxWorld old = SandboxWorld.load(legacy.toString());
        assertEquals("", old.trafficMessage(0));
        assertEquals(0f, old.trafficCooldown(0, trader.id));
        assertEquals(0f, old.trafficAmbushTimer(0));
    }
}
