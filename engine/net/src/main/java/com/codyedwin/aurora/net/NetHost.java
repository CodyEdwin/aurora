package com.codyedwin.aurora.net;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Authoritative host session for a Starfall sandbox world. Runs either as a direct TCP server or
 * through {@link RelayServer} (outbound registration, no port forwarding). Handles the lobby
 * handshake (SF-XXXX-XXXX code, capacity, roster), distributes the world snapshot, broadcasts state
 * frames at the caller's cadence and exposes player command/chat callbacks.
 */
public final class NetHost implements AutoCloseable {
    public interface Listener {
        default void onPlayerJoined(int id, String name) {}
        default void onPlayerLeft(int id, String name) {}
        default void onCommand(int playerId, byte[] command) {}
        default void onChat(int playerId, String text) {}
    }

    private final String code;
    private final String worldName;
    private final long seed;
    private final int capacity;
    private volatile boolean creative;
    private final byte[] snapshot;
    private final Listener listener;
    private final Map<Integer, Channel> peers = new ConcurrentHashMap<>();
    private final Map<Integer, String> roster = new ConcurrentHashMap<>();
    private final Map<Channel, Integer> channelIds = new ConcurrentHashMap<>();
    private final AtomicInteger nextId = new AtomicInteger(1);
    private final EventLoopGroup boss = new NioEventLoopGroup(1);
    private final EventLoopGroup worker = new NioEventLoopGroup(2);
    private Channel serverChannel;
    private Channel relayChannel;
    private final CountDownLatch relayReady = new CountDownLatch(1);
    private volatile String relayError;

    public NetHost(String code, String worldName, long seed, int capacity, boolean creative, byte[] snapshot, Listener listener) {
        this.code = LobbyCode.normalize(code);
        this.worldName = worldName;
        this.seed = seed;
        this.capacity = Math.max(1, capacity);
        this.creative = creative;
        this.snapshot = snapshot == null ? new byte[0] : snapshot.clone();
        this.listener = listener == null ? new Listener() {} : listener;
    }

    public String code() {
        return code;
    }

    /** Updates the advertised creative/survival mode (host lobby toggle before world start). */
    public void setCreative(boolean creative) {
        this.creative = creative;
    }

    public int playerCount() {
        return roster.size();
    }

    public Map<Integer, String> roster() {
        return new java.util.LinkedHashMap<>(roster);
    }

    /** Starts a direct TCP server on the given port (0 = ephemeral) and returns the bound port. */
    public int startDirect(int port) throws InterruptedException {
        ServerBootstrap b = new ServerBootstrap();
        b.group(boss, worker).channel(NioServerSocketChannel.class).childHandler(new ChannelInitializer<SocketChannel>() {
            @Override
            protected void initChannel(SocketChannel ch) {
                ch.pipeline().addLast(new PacketCodec.Decoder(), new PacketCodec.Encoder());
                bootstrapPeer(ch);
            }
        });
        serverChannel = b.bind(port).sync().channel();
        return ((java.net.InetSocketAddress) serverChannel.localAddress()).getPort();
    }

    /** Registers the host with a relay server and returns once the code is registered. */
    public void startRelay(String relayHost, int relayPort) throws Exception {
        Bootstrap b = new Bootstrap();
        b.group(worker).channel(NioSocketChannel.class).handler(new ChannelInitializer<SocketChannel>() {
            @Override
            protected void initChannel(SocketChannel ch) {
                ch.pipeline().addLast(new PacketCodec.Decoder(), new PacketCodec.Encoder(), new SimpleChannelInboundHandler<Packet>() {
                    @Override
                    protected void channelRead0(ChannelHandlerContext ctx, Packet p) {
                        switch (p.type) {
                            case Packet.RELAY_REGISTER_OK -> relayReady.countDown();
                            case Packet.RELAY_JOIN_ERR -> {
                                relayError = PacketCodec.string(p);
                                relayReady.countDown();
                            }
                            case Packet.RELAY_CLIENT_JOINED -> {
                                int slot = Integer.parseInt(PacketCodec.string(p).trim());
                                Channel rc = ctx.channel();
                                peers.put(slot, rc);
                                channelIds.put(rc, slot);
                                // Wait for JOIN_REQUEST from this slot.
                            }
                            case Packet.RELAY_CLIENT_LEFT -> {
                                int slot = Integer.parseInt(PacketCodec.string(p).trim());
                                removePeer(slot);
                            }
                            case Packet.RELAY_DATA_CLIENT_TO_HOST -> {
                                if (p.payload.length >= 5) {
                                    int slot = NetUtil.slotOf(p.payload);
                                    Packet inner = NetUtil.decodeInner(p.payload, 4);
                                    if (inner != null) {
                                        handlePacket(slot, inner);
                                    }
                                }
                            }
                            default -> {
                            }
                        }
                    }
                });
            }
        });
        relayChannel = b.connect(relayHost, relayPort).sync().channel();
        relayChannel.writeAndFlush(PacketCodec.ofString(Packet.RELAY_REGISTER, code + "|" + worldName + "|" + capacity));
        if (!relayReady.await(5, TimeUnit.SECONDS)) {
            throw new java.io.IOException("Relay registration timed out");
        }
        if (relayError != null) {
            throw new java.io.IOException("Relay rejected host: " + relayError);
        }
    }

    private void bootstrapPeer(Channel ch) {
        int id = nextId.getAndIncrement();
        channelIds.put(ch, id);
        peers.put(id, ch);
        ch.pipeline().addLast(new SimpleChannelInboundHandler<Packet>() {
            @Override
            protected void channelRead0(ChannelHandlerContext ctx, Packet p) {
                Integer id = channelIds.get(ctx.channel());
                if (id != null) {
                    handlePacket(id, p);
                }
            }

            @Override
            public void channelInactive(ChannelHandlerContext ctx) {
                Integer id = channelIds.remove(ctx.channel());
                if (id != null) {
                    removePeer(id);
                }
            }
        });
    }

    private void removePeer(int id) {
        peers.remove(id);
        String name = roster.remove(id);
        if (name != null) {
            broadcastRoster();
            listener.onPlayerLeft(id, name);
        }
    }

    private void handlePacket(int peerId, Packet p) {
        switch (p.type) {
            case Packet.JOIN_REQUEST -> {
                if (roster.containsKey(peerId)) {
                    return;
                }
                String[] req = NetUtil.split(p.payload, 2);
                if (req.length < 2) {
                    reject(peerId, "Bad join request");
                    return;
                }
                if (!LobbyCode.matches(code, req[1])) {
                    reject(peerId, "Wrong lobby code");
                    return;
                }
                if (roster.size() >= capacity) {
                    reject(peerId, "Lobby is full");
                    return;
                }
                String name = req[0].trim();
                if (name.isEmpty()) {
                    name = "Pathfinder-" + peerId;
                }
                if (name.length() > 20) {
                    name = name.substring(0, 20);
                }
                roster.put(peerId, name);
                send(peerId, new Packet(Packet.JOIN_ACCEPT, NetUtil.join(String.valueOf(peerId), worldName, String.valueOf(seed),
                        String.valueOf(capacity), String.valueOf(creative))));
                send(peerId, new Packet(Packet.SNAPSHOT, snapshot));
                broadcastRoster();
                listener.onPlayerJoined(peerId, name);
            }
            case Packet.COMMAND -> listener.onCommand(peerId, p.payload);
            case Packet.CHAT -> {
                String text = PacketCodec.string(p);
                if (text.length() > 300) {
                    text = text.substring(0, 300);
                }
                listener.onChat(peerId, text);
                broadcast(new Packet(Packet.CHAT, NetUtil.join(String.valueOf(peerId), text)));
            }
            case Packet.PING -> send(peerId, new Packet(Packet.PONG, p.payload));
            default -> {
            }
        }
    }

    private void reject(int peerId, String reason) {
        Channel ch = peers.get(peerId);
        if (ch != null) {
            sendPacket(ch, peerId, PacketCodec.ofString(Packet.JOIN_REJECT, reason));
            if (ch == relayChannel) {
                // Shared relay channel: drop just this slot, never the whole relay link.
                peers.remove(peerId);
                channelIds.remove(ch);
            } else {
                ch.close();
            }
        }
    }

    private void broadcastRoster() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, String> en : roster.entrySet()) {
            sb.append(en.getKey()).append('|').append(en.getValue()).append('\n');
        }
        broadcast(PacketCodec.ofString(Packet.ROSTER, sb.toString()));
    }

    public void send(int playerId, Packet p) {
        Channel ch = peers.get(playerId);
        if (ch != null) {
            sendPacket(ch, playerId, p);
        }
    }

    private void sendPacket(Channel ch, int id, Packet p) {
        if (relayChannel != null && ch == relayChannel) {
            ch.writeAndFlush(new Packet(Packet.RELAY_DATA_HOST_TO_CLIENT, NetUtil.wrapSlot(id, NetUtil.encodeInner(p))));
        } else {
            ch.writeAndFlush(p);
        }
    }

    public void broadcast(Packet p) {
        for (Map.Entry<Integer, Channel> en : peers.entrySet()) {
            if (roster.containsKey(en.getKey()) || p.type == Packet.JOIN_REJECT) {
                sendPacket(en.getValue(), en.getKey(), p);
            }
        }
    }

    /** Broadcasts an authoritative world state frame to every joined player. */
    public void broadcastState(byte[] state) {
        broadcast(new Packet(Packet.STATE, state));
    }

    public void broadcastChat(String text) {
        broadcastChatFrom(0, text);
    }

    /** Broadcasts a chat line attributed to a specific player id. */
    public void broadcastChatFrom(int playerId, String text) {
        broadcast(new Packet(Packet.CHAT, NetUtil.join(String.valueOf(playerId), text)));
    }

    @Override
    public void close() {
        if (relayChannel != null) {
            relayChannel.close();
        }
        if (serverChannel != null) {
            serverChannel.close();
        }
        boss.shutdownGracefully();
        worker.shutdownGracefully();
    }
}
