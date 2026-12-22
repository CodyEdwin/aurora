package com.codyedwin.aurora.world;

import com.codyedwin.aurora.render.gl.GpuMesh;
import com.codyedwin.aurora.render.gl.VertexLayout;

/**
 * Builds terrain chunk meshes (world-space vertices + skirts to hide LOD cracks). Vertex layout:
 * position(3), normal(3), uv(2 world metres), splat weights(4) at locations 0..3.
 */
public final class TerrainChunk {
    public static final VertexLayout LAYOUT = VertexLayout.builder()
            .add(0, 3).add(1, 3).add(2, 2).add(3, 4).build();
    private static final VertexLayout INSTANCE_LAYOUT = VertexLayout.builder()
            .add(4, 4).add(5, 4).add(6, 4).add(7, 4).add(8, 4).build();

    private TerrainChunk() {
    }

    /** Builds one LOD mesh for chunk (cx, cz) covering [cx*size, (cx+1)*size) on X/Z. */
    public static GpuMesh build(TerrainField field, int cx, int cz, int chunkSize, int segments, float skirtDepth) {
        int n = segments;
        float step = chunkSize / (float) n;
        float ox = cx * chunkSize;
        float oz = cz * chunkSize;
        int gridVerts = (n + 1) * (n + 1);
        int skirtVerts = 4 * (n + 1);
        float[] vertices = new float[(gridVerts + skirtVerts) * 12];
        float[] normal = new float[3];
        float[] splat = new float[4];
        int v = 0;
        for (int j = 0; j <= n; j++) {
            float z = oz + j * step;
            for (int i = 0; i <= n; i++) {
                float x = ox + i * step;
                float h = field.height(x, z);
                field.normal(x, z, normal);
                field.splat(x, z, h, splat);
                v = put(vertices, v, x, h, z, normal, splat);
            }
        }
        // Skirt vertices along the four edges (duplicated edge positions lowered by skirtDepth).
        for (int side = 0; side < 4; side++) {
            for (int k = 0; k <= n; k++) {
                float x;
                float z;
                if (side == 0) {
                    x = ox + k * step;
                    z = oz;
                } else if (side == 1) {
                    x = ox + k * step;
                    z = oz + chunkSize;
                } else if (side == 2) {
                    x = ox;
                    z = oz + k * step;
                } else {
                    x = ox + chunkSize;
                    z = oz + k * step;
                }
                float h = field.height(x, z);
                field.normal(x, z, normal);
                field.splat(x, z, h, splat);
                // Use the lowered position but keep the original height's normal/splat.
                v = put(vertices, v, x, h, z, normal, splat);
                vertices[v - 12 + 1] = h - skirtDepth;
            }
        }
        int gridTris = n * n * 2;
        int skirtTris = 4 * n * 2;
        int[] indices = new int[(gridTris + skirtTris) * 3];
        int idx = 0;
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int a = j * (n + 1) + i;
                int b = a + 1;
                int c = a + (n + 1);
                int d = c + 1;
                indices[idx++] = a;
                indices[idx++] = c;
                indices[idx++] = b;
                indices[idx++] = b;
                indices[idx++] = c;
                indices[idx++] = d;
            }
        }
        int base = gridVerts;
        for (int side = 0; side < 4; side++) {
            int skirtBase = base + side * (n + 1);
            for (int k = 0; k < n; k++) {
                int e0, e1;
                if (side == 0) {
                    e0 = k;
                    e1 = k + 1;
                } else if (side == 1) {
                    e0 = n * (n + 1) + k;
                    e1 = e0 + 1;
                } else if (side == 2) {
                    e0 = k * (n + 1);
                    e1 = e0 + (n + 1);
                } else {
                    e0 = k * (n + 1) + n;
                    e1 = e0 + (n + 1);
                }
                int s0 = skirtBase + k;
                int s1 = skirtBase + k + 1;
                indices[idx++] = e0;
                indices[idx++] = s0;
                indices[idx++] = e1;
                indices[idx++] = e1;
                indices[idx++] = s0;
                indices[idx++] = s1;
            }
        }
        GpuMesh mesh = new GpuMesh(LAYOUT, vertices, indices, 4);
        // Identity instance stream so the shared shadow shader can draw terrain chunks.
        float[] identity = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 1, 1, 1, 1};
        mesh.setInstances(INSTANCE_LAYOUT, identity, 1);
        return mesh;
    }

    private static int put(float[] vertices, int v, float x, float y, float z, float[] normal, float[] splat) {
        vertices[v++] = x;
        vertices[v++] = y;
        vertices[v++] = z;
        vertices[v++] = normal[0];
        vertices[v++] = normal[1];
        vertices[v++] = normal[2];
        vertices[v++] = x;
        vertices[v++] = z;
        vertices[v++] = splat[0];
        vertices[v++] = splat[1];
        vertices[v++] = splat[2];
        vertices[v++] = splat[3];
        return v;
    }
}
