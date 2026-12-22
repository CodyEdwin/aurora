package com.codyedwin.aurora.net;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.MessageToByteEncoder;
import java.util.List;

/** Length-prefixed packet framing (4-byte length incl. type, 1-byte type, payload). */
public final class PacketCodec {
    public static final int MAX_FRAME = 4 * 1024 * 1024;

    private PacketCodec() {
    }

    public static final class Decoder extends ByteToMessageDecoder {
        @Override
        protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
            if (in.readableBytes() < 4) {
                return;
            }
            in.markReaderIndex();
            int len = in.readInt();
            if (len < 1 || len > MAX_FRAME) {
                ctx.close();
                return;
            }
            if (in.readableBytes() < len) {
                in.resetReaderIndex();
                return;
            }
            byte type = in.readByte();
            byte[] payload = new byte[len - 1];
            in.readBytes(payload);
            out.add(new Packet(type, payload));
        }
    }

    public static final class Encoder extends MessageToByteEncoder<Packet> {
        @Override
        protected void encode(ChannelHandlerContext ctx, Packet msg, ByteBuf out) {
            out.writeInt(1 + msg.payload.length);
            out.writeByte(msg.type);
            out.writeBytes(msg.payload);
        }
    }

    public static Packet ofString(byte type, String text) {
        return new Packet(type, text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public static String string(Packet p) {
        return new String(p.payload, java.nio.charset.StandardCharsets.UTF_8);
    }
}
