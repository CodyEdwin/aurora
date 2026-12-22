package com.codyedwin.aurora.net;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Sandbox client transport supporting direct TCP connections and relay-joined lobbies. Performs
 * the JOIN_REQUEST handshake, exposes the accepted lobby metadata, initial world snapshot, roster,
 * state frames, chat and host command channel.
 */
public final class NetClient implements AutoCloseable {
    public interface Listener {
        default void onState(byte[] state) {}
        default void onChat(int playerId, String text) {}
        default void onRoster(Map<Integer, String> roster) {}
        default void onDisconnected(String reason) {}
    }

    private final EventLoopGroup worker = new NioEventLoopGroup(1);
    private final CountDownLatch joined = new CountDownLatch(1);
    private final CountDownLatch snapshotReady = new CountDownLatch(1);
    private final Map<Integer, String> roster = new ConcurrentHashMap<>();
    private final Listener listener;
    private Channel channel;
    private boolean relayMode;
    private volatile boolean accepted;
    private volatile String rejectReason = "";
    private volatile int playerId = -1;
    private volatile String worldName = "";
    private volatile long seed;
    private volatile int capacity;
    private volatile boolean creative;
    private volatile byte[] snapshot = new byte[0];
    private volatile String pendingCode = "";
    private volatile String pendingName = "";

    public NetClient(Listener listener) {
        this.listener = listener == null ? new Listener() {} : listener;
    }

    public NetClient() {
        this(null);
    }

    private void bootstrap(String host, int port) throws InterruptedException {
        Bootstrap b = new Bootstrap();
        b.group(worker).channel(NioSocketChannel.class).handler(new ChannelInitializer<SocketChannel>() {
            @Override
            protected void initChannel(SocketChannel ch) {
                ch.pipeline().addLast(new PacketCodec.Decoder(), new PacketCodec.Encoder(), new SimpleChannelInboundHandler<Packet>() {
                    @Override
                    protected void channelRead0(ChannelHandlerContext ctx, Packet p) {
                        handle(ctx.channel(), p);
                    }

                    @Override
                    public void channelInactive(ChannelHandlerContext ctx) {
                        if (!accepted && joined.getCount() > 0) {
                            rejectReason = "Disconnected";
                            joined.countDown();
                        }
                        listener.onDisconnected(rejectReason);
                    }
                });
            }
        });
        channel = b.connect(host, port).sync().channel();
    }

    /** Connects directly to a host and sends the join request for {@code code}. */
    public void connectDirect(String host, int port, String code, String playerName) throws InterruptedException {
        relayMode = false;
        bootstrap(host, port);
        sendToHost(new Packet(Packet.JOIN_REQUEST, NetUtil.join(playerName, LobbyCode.normalize(code))));
    }

    /** Joins a lobby through the relay server using the lobby passphrase code. */
    public void connectRelay(String relayHost, int relayPort, String code, String playerName) throws InterruptedException {
        relayMode = true;
        pendingCode = LobbyCode.normalize(code);
        pendingName = playerName;
        bootstrap(relayHost, relayPort);
        sendToHost(PacketCodec.ofString(Packet.RELAY_JOIN, pendingCode));
    }

    private void handle(Channel ch, Packet p) {
        if (relayMode) {
            switch (p.type) {
                case Packet.RELAY_JOIN_OK -> sendToHost(new Packet(Packet.JOIN_REQUEST, NetUtil.join(pendingName, pendingCode)));
                case Packet.RELAY_JOIN_ERR -> {
                    rejectReason = PacketCodec.string(p);
                    joined.countDown();
                    snapshotReady.countDown();
                }
                case Packet.RELAY_DATA_HOST_TO_CLIENT -> {
                    Packet inner = NetUtil.decodeInner(p.payload, 0);
                    if (inner != null) {
                        handleSession(inner);
                    }
                }
                default -> {
                }
            }
        } else {
            handleSession(p);
        }
    }

    private void handleSession(Packet p) {
        switch (p.type) {
            case Packet.JOIN_ACCEPT -> {
                String[] f = NetUtil.split(p.payload, 5);
                if (f.length == 5) {
                    playerId = Integer.parseInt(f[0]);
                    worldName = f[1];
                    seed = Long.parseLong(f[2]);
                    capacity = Integer.parseInt(f[3]);
                    creative = Boolean.parseBoolean(f[4]);
                    accepted = true;
                    joined.countDown();
                }
            }
            case Packet.JOIN_REJECT -> {
                rejectReason = PacketCodec.string(p);
                joined.countDown();
                snapshotReady.countDown();
            }
            case Packet.SNAPSHOT -> {
                snapshot = p.payload.clone();
                snapshotReady.countDown();
            }
            case Packet.ROSTER -> {
                roster.clear();
                String body = PacketCodec.string(p);
                for (String line : body.split("\n")) {
                    int bar = line.indexOf('|');
                    if (bar > 0) {
                        try {
                            roster.put(Integer.parseInt(line.substring(0, bar)), line.substring(bar + 1));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
                listener.onRoster(new java.util.LinkedHashMap<>(roster));
            }
            case Packet.STATE -> listener.onState(p.payload);
            case Packet.CHAT -> {
                String[] f = NetUtil.split(p.payload, 2);
                if (f.length == 2) {
                    listener.onChat(parseInt(f[0], 0), f[1]);
                }
            }
            case Packet.PING -> sendToHost(new Packet(Packet.PONG, p.payload));
            default -> {
            }
        }
    }

    private static int parseInt(String s, int fallback) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Sends a packet either directly or wrapped in a relay client-to-host data frame. */
    private void sendToHost(Packet p) {
        if (channel == null) {
            return;
        }
        if (relayMode && p.type != Packet.RELAY_JOIN) {
            channel.writeAndFlush(new Packet(Packet.RELAY_DATA_CLIENT_TO_HOST, NetUtil.encodeInner(p)));
        } else {
            channel.writeAndFlush(p);
        }
    }

    /** Blocks until the lobby accepts or rejects the join and the initial snapshot arrives. */
    public boolean joinBlocking(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        if (!joined.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            rejectReason = "Join timed out";
            return false;
        }
        if (accepted) {
            long remain = Math.max(0, deadline - System.currentTimeMillis());
            snapshotReady.await(remain, TimeUnit.MILLISECONDS);
        }
        return accepted;
    }

    public void sendCommand(String command) {
        sendToHost(PacketCodec.ofString(Packet.COMMAND, command));
    }

    public void sendCommand(byte[] command) {
        sendToHost(new Packet(Packet.COMMAND, command));
    }

    public void sendChat(String text) {
        sendToHost(PacketCodec.ofString(Packet.CHAT, text));
    }

    public void ping(byte[] payload) {
        sendToHost(new Packet(Packet.PING, payload));
    }

    public boolean accepted() {
        return accepted;
    }

    public String rejectReason() {
        return rejectReason;
    }

    public int playerId() {
        return playerId;
    }

    public String worldName() {
        return worldName;
    }

    public long seed() {
        return seed;
    }

    public int capacity() {
        return capacity;
    }

    public boolean creative() {
        return creative;
    }

    public byte[] snapshot() {
        return snapshot.clone();
    }

    public Map<Integer, String> roster() {
        return new java.util.LinkedHashMap<>(roster);
    }

    @Override
    public void close() {
        if (channel != null) {
            channel.close();
        }
        worker.shutdownGracefully();
    }
}
