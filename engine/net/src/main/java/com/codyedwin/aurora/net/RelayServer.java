package com.codyedwin.aurora.net;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Passphrase rendezvous relay: hosts register a lobby code, clients join with the same code, and
 * the relay forwards framed packets between them. Hosts and clients only make outbound connections,
 * so no port forwarding is needed on either side. Control frames use {@link Packet} types 40-48.
 */
public final class RelayServer implements AutoCloseable {
    private static final class Lobby {
        Channel host;
        final Map<Integer, Channel> clients = new ConcurrentHashMap<>();
        final AtomicInteger nextSlot = new AtomicInteger(1);
        String worldName = "";
        int capacity = 8;
    }

    private final EventLoopGroup boss = new NioEventLoopGroup(1);
    private final EventLoopGroup worker = new NioEventLoopGroup(2);
    private final Map<String, Lobby> lobbies = new ConcurrentHashMap<>();
    private final Map<Channel, String> hostCodes = new ConcurrentHashMap<>();
    private final Map<Channel, Integer> clientSlots = new ConcurrentHashMap<>();
    private final Map<Channel, String> clientCodes = new ConcurrentHashMap<>();
    private Channel serverChannel;

    public RelayServer start(int port) throws InterruptedException {
        ServerBootstrap b = new ServerBootstrap();
        b.group(boss, worker).channel(NioServerSocketChannel.class).childHandler(new ChannelInitializer<SocketChannel>() {
            @Override
            protected void initChannel(SocketChannel ch) {
                ch.pipeline().addLast(new PacketCodec.Decoder(), new PacketCodec.Encoder(), new Handler());
            }
        });
        serverChannel = b.bind(port).sync().channel();
        return this;
    }

    public int port() {
        return ((java.net.InetSocketAddress) serverChannel.localAddress()).getPort();
    }

    public int lobbyCount() {
        return lobbies.size();
    }

    private final class Handler extends SimpleChannelInboundHandler<Packet> {
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, Packet p) {
            Channel ch = ctx.channel();
            switch (p.type) {
                case Packet.RELAY_REGISTER -> {
                    String[] parts = PacketCodec.string(p).split("\\|", 3);
                    String code = LobbyCode.normalize(parts[0]);
                    if (code.isEmpty() || lobbies.containsKey(code)) {
                        ctx.close();
                        return;
                    }
                    Lobby lobby = new Lobby();
                    lobby.host = ch;
                    if (parts.length > 1 && !parts[1].isEmpty()) {
                        lobby.worldName = parts[1];
                    }
                    if (parts.length > 2) {
                        try {
                            lobby.capacity = Math.max(1, Math.min(64, Integer.parseInt(parts[2])));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    lobbies.put(code, lobby);
                    hostCodes.put(ch, code);
                    ctx.writeAndFlush(PacketCodec.ofString(Packet.RELAY_REGISTER_OK, code));
                }
                case Packet.RELAY_JOIN -> {
                    String code = LobbyCode.normalize(PacketCodec.string(p));
                    Lobby lobby = lobbies.get(code);
                    if (lobby == null) {
                        ctx.writeAndFlush(PacketCodec.ofString(Packet.RELAY_JOIN_ERR, "No lobby with that code"));
                        return;
                    }
                    if (lobby.clients.size() >= lobby.capacity) {
                        ctx.writeAndFlush(PacketCodec.ofString(Packet.RELAY_JOIN_ERR, "Lobby is full"));
                        return;
                    }
                    int slot = lobby.nextSlot.getAndIncrement();
                    lobby.clients.put(slot, ch);
                    clientSlots.put(ch, slot);
                    clientCodes.put(ch, code);
                    ctx.writeAndFlush(PacketCodec.ofString(Packet.RELAY_JOIN_OK, String.valueOf(slot)));
                    lobby.host.writeAndFlush(PacketCodec.ofString(Packet.RELAY_CLIENT_JOINED, String.valueOf(slot)));
                }
                case Packet.RELAY_DATA_CLIENT_TO_HOST -> {
                    Integer slot = clientSlots.get(ch);
                    String code = clientCodes.get(ch);
                    if (slot == null || code == null) {
                        return;
                    }
                    Lobby lobby = lobbies.get(code);
                    if (lobby != null) {
                        byte[] out = new byte[4 + p.payload.length];
                        out[0] = (byte) (slot >> 24);
                        out[1] = (byte) (slot >> 16);
                        out[2] = (byte) (slot >> 8);
                        out[3] = (byte) (int) slot;
                        System.arraycopy(p.payload, 0, out, 4, p.payload.length);
                        lobby.host.writeAndFlush(new Packet(Packet.RELAY_DATA_CLIENT_TO_HOST, out));
                    }
                }
                case Packet.RELAY_DATA_HOST_TO_CLIENT -> {
                    String code = hostCodes.get(ch);
                    if (code == null || p.payload.length < 4) {
                        return;
                    }
                    Lobby lobby = lobbies.get(code);
                    if (lobby == null) {
                        return;
                    }
                    int slot = ((p.payload[0] & 0xFF) << 24) | ((p.payload[1] & 0xFF) << 16)
                            | ((p.payload[2] & 0xFF) << 8) | (p.payload[3] & 0xFF);
                    Channel client = lobby.clients.get(slot);
                    if (client != null) {
                        byte[] data = new byte[p.payload.length - 4];
                        System.arraycopy(p.payload, 4, data, 0, data.length);
                        client.writeAndFlush(new Packet(Packet.RELAY_DATA_HOST_TO_CLIENT, data));
                    }
                }
                default -> {
                }
            }
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            Channel ch = ctx.channel();
            String hostCode = hostCodes.remove(ch);
            if (hostCode != null) {
                Lobby lobby = lobbies.remove(hostCode);
                if (lobby != null) {
                    for (Channel c : lobby.clients.values()) {
                        c.close();
                    }
                }
            }
            Integer slot = clientSlots.remove(ch);
            String code = clientCodes.remove(ch);
            if (slot != null && code != null) {
                Lobby lobby = lobbies.get(code);
                if (lobby != null) {
                    lobby.clients.remove(slot);
                    if (lobby.host.isActive()) {
                        lobby.host.writeAndFlush(PacketCodec.ofString(Packet.RELAY_CLIENT_LEFT, String.valueOf(slot)));
                    }
                }
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
        }
    }

    @Override
    public void close() {
        if (serverChannel != null) {
            serverChannel.close();
        }
        boss.shutdownGracefully();
        worker.shutdownGracefully();
    }
}
