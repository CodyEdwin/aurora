package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class LivingShipWorldTest {
    private static SandboxWorld worldWithShips(String... names) {
        SandboxWorld w = new SandboxWorld("Living Ship Test", 1867L, true);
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

    private static String pose(float x, float y, float z, float yaw, float pitch, float roll, float thr) {
        return String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f", x, y, z, yaw, pitch, roll, thr);
    }

    @Test
    void npcVesselsAreDeterministicAndBlueprintDerived() {
        SandboxWorld w = new SandboxWorld();
        assertEquals(4, w.npcShips().size());
        assertEquals(2, w.npcShips().values().stream().filter(n -> n.trader).count());
        assertEquals(2, w.npcShips().values().stream().filter(n -> !n.trader).count());
        assertTrue(w.npcShips().get(1).trader);
        assertTrue(w.npcShips().get(3).aliveTarget());
        float[] a = new float[4], b = new float[4];
        SandboxWorld.orbitNpcPose(w.npcShips().get(1), 12f, a);
        SandboxWorld.orbitNpcPose(w.npcShips().get(1), 12f, b);
        assertEquals(a[0], b[0]);
        assertEquals(a[3], b[3]);
        float[] c = new float[4];
        SandboxWorld.orbitNpcPose(w.npcShips().get(1), 20f, c);
        assertTrue(Math.abs(a[0] - c[0]) + Math.abs(a[2] - c[2]) > 1f, "NPCs drift around the station");
        assertTrue(ShipBlueprint.raiderSkiff().isValid(), "commandeered raider skiff is flight-ready");
        assertTrue(ShipBlueprint.traderHauler().isValid(), "trader hauler is flight-ready");
        assertTrue(ShipInteriorLayout.fromBlueprint(ShipBlueprint.traderHauler()).hasRoom(ShipInteriorLayout.RoomId.CARGO));
        // Shared targets: raider NPCs are hittable and become captured at zero hull; traders are not targets.
        SandboxWorld world = worldWithShips("Alex");
        assertFalse(world.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + 1, 50f), "traders cannot be shot");
        assertTrue(world.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + 3, 50f));
        assertFalse(world.npcShips().get(3).captured);
        assertTrue(world.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + 3, 500f), "damage clamps to 200");
        assertTrue(world.npcShips().get(3).captured);
        assertEquals(0f, world.npcShips().get(3).hp, 1e-3f);
        assertTrue(world.npcShips().get(3).canCommandeer());
        assertFalse(world.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + 3, 10f), "captured raider ignores hits");
    }

    @Test
    void boardComeAboardGunnerAndLeaveFlowIsHostValidated() {
        SandboxWorld w = worldWithShips("Alex", "Blake");
        int alex = 0, blake = 1;
        assertTrue(w.applyCommand(alex, pose(0f, 20f, 100f, 0f, 0f, 0f, 0.4f)));
        assertTrue(w.applyCommand(blake, pose(30f, 20f, 100f, 0f, 0f, 0f, 0.4f)));
        SandboxWorld.Player ap = w.players().get(alex), bp = w.players().get(blake);
        assertEquals(SandboxWorld.Seat.PILOT, ap.seat);
        assertEquals(SandboxWorld.Seat.PILOT, bp.seat);
        assertTrue(w.isPilotingOwnShip(alex) && w.isPilotingOwnShip(blake));
        assertTrue(w.applyCommand(alex, "interior:0.4,2.6,10,0"), "interior walks own ship");
        assertTrue(ap.interior);
        assertEquals(SandboxWorld.Seat.PILOT, ap.seat);
        // Host clamps out-of-bounds interior poses to the walkable deck.
        assertTrue(w.applyCommand(alex, "interior:99,99,0,200"));
        ShipInteriorLayout layout = w.layoutAboard(ap);
        assertTrue(layout.canStand(ap.interiorX, ap.interiorZ));
        assertEquals(InteriorWalker.MAX_PITCH, ap.interiorPitchDeg, 1e-3f);
        assertTrue(w.applyCommand(alex, "pilot"));
        assertFalse(ap.interior);
        assertTrue(w.isPilotingOwnShip(alex));

        // Blake boards Alex's ship as a passenger.
        assertTrue(w.applyCommand(blake, "board:ship,0"));
        SandboxWorld.Ship alexShip = w.playerShip(alex);
        assertEquals(alexShip.id, bp.aboardShipId);
        assertEquals(SandboxWorld.Seat.PASSENGER, bp.seat);
        assertTrue(bp.interior);
        assertTrue(w.playerShip(blake).inOrbit, "guest's own ship keeps coasting in orbit");
        assertTrue(w.playersAboard(alexShip.id).size() == 2);
        // Guest cannot pilot or upload their own ship pose while aboard.
        assertFalse(w.applyCommand(blake, pose(999f, 0f, 0f, 0f, 0f, 0f, 1f)), "passenger cannot steer own ship");
        // Guest replicates interior walking on Alex's deck; host clamps to Alex's layout.
        assertTrue(w.applyCommand(blake, "interior:0.0,3.1,180,0"));
        assertTrue(w.layoutAboard(bp).canStand(bp.interiorX, bp.interiorZ));
        // A passenger can take the gunner seat at the console and step back out.
        assertTrue(w.applyCommand(blake, "sitgunner"));
        assertEquals(SandboxWorld.Seat.GUNNER, bp.seat);
        assertTrue(w.applyCommand(blake, "sitgunner"));
        assertEquals(SandboxWorld.Seat.PASSENGER, bp.seat);
        assertFalse(w.applyCommand(alex, "sitgunner"), "owner uses F/pilot, not the guest gunner toggle");
        // Owner promotes Blake to gunner; only the owner can assign crew seats.
        assertFalse(w.applyCommand(blake, "gunner:1"));
        assertTrue(w.applyCommand(alex, "gunner:1"));
        assertEquals(SandboxWorld.Seat.GUNNER, bp.seat);
        // Gunner fire: host checks range/cone/cooldown and derives damage from Alex's ship power.
        float[] raiderPose = new float[4];
        SandboxWorld.orbitRaiderPose(w.orbitRaiders().get(1), w.orbitTime, raiderPose);
        assertTrue(w.applyCommand(alex, pose(raiderPose[0], raiderPose[1], raiderPose[2] + 120f, 0f, 0f, 0f, 0.4f)));
        w.stepOrbit(0.05f);
        assertFalse(w.applyCommand(blake, "gunnerfire:0,0,1,1"), "aim vector away from target rejected");
        assertTrue(w.applyCommand(blake, "gunnerfire:0,0,-1,1"), "valid gunner volley accepted");
        float hpAfter = w.orbitRaiders().get(1).hp;
        assertTrue(hpAfter < 42f, "raider took damage, hp=" + hpAfter);
        assertFalse(w.applyCommand(blake, "gunnerfire:0,0,-1,1"), "cooldown enforced on host");
        w.stepOrbit(0.3f);
        assertTrue(w.applyCommand(blake, "gunnerfire:0,0,-1,1"));
        // Weapons offline with zero WPN pips rejects gunner fire.
        assertTrue(w.applyCommand(alex, "power:0,0,4,4"));
        w.stepOrbit(0.3f);
        assertFalse(w.applyCommand(blake, "gunnerfire:0,0,-1,1"), "0 WPN pips take weapons offline");
        assertTrue(w.applyCommand(alex, "power:2,2,2,2"));
        // Demote gunner -> passenger, then leave aboard back to own helm.
        assertTrue(w.applyCommand(alex, "gunner:1"));
        assertEquals(SandboxWorld.Seat.PASSENGER, bp.seat);
        assertFalse(w.applyCommand(alex, "leaveaboard"), "owner cannot leave own ship");
        assertTrue(w.applyCommand(blake, "leaveaboard"));
        assertEquals(SandboxWorld.Seat.PILOT, bp.seat);
        assertFalse(bp.interior);
        assertFalse(w.playersAboard(alexShip.id).contains(bp));
        // "Come aboard" invitation: owner brings a nearby pilot aboard; out of range rejected.
        assertTrue(w.applyCommand(blake, pose(60f, 20f, 100f, 0f, 0f, 0f, 0.4f)));
        assertTrue(w.applyCommand(alex, pose(0f, 20f, 100f, 0f, 0f, 0f, 0.4f)));
        assertTrue(w.applyCommand(alex, "comeaboard:1"));
        assertEquals(alexShip.id, bp.aboardShipId);
        assertEquals(SandboxWorld.Seat.PASSENGER, bp.seat);
        assertTrue(w.applyCommand(blake, "leaveaboard"));
        assertTrue(w.applyCommand(blake, pose(400f, 20f, 100f, 0f, 0f, 0f, 0.4f)));
        assertFalse(w.applyCommand(alex, "comeaboard:1"), "out of docking range");
        // Docking the owner's ship releases everyone aboard.
        assertTrue(w.applyCommand(blake, pose(30f, 20f, 100f, 0f, 0f, 0f, 0.4f)));
        assertTrue(w.applyCommand(blake, "board:ship,0"));
        assertTrue(w.applyCommand(alex, "orbitdock"));
        assertFalse(alexShip.inOrbit);
        assertEquals(SandboxWorld.Seat.NONE, ap.seat);
        assertEquals(alexShip.id == bp.aboardShipId, false);
        assertTrue(bp.seat == SandboxWorld.Seat.PILOT || bp.seat == SandboxWorld.Seat.NONE);
    }

    @Test
    void npcTradeBoardAndCommandeerFlow() {
        SandboxWorld w = worldWithShips("Alex");
        SandboxWorld.Player p = w.players().get(0);
        SandboxWorld.NpcShip trader = w.npcShips().get(1);
        float[] pose = w.npcPose(1);
        assertTrue(w.applyCommand(0, pose(pose[0] + 30f, pose[1], pose[2], 0f, 0f, 0f, 0.3f)));
        // Trade: need 3 cobalt ore for a hull plate; rejected when unaffordable, accepted when stocked.
        p.addItem(Item.COBALT_ORE, 2);
        assertFalse(w.applyCommand(0, "trade:1,hull_plate"));
        p.addItem(Item.COBALT_ORE, 1);
        assertTrue(w.applyCommand(0, "trade:1,hull_plate"));
        assertEquals(0, p.countItem(Item.COBALT_ORE));
        assertEquals(1, p.countItem(Item.HULL_PLATE));
        assertFalse(w.applyCommand(0, "trade:1,no_such_offer"));
        // Out of range trade rejected.
        assertTrue(w.applyCommand(0, pose(pose[0] + 300f, pose[1], pose[2], 0f, 0f, 0f, 0.3f)));
        p.addItem(Item.COBALT_ORE, 3);
        assertFalse(w.applyCommand(0, "trade:1,hull_plate"));
        // Board the trader and walk its cargo-room interior, then leave.
        assertTrue(w.applyCommand(0, pose(pose[0] + 30f, pose[1], pose[2], 0f, 0f, 0f, 0.3f)));
        assertTrue(w.applyCommand(0, "board:npc,1"));
        assertEquals(-trader.id, p.aboardShipId);
        assertTrue(p.interior);
        assertTrue(ShipInteriorLayout.fromBlueprint(trader.blueprint()).hasRoom(ShipInteriorLayout.RoomId.CARGO));
        assertTrue(w.applyCommand(0, "interior:4,3,90,0"));
        assertTrue(w.layoutAboard(p).canStand(p.interiorX, p.interiorZ));
        assertTrue(w.applyCommand(0, "leaveaboard"));
        assertEquals(SandboxWorld.Seat.PILOT, p.seat);
        // Commandeer requires a captured raider within dock range.
        SandboxWorld.NpcShip raider = w.npcShips().get(3);
        float[] rp = w.npcPose(3);
        assertTrue(w.applyCommand(0, pose(rp[0] + 20f, rp[1], rp[2], 0f, 0f, 0f, 0.3f)));
        assertFalse(w.applyCommand(0, "commandeer:3"), "uncaptured raider cannot be commandeered");
        assertTrue(w.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + 3, 500f));
        assertTrue(raider.captured);
        int oldShip = w.playerShip(0).id;
        assertTrue(w.applyCommand(0, "commandeer:3"));
        SandboxWorld.Ship captured = w.playerShip(0);
        assertNotEquals(oldShip, captured.id);
        assertEquals(0, captured.ownerId);
        assertTrue(captured.inOrbit);
        assertTrue(captured.blueprint.isValid());
        assertEquals(2, captured.blueprint.count(ShipModule.CANNON));
        assertEquals(rp[0], captured.x, 0.01f);
        assertEquals(captured.id, p.activeShipId);
        assertEquals(captured.id, p.aboardShipId);
        assertEquals(SandboxWorld.Seat.PILOT, p.seat);
        assertEquals(0, raider.commandeeredBy);
        assertFalse(w.applyCommand(0, "commandeer:3"), "raider already commandeered");
        assertFalse(w.applyCommand(0, "board:npc,3"), "commandeered raider is no longer an NPC stop");
    }

    @Test
    void powerCommandsAndSnapshotRoundTripStayBackwardCompatible() {
        SandboxWorld w = worldWithShips("Alex", "Blake");
        assertTrue(w.applyCommand(0, pose(12f, 34f, 56f, 45f, 2f, 0f, 0.6f)));
        assertTrue(w.applyCommand(1, pose(-20f, 14f, 80f, 10f, 0f, 0f, 0.4f)));
        SandboxWorld.Ship ship = w.playerShip(0);
        assertEquals(8, ship.power().capacity());
        assertTrue(w.applyCommand(0, "power:3,2,2,1"));
        assertEquals(3, ship.power().pips(ShipPower.Channel.ENG));
        assertEquals(1, ship.power().pips(ShipPower.Channel.GRAV));
        assertFalse(w.applyCommand(0, "power:4,2,2,1"), "would exceed capacity");
        assertFalse(w.applyCommand(0, "power:-1,2,2,2"));
        assertFalse(w.applyCommand(0, "power:5,0,0,0"));
        assertFalse(w.applyCommand(0, "power:a,b,c,d"));
        // Adding a second reactor (creative build; free cell) raises capacity; pips survive.
        SandboxWorld.Player p = w.players().get(0);
        assertTrue(w.applyCommand(0, "build:2,0,0,POWER"));
        assertTrue(ship.power().capacity() > 8);
        assertTrue(w.applyCommand(0, "power:4,2,2,2"));
        // Interior + aboard state for a multi-crew snapshot.
        assertTrue(w.applyCommand(0, "interior:0.2,2.4,15,5"));
        assertTrue(w.applyCommand(1, "board:ship,0"));
        assertTrue(w.applyCommand(0, "gunner:1"));
        assertTrue(w.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + 4, 100f));
        String saved = w.save();
        assertTrue(saved.contains("A|"));
        assertTrue(saved.contains("W|"));
        assertTrue(saved.contains("N|"));
        SandboxWorld loaded = SandboxWorld.load(saved);
        SandboxWorld.Ship ls = loaded.playerShip(0);
        assertNotNull(ls);
        assertEquals(ship.id, ls.id);
        assertEquals(4, ls.power().pips(ShipPower.Channel.ENG));
        assertEquals(2, ls.power().pips(ShipPower.Channel.GRAV));
        SandboxWorld.Player lp0 = loaded.players().get(0);
        assertTrue(lp0.interior);
        assertEquals(0.2f, lp0.interiorX, 1e-4f);
        assertEquals(15f, lp0.interiorYawDeg, 1e-4f);
        SandboxWorld.Player lp1 = loaded.players().get(1);
        assertEquals(SandboxWorld.Seat.GUNNER, lp1.seat);
        assertEquals(ls.id, lp1.aboardShipId);
        assertEquals(20f, loaded.npcShips().get(4).hp, 1e-3f);
        assertTrue(loaded.playerShip(1) != null && loaded.playerShip(1).inOrbit);
        // Legacy v0.6 format: strip every v0.7 row and verify defaults + lazy NPCs.
        StringBuilder legacy = new StringBuilder();
        for (String line : saved.split("\n")) {
            if (line.startsWith("A|") || line.startsWith("W|") || line.startsWith("N|")) {
                continue;
            }
            legacy.append(line).append('\n');
        }
        SandboxWorld old = SandboxWorld.load(legacy.toString());
        SandboxWorld.Player op = old.players().get(0);
        assertEquals(0, op.aboardShipId);
        assertFalse(op.interior);
        assertEquals(SandboxWorld.Seat.NONE, op.seat);
        assertEquals(old.playerShip(0).id, op.activeShipId);
        assertTrue(old.playerShip(0).inOrbit);
        assertEquals(2, old.playerShip(0).power().pips(ShipPower.Channel.ENG));
        assertEquals(4, old.npcShips().size());
        assertEquals(old.npcShips().get(3).maxHp, old.npcShips().get(3).hp, 1e-3f);
        assertFalse(old.npcShips().get(3).captured);
        // prepareForHost lands everything and clears crew/interior state.
        old.prepareForHost("Host");
        assertEquals(0, old.players().get(0).aboardShipId);
        assertEquals(SandboxWorld.Seat.NONE, old.players().get(0).seat);
        assertFalse(old.playerShip(0).inOrbit);
    }
}
