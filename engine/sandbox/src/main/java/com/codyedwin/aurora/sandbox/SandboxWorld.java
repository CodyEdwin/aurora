package com.codyedwin.aurora.sandbox;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Host-authoritative shared sandbox world state: players, physics props, player ships (built from
 * {@link ShipBlueprint}s) and host rules. Pure logic (no GL/Gdx) so the host, tests and the harness
 * run identical code; {@link #save()} / {@link #load(String)} provide deterministic persistence and
 * network snapshots.
 */
public final class SandboxWorld {
    public static final int MAX_PROPS = 256;
    public static final float GRAVITY = 18f;
    /** Only models in this catalog may be spawned (guards clients against unknown asset paths). */
    public static final java.util.Set<String> SPAWN_MODELS = java.util.Set.of(
            "cargo_container", "habitat_dome", "solar_array", "alien_tree", "crystal_cluster", "rock_formation", "monolith_arch");

    @FunctionalInterface
    public interface GroundHeight {
        float height(float x, float z);
    }

    public static final class Player {
        public int id;
        public String name = "";
        public float x, y, z, yawDeg, pitchDeg;
        public final Resource.SimplePool resources = new Resource.SimplePool(40, 8, 6, 20);
    }

    public static final class Prop {
        public int id;
        public String model = "";
        public float x, y, z, yawDeg;
        public float vx, vy, vz;
        public boolean settled;
        public float scale = 1f;
    }

    public static final class Ship {
        public int id;
        public int ownerId;
        public final ShipBlueprint blueprint = new ShipBlueprint();
        /** When {@link #inOrbit} is true these hold the orbital pose; otherwise the parked/landed pose. */
        public float x, y, z, yawDeg, pitchDeg, rollDeg;
        public float throttle;
        public boolean inOrbit;
    }

    /** Shared co-op raider target orbiting the relay station in Vesper Orbit. */
    public static final class OrbitRaider {
        public int id;
        public float hp, maxHp = 42f;
        public float phase;
        public boolean alive = true;
        public float respawnTimer;
    }

    /** Shared orbit constants (kept in sync with OrbitSimulation's station/planet geometry). */
    public static final float ORBIT_STATION_X = 0f, ORBIT_STATION_Y = 40f, ORBIT_STATION_Z = -420f;
    public static final int ORBIT_RAIDER_COUNT = 4;
    public static final float ORBIT_RAIDER_RESPAWN = 14f;
    public static final float ORBIT_RAIDER_MAX_HIT = 200f;

    public String worldName = "Vesper Yard";
    public long seed = 1867L;
    public boolean creative;
    public boolean locked;
    public int hostId = 1;
    private int nextPlayerId = 1, nextPropId = 1, nextShipId = 1;
    private final Map<Integer, Player> players = new LinkedHashMap<>();
    private final Map<Integer, Prop> props = new LinkedHashMap<>();
    private final Map<Integer, Ship> ships = new LinkedHashMap<>();
    private final Map<Integer, OrbitRaider> orbitRaiders = new LinkedHashMap<>();
    private final List<String> log = new ArrayList<>();
    /** Shared orbital clock (seconds) driving raider patrol positions and respawn timers. */
    public float orbitTime;
    public int orbitKills;

    public SandboxWorld() {
    }

    public SandboxWorld(String worldName, long seed, boolean creative) {
        this.worldName = worldName;
        this.seed = seed;
        this.creative = creative;
    }

    public Map<Integer, Player> players() {
        return players;
    }

    public Map<Integer, Prop> props() {
        return props;
    }

    public Map<Integer, Ship> ships() {
        return ships;
    }

    public List<String> log() {
        return log;
    }

    /** Shared orbital raiders; lazily creates the deterministic starting wing if absent. */
    public Map<Integer, OrbitRaider> orbitRaiders() {
        ensureOrbitRaiders();
        return orbitRaiders;
    }

    private void ensureOrbitRaiders() {
        if (!orbitRaiders.isEmpty()) {
            return;
        }
        for (int i = 0; i < ORBIT_RAIDER_COUNT; i++) {
            OrbitRaider r = new OrbitRaider();
            r.id = i + 1;
            r.hp = r.maxHp;
            r.phase = (float) (i * 1.5707963) + 0.4f;
            r.alive = true;
            orbitRaiders.put(r.id, r);
        }
    }

    /**
     * Deterministic patrol position of a shared raider at orbital time {@code t}: a slightly
     * inclined circle around the relay station scaled by raider id, with the nose along the tangent.
     */
    public static void orbitRaiderPose(OrbitRaider r, float t, float[] out) {
        float ang = t * 0.16f + r.phase;
        float radius = 150f + r.id * 28f;
        float x = ORBIT_STATION_X + (float) Math.cos(ang) * radius;
        float y = ORBIT_STATION_Y + (float) Math.sin(t * 0.37f + r.phase) * (26f + r.id * 4f);
        float z = ORBIT_STATION_Z + (float) Math.sin(ang) * radius;
        // Tangent heading in the same yaw convention as flight (yaw 0 = -Z, positive = +X).
        float tx = -(float) Math.sin(ang), tz = (float) Math.cos(ang);
        float yaw = (float) Math.toDegrees(Math.atan2(tx, -tz));
        out[0] = x;
        out[1] = y;
        out[2] = z;
        out[3] = yaw;
    }

    /**
     * Prepares a snapshot loaded by the local host for continued play (CONTINUE SANDBOX or the host
     * lobby load key): the host owns player 0, every ship is back at the outpost pad (no live orbit
     * session survives a save) and any missing host player entry is recreated.
     */
    public SandboxWorld prepareForHost(String hostName) {
        hostId = 0;
        localPlayerIdCheck();
        if (!players.containsKey(0)) {
            join(0, hostName == null || hostName.isBlank() ? "Pathfinder" : hostName);
        }
        for (Ship ship : ships.values()) {
            ship.inOrbit = false;
            ship.throttle = 0f;
        }
        return this;
    }

    private void localPlayerIdCheck() {
        // World invariants only; kept as a named hook so snapshot import stays explicit.
        if (nextPlayerId <= 0) {
            nextPlayerId = 1;
        }
        for (int id : players.keySet()) {
            nextPlayerId = Math.max(nextPlayerId, id + 1);
        }
    }

    /** Host tick for shared orbit: advances patrol clock and respawns dead raiders after 14 s. */
    public void stepOrbit(float dt) {
        dt = Math.min(Math.max(dt, 0f), 0.25f);
        ensureOrbitRaiders();
        orbitTime += dt;
        for (OrbitRaider r : orbitRaiders.values()) {
            if (r.alive) {
                continue;
            }
            r.respawnTimer -= dt;
            if (r.respawnTimer <= 0f) {
                r.alive = true;
                r.hp = r.maxHp;
                r.respawnTimer = 0f;
            }
        }
    }

    /** Host applies damage to a shared raider (validated + clamped). Returns true when it was alive. */
    public boolean applyOrbitHit(int playerId, int raiderId, float damage) {
        if (damage <= 0f || Float.isNaN(damage) || !players.containsKey(playerId)) {
            return false;
        }
        ensureOrbitRaiders();
        OrbitRaider r = orbitRaiders.get(raiderId);
        if (r == null || !r.alive) {
            return false;
        }
        float dmg = Math.min(damage, ORBIT_RAIDER_MAX_HIT);
        r.hp -= dmg;
        if (r.hp <= 0f) {
            r.hp = 0f;
            r.alive = false;
            r.respawnTimer = ORBIT_RAIDER_RESPAWN;
            orbitKills++;
            log.add("orbitkill:" + raiderId + ":" + playerId);
        }
        return true;
    }

    public Player join(int id, String name) {
        Player existed = players.get(id);
        if (existed != null) {
            existed.name = name;
            return existed;
        }
        Player p = new Player();
        p.id = id;
        p.name = name == null || name.isBlank() ? "Pathfinder-" + id : name;
        p.x = 2.6f;
        p.y = 6f;
        p.z = 24.5f;
        players.put(id, p);
        if (players.size() == 1 && !players.containsKey(hostId)) {
            hostId = id;
        }
        nextPlayerId = Math.max(nextPlayerId, id + 1);
        log.add("join:" + id + ":" + p.name);
        return p;
    }

    public void removePlayer(int id) {
        if (players.remove(id) != null) {
            log.add("leave:" + id);
        }
    }

    public void movePlayer(int id, float x, float y, float z, float yawDeg, float pitchDeg) {
        Player p = players.get(id);
        if (p == null) {
            return;
        }
        p.x = x;
        p.y = y;
        p.z = z;
        p.yawDeg = yawDeg;
        p.pitchDeg = pitchDeg;
    }

    /** Host and (when unlocked) everyone can spawn/build; locking restricts edits to the host. */
    public boolean canBuild(int playerId) {
        return !locked || playerId == hostId;
    }

    public Ship playerShip(int playerId) {
        for (Ship s : ships.values()) {
            if (s.ownerId == playerId) {
                return s;
            }
        }
        return null;
    }

    /** Applies a host command string (also used by the net command channel). Returns true if accepted. */
    public boolean applyCommand(int playerId, String cmd) {
        if (cmd == null) {
            return false;
        }
        if (cmd.startsWith("move:")) {
            String[] p = cmd.substring(5).split(",");
            if (p.length >= 5 && players.containsKey(playerId)) {
                try {
                    movePlayer(playerId, f(p[0]), f(p[1]), f(p[2]), f(p[3]), f(p[4]));
                    return true;
                } catch (NumberFormatException e) {
                    return false;
                }
            }
            return false;
        }
        if (cmd.startsWith("spawn:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            String[] p = cmd.substring(6).split(",");
            if (p.length < 4) {
                return false;
            }
            try {
                return spawnProp(playerId, p[0], f(p[1]), f(p[2]), f(p[3]), p.length > 4 ? f(p[4]) : 0f) != null;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("remove:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            try {
                Prop removed = props.remove(Integer.parseInt(cmd.substring(7).trim()));
                if (removed != null) {
                    log.add("remove:" + removed.id);
                    return true;
                }
            } catch (NumberFormatException ignored) {
            }
            return false;
        }
        if (cmd.startsWith("explode:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            String[] p = cmd.substring(8).split(",");
            if (p.length < 4) {
                return false;
            }
            try {
                return explode(f(p[0]), f(p[1]), f(p[2]), f(p[3]));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("build:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            String[] p = cmd.substring(6).split(",");
            if (p.length < 4) {
                return false;
            }
            try {
                return build(playerId, Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()),
                        Integer.parseInt(p[2].trim()), ShipModule.valueOf(p[3].trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        if (cmd.equals("shipstarter")) {
            // Ensures the player has a valid ship by giving them the free starter Aurora-7 blueprint.
            Player p = players.get(playerId);
            if (p == null) {
                return false;
            }
            Ship existing = playerShip(playerId);
            if (existing != null) {
                for (String cell : existing.blueprint.cells().keySet()) {
                    String[] xyz = cell.split(",");
                    existing.blueprint.remove(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]), null, true);
                }
                existing.blueprint.name = "Aurora-7";
            } else {
                existing = getOrCreateShip(playerId);
            }
            ShipBlueprint starter = ShipBlueprint.starterShip();
            for (java.util.Map.Entry<String, ShipModule> en : starter.cells().entrySet()) {
                String[] xyz = en.getKey().split(",");
                existing.blueprint.place(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]), en.getValue(), null, true);
            }
            log.add("shipstarter:" + playerId);
            return true;
        }
        if (cmd.startsWith("orbit:")) {
            // Player ship orbital pose: orbit:x,y,z,yaw,pitch,roll,throttle
            Player p = players.get(playerId);
            Ship ship = playerShip(playerId);
            if (p == null) {
                return false;
            }
            if (ship == null) {
                ship = getOrCreateShip(playerId);
            }
            if (ship.blueprint.moduleCount() == 0) {
                ShipBlueprint starter = ShipBlueprint.starterShip();
                for (java.util.Map.Entry<String, ShipModule> en : starter.cells().entrySet()) {
                    String[] xyz = en.getKey().split(",");
                    ship.blueprint.place(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]), en.getValue(), null, true);
                }
            }
            String[] q = cmd.substring(6).split(",");
            if (q.length < 7) {
                return false;
            }
            try {
                ship.x = f(q[0]);
                ship.y = f(q[1]);
                ship.z = f(q[2]);
                ship.yawDeg = f(q[3]);
                ship.pitchDeg = f(q[4]);
                ship.rollDeg = f(q[5]);
                ship.throttle = Math.max(0f, Math.min(1f, f(q[6])));
                ship.inOrbit = true;
                return true;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("orbitdock")) {
            Ship ship = playerShip(playerId);
            if (ship == null) {
                return false;
            }
            ship.inOrbit = false;
            ship.throttle = 0f;
            return true;
        }
        if (cmd.startsWith("orbithit:")) {
            String[] q = cmd.substring(9).split(",");
            if (q.length < 2) {
                return false;
            }
            try {
                return applyOrbitHit(playerId, Integer.parseInt(q[0].trim()), f(q[1]));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("unbuild:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            String[] p = cmd.substring(8).split(",");
            if (p.length < 3) {
                return false;
            }
            try {
                return unbuild(playerId, Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return false;
    }

    private static float f(String s) {
        return Float.parseFloat(s.trim());
    }

    public Prop spawnProp(int playerId, String model, float x, float y, float z, float yawDeg) {
        if (props.size() >= MAX_PROPS || model == null || !SPAWN_MODELS.contains(model)) {
            return null;
        }
        Prop p = new Prop();
        p.id = nextPropId++;
        p.model = model;
        p.x = x;
        p.y = y;
        p.z = z;
        p.yawDeg = yawDeg;
        props.put(p.id, p);
        log.add("spawn:" + p.id + ":" + model);
        return p;
    }

    /** Radial explosion impulse: pushes nearby props away and wakes them up. */
    public boolean explode(float x, float y, float z, float radius) {
        if (radius <= 0f) {
            return false;
        }
        int affected = 0;
        for (Prop p : props.values()) {
            float dx = p.x - x, dy = p.y - y, dz = p.z - z;
            float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > radius) {
                continue;
            }
            float falloff = 1f - d / radius;
            float inv = 1f / Math.max(0.2f, d);
            float kick = 26f * falloff;
            p.vx += dx * inv * kick;
            p.vy += (dy * inv + 0.6f) * kick;
            p.vz += dz * inv * kick;
            p.settled = false;
            affected++;
        }
        log.add("explode:" + affected);
        return affected > 0;
    }

    private Ship getOrCreateShip(int playerId) {
        Ship s = playerShip(playerId);
        if (s == null) {
            s = new Ship();
            s.id = nextShipId++;
            s.ownerId = playerId;
            Player owner = players.get(playerId);
            s.blueprint.name = (owner != null ? owner.name : "Player") + " Ship";
            ships.put(s.id, s);
        }
        return s;
    }

    public boolean build(int playerId, int x, int y, int z, ShipModule module) {
        Player p = players.get(playerId);
        if (p == null) {
            return false;
        }
        Ship ship = getOrCreateShip(playerId);
        if (!ship.blueprint.place(x, y, z, module, p.resources, creative)) {
            return false;
        }
        log.add("build:" + playerId + ":" + x + "," + y + "," + z + ":" + module);
        return true;
    }

    public boolean unbuild(int playerId, int x, int y, int z) {
        Player p = players.get(playerId);
        Ship ship = playerShip(playerId);
        if (p == null || ship == null) {
            return false;
        }
        ShipModule m = ship.blueprint.remove(x, y, z, p.resources, creative);
        if (m == null) {
            return false;
        }
        log.add("unbuild:" + playerId + ":" + x + "," + y + "," + z + ":" + m);
        return true;
    }

    /** Advances prop physics (gravity, ground bounce, settling). */
    public void step(float dt, GroundHeight ground) {
        dt = Math.min(Math.max(dt, 0f), 0.05f);
        for (Prop p : props.values()) {
            if (p.settled) {
                continue;
            }
            p.vy -= GRAVITY * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
            // Prop origins sit at their base (models are authored with y=0 on the ground plane).
            float restY = ground != null ? ground.height(p.x, p.z) : 0f;
            if (p.y <= restY) {
                p.y = restY;
                if (p.vy < -4f) {
                    p.vy = -p.vy * 0.32f;
                } else {
                    p.vy = 0f;
                }
                p.vx *= 0.62f;
                p.vz *= 0.62f;
                if (Math.abs(p.vy) < 0.8f && p.vx * p.vx + p.vz * p.vz < 0.05f) {
                    p.vy = 0f;
                    p.vx = 0f;
                    p.vz = 0f;
                    p.settled = true;
                }
            }
        }
    }

    /** Deterministic text snapshot (persistence + lobby snapshot payload). */
    public String save() {
        StringBuilder sb = new StringBuilder();
        sb.append("SANDBOX1\n");
        sb.append("name=").append(worldName.replace("\n", " ").replace("|", "/")).append('\n');
        sb.append("seed=").append(seed).append('\n');
        sb.append("creative=").append(creative ? 1 : 0).append('\n');
        sb.append("locked=").append(locked ? 1 : 0).append('\n');
        sb.append("host=").append(hostId).append('\n');
        sb.append("next=").append(nextPlayerId).append(',').append(nextPropId).append(',').append(nextShipId).append('\n');
        ensureOrbitRaiders();
        sb.append("orbit=").append(orbitTime).append(',').append(orbitKills).append('\n');
        for (OrbitRaider r : orbitRaiders.values()) {
            sb.append("O|").append(r.id).append('|').append(r.hp).append('|').append(r.maxHp).append('|')
                    .append(r.phase).append('|').append(r.alive ? 1 : 0).append('|').append(r.respawnTimer).append('\n');
        }
        for (Player p : players.values()) {
            sb.append("P|").append(p.id).append('|').append(p.name.replace("|", "/")).append('|')
                    .append(p.x).append('|').append(p.y).append('|').append(p.z).append('|')
                    .append(p.yawDeg).append('|').append(p.pitchDeg).append('|');
            int[] r = p.resources.raw();
            sb.append(r[0]).append(',').append(r[1]).append(',').append(r[2]).append(',').append(r[3]).append('\n');
        }
        for (Prop p : props.values()) {
            sb.append("R|").append(p.id).append('|').append(p.model.replace("|", "/")).append('|')
                    .append(p.x).append('|').append(p.y).append('|').append(p.z).append('|').append(p.yawDeg).append('|')
                    .append(p.vx).append('|').append(p.vy).append('|').append(p.vz).append('|').append(p.settled ? 1 : 0)
                    .append('|').append(p.scale).append('\n');
        }
        for (Ship s : ships.values()) {
            String b64 = Base64.getEncoder().encodeToString(s.blueprint.serialize().getBytes(StandardCharsets.UTF_8));
            sb.append("S|").append(s.id).append('|').append(s.ownerId).append('|')
                    .append(s.x).append('|').append(s.y).append('|').append(s.z).append('|')
                    .append(s.yawDeg).append('|').append(s.pitchDeg).append('|').append(s.rollDeg).append('|')
                    .append(s.inOrbit ? 1 : 0).append('|').append(s.throttle).append('|').append(b64).append('\n');
        }
        return sb.toString();
    }

    public static SandboxWorld load(String text) {
        SandboxWorld w = new SandboxWorld();
        if (text == null || text.isBlank()) {
            return w;
        }
        boolean header = false;
        for (String line : text.split("\n")) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (!header) {
                if (!line.equals("SANDBOX1")) {
                    return w;
                }
                header = true;
                continue;
            }
            try {
                if (line.startsWith("name=")) {
                    w.worldName = line.substring(5);
                } else if (line.startsWith("seed=")) {
                    w.seed = Long.parseLong(line.substring(5));
                } else if (line.startsWith("creative=")) {
                    w.creative = line.substring(9).equals("1");
                } else if (line.startsWith("locked=")) {
                    w.locked = line.substring(7).equals("1");
                } else if (line.startsWith("host=")) {
                    w.hostId = Integer.parseInt(line.substring(5));
                } else if (line.startsWith("next=")) {
                    String[] p = line.substring(5).split(",");
                    w.nextPlayerId = Integer.parseInt(p[0]);
                    w.nextPropId = Integer.parseInt(p[1]);
                    w.nextShipId = Integer.parseInt(p[2]);
                } else if (line.startsWith("orbit=")) {
                    String[] p = line.substring(6).split(",");
                    w.orbitTime = Float.parseFloat(p[0]);
                    if (p.length > 1) {
                        w.orbitKills = Integer.parseInt(p[1]);
                    }
                } else if (line.startsWith("O|")) {
                    String[] p = line.split("\\|", 7);
                    OrbitRaider r = new OrbitRaider();
                    r.id = Integer.parseInt(p[1]);
                    r.hp = Float.parseFloat(p[2]);
                    r.maxHp = Float.parseFloat(p[3]);
                    r.phase = Float.parseFloat(p[4]);
                    r.alive = p[5].equals("1");
                    r.respawnTimer = Float.parseFloat(p[6]);
                    w.orbitRaiders.put(r.id, r);
                } else if (line.startsWith("P|")) {
                    String[] p = line.split("\\|", 9);
                    Player pl = new Player();
                    pl.id = Integer.parseInt(p[1]);
                    pl.name = p[2];
                    pl.x = Float.parseFloat(p[3]);
                    pl.y = Float.parseFloat(p[4]);
                    pl.z = Float.parseFloat(p[5]);
                    pl.yawDeg = Float.parseFloat(p[6]);
                    pl.pitchDeg = Float.parseFloat(p[7]);
                    String[] r = p[8].split(",");
                    for (int i = 0; i < 4 && i < r.length; i++) {
                        int cur = pl.resources.count(Resource.values()[i]);
                        pl.resources.add(Resource.values()[i], Integer.parseInt(r[i]) - cur);
                    }
                    w.players.put(pl.id, pl);
                } else if (line.startsWith("R|")) {
                    String[] p = line.split("\\|", 12);
                    Prop pr = new Prop();
                    pr.id = Integer.parseInt(p[1]);
                    pr.model = p[2];
                    pr.x = Float.parseFloat(p[3]);
                    pr.y = Float.parseFloat(p[4]);
                    pr.z = Float.parseFloat(p[5]);
                    pr.yawDeg = Float.parseFloat(p[6]);
                    pr.vx = Float.parseFloat(p[7]);
                    pr.vy = Float.parseFloat(p[8]);
                    pr.vz = Float.parseFloat(p[9]);
                    pr.settled = p[10].equals("1");
                    pr.scale = Float.parseFloat(p[11]);
                    w.props.put(pr.id, pr);
                } else if (line.startsWith("S|")) {
                    String[] p = line.split("\\|", 12);
                    Ship s = new Ship();
                    s.id = Integer.parseInt(p[1]);
                    s.ownerId = Integer.parseInt(p[2]);
                    s.x = Float.parseFloat(p[3]);
                    s.y = Float.parseFloat(p[4]);
                    s.z = Float.parseFloat(p[5]);
                    s.yawDeg = Float.parseFloat(p[6]);
                    s.pitchDeg = Float.parseFloat(p[7]);
                    s.rollDeg = Float.parseFloat(p[8]);
                    s.inOrbit = p[9].equals("1");
                    int b64Index;
                    if (p.length >= 12) {
                        s.throttle = Float.parseFloat(p[10]);
                        b64Index = 11;
                    } else {
                        b64Index = 10; // v0.3.0 snapshots stored the blueprint at column 10
                    }
                    String blueprintText = new String(Base64.getDecoder().decode(p[b64Index]), StandardCharsets.UTF_8);
                    ShipBlueprint bp = ShipBlueprint.deserialize(blueprintText);
                    s.blueprint.name = bp.name;
                    for (Map.Entry<String, ShipModule> en : bp.cells().entrySet()) {
                        String[] xyz = en.getKey().split(",");
                        s.blueprint.place(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]),
                                en.getValue(), null, true);
                    }
                    w.ships.put(s.id, s);
                }
            } catch (RuntimeException ignored) {
                // Skip malformed lines rather than losing the whole world snapshot.
            }
        }
        return w;
    }
}
