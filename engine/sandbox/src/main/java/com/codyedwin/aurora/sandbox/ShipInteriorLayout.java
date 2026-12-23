package com.codyedwin.aurora.sandbox;

import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic walk-around interior derived from a {@link ShipBlueprint}'s installed modules.
 *
 * <p>The deck is laid out in ship-local metres: X right, Z aft (flight forward is -Z, matching
 * {@code OrbitSimulation.forward}). The cockpit sits at the bow, a corridor runs aft, and optional
 * side rooms (crew cabin port, cargo hold starboard) and an engineering bay aft open off it through
 * doorways. All geometry is pure data so tests, the headless harness and the renderer agree.
 */
public final class ShipInteriorLayout {
    public enum RoomId {
        COCKPIT("COCKPIT", "Pilot Deck", "Canopy glass, flight stick and the hum of the comms array."),
        ENGINEERING("ENGINEERING", "Engineering Bay", "The reactor purrs behind shielded conduits and warm coolant lines."),
        CARGO("CARGO", "Cargo Hold", "Strapped crates, cargo clamps and the smell of raw ore."),
        CREW("CREW", "Crew Cabin", "Bunks, a fold-down table and a porthole to the stars.");

        public final String code;
        public final String title;
        public final String flavour;

        RoomId(String code, String title, String flavour) {
            this.code = code;
            this.title = title;
            this.flavour = flavour;
        }
    }

    public enum Wall {
        FRONT, BACK, LEFT, RIGHT
    }

    public enum StationKind {
        PILOT_SEAT, GUNNER_SEAT, CONSOLE, REACTOR, ENGINE, CRATE, BUNK, TABLE
    }

    /** Axis-aligned deck rectangle in local XZ. */
    public static final class Rect {
        public final float x0, z0, x1, z1;

        public Rect(float x0, float z0, float x1, float z1) {
            this.x0 = Math.min(x0, x1);
            this.z0 = Math.min(z0, z1);
            this.x1 = Math.max(x0, x1);
            this.z1 = Math.max(z0, z1);
        }

        public float centerX() {
            return (x0 + x1) * 0.5f;
        }

        public float centerZ() {
            return (z0 + z1) * 0.5f;
        }

        public float width() {
            return x1 - x0;
        }

        public float depth() {
            return z1 - z0;
        }

        public boolean contains(float x, float z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }

        /** True when the point is inside after insetting every edge by {@code margin}. */
        public boolean containsInset(float x, float z, float margin) {
            return x >= x0 + margin && x <= x1 - margin && z >= z0 + margin && z <= z1 - margin;
        }

        public boolean overlaps(Rect o) {
            return x0 < o.x1 && x1 > o.x0 && z0 < o.z1 && z1 > o.z0;
        }
    }

    /** A wall opening the renderer leaves clear so the orbit scene shows through. */
    public static final class Window {
        public final Wall wall;
        /** Wall plane coordinate: z for FRONT/BACK, x for LEFT/RIGHT. */
        public final float plane;
        /** Centre along the wall: x for FRONT/BACK, z for LEFT/RIGHT. */
        public final float center;
        public final float width;
        public final float height;
        public final float sillY;

        Window(Wall wall, float plane, float center, float width, float height, float sillY) {
            this.wall = wall;
            this.plane = plane;
            this.center = center;
            this.width = width;
            this.height = height;
            this.sillY = sillY;
        }

        public float minAlong() {
            return center - width * 0.5f;
        }

        public float maxAlong() {
            return center + width * 0.5f;
        }
    }

    /** A console/prop placed on the deck; {@code yawDeg} faces into the room. */
    public static final class Station {
        public final String id;
        public final String label;
        public final StationKind kind;
        public final float x, z, yawDeg;

        Station(String id, String label, StationKind kind, float x, float z, float yawDeg) {
            this.id = id;
            this.label = label;
            this.kind = kind;
            this.x = x;
            this.z = z;
            this.yawDeg = yawDeg;
        }
    }

    /** One generated room (walkable rect + walls for rendering). */
    public static final class Room {
        public final RoomId id;
        public final Rect rect;
        public final float ceilingHeight;
        public final List<Window> windows = new ArrayList<>();
        public final List<Station> stations = new ArrayList<>();

        Room(RoomId id, Rect rect, float ceilingHeight) {
            this.id = id;
            this.rect = rect;
            this.ceilingHeight = ceilingHeight;
        }
    }

    /** Walkable rectangles: room interiors, the corridor and doorway thresholds (all overlapping). */
    public static final class WalkRect {
        public final float x0, z0, x1, z1;

        WalkRect(float x0, float z0, float x1, float z1) {
            this.x0 = x0;
            this.z0 = z0;
            this.x1 = x1;
            this.z1 = z1;
        }
    }

    // ---- Shared deck constants (metres) ----
    public static final float WALK_RADIUS = 0.30f;
    public static final float EYE_HEIGHT = 1.62f;
    public static final float PLAYER_HEIGHT = 1.80f;
    public static final Rect COCKPIT_RECT = new Rect(-2.8f, -6.2f, 2.8f, -1.0f);
    public static final Rect CORRIDOR_RECT = new Rect(-1.25f, -1.0f, 1.25f, 7.0f);
    public static final Rect CREW_RECT = new Rect(-6.6f, 0.4f, -1.25f, 5.8f);
    public static final Rect CARGO_RECT = new Rect(1.25f, 0.4f, 7.2f, 6.4f);
    public static final Rect ENGINEERING_RECT = new Rect(-3.0f, 7.0f, 3.0f, 12.4f);
    public static final float CORRIDOR_CEILING = 2.45f;
    public static final float ROOM_CEILING = 2.75f;

    public final String shipName;
    public final boolean hasCrew;
    public final boolean hasCargo;
    public final boolean hasEngineering;
    public final int moduleCount;
    public final List<Room> rooms = new ArrayList<>();
    public final List<WalkRect> walkRects = new ArrayList<>();
    public final List<Rect> doorways = new ArrayList<>();
    /** Seat pose used by the pilot camera and by F-to-interior. */
    public final float pilotX, pilotZ, pilotYawDeg;
    public final float standX, standZ, standYawDeg;

    private ShipInteriorLayout(ShipBlueprint bp) {
        this.shipName = bp == null ? "Aurora-7" : (bp.name == null || bp.name.isBlank() ? "Aurora-7" : bp.name);
        int count = bp == null ? 0 : bp.moduleCount();
        this.moduleCount = count;
        this.hasEngineering = bp != null && (bp.count(ShipModule.ENGINE) > 0 || bp.count(ShipModule.POWER) > 0
                || bp.count(ShipModule.THRUSTER) > 0);
        this.hasCargo = bp != null && bp.count(ShipModule.CARGO) > 0;
        // Starter ships (hull + systems) always have a crew cabin; otherwise HULL / larger frames add one.
        this.hasCrew = bp != null && (bp.count(ShipModule.HULL) > 0 || count >= 7);

        // ---- cockpit (always) ----
        Room cockpit = new Room(RoomId.COCKPIT, COCKPIT_RECT, ROOM_CEILING);
        cockpit.windows.add(new Window(Wall.FRONT, COCKPIT_RECT.z0, 0f, 4.3f, 1.35f, 0.98f));
        cockpit.stations.add(new Station("pilot_seat", "PILOT SEAT", StationKind.PILOT_SEAT, 0f, -4.15f, 0f));
        cockpit.stations.add(new Station("gunner_seat", "GUNNER SEAT", StationKind.GUNNER_SEAT, -2.15f, -4.15f, 0f));
        cockpit.stations.add(new Station("helm_console", "HELM CONSOLE", StationKind.CONSOLE, 0f, -5.55f, 0f));
        cockpit.stations.add(new Station("nav_console", "NAV CONSOLE", StationKind.CONSOLE, 2.15f, -4.15f, -90f));
        rooms.add(cockpit);

        // ---- side rooms ----
        if (hasCrew) {
            Room crew = new Room(RoomId.CREW, CREW_RECT, ROOM_CEILING);
            crew.windows.add(new Window(Wall.LEFT, CREW_RECT.x0, 3.4f, 2.0f, 0.95f, 1.10f));
            crew.stations.add(new Station("bunk_a", "BUNK A", StationKind.BUNK, -6.15f, 1.3f, 90f));
            crew.stations.add(new Station("bunk_b", "BUNK B", StationKind.BUNK, -6.15f, 2.5f, 90f));
            crew.stations.add(new Station("crew_table", "CREW TABLE", StationKind.TABLE, -4.2f, 4.4f, 0f));
            crew.stations.add(new Station("crew_console", "CREW CONSOLE", StationKind.CONSOLE, -2.0f, 5.25f, 180f));
            rooms.add(crew);
            doorways.add(new Rect(-2.9f, 2.3f, -0.3f, 3.9f));
            addWalk(CREW_RECT);
        }
        if (hasCargo) {
            Room cargo = new Room(RoomId.CARGO, CARGO_RECT, ROOM_CEILING);
            cargo.windows.add(new Window(Wall.RIGHT, CARGO_RECT.x1, 3.2f, 2.2f, 0.95f, 1.10f));
            cargo.stations.add(new Station("crate_a", "CARGO CRATE A", StationKind.CRATE, 6.2f, 1.4f, -90f));
            cargo.stations.add(new Station("crate_b", "CARGO CRATE B", StationKind.CRATE, 6.2f, 2.5f, -90f));
            cargo.stations.add(new Station("crate_c", "CARGO CRATE C", StationKind.CRATE, 6.2f, 4.9f, -90f));
            cargo.stations.add(new Station("cargo_console", "CARGO MANIFEST", StationKind.CONSOLE, 2.15f, 5.8f, 180f));
            rooms.add(cargo);
            doorways.add(new Rect(0.3f, 2.4f, 2.9f, 4.0f));
            addWalk(CARGO_RECT);
        }
        if (hasEngineering) {
            Room eng = new Room(RoomId.ENGINEERING, ENGINEERING_RECT, ROOM_CEILING);
            eng.windows.add(new Window(Wall.BACK, ENGINEERING_RECT.z1, 0f, 2.1f, 0.95f, 1.10f));
            eng.stations.add(new Station("reactor_core", "FUSION REACTOR", StationKind.REACTOR, 0f, 11.3f, 0f));
            eng.stations.add(new Station("engine_bus", "ENGINE BUS", StationKind.ENGINE, -2.25f, 9.4f, 90f));
            eng.stations.add(new Station("engineering_console", "ENGINEERING CONSOLE", StationKind.CONSOLE, 2.25f, 9.4f, -90f));
            rooms.add(eng);
            doorways.add(new Rect(-1.0f, 6.3f, 1.0f, 7.7f));
            addWalk(ENGINEERING_RECT);
        }
        // Core walkable union: cockpit, corridor, doorway thresholds and the cockpit/corridor door.
        addWalk(COCKPIT_RECT);
        addWalk(CORRIDOR_RECT);
        doorways.add(new Rect(-1.0f, -1.8f, 1.0f, -0.3f));
        for (Rect d : doorways) {
            walkRects.add(new WalkRect(d.x0, d.z0, d.x1, d.z1));
        }
        this.pilotX = 0f;
        this.pilotZ = -4.15f;
        this.pilotYawDeg = 0f;
        this.standX = 0f;
        this.standZ = -2.55f;
        this.standYawDeg = 0f;
    }

    private void addWalk(Rect r) {
        walkRects.add(new WalkRect(r.x0, r.z0, r.x1, r.z1));
    }

    public static ShipInteriorLayout fromBlueprint(ShipBlueprint bp) {
        return new ShipInteriorLayout(bp);
    }

    /** True when a walker of {@link #WALK_RADIUS} can stand at local (x, z). */
    public boolean canStand(float x, float z) {
        for (WalkRect r : walkRects) {
            if (x >= r.x0 + WALK_RADIUS && x <= r.x1 - WALK_RADIUS
                    && z >= r.z0 + WALK_RADIUS && z <= r.z1 - WALK_RADIUS) {
                return true;
            }
        }
        return false;
    }

    /** Clamps a point into the nearest walkable position (axis-wise fallback). */
    public float[] clamp(float x, float z) {
        if (canStand(x, z)) {
            return new float[] {x, z};
        }
        // Move to the closest point on any walkable rect (inset by the walker radius).
        float bestD = Float.MAX_VALUE;
        float bx = COCKPIT_RECT.centerX(), bz = COCKPIT_RECT.centerZ();
        for (WalkRect r : walkRects) {
            float cx = Math.max(r.x0 + WALK_RADIUS, Math.min(r.x1 - WALK_RADIUS, x));
            float cz = Math.max(r.z0 + WALK_RADIUS, Math.min(r.z1 - WALK_RADIUS, z));
            float dx = cx - x, dz = cz - z;
            float d = dx * dx + dz * dz;
            if (d < bestD) {
                bestD = d;
                bx = cx;
                bz = cz;
            }
        }
        return new float[] {bx, bz};
    }

    /** Room containing the point (corridor resolves to the nearest named room, default COCKPIT). */
    public RoomId roomAt(float x, float z) {
        for (Room r : rooms) {
            if (r.rect.contains(x, z)) {
                return r.id;
            }
        }
        // Corridor: label it by the room it leads toward for readable HUD feedback.
        if (CORRIDOR_RECT.contains(x, z)) {
            if (z > 6.55f && hasEngineering) {
                return RoomId.ENGINEERING;
            }
            if (z > 4.6f) {
                return hasCargo || hasCrew ? (hasCargo ? RoomId.CARGO : RoomId.CREW) : RoomId.COCKPIT;
            }
            if (z > 0.4f) {
                return hasCrew ? RoomId.CREW : (hasCargo ? RoomId.CARGO : RoomId.COCKPIT);
            }
            return RoomId.COCKPIT;
        }
        return RoomId.COCKPIT;
    }

    public Room room(RoomId id) {
        for (Room r : rooms) {
            if (r.id == id) {
                return r;
            }
        }
        return null;
    }

    public boolean hasRoom(RoomId id) {
        return room(id) != null;
    }

    /** Nearest station within {@code radius} metres, or null. */
    public Station nearestStation(float x, float z, float radius) {
        Station best = null;
        float bestD = radius * radius;
        for (Room r : rooms) {
            for (Station s : r.stations) {
                float dx = s.x - x, dz = s.z - z;
                float d = dx * dx + dz * dz;
                if (d <= bestD) {
                    bestD = d;
                    best = s;
                }
            }
        }
        return best;
    }

    /** Total window count across rooms (used by tests and the renderer budget check). */
    public int windowCount() {
        int n = 0;
        for (Room r : rooms) {
            n += r.windows.size();
        }
        return n;
    }

    /** Colour accent (RGB) for a room's lighting and HUD header. */
    public static float[] accent(RoomId id) {
        return switch (id) {
            case COCKPIT -> new float[] {0.32f, 0.82f, 1.0f};
            case ENGINEERING -> new float[] {1.0f, 0.62f, 0.28f};
            case CARGO -> new float[] {0.95f, 0.82f, 0.42f};
            case CREW -> new float[] {0.62f, 0.92f, 0.68f};
        };
    }
}
