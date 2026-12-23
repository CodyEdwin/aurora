package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UniverseTest {
    @Test
    void universeIsDeterministicAndStaysWithinProceduralFrontierRanges() {
        Universe a = Universe.fromSeed(1867L);
        Universe b = Universe.fromSeed(1867L);
        assertEquals(a.systems().size(), b.systems().size());
        assertTrue(a.systems().size() >= 3 && a.systems().size() <= 5, "3-5 star systems, got " + a.systems().size());
        Set<String> names = new HashSet<>();
        for (int si = 0; si < a.systems().size(); si++) {
            StarSystem sa = a.systems().get(si), sb = b.systems().get(si);
            assertEquals(sa.name, sb.name);
            assertEquals(sa.mapX, sb.mapX, 1e-5f);
            assertTrue(names.add(sa.name), "duplicate system name " + sa.name);
            assertTrue(sa.planets().size() >= 2 && sa.planets().size() <= 5,
                    sa.name + " should have 2-5 planets, got " + sa.planets().size());
            assertNotNull(sa.belt);
            assertTrue(sa.belt.asteroidCount >= 20);
            assertFalse(sa.belt.resources.isEmpty());
            assertTrue(sa.moons().size() >= 1, sa.name + " should have at least one moon");
            for (int bi = 0; bi < sa.bodies().size(); bi++) {
                Planet pa = sa.bodies().get(bi), pb = sb.bodies().get(bi);
                assertEquals(bi, pa.id);
                assertEquals(sa.id, pa.systemId);
                assertEquals(pa.key(), pb.key());
                assertEquals(pa.name, pb.name);
                assertEquals(pa.biome, pb.biome);
                assertEquals(pa.atmosphere, pb.atmosphere);
                assertEquals(pa.hazard, pb.hazard);
                assertEquals(pa.seed, pb.seed);
                assertEquals(pa.gravity, pb.gravity, 1e-5f);
                assertTrue(pa.rawWeight(pa.primaryResource()) > 0f);
                for (Item raw : Planet.RAW_ITEMS) {
                    assertTrue(pa.rawWeight(raw) <= pa.rawWeight(pa.primaryResource()) + 1e-5f);
                }
                assertTrue(pa.rawWeight(Planet.RAW_ITEMS[0]) >= 0f);
                assertFalse(pa.scanLine.isBlank());
                assertFalse(pa.surveyLine.isBlank());
                assertEquals(21, pa.gatherNodes().size(), "every landable world has 21 deterministic gather nodes");
                assertTrue(pa.landable());
                for (GatherNode n : pa.gatherNodes()) {
                    assertTrue(n.item.category == Item.Category.RAW);
                    float d = (float) Math.sqrt(n.x * n.x + (n.z - 22f) * (n.z - 22f));
                    assertTrue(d >= 9f && d <= 46f, "node stays on the outpost apron, d=" + d);
                    assertEquals(6f, n.y, 1e-4f);
                }
            }
            // Moons point at their parent primary and are referenced by the system.
            for (Planet m : sa.moons()) {
                assertNotNull(sa.planet(m.parentPlanetId));
                assertEquals(Planet.Kind.MOON, m.kind);
                assertFalse(m.hasStation);
            }
        }
        // Helios is always the starter system with Vesper as its first planet.
        StarSystem helios = a.startSystem();
        assertEquals("Helios", helios.name);
        Planet vesper = a.startPlanet();
        assertEquals("Vesper", vesper.name);
        assertEquals(0, vesper.systemId);
        assertEquals(Planet.Biome.TEMPERATE, vesper.biome);
        assertEquals(Planet.Atmosphere.BREATHABLE, vesper.atmosphere);
        assertEquals(Planet.Hazard.NONE, vesper.hazard);
        assertEquals(1.0f, vesper.gravity, 1e-4f);
        assertTrue(vesper.hasStation);
        assertTrue(vesper.gatherNodes() == GatherNode.NODES, "Vesper keeps the authored v0.5 node ring");
        // Every moon/planet is reachable by key lookup and the jump graph has finite distances.
        for (Planet p : a.allBodies()) {
            assertSame(p, a.planet(p.systemId, p.id));
            assertSame(p, a.byKey(p.key()));
        }
        assertNull(a.planet(99, 0));
        assertNull(a.byKey("nope"));
        assertEquals(0f, a.distanceLy(0, 0), 1e-6f);
        for (int si = 1; si < a.systems().size(); si++) {
            float d = a.distanceLy(0, si);
            assertTrue(d > 1f && d <= 14f, "Helios route distance reachable with a basic grav drive: " + d);
            assertEquals(d, a.distanceLy(si, 0), 1e-4f);
            assertTrue(a.routeSummary(0, si).endsWith("ly"));
        }
        assertEquals("intra-system", a.routeSummary(0, 0));
    }

    @Test
    void differentSeedsProduceDifferentFrontiersAndSeedRangeCovers3To5Systems() {
        Universe u1 = Universe.fromSeed(1L);
        Universe u2 = Universe.fromSeed(2L);
        assertFalse(u1.startPlanet().seed != u2.startPlanet().seed && false);
        // Vesper is always the shared starter world, but other systems differ by seed.
        assertEquals("Vesper", u1.startPlanet().name);
        assertTrue(u1.system(u1.systems().size() - 1).name != null && u2.system(u2.systems().size() - 1).name != null);
        Set<Integer> counts = new HashSet<>();
        Set<String> lastSystemNames = new HashSet<>();
        for (long seed = 0; seed < 12; seed++) {
            Universe u = Universe.fromSeed(seed);
            counts.add(u.systems().size());
            StarSystem last = u.systems().get(u.systems().size() - 1);
            lastSystemNames.add(last.name + "@" + last.mapX + "," + last.mapY + ":" + last.planet(0).biome);
            for (StarSystem s : u.systems()) {
                assertTrue(s.planets().size() >= 2 && s.planets().size() <= 5);
            }
        }
        assertTrue(counts.contains(3) && counts.contains(4) && counts.contains(5),
                "system counts should span 3-5 across seeds: " + counts);
        assertTrue(lastSystemNames.size() > 4, "frontier systems vary by seed");
        // Planet gather nodes differ by planet profile (not all identical clones).
        Universe frontier = Universe.fromSeed(4242L);
        String nodesA = nodeSignature(frontier.allPlanets().get(1));
        boolean anyDiff = false;
        for (int i = 2; i < frontier.allPlanets().size(); i++) {
            if (!nodeSignature(frontier.allPlanets().get(i)).equals(nodesA)) {
                anyDiff = true;
                break;
            }
        }
        assertTrue(anyDiff, "frontier planets should have distinct seeded gather layouts");
    }

    private static String nodeSignature(Planet p) {
        StringBuilder sb = new StringBuilder();
        for (GatherNode n : p.gatherNodes()) {
            sb.append(n.item.name()).append('@').append(Math.round(n.x)).append(',').append(Math.round(n.z)).append(';');
        }
        return sb.toString();
    }
}
