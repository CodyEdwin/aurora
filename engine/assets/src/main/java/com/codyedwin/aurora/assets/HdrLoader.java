package com.codyedwin.aurora.assets;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Radiance RGBE (.hdr) decoder producing linear float RGB. Handles both flat and new-style RLE
 * scanlines. Used for pre-baked environment maps and HDR test fixtures.
 */
public final class HdrLoader {
    public static final class HdrImage {
        public final int width;
        public final int height;
        /** Linear RGB floats, 3 per pixel, top-to-bottom. */
        public final float[] rgb;

        public HdrImage(int width, int height, float[] rgb) {
            this.width = width;
            this.height = height;
            this.rgb = rgb;
        }
    }

    private HdrLoader() {
    }

    public static HdrImage load(byte[] data) {
        int pos = 0;
        // Header: magic line, key=value lines until an empty line.
        String first = readLine(data, pos);
        if (!first.startsWith("#?")) {
            throw new IllegalArgumentException("Not a Radiance HDR file");
        }
        pos += first.length() + 1;
        int width = -1;
        int height = -1;
        // Skip header lines until blank line, then parse resolution.
        while (pos < data.length) {
            String line = readLine(data, pos);
            pos += line.length() + 1;
            if (line.isEmpty()) {
                String res = readLine(data, pos);
                pos += res.length() + 1;
                String[] parts = res.trim().split("\\s+");
                if (parts.length != 4) {
                    throw new IllegalArgumentException("Bad HDR resolution line: " + res);
                }
                width = Integer.parseInt(parts[3]);
                height = Integer.parseInt(parts[1]);
                break;
            }
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Missing HDR resolution");
        }
        byte[] scan = new byte[width * 4];
        float[] rgb = new float[width * height * 3];
        int out = 0;
        for (int y = 0; y < height; y++) {
            if (width >= 8 && width <= 32767 && pos + 4 <= data.length
                    && (data[pos] & 0xFF) == 2 && (data[pos + 1] & 0xFF) == 2
                    && (((data[pos + 2] & 0xFF) << 8) | (data[pos + 3] & 0xFF)) == width) {
                pos += 4;
                for (int c = 0; c < 4; c++) {
                    int x = 0;
                    while (x < width) {
                        int count = data[pos++] & 0xFF;
                        if (count > 128) {
                            int run = count - 128;
                            byte value = data[pos++];
                            for (int i = 0; i < run; i++) {
                                scan[(x++) * 4 + c] = value;
                            }
                        } else {
                            for (int i = 0; i < count; i++) {
                                scan[(x++) * 4 + c] = data[pos++];
                            }
                        }
                    }
                }
            } else {
                System.arraycopy(data, pos, scan, 0, width * 4);
                pos += width * 4;
            }
            for (int x = 0; x < width; x++) {
                int r = scan[x * 4] & 0xFF;
                int g = scan[x * 4 + 1] & 0xFF;
                int b = scan[x * 4 + 2] & 0xFF;
                int e = scan[x * 4 + 3] & 0xFF;
                if (e == 0) {
                    rgb[out++] = 0f;
                    rgb[out++] = 0f;
                    rgb[out++] = 0f;
                } else {
                    float f = (float) Math.pow(2.0, e - 136);
                    rgb[out++] = (r + 0.5f) * f;
                    rgb[out++] = (g + 0.5f) * f;
                    rgb[out++] = (b + 0.5f) * f;
                }
            }
        }
        return new HdrImage(width, height, rgb);
    }

    private static String readLine(byte[] data, int pos) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (pos < data.length && data[pos] != '\n') {
            if (data[pos] != '\r') {
                out.write(data[pos]);
            }
            pos++;
        }
        return out.toString(StandardCharsets.US_ASCII);
    }

    /** Encodes linear RGB floats into an uncompressed Radiance HDR byte stream (used by tests/tools). */
    public static byte[] encodeFlat(int width, int height, float[] rgb) {
        StringBuilder header = new StringBuilder();
        header.append("#?RADIANCE\nFORMAT=32-bit_rle_rgbe\n\n-Y ").append(height).append(" +X ").append(width).append('\n');
        byte[] head = header.toString().getBytes(StandardCharsets.US_ASCII);
        byte[] out = new byte[head.length + width * height * 4];
        System.arraycopy(head, 0, out, 0, head.length);
        int p = head.length;
        for (int i = 0; i < width * height; i++) {
            float r = Math.max(0f, rgb[i * 3]);
            float g = Math.max(0f, rgb[i * 3 + 1]);
            float b = Math.max(0f, rgb[i * 3 + 2]);
            float max = Math.max(r, Math.max(g, b));
            if (max < 1e-32f) {
                out[p++] = 0;
                out[p++] = 0;
                out[p++] = 0;
                out[p++] = 0;
            } else {
                int e = (int) Math.ceil(Math.log(max) / Math.log(2.0));
                float scale = (float) Math.pow(2.0, -e) * 256f;
                out[p++] = (byte) Math.min(255, (int) (r * scale));
                out[p++] = (byte) Math.min(255, (int) (g * scale));
                out[p++] = (byte) Math.min(255, (int) (b * scale));
                out[p++] = (byte) (e + 128);
            }
        }
        return out;
    }
}
