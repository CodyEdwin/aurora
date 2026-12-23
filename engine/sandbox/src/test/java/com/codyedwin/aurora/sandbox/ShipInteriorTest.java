package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShipInteriorTest {
    private static ShipBlueprint expandedShip() {
        ShipBlueprint bp = ShipBlueprint.starterShip();
        bp.place(0, -1, 0, ShipModule.CARGO, null, true);
        bp.place(2, 0, 0, ShipModule.HULL, null, true); // connect cargo bay to the frame
        return bp;
    }

    @Test
    void layoutDerivesRoomsFromInstalledModules() {
        ShipInteriorLayout starter = ShipInteriorLayout.fromBlueprint(ShipBlueprint.starterShip());
        assertTrue(starter.hasRoom(ShipInteriorLayout.RoomId.COCKPIT));
        assertTrue(starter.hasRoom(ShipInteriorLayout.RoomId.ENGINEERING), "engine + reactor");
        assertTrue(starter.hasRoom(ShipInteriorLayout.RoomId.CREW), "hull + systems");
        assertFalse(starter.hasRoom(ShipInteriorLayout.RoomId.CARGO), "no cargo module fitted");
        assertTrue(starter.windowCount() >= 3, "canopy + engineering + cabin windows");
        assertNotNull(starter.room(ShipInteriorLayout.RoomId.ENGINEERING).stations.stream()
                .filter(s -> s.kind == ShipInteriorLayout.StationKind.REACTOR).findFirst().orElse(null));

        ShipInteriorLayout expanded = ShipInteriorLayout.fromBlueprint(expandedShip());
        assertTrue(expanded.hasRoom(ShipInteriorLayout.RoomId.CARGO));
        assertTrue(expanded.hasRoom(ShipInteriorLayout.RoomId.CREW));
        assertTrue(expanded.hasRoom(ShipInteriorLayout.RoomId.ENGINEERING));
        assertTrue(expanded.windowCount() >= 4);

        // A bare cockpit-only hull still yields a flyable, walkable cockpit.
        ShipBlueprint bare = new ShipBlueprint();
        bare.place(0, 0, 0, ShipModule.COCKPIT, null, true);
        bare.place(0, 0, -1, ShipModule.ENGINE, null, true);
        ShipInteriorLayout tiny = ShipInteriorLayout.fromBlueprint(bare);
        assertTrue(tiny.hasRoom(ShipInteriorLayout.RoomId.COCKPIT));
        assertTrue(tiny.hasRoom(ShipInteriorLayout.RoomId.ENGINEERING), "fitted engine opens the engineering bay");
        assertFalse(tiny.hasRoom(ShipInteriorLayout.RoomId.CARGO));
        assertFalse(tiny.hasRoom(ShipInteriorLayout.RoomId.CREW));
        assertFalse(tiny.hasRoom(ShipInteriorLayout.RoomId.COCKPIT) && tiny.rooms.size() > 2);
        assertTrue(tiny.canStand(tiny.standX, tiny.standZ));
    }

    @Test
    void layoutIsDeterministicAndStationsAreFlavoured() {
        ShipInteriorLayout a = ShipInteriorLayout.fromBlueprint(expandedShip());
        ShipInteriorLayout b = ShipInteriorLayout.fromBlueprint(expandedShip());
        assertEquals(a.rooms.size(), b.rooms.size());
        assertEquals(a.windowCount(), b.windowCount());
        assertEquals(a.walkRects.size(), b.walkRects.size());
        for (int i = 0; i < a.rooms.size(); i++) {
            ShipInteriorLayout.Room ra = a.rooms.get(i), rb = b.rooms.get(i);
            assertEquals(ra.id, rb.id);
            assertEquals(ra.stations.size(), rb.stations.size());
            assertEquals(ra.windows.size(), rb.windows.size());
            assertFalse(ra.id.flavour.isBlank());
            assertFalse(ra.id.title.isBlank());
            for (int s = 0; s < ra.stations.size(); s++) {
                assertEquals(ra.stations.get(s).id, rb.stations.get(s).id);
                assertEquals(ra.stations.get(s).x, rb.stations.get(s).x);
                assertEquals(ra.stations.get(s).z, rb.stations.get(s).z);
                assertFalse(ra.stations.get(s).label.isBlank());
            }
            for (int w = 0; w < ra.windows.size(); w++) {
                assertEquals(ra.windows.get(w).wall, rb.windows.get(w).wall);
                assertEquals(ra.windows.get(w).plane, rb.windows.get(w).plane);
                assertTrue(ra.windows.get(w).width > 0.5f);
                assertTrue(ra.windows.get(w).height > 0.5f);
            }
        }
        // Room lookup classifies points into their named rooms; outside points clamp onto the deck.
        assertEquals(ShipInteriorLayout.RoomId.COCKPIT, a.roomAt(0f, -4f));
        assertEquals(ShipInteriorLayout.RoomId.CREW, a.roomAt(-4f, 3f));
        assertEquals(ShipInteriorLayout.RoomId.CARGO, a.roomAt(4f, 3f));
        assertEquals(ShipInteriorLayout.RoomId.ENGINEERING, a.roomAt(0f, 9f));
        assertFalse(a.canStand(50f, 50f));
        float[] clamped = a.clamp(50f, 50f);
        assertTrue(a.canStand(clamped[0], clamped[1]));
        assertNotNull(a.nearestStation(a.standX, a.standZ, 3f));
        assertNull(a.nearestStation(4f, 3f, 0.2f));
    }

    @Test
    void walkerWalksThroughDoorwaysAndSlidesAlongWalls() {
        ShipInteriorLayout layout = ShipInteriorLayout.fromBlueprint(expandedShip());
        InteriorWalker walker = new InteriorWalker(layout);
        assertEquals(ShipInteriorLayout.RoomId.COCKPIT, walker.room);
        assertTrue(layout.canStand(walker.x, walker.z));

        // Turn around (yaw 180 -> forward = +Z) and walk aft down the corridor into engineering.
        walker.setPose(0f, -2.55f, 180f, 0f);
        for (int i = 0; i < 240; i++) {
            walker.update(1f / 30f, 1f, 0f, 0f, 0f, false);
        }
        assertEquals(ShipInteriorLayout.RoomId.ENGINEERING, walker.room);
        assertTrue(walker.z > 8f, "walker crossed the cockpit door and corridor into engineering, z=" + walker.z);
        assertTrue(walker.z <= ShipInteriorLayout.ENGINEERING_RECT.z1 - ShipInteriorLayout.WALK_RADIUS + 1e-3f);

        // Strafe port through the crew doorway at z ~ 3.1.
        walker.setPose(0f, 3.1f, 0f, 0f);
        for (int i = 0; i < 90; i++) {
            walker.update(1f / 30f, 0f, -1f, 0f, 0f, false);
        }
        assertEquals(ShipInteriorLayout.RoomId.CREW, walker.room);
        assertTrue(walker.x < -1.3f, "walker entered the crew cabin, x=" + walker.x);

        // Strafe starboard through the cargo doorway at z ~ 3.2.
        walker.setPose(0f, 3.2f, 0f, 0f);
        for (int i = 0; i < 120; i++) {
            walker.update(1f / 30f, 0f, 1f, 0f, 0f, false);
        }
        assertEquals(ShipInteriorLayout.RoomId.CARGO, walker.room);
        assertTrue(walker.x > 1.3f, "walker entered the cargo hold, x=" + walker.x);

        // Solid wall: in the corridor at z=1.0 walking starboard stops at the wall (no doorway there).
        walker.setPose(0f, 1.0f, 0f, 0f);
        for (int i = 0; i < 90; i++) {
            walker.update(1f / 30f, 0f, 1f, 0f, 0f, false);
        }
        assertTrue(walker.x <= ShipInteriorLayout.CORRIDOR_RECT.x1 - ShipInteriorLayout.WALK_RADIUS + 1e-3f,
                "wall stopped the walker, x=" + walker.x);
        assertNotNull(layout.roomAt(walker.x, walker.z));

        // Sprint covers more distance than walking; look deltas rotate the view and clamp pitch.
        InteriorWalker a = new InteriorWalker(layout);
        InteriorWalker b = new InteriorWalker(layout);
        a.setPose(-4f, 3f, 0f, 0f);
        b.setPose(-4f, 3f, 0f, 0f);
        for (int i = 0; i < 20; i++) {
            a.update(1f / 30f, 1f, 0f, 0f, 0f, false);
            b.update(1f / 30f, 1f, 0f, 0f, 0f, true);
        }
        assertTrue(b.distanceWalked > a.distanceWalked);
        a.setPose(0f, 0f, 0f, 0f);
        a.update(1f / 30f, 0f, 0f, 0.05f, 5f, false);
        assertEquals(InteriorWalker.MAX_PITCH, a.pitchDeg, 1e-3f);
        assertTrue(a.yawDeg > 0f);
        // Invalid teleports are clamped back onto the walkable deck.
        a.setPose(100f, 100f, 0f, 0f);
        assertTrue(layout.canStand(a.x, a.z));
    }
}
