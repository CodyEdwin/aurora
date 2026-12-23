package com.codyedwin.aurora.sandbox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * v1.0 Field Guide / First Flight onboarding: a pure, derived checklist of the whole Starfall
 * journey from waking on Vesper to living in the frontier. Steps are grouped into four chapters
 * and every completion test reads real host-authoritative {@link SandboxWorld} state (career
 * flags, owned ships, placed structures, outposts, lifetime action counters), so nothing new has
 * to be stored and legacy v0.3-v0.9 saves derive sensible progress automatically.
 *
 * <p>Pure data + predicates: no GL, no Gdx, safe in tests and on clients.
 */
public final class FieldGuide {
    /** The four acts of the First Flight journey. */
    public enum Chapter {
        FIRST_STEPS("I", "FIRST STEPS ON VESPER", "Wake up, gather, and put down a workshop."),
        SHIPWRIGHT("II", "BUILD A SHIP", "Craft kits and assemble a hull at STARBASE SHIPWORKS."),
        FRONTIER("III", "FLY THE FRONTIER", "Launch, mine, jump and survey what is out there."),
        LIVING("IV", "LIVE YOUR WAY", "Trade, take contracts, grow a crew and claim a raider.");

        public final String numeral;
        public final String title;
        public final String blurb;

        Chapter(String numeral, String title, String blurb) {
            this.numeral = numeral;
            this.title = title;
            this.blurb = blurb;
        }
    }

    /** One ordered objective: what to do, how to do it and which control opens the relevant screen. */
    public static final class Step {
        public final String id;
        public final Chapter chapter;
        public final String title;
        public final String hint;
        public final String key;

        Step(String id, Chapter chapter, String title, String hint, String key) {
            this.id = id;
            this.chapter = chapter;
            this.title = title;
            this.hint = hint;
            this.key = key;
        }
    }

    private static final List<Step> STEPS = Collections.unmodifiableList(List.of(
            new Step("background", Chapter.FIRST_STEPS, "Choose Your Background",
                    "Pick the origin and trait you want to live out here - it sets your credits, standing and bonuses.",
                    "K / CAREER"),
            new Step("gather", Chapter.FIRST_STEPS, "Gather Raw Resources",
                    "Follow the glowing node markers around Helios Outpost and hold E to gather ore, shards, regolith, salvage and fiber.",
                    "E"),
            new Step("fabricator", Chapter.FIRST_STEPS, "Craft & Place a Field Fabricator",
                    "Open the FIELD FABRICATOR [C], craft a Field Fabricator kit, then press P to set it down near the outpost.",
                    "C  then  P"),
            new Step("first_kit", Chapter.SHIPWRIGHT, "Install Your First Ship System",
                    "At the Field Fabricator craft a ship kit such as a Cockpit Frame Kit, then open STARBASE SHIPWORKS [B] and INSTALL it.",
                    "B"),
            new Step("flight_ready", Chapter.SHIPWRIGHT, "Assemble a Flight-Ready Ship",
                    "Install a cockpit, ion engine, reactor and maneuver thrusters until STARBASE SHIPWORKS shows FLIGHT READY.",
                    "B"),
            new Step("launch", Chapter.FRONTIER, "Launch Into Orbit",
                    "Board your ship at the Aurora-7 pad and press E to lift off into orbit for the first time.",
                    "E at pad"),
            new Step("mine", Chapter.FRONTIER, "Mine an Asteroid",
                    "In orbit, fly within 260 m of a belt asteroid (fit a Mining Laser first) and press X to fire the mining laser.",
                    "X"),
            new Step("jump", Chapter.FRONTIER, "Grav Jump to Another World",
                    "Fit a Grav Drive, route GRAV power, open the STAR MAP [M] and PLOT & JUMP to a new planet or moon.",
                    "M"),
            new Step("survey", Chapter.FRONTIER, "Survey a World",
                    "Press Z in the CAREER overlay [K] to survey the world beneath you - survey data sells at any market.",
                    "K  then  Z"),
            new Step("trade", Chapter.LIVING, "Make a Trade",
                    "Dock an NPC trader within 75 m [E] and barter [T], or buy and sell goods at CAREER [K] -> MARKET.",
                    "K / MARKET"),
            new Step("contract", Chapter.LIVING, "Complete a Contract",
                    "Open CAREER [K] -> CONTRACTS, accept an offer, finish its objective, then CLAIM the reward.",
                    "K / CONTRACTS"),
            new Step("commandeer", Chapter.LIVING, "Commandeer a Raider",
                    "Disable a raider in orbit with pulse cannons, dock [E], then press C to claim its hull as your own.",
                    "C"),
            new Step("crew", Chapter.LIVING, "Hire Crew or Upgrade Your Outpost",
                    "Recruit a crew member in CAREER [K] -> CREW, or press O on CONTRACTS to upgrade an owned outpost.",
                    "K / CREW")
    ));

    private FieldGuide() {
    }

    /** All steps in journey order (immutable). */
    public static List<Step> steps() {
        return STEPS;
    }

    public static Step step(String id) {
        if (id == null) {
            return null;
        }
        for (Step s : STEPS) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    /** Steps of one chapter in journey order. */
    public static List<Step> stepsIn(Chapter chapter) {
        List<Step> out = new ArrayList<>();
        for (Step s : STEPS) {
            if (s.chapter == chapter) {
                out.add(s);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ predicates

    private static boolean ownsShipWith(SandboxWorld w, int playerId, java.util.function.Predicate<SandboxWorld.Ship> test) {
        for (SandboxWorld.Ship s : w.ships().values()) {
            if (s.ownerId == playerId && test.test(s)) {
                return true;
            }
        }
        return false;
    }

    private static boolean ownsStructure(SandboxWorld w, int playerId, StructureType type) {
        for (SandboxWorld.Structure st : w.structures().values()) {
            if (st.ownerId == playerId && st.type == type) {
                return true;
            }
        }
        return false;
    }

    private static boolean ownsUpgradedOutpost(SandboxWorld w, int playerId) {
        if (w == null) {
            return false;
        }
        for (int sid = 0; sid < 8; sid++) {
            for (int pid = 0; pid < 32; pid++) {
                SandboxWorld.PlanetBase base = w.planetBaseOrNull(sid, pid);
                if (base != null && base.tier > 0 && base.ownerId == playerId) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasRawCargo(SandboxWorld.Ship s) {
        for (Item it : s.cargo.keySet()) {
            if (it != null && it.category == Item.Category.RAW && s.cargo.getOrDefault(it, 0) > 0) {
                return true;
            }
        }
        return false;
    }

    /** True when {@code step} is complete for the player in this world. */
    public static boolean isDone(SandboxWorld w, int playerId, Step step) {
        if (w == null || step == null) {
            return false;
        }
        SandboxWorld.Player p = w.players().get(playerId);
        if (p == null) {
            return false;
        }
        CareerState c = p.career;
        return switch (step.id) {
            case "background" -> c.backgroundChosen;
            case "gather" -> p.gathered > 0;
            case "fabricator" -> ownsStructure(w, playerId, StructureType.FABRICATOR);
            case "first_kit" -> ownsShipWith(w, playerId, s -> !s.blueprint.cells().isEmpty());
            case "flight_ready" -> w.isFlightReady(playerId);
            case "launch" -> p.launched > 0 || p.systemId != 0 || p.planetId != 0
                    || ownsShipWith(w, playerId, s -> s.inOrbit);
            case "mine" -> p.mined > 0 || ownsShipWith(w, playerId, FieldGuide::hasRawCargo);
            case "jump" -> p.jumped > 0 || p.systemId != 0 || p.planetId != 0;
            case "survey" -> !c.surveyedBodies().isEmpty();
            case "trade" -> p.traded > 0;
            case "contract" -> c.completedContracts > 0;
            case "commandeer" -> p.commandeered > 0 || ownedShipCount(w, playerId) > 1;
            case "crew" -> !c.crew().isEmpty() || ownsUpgradedOutpost(w, playerId);
            default -> false;
        };
    }

    private static int ownedShipCount(SandboxWorld w, int playerId) {
        int n = 0;
        for (SandboxWorld.Ship s : w.ships().values()) {
            if (s.ownerId == playerId) {
                n++;
            }
        }
        return n;
    }

    /** Completion flags in journey order. */
    public static boolean[] doneFlags(SandboxWorld w, int playerId) {
        boolean[] out = new boolean[STEPS.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = isDone(w, playerId, STEPS.get(i));
        }
        return out;
    }

    public static int completedCount(SandboxWorld w, int playerId) {
        int n = 0;
        for (Step s : STEPS) {
            if (isDone(w, playerId, s)) {
                n++;
            }
        }
        return n;
    }

    /** Index of the next unfinished step, or -1 when every step is complete / player unknown. */
    public static int nextIndex(SandboxWorld w, int playerId) {
        if (w == null || w.players().get(playerId) == null) {
            return -1;
        }
        for (int i = 0; i < STEPS.size(); i++) {
            if (!isDone(w, playerId, STEPS.get(i))) {
                return i;
            }
        }
        return -1;
    }

    /** The next unfinished step, or null when the guide is complete. */
    public static Step nextStep(SandboxWorld w, int playerId) {
        int i = nextIndex(w, playerId);
        return i < 0 ? null : STEPS.get(i);
    }

    /** Progress in 0..1 over all steps. */
    public static float progress(SandboxWorld w, int playerId) {
        if (STEPS.isEmpty()) {
            return 1f;
        }
        return completedCount(w, playerId) / (float) STEPS.size();
    }

    public static boolean isComplete(SandboxWorld w, int playerId) {
        return w != null && w.players().get(playerId) != null && nextIndex(w, playerId) < 0;
    }

    /** Compact one-line HUD label for the next objective (never null/empty). */
    public static String nextLine(SandboxWorld w, int playerId) {
        Step next = nextStep(w, playerId);
        if (next == null) {
            return isComplete(w, playerId) ? "ALL STEPS COMPLETE - ENJOY THE FRONTIER" : "GUIDE UNAVAILABLE";
        }
        return next.title;
    }
}
