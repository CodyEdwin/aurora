package com.codyedwin.aurora.net;

import io.netty.channel.Channel;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/** Small payload helpers shared by host/client/relay endpoints. */
final class NetUtil {
    private NetUtil() {
    }

    static byte[] join(String... parts) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bos);
            for (String s : parts) {
                out.writeUTF(s == null ? "" : s);
            }
            return bos.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static String[] split(byte[] payload, int count) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            String[] out = new String[count];
            for (int i = 0; i < count; i++) {
                out[i] = in.readUTF();
            }
            return out;
        } catch (java.io.IOException e) {
            return new String[0];
        }
    }

    /** Serializes a packet body (type + payload, no length prefix) for relay data frames. */
    static byte[] encodeInner(Packet p) {
        byte[] out = new byte[1 + p.payload.length];
        out[0] = p.type;
        System.arraycopy(p.payload, 0, out, 1, p.payload.length);
        return out;
    }

    static Packet decodeInner(byte[] data, int offset) {
        if (data.length - offset < 1) {
            return null;
        }
        byte[] payload = new byte[data.length - offset - 1];
        System.arraycopy(data, offset + 1, payload, 0, payload.length);
        return new Packet(data[offset], payload);
    }

    static byte[] wrapSlot(int slot, byte[] inner) {
        byte[] out = new byte[4 + inner.length];
        out[0] = (byte) (slot >> 24);
        out[1] = (byte) (slot >> 16);
        out[2] = (byte) (slot >> 8);
        out[3] = (byte) slot;
        System.arraycopy(inner, 0, out, 4, inner.length);
        return out;
    }

    static int slotOf(byte[] data) {
        return ((data[0] & 0xFF) << 24) | ((data[1] & 0xFF) << 16) | ((data[2] & 0xFF) << 8) | (data[3] & 0xFF);
    }

    static String utf(byte[] data) {
        return new String(data, StandardCharsets.UTF_8);
    }

    static byte[] utf(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
