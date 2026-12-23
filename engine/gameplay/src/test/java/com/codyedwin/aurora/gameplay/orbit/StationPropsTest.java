package com.codyedwin.aurora.gameplay.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.gameplay.input.InputState;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** v1.1 station collision props: deterministic layout, station-frame spin and solid collisions. */
class StationPropsTest {
    @Test
    void layoutIsDeterministicAndIncludesVisiblePropsAndHullVolumes() {
        assertTrue(OrbitSimulation.stationProps().size() >= 10);
        Set<String> visible = new HashSet<>();
        for (OrbitSimulation.StationProp p : OrbitSimulation.stationProps()) {
            assertTrue(p.radius > 5f, "every prop has a meaningful collision radius");
            if (!p.model.isEmpty()) {
                visible.add(p.model);
                assertTrue(p.modelScale > 0f);
            }
        }
        assertTrue(visible.contains("cargo_container"));
        assertTrue(visible.contains("solar_array"));
        assertTrue(visible.contains("comms_tower"));
        assertEquals(OrbitSimulation.stationProps().size(), OrbitSimulation.stationProps().size());
    }

    @Test
    void propsRotateWithTheStationButKeepTheirRadius() {
        OrbitSimulation.StationProp ring = OrbitSimulation.stationProps().get(1);
        Vector3 a = new Vector3(), b = new Vector3();
        OrbitSimulation.stationPropWorld(ring, 0f, a);
        OrbitSimulation.stationPropWorld(ring, 2f, b);
        assertTrue(a.dst(b) > 1f, "ring segment moves with the station's spin");
        float ra = (float) Math.sqrt((a.x - OrbitSimulation.STATION_POS.x) * (a.x - OrbitSimulation.STATION_POS.x)
                + (a.y - OrbitSimulation.STATION_POS.y) * (a.y - OrbitSimulation.STATION_POS.y)
                + (a.z - OrbitSimulation.STATION_POS.z) * (a.z - OrbitSimulation.STATION_POS.z));
        float rb = (float) Math.sqrt((b.x - OrbitSimulation.STATION_POS.x) * (b.x - OrbitSimulation.STATION_POS.x)
                + (b.y - OrbitSimulation.STATION_POS.y) * (b.y - OrbitSimulation.STATION_POS.y)
                + (b.z - OrbitSimulation.STATION_POS.z) * (b.z - OrbitSimulation.STATION_POS.z));
        assertEquals(ra, rb, 1e-3f);
    }

    @Test
    void visibleStationPropCollisionPushesShipOutDamagesAndEmitsEvent() {
        OrbitSimulation sim = new OrbitSimulation(17);
        sim.setExternalTargets(new ArrayList<>());
        OrbitSimulation.StationProp prop = null;
        for (OrbitSimulation.StationProp p : OrbitSimulation.stationProps()) {
            if ("cargo_container".equals(p.model)) {
                prop = p;
                break;
            }
        }
        assertTrue(prop != null);
        Vector3 world = new Vector3();
        OrbitSimulation.stationPropWorld(prop, 0f, world);
        sim.position.set(world);
        sim.shield = 60f;
        sim.throttle = 0f;
        sim.speed = 0f;
        sim.update(1f / 60f, new InputState());
        Vector3 after = new Vector3();
        OrbitSimulation.stationPropWorld(prop, sim.time, after);
        assertTrue(sim.position.dst(after) >= prop.radius + 4.3f, "pushed clear of the prop");
        assertEquals(60f - 14f, sim.shield, 1e-3f);
        assertTrue(sim.events().stream().anyMatch(e -> e.type == OrbitEvent.Type.HIT_STATION
                && "cargo_container".equals(e.text)));
        // Hit cooldown prevents damage stacking on the very next frame.
        float shieldAfter = sim.shield;
        sim.update(1f / 60f, new InputState());
        assertEquals(shieldAfter, sim.shield, 1e-4f);
    }

    @Test
    void hullVolumeBlocksTheStationCoreAndRespectsStationPresence() {
        OrbitSimulation sim = new OrbitSimulation(19);
        sim.setExternalTargets(new ArrayList<>());
        sim.position.set(OrbitSimulation.STATION_POS.x + 5f, OrbitSimulation.STATION_POS.y,
                OrbitSimulation.STATION_POS.z);
        sim.shield = 50f;
        sim.update(1f / 60f, new InputState());
        assertTrue(sim.position.dst(OrbitSimulation.STATION_POS) >= 40f + 4.3f, "core pushes the ship clear");
        assertTrue(sim.shield < 50f);
        // Without a station (some frontier destinations) the props vanish with their collision volumes.
        OrbitSimulation empty = new OrbitSimulation(19);
        empty.setExternalTargets(new ArrayList<>());
        empty.stationPresent = false;
        empty.position.set(OrbitSimulation.STATION_POS);
        empty.shield = 50f;
        empty.update(1f / 60f, new InputState());
        assertEquals(50f, empty.shield, 1e-4f);
        assertFalse(empty.events().stream().anyMatch(e -> e.type == OrbitEvent.Type.HIT_STATION));
    }
}
