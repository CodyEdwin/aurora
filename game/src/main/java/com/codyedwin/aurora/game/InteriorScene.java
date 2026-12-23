package com.codyedwin.aurora.game;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.render.GpuModel;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.sandbox.ShipInteriorLayout;
import com.codyedwin.aurora.sandbox.ShipLoot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Renders the walk-around ship interior procedurally from a {@link ShipInteriorLayout}: hull-panel
 * decks, walls with real door openings and window cut-outs (so the regular orbit scene shows
 * through), consoles/reactor/crates/bunks as stations, crew avatars and accent point lights. All
 * geometry is expressed in ship-local metres and transformed by the host ship's orbital pose, so
 * the interior shares the ship's coasting motion and space drifts past the windows.
 *
 * <p>Uses only already-generated models batched by {@link RenderScene} (no new shaders, a handful
 * of static batches) to stay inside the MOBILE draw budget.
 */
public final class InteriorScene {
    /** One crew figure standing in the local deck at (x, z) facing yawDeg. */
    public static final class CrewAvatar {
        public float x, z, yawDeg;
        public float r = 0.42f, g = 0.92f, b = 0.55f;

        public CrewAvatar(float x, float z, float yawDeg) {
            this.x = x;
            this.z = z;
            this.yawDeg = yawDeg;
        }
    }

    private static final class Opening {
        float min, max, bottom, top;

        Opening(float min, float max, float bottom, float top) {
            this.min = min;
            this.max = max;
            this.bottom = bottom;
            this.top = top;
        }
    }

    private final GpuModel panelModel;
    private final GpuModel consoleModel;
    private final GpuModel reactorModel;
    private final GpuModel engineModel;
    private final GpuModel crateModel;
    private final GpuModel pilotModel;
    private final GpuModel gunnerModel;
    private final GpuModel crewModel;
    private final Matrix4 local = new Matrix4();
    private final Matrix4 tmp = new Matrix4();
    private final Vector3 lightPos = new Vector3();
    private final List<Opening> openings = new ArrayList<>();

    public InteriorScene(Content content) {
        panelModel = content.model("ship_hull");
        consoleModel = content.model("terminal");
        reactorModel = content.model("ship_power");
        engineModel = content.model("ship_engine");
        crateModel = content.model("cargo_container");
        pilotModel = content.model("ship_cockpit");
        gunnerModel = content.model("ship_cannon");
        crewModel = content.model("pathfinder");
    }

    /**
     * Adds the interior shell, stations, lights and crew to {@code scene}. {@code shipPose} is the
     * ship's world transform (see {@link OrbitScene#poseTransform}).
     */
    public void populate(ShipInteriorLayout layout, Matrix4 shipPose, List<CrewAvatar> crew, RenderScene scene) {
        populate(layout, shipPose, crew, Collections.emptySet(), scene);
    }

    /**
     * v1.0 overload with interior loot state: unopened searchable containers glow in their room
     * accent colour, opened ones are dimmed and slightly sunken so players can read the room.
     */
    public void populate(ShipInteriorLayout layout, Matrix4 shipPose, List<CrewAvatar> crew,
                         Set<String> looted, RenderScene scene) {
        if (layout == null || shipPose == null) {
            return;
        }
        // Corridor shell first (no windows), then each named room.
        drawShell(scene, shipPose, ShipInteriorLayout.CORRIDOR_RECT, ShipInteriorLayout.CORRIDOR_CEILING,
                layout, null, 0.78f, 0.9f, 1.05f);
        lightPos.set(ShipInteriorLayout.CORRIDOR_RECT.centerX(), 2.05f, ShipInteriorLayout.CORRIDOR_RECT.centerZ()).mul(shipPose);
        scene.pointLights.add(new RenderScene.PointLight().set(lightPos.x, lightPos.y, lightPos.z,
                0.78f, 0.9f, 1.0f, 2.3f, 15f));
        for (ShipInteriorLayout.Room room : layout.rooms) {
            drawShell(scene, shipPose, room.rect, room.ceilingHeight, layout, room, 0.86f, 0.96f, 1.1f);
            drawStations(scene, shipPose, layout, room);
            float[] acc = ShipInteriorLayout.accent(room.id);
            lightPos.set(room.rect.centerX(), Math.min(2.0f, room.ceilingHeight - 0.5f), room.rect.centerZ()).mul(shipPose);
            scene.pointLights.add(new RenderScene.PointLight().set(lightPos.x, lightPos.y, lightPos.z,
                    acc[0], acc[1], acc[2], 3.0f, 15f));
        }
        if (crew != null) {
            for (CrewAvatar a : crew) {
                local.idt().translate(a.x, 0f, a.z).rotate(Vector3.Y, -a.yawDeg).scl(0.92f);
                tmp.set(shipPose).mul(local);
                scene.draw(crewModel, tmp, a.r, a.g, a.b, 1f);
            }
        }
        drawLootContainers(scene, shipPose, layout, looted);
    }

    /** Draws the searchable loot containers for every room present on this deck. */
    private void drawLootContainers(RenderScene scene, Matrix4 shipPose, ShipInteriorLayout layout, Set<String> looted) {
        for (ShipLoot.ContainerKind k : ShipLoot.containers(layout)) {
            boolean opened = looted != null && looted.contains(k.id);
            float scale = switch (k) {
                case PILOT_CASE -> 0.30f;
                case CREW_LOCKER -> 0.38f;
                case CARGO_CRATE -> 0.48f;
                case TOOLBOX -> 0.28f;
            };
            if (opened) {
                place(scene, crateModel, shipPose, k.x, 0f, k.z, scale * 0.82f, k.yawDeg, 0.30f, 0.33f, 0.36f);
            } else {
                float[] acc = ShipInteriorLayout.accent(k.room);
                place(scene, crateModel, shipPose, k.x, 0f, k.z, scale,
                        k.yawDeg, Math.min(1f, acc[0] * 0.9f + 0.12f), Math.min(1f, acc[1] * 0.9f + 0.12f),
                        Math.min(1f, acc[2] * 0.9f + 0.12f));
            }
        }
    }

    private void drawShell(RenderScene scene, Matrix4 shipPose, ShipInteriorLayout.Rect rect, float ceiling,
                           ShipInteriorLayout layout, ShipInteriorLayout.Room room,
                           float wr, float wg, float wb) {
        float cx = rect.centerX(), cz = rect.centerZ(), width = rect.width(), depth = rect.depth();
        // Floor (deck) and ceiling slabs: ship_hull models flattened into 10 cm slabs.
        panel(scene, panelModel, shipPose, cx, -0.05f, cz, width, 0.10f, depth, 0f, 0.84f, 0.9f, 1.0f);
        panel(scene, panelModel, shipPose, cx, ceiling + 0.05f, cz, width, 0.10f, depth, 0f, 0.52f, 0.6f, 0.72f);
        // Four wall planes with window and doorway openings.
        drawWall(scene, shipPose, layout, room, ShipInteriorLayout.Wall.FRONT, rect.z0, rect.x0, rect.x1, ceiling, wr, wg, wb);
        drawWall(scene, shipPose, layout, room, ShipInteriorLayout.Wall.BACK, rect.z1, rect.x0, rect.x1, ceiling, wr, wg, wb);
        drawWall(scene, shipPose, layout, room, ShipInteriorLayout.Wall.LEFT, rect.x0, rect.z0, rect.z1, ceiling, wr, wg, wb);
        drawWall(scene, shipPose, layout, room, ShipInteriorLayout.Wall.RIGHT, rect.x1, rect.z0, rect.z1, ceiling, wr, wg, wb);
    }

    private void drawWall(RenderScene scene, Matrix4 shipPose, ShipInteriorLayout layout, ShipInteriorLayout.Room room,
                          ShipInteriorLayout.Wall wall, float plane, float spanMin, float spanMax, float ceiling,
                          float wr, float wg, float wb) {
        openings.clear();
        if (room != null) {
            for (ShipInteriorLayout.Window win : room.windows) {
                if (win.wall == wall && Math.abs(win.plane - plane) < 0.02f) {
                    openings.add(new Opening(win.minAlong(), win.maxAlong(), win.sillY,
                            Math.min(ceiling, win.sillY + win.height)));
                }
            }
        }
        boolean alongX = wall == ShipInteriorLayout.Wall.FRONT || wall == ShipInteriorLayout.Wall.BACK;
        for (ShipInteriorLayout.Rect d : layout.doorways) {
            float overlapMin, overlapMax;
            boolean crosses;
            if (alongX) {
                crosses = plane >= d.z0 - 0.05f && plane <= d.z1 + 0.05f;
                overlapMin = Math.max(spanMin, d.x0);
                overlapMax = Math.min(spanMax, d.x1);
            } else {
                crosses = plane >= d.x0 - 0.05f && plane <= d.x1 + 0.05f;
                overlapMin = Math.max(spanMin, d.z0);
                overlapMax = Math.min(spanMax, d.z1);
            }
            if (crosses && overlapMax - overlapMin > 0.2f) {
                openings.add(new Opening(overlapMin, overlapMax, 0f, Math.min(ceiling, 2.25f)));
            }
        }
        openings.sort(Comparator.comparingDouble(o -> o.min));
        float cursor = spanMin;
        for (Opening op : openings) {
            float a = Math.max(spanMin, Math.min(spanMax, op.min));
            float b = Math.max(spanMin, Math.min(spanMax, op.max));
            if (b <= a + 0.01f) {
                continue;
            }
            if (a > cursor + 0.02f) {
                wallSegment(scene, shipPose, wall, plane, cursor, a, 0f, ceiling, wr, wg, wb);
            }
            if (op.bottom > 0.05f) {
                wallSegment(scene, shipPose, wall, plane, a, b, 0f, Math.min(op.bottom, ceiling), wr, wg, wb);
            }
            if (op.top < ceiling - 0.05f) {
                wallSegment(scene, shipPose, wall, plane, a, b, Math.max(0f, op.top), ceiling, wr, wg, wb);
            }
            cursor = Math.max(cursor, b);
        }
        if (cursor < spanMax - 0.02f) {
            wallSegment(scene, shipPose, wall, plane, cursor, spanMax, 0f, ceiling, wr, wg, wb);
        }
    }

    private void wallSegment(RenderScene scene, Matrix4 shipPose, ShipInteriorLayout.Wall wall, float plane,
                             float a, float b, float y0, float y1, float r, float g, float bl) {
        float len = b - a;
        float h = y1 - y0;
        if (len <= 0.02f || h <= 0.02f) {
            return;
        }
        float mid = (a + b) * 0.5f;
        float cy = (y0 + y1) * 0.5f;
        if (wall == ShipInteriorLayout.Wall.FRONT || wall == ShipInteriorLayout.Wall.BACK) {
            panel(scene, panelModel, shipPose, mid, cy, plane, len, h, 0.14f, 0f, r, g, bl);
        } else {
            panel(scene, panelModel, shipPose, plane, cy, mid, len, h, 0.14f, 90f, r, g, bl);
        }
    }

    private void drawStations(RenderScene scene, Matrix4 shipPose, ShipInteriorLayout layout,
                              ShipInteriorLayout.Room room) {
        for (ShipInteriorLayout.Station st : room.stations) {
            switch (st.kind) {
                case CONSOLE -> place(scene, consoleModel, shipPose, st.x, 0f, st.z, 0.88f, st.yawDeg, 0.85f, 0.95f, 1.0f);
                case REACTOR -> place(scene, reactorModel, shipPose, st.x, 0.78f, st.z, 0.86f, st.yawDeg, 0.92f, 0.78f, 0.62f);
                case ENGINE -> place(scene, engineModel, shipPose, st.x, 0.55f, st.z, 0.8f, st.yawDeg, 0.78f, 0.86f, 1.0f);
                case CRATE -> place(scene, crateModel, shipPose, st.x, 0f, st.z, 0.42f, st.yawDeg, 0.88f, 0.8f, 0.58f);
                case BUNK -> place(scene, crateModel, shipPose, st.x, 0f, st.z, 0.34f, st.yawDeg, 0.62f, 0.78f, 0.68f);
                case PILOT_SEAT -> place(scene, pilotModel, shipPose, st.x, 0.38f, st.z, 0.34f, st.yawDeg, 0.62f, 0.86f, 0.98f);
                case GUNNER_SEAT -> place(scene, gunnerModel, shipPose, st.x, 0.42f, st.z, 0.34f, st.yawDeg, 0.92f, 0.8f, 0.52f);
                case TABLE -> panel(scene, panelModel, shipPose, st.x, 0.46f, st.z, 1.2f, 0.42f, 0.7f, st.yawDeg, 0.6f, 0.56f, 0.48f);
            }
        }
    }

    private void place(RenderScene scene, GpuModel model, Matrix4 shipPose, float x, float y, float z,
                       float scale, float yawDeg, float r, float g, float b) {
        local.idt().translate(x, y, z).rotate(Vector3.Y, -yawDeg).scl(scale);
        tmp.set(shipPose).mul(local);
        scene.draw(model, tmp, r, g, b, 1f);
    }

    private void panel(RenderScene scene, GpuModel model, Matrix4 shipPose, float cx, float cy, float cz,
                       float lenX, float height, float thick, float yawDeg, float r, float g, float b) {
        local.idt().translate(cx, cy, cz).rotate(Vector3.Y, yawDeg).scl(lenX * 0.5f, height * 0.5f, thick * 0.5f);
        tmp.set(shipPose).mul(local);
        scene.draw(model, tmp, r, g, b, 1f);
    }
}
