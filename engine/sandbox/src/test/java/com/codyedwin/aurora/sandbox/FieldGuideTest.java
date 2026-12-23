package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** v1.0 Field Guide: derived onboarding checklist from fresh start to a complete frontier life. */
class FieldGuideTest {
    private static SandboxWorld world(boolean creative) {
        SandboxWorld w = new SandboxWorld("Guide Test", 1867L, creative);
        w.hostId = 0;
        w.join(0, "Alex");
        return w;
    }

    private static String pose(float x, float y, float z, float thr) {
        return String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,%.2f", x, y, z, thr);
    }

    private static void walkTo(SandboxWorld w, float x, float z) {
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "move:%.2f,6.00,%.2f,0,0", x, z)), "move");
    }

    @Test
    void catalogIsOrderedAcrossFourChaptersWithHelpfulCopy() {
        List<FieldGuide.Step> steps = FieldGuide.steps();
        assertEquals(13, steps.size());
        assertEquals(4, FieldGuide.Chapter.values().length);
        java.util.Set<String> ids = new java.util.HashSet<>();
        FieldGuide.Chapter lastChapter = null;
        int chapterRank = -1;
        for (FieldGuide.Step s : steps) {
            assertTrue(ids.add(s.id), "duplicate step id " + s.id);
            assertFalse(s.title.isBlank());
            assertFalse(s.hint.isBlank(), "step needs a concrete hint: " + s.id);
            assertFalse(s.key.isBlank(), "step needs a key hint: " + s.id);
            assertNotNull(FieldGuide.step(s.id));
            int rank = s.chapter.ordinal();
            assertTrue(rank >= chapterRank, "chapters stay grouped in order: " + s.id);
            chapterRank = rank;
            if (s.chapter != lastChapter) {
                assertFalse(s.chapter.title.isBlank());
                assertFalse(s.chapter.blurb.isBlank());
                assertFalse(s.chapter.numeral.isBlank());
                lastChapter = s.chapter;
            }
        }
        for (FieldGuide.Chapter ch : FieldGuide.Chapter.values()) {
            assertFalse(FieldGuide.stepsIn(ch).isEmpty(), "chapter has steps: " + ch);
        }
        int total = 0;
        for (FieldGuide.Chapter ch : FieldGuide.Chapter.values()) {
            total += FieldGuide.stepsIn(ch).size();
        }
        assertEquals(steps.size(), total);
        assertNull(FieldGuide.step("nope"));
    }

    @Test
    void freshWorldStartsAtBackgroundAndProgressesInOrder() {
        SandboxWorld w = world(false);
        assertEquals(0, FieldGuide.completedCount(w, 0));
        assertEquals(0, FieldGuide.nextIndex(w, 0));
        assertEquals("background", FieldGuide.nextStep(w, 0).id);
        assertEquals(0f, FieldGuide.progress(w, 0), 1e-4f);
        assertFalse(FieldGuide.isComplete(w, 0));
        assertEquals("Choose Your Background", FieldGuide.nextLine(w, 0));
        boolean[] flags = FieldGuide.doneFlags(w, 0);
        assertEquals(13, flags.length);
        for (boolean f : flags) {
            assertFalse(f);
        }
        // Unknown player never crashes and reports nothing done.
        assertFalse(FieldGuide.isDone(w, 99, FieldGuide.step("gather")));
        assertNull(FieldGuide.nextStep(w, 99));

        // Choosing a background (even one with starting goods) completes only the first step.
        assertTrue(w.chooseBackground(0, Background.SMUGGLER), "smuggler starts with ice, but has not gathered yet");
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("background")));
        assertFalse(FieldGuide.isDone(w, 0, FieldGuide.step("gather")), "starting items never fake a gather");
        assertEquals("gather", FieldGuide.nextStep(w, 0).id);
        assertEquals(1, FieldGuide.completedCount(w, 0));
        assertEquals(1, FieldGuide.nextIndex(w, 0));
        assertTrue(FieldGuide.progress(w, 0) > 0f && FieldGuide.progress(w, 0) < 1f);
    }

    @Test
    void gatheringAndFabricatorAdvanceTheGuide() {
        SandboxWorld w = world(true);
        assertTrue(w.chooseBackground(0, Background.TRADER));
        GatherNode node = GatherNode.NODES.get(0);
        walkTo(w, node.x, node.z);
        assertTrue(w.applyCommand(0, "gather:" + node.id));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("gather")));
        assertEquals("fabricator", FieldGuide.nextStep(w, 0).id);

        // Crafting alone is not enough: the fabricator has to be placed in the world.
        walkTo(w, 2.6f, 30f);
        assertTrue(w.applyCommand(0, "craft:" + Item.FABRICATOR.id()));
        assertFalse(FieldGuide.isDone(w, 0, FieldGuide.step("fabricator")));
        assertTrue(w.applyCommand(0, "place:" + Item.FABRICATOR.name()));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("fabricator")));
        assertEquals("first_kit", FieldGuide.nextStep(w, 0).id);
    }

    /** Creative-mode helper that walks the whole journey and completes every Field Guide step. */
    private static void completeJourney(SandboxWorld w) {
        assertTrue(w.chooseBackground(0, Background.TRADER));
        GatherNode node = GatherNode.NODES.get(0);
        walkTo(w, node.x, node.z);
        assertTrue(w.applyCommand(0, "gather:" + node.id));
        walkTo(w, 2.6f, 30f);
        assertTrue(w.applyCommand(0, "craft:" + Item.FABRICATOR.id()));
        assertTrue(w.applyCommand(0, "place:" + Item.FABRICATOR.name()));

        // Ship assembly: first kit, then a flight-ready hull with grav drive, miner and cargo.
        assertTrue(w.applyCommand(0, "craft:cockpit_kit"));
        assertTrue(w.applyCommand(0, "install:COCKPIT"));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("first_kit")));
        assertFalse(FieldGuide.isDone(w, 0, FieldGuide.step("flight_ready")));
        for (String kit : new String[] {"engine_kit", "reactor_kit", "reactor_kit", "grav_drive_kit", "miner_kit", "cargo_kit"}) {
            assertTrue(w.applyCommand(0, "craft:" + kit), "craft " + kit);
        }
        for (String mod : new String[] {"ENGINE", "POWER", "POWER", "GRAV", "MINER", "CARGO"}) {
            assertTrue(w.applyCommand(0, "install:" + mod), "install " + mod);
        }
        assertTrue(w.isFlightReady(0));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("flight_ready")));

        // Launch into orbit and survey Vesper.
        assertTrue(w.applyCommand(0, pose(0f, 10f, 120f, 0.35f)));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("launch")));
        assertTrue(w.applyCommand(0, "survey"));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("survey")));

        // Mine asteroid 0 from close range.
        SandboxWorld.AsteroidNode asteroid = w.systemAsteroids(0).get(0);
        assertNotNull(asteroid);
        assertTrue(w.applyCommand(0, pose(asteroid.x + 20f, asteroid.y, asteroid.z, 0.2f)));
        assertTrue(w.applyCommand(0, "mine:0"));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("mine")));

        // Jump to another body in the same system (gap 0 -> any other planet).
        SandboxWorld.Ship ship = w.playerShip(0);
        ship.gravCharge = 1f;
        ship.jumpCooldown = 0f;
        int destBody = 1;
        assertNull(w.jumpBlockReason(0, 0, destBody), "jump ready: " + w.jumpBlockReason(0, 0, destBody));
        assertTrue(w.applyCommand(0, "jump:0," + destBody));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("jump")));

        // Trade: buy one trade good at the new world's market.
        assertTrue(w.applyCommand(0, "buy:coolant,1"));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("trade")));

        // Contract: accept a TRADE offer, sell units until complete, then claim.
        String tradeOffer = null;
        for (Contract c : w.contractOffers(0)) {
            if (c.type == ContractType.TRADE) {
                tradeOffer = c.id;
            }
        }
        assertNotNull(tradeOffer);
        assertNull(w.contractBlockReason(0, tradeOffer), "trader standing opens trade offers");
        assertTrue(w.acceptContract(0, tradeOffer));
        Contract active = w.players().get(0).career.contract(tradeOffer);
        assertNotNull(active);
        for (int i = 0; i < 24 && !active.isComplete(); i++) {
            assertTrue(w.applyCommand(0, "buy:coolant,1"));
            assertTrue(w.applyCommand(0, "sell:coolant,1"));
        }
        assertTrue(active.isComplete(), "trade contract completes: " + active.progressLabel());
        assertTrue(w.claimContract(0, tradeOffer));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("contract")));

        // Commandeer: disable a raider, sit within dock range, claim its hull.
        SandboxWorld.NpcShip raider = w.npcShips().get(3);
        float[] rp = w.npcPose(3);
        assertTrue(w.applyCommand(0, pose(rp[0] + 20f, rp[1], rp[2], 0.3f)));
        assertTrue(w.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + 3, 500f));
        assertTrue(raider.captured);
        assertTrue(w.applyCommand(0, "commandeer:3"));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("commandeer")));
        assertFalse(FieldGuide.isDone(w, 0, FieldGuide.step("crew")), "commanding a raider is not hiring crew");

        // Crew or outpost: recruit the first crew candidate at the outpost exchange.
        w.players().get(0).career.earn(500);
        assertTrue(w.applyCommand(0, "hire:0"));
        assertTrue(FieldGuide.isDone(w, 0, FieldGuide.step("crew")));
    }

    @Test
    void fullJourneyCompletesEveryStepAndPersists() {
        SandboxWorld w = world(true);
        completeJourney(w);
        assertEquals(FieldGuide.steps().size(), FieldGuide.completedCount(w, 0));
        assertTrue(FieldGuide.isComplete(w, 0));
        assertEquals(-1, FieldGuide.nextIndex(w, 0));
        assertNull(FieldGuide.nextStep(w, 0));
        assertEquals(1f, FieldGuide.progress(w, 0), 1e-4f);
        assertEquals("ALL STEPS COMPLETE - ENJOY THE FRONTIER", FieldGuide.nextLine(w, 0));

        // Counters are persisted in the optional V| row and survive a round trip.
        String saved = w.save();
        assertTrue(saved.contains("V|0|"), "guide counters row written");
        SandboxWorld loaded = SandboxWorld.load(saved);
        assertTrue(FieldGuide.isComplete(loaded, 0), "guide complete after load");
        SandboxWorld.Player lp = loaded.players().get(0);
        SandboxWorld.Player p = w.players().get(0);
        assertEquals(p.gathered, lp.gathered);
        assertEquals(p.launched, lp.launched);
        assertEquals(p.mined, lp.mined);
        assertEquals(p.jumped, lp.jumped);
        assertEquals(p.traded, lp.traded);
        assertEquals(p.commandeered, lp.commandeered);
        assertEquals(saved, loaded.save());
        // Separate players keep separate guide progress.
        loaded.join(1, "Blake");
        assertFalse(FieldGuide.isDone(loaded, 1, FieldGuide.step("gather")));
        assertEquals(0, FieldGuide.completedCount(loaded, 1));
    }

    @Test
    void legacySavesDeriveSensibleProgressWithoutCountersRow() {
        SandboxWorld w = world(true);
        completeJourney(w);
        StringBuilder legacy = new StringBuilder();
        for (String line : w.save().split("\n")) {
            if (line.startsWith("V|")) {
                continue; // simulate a v0.9 snapshot without Field Guide counters
            }
            legacy.append(line).append('\n');
        }
        SandboxWorld loaded = SandboxWorld.load(legacy.toString());
        SandboxWorld.Player lp = loaded.players().get(0);
        assertTrue(lp.gathered > 0, "raw stock or crafting implies past gathering");
        assertTrue(lp.launched > 0, "orbit / non-starter location implies launch");
        assertTrue(lp.mined > 0, "raw cargo implies mining");
        assertTrue(lp.jumped > 0, "non-starter location implies a jump");
        assertTrue(lp.commandeered > 0, "multiple owned hulls imply a commandeer");
        for (String id : new String[] {"background", "gather", "fabricator", "first_kit", "flight_ready", "launch",
                "mine", "jump", "survey", "contract", "commandeer", "crew"}) {
            assertTrue(FieldGuide.isDone(loaded, 0, FieldGuide.step(id)), "legacy-derived step " + id);
        }
        // Re-saving the migrated world writes real counters again.
        assertTrue(loaded.save().contains("V|0|"));
    }
}
