package com.codyedwin.aurora.net;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** UDP broadcast discovery for lobbies on the same LAN (port 47777, beacon "STARFALL1|port|code|world|players|capacity"). */
public final class LanDiscovery {
    public static final int DISCOVERY_PORT = 47777;
    public static final String MAGIC = "STARFALL1";

    public static final class LobbyInfo {
        public String host;
        public int port;
        public String code;
        public String worldName;
        public int players;
        public int capacity;
    }

    private LanDiscovery() {
    }

    public static String beacon(int tcpPort, String code, String worldName, int players, int capacity) {
        return MAGIC + "|" + tcpPort + "|" + LobbyCode.normalize(code) + "|" + worldName.replace("|", "/") + "|" + players + "|" + capacity;
    }

    public static LobbyInfo parseBeacon(String line, String host) {
        if (line == null || !line.startsWith(MAGIC + "|")) {
            return null;
        }
        String[] p = line.split("\\|", 6);
        if (p.length < 6) {
            return null;
        }
        try {
            LobbyInfo info = new LobbyInfo();
            info.host = host;
            info.port = Integer.parseInt(p[1]);
            info.code = LobbyCode.normalize(p[2]);
            info.worldName = p[3];
            info.players = Integer.parseInt(p[4]);
            info.capacity = Integer.parseInt(p[5]);
            return info;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Broadcasts a lobby beacon every 500 ms on a daemon thread; returns a handle whose close() stops it. */
    public static AutoCloseable announce(int tcpPort, String code, String worldName, int players, int capacity) {
        final boolean[] running = {true};
        Thread t = new Thread(() -> {
            try (DatagramSocket socket = new DatagramSocket()) {
                socket.setBroadcast(true);
                byte[] data = beacon(tcpPort, code, worldName, players, capacity).getBytes(StandardCharsets.UTF_8);
                while (running[0]) {
                    socket.send(new DatagramPacket(data, data.length, new InetSocketAddress("255.255.255.255", DISCOVERY_PORT)));
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            } catch (Exception ignored) {
            }
        }, "starfall-lan-announce");
        t.setDaemon(true);
        t.start();
        return () -> running[0] = false;
    }

    /** Scans for LAN lobbies for the given number of milliseconds. */
    public static List<LobbyInfo> browse(int timeoutMs) {
        List<LobbyInfo> found = new ArrayList<>();
        try (DatagramSocket socket = new DatagramSocket(null)) {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(DISCOVERY_PORT));
            socket.setSoTimeout(Math.max(50, timeoutMs));
            byte[] buf = new byte[512];
            long end = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < end) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(p);
                } catch (SocketTimeoutException e) {
                    break;
                }
                String line = new String(p.getData(), p.getOffset(), p.getLength(), StandardCharsets.UTF_8);
                LobbyInfo info = parseBeacon(line, p.getAddress() == null ? "" : p.getAddress().getHostAddress());
                if (info != null && found.stream().noneMatch(f -> f.code.equals(info.code))) {
                    found.add(info);
                }
            }
        } catch (Exception ignored) {
        }
        return found;
    }
}
