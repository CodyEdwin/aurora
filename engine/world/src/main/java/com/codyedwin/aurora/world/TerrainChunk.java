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

    /**
     * Builds one LOD mesh for chunk (cx, cz) covering [cx*size, (cx+1)*size) on X/Z.
     *
     * <p>Performance: heights are sampled once per grid vertex and normals are derived from the
     * height grid (central differences), and splat weights reuse that normal. The previous version
     * called {@code height()} nine times per vertex (height + 4-tap normal + splat's own normal),
     * which made a single LOD0 chunk take ~170 ms on a phone. Skirt vertices copy the edge grid
     * vertices instead of re-evaluating noise.
     */
    public static GpuMesh build(TerrainField field, int cx, int cz, int chunkSize, int segments, float skirtDepth) {
        int n = segments;
        int row = n + 1;
        float step = chunkSize / (float) n;
        float ox = cx * chunkSize;
        float oz = cz * chunkSize;
        int gridVerts = row * row;
        int skirtVerts = 4 * row;
        float[] heights = new float[gridVerts];
        for (int j = 0; j <= n; j++) {
            float z = oz + j * step;
            for (int i = 0; i <= n; i++) {
                heights[j * row + i] = field.height(ox + i * step, z);
            }
        }
        float[] vertices = new float[(gridVerts + skirtVerts) * 12];
        float[] normal = new float[3];
        float[] splat = new float[4];
        int v = 0;
        for (int j = 0; j <= n; j++) {
            float z = oz + j * step;
            int jD = Math.max(0, j - 1), jU = Math.min(n, j + 1);
            float dz = step * ((j > 0 && j < n) ? 2f : 1f);
            for (int i = 0; i <= n; i++) {
                float x = ox + i * step;
                int iL = Math.max(0, i - 1), iR = Math.min(n, i + 1);
                float dx = step * ((i > 0 && i < n) ? 2f : 1f);
                float h = heights[j * row + i];
                float hL = heights[j * row + iL];
                float hR = heights[j * row + iR];
                float hD = heights[jD * row + i];
                float hU = heights[jU * row + i];
                // Surface normal from central differences of the height grid.
                float nx = (hL - hR) / dx;
                float nz = (hD - hU) / dz;
                float inv = 1f / (float) Math.sqrt(nx * nx + 1f + nz * nz);
                nx *= inv;
                float ny = inv;
                nz *= inv;
                normal[0] = nx;
                normal[1] = ny;
                normal[2] = nz;
                field.splat(x, z, h, nx, ny, nz, splat);
                v = put(vertices, v, x, h, z, normal, splat);
            }
        }
        // Skirt vertices along the four edges: copy the edge grid vertex and lower it.
        for (int side = 0; side < 4; side++) {
            for (int k = 0; k <= n; k++) {
                int si, sj;
                if (side == 0) {
                    si = k;
                    sj = 0;
                } else if (side == 1) {
                    si = k;
                    sj = n;
                } else if (side == 2) {
                    si = 0;
                    sj = k;
                } else {
                    si = n;
                    sj = k;
                }
                int src = (sj * row + si) * 12;
                System.arraycopy(vertices, src, vertices, v, 12);
                vertices[v + 1] -= skirtDepth;
                v += 12;
            }
        }
        int gridTris = n * n * 2;
        int skirtTris = 4 * n * 2;
        int[] indices = new int[(gridTris + skirtTris) * 3];
        int idx = 0;
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int a = j * row + i;
                int b = a + 1;
                int c = a + row;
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
            int skirtBase = base + side * row;
            for (int k = 0; k < n; k++) {
                int e0, e1;
                if (side == 0) {
                    e0 = k;
                    e1 = k + 1;
                } else if (side == 1) {
                    e0 = n * row + k;
                    e1 = e0 + 1;
                } else if (side == 2) {
                    e0 = k * row;
                    e1 = e0 + row;
                } else {
                    e0 = k * row + n;
                    e1 = e0 + row;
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
