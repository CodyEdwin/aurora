package com.codyedwin.aurora.net;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class NetSessionTest {
    private static final class Recorder implements NetClient.Listener {
        final CountDownLatch stateLatch = new CountDownLatch(1);
        final CountDownLatch chatLatch = new CountDownLatch(1);
        final CountDownLatch rosterLatch = new CountDownLatch(1);
        final AtomicReference<byte[]> state = new AtomicReference<>();
        final AtomicReference<String> chat = new AtomicReference<>();
        final AtomicReference<String> rosterNames = new AtomicReference<>("");

        @Override
        public void onState(byte[] s) {
            state.set(s);
            stateLatch.countDown();
        }

        @Override
        public void onChat(int playerId, String text) {
            chat.set(playerId + ":" + text);
            chatLatch.countDown();
        }

        @Override
        public void onRoster(java.util.Map<Integer, String> roster) {
            rosterNames.set(String.join(",", roster.values()));
            rosterLatch.countDown();
        }
    }

    @Test
    void lobbyCodeGeneratorAndNormalization() {
        for (int i = 0; i < 20; i++) {
            String c = LobbyCode.generate();
            assertTrue(c.matches("SF-[A-Z2-9]{4}-[A-Z2-9]{4}"), c);
            assertEquals(c, LobbyCode.normalize(c));
            assertEquals(c, LobbyCode.normalize(" " + c.toLowerCase() + " "));
            assertEquals("SF-ABCD-2345", LobbyCode.normalize("abcd2345"));
            assertTrue(LobbyCode.matches("sf-abcd-2345", "ABCD2345"));
            assertFalse(LobbyCode.matches("SF-ABCD-2345", "SF-ABCD-2346"));
        }
    }

    @Test
    void directHostAcceptsTwoClientsReplicatesStateAndChat() throws Exception {
        List<String> joins = new CopyOnWriteArrayList<>();
        List<String> commands = new CopyOnWriteArrayList<>();
        CountDownLatch cmdLatch = new CountDownLatch(1);
        NetHost.Listener hostListener = new NetHost.Listener() {
            @Override
            public void onPlayerJoined(int id, String name) {
                joins.add(id + ":" + name);
            }

            @Override
            public void onCommand(int playerId, byte[] command) {
                commands.add(playerId + ":" + new String(command, java.nio.charset.StandardCharsets.UTF_8));
                cmdLatch.countDown();
            }
        };
        String code = "SF-TEST-0001";
        byte[] snapshot = {9, 8, 7, 6};
        NetHost host = new NetHost(code, "Vesper Yard", 1867L, 4, true, snapshot, hostListener);
        try (host) {
            int port = host.startDirect(0);
            Recorder ra = new Recorder();
            NetClient a = new NetClient(ra);
            Recorder rb = new Recorder();
            NetClient b = new NetClient(rb);
            try (a; b) {
                a.connectDirect("127.0.0.1", port, code.toLowerCase(), "Alex");
                assertTrue(a.joinBlocking(4000), "client A joined: " + a.rejectReason());
                assertTrue(a.accepted());
                assertEquals("Vesper Yard", a.worldName());
                assertEquals(1867L, a.seed());
                assertEquals(4, a.capacity());
                assertTrue(a.creative());
                assertTrue(a.playerId() > 0);
                assertArrayEquals(snapshot, a.snapshot());
                b.connectDirect("127.0.0.1", port, "sf-test-0001", "Blake");
                assertTrue(b.joinBlocking(4000), "client B joined: " + b.rejectReason());
                assertTrue(ra.rosterLatch.await(2, TimeUnit.SECONDS) || ra.rosterNames.get().contains("Alex"));
                Thread.sleep(150);
                assertTrue(ra.rosterNames.get().contains("Alex"));
                assertTrue(ra.rosterNames.get().contains("Blake"), "roster: " + ra.rosterNames.get());
                assertTrue(b.roster().size() == 2);
                assertEquals(2, joins.size());
                // Snapshot already delivered; state broadcast reaches both.
                host.broadcastState(new byte[] {1, 2, 3});
                assertTrue(ra.stateLatch.await(2, TimeUnit.SECONDS));
                assertTrue(rb.stateLatch.await(2, TimeUnit.SECONDS));
                assertArrayEquals(new byte[] {1, 2, 3}, ra.state.get());
                assertArrayEquals(new byte[] {1, 2, 3}, rb.state.get());
                // Client commands reach the host with the sender id.
                a.sendCommand("spawn:cargo_container@1,2,3");
                assertTrue(cmdLatch.await(2, TimeUnit.SECONDS));
                assertTrue(commands.get(0).endsWith(":spawn:cargo_container@1,2,3"));
                // Chat is broadcast to everyone including the sender.
                a.sendChat("hello Vesper");
                assertTrue(ra.chatLatch.await(2, TimeUnit.SECONDS));
                assertTrue(rb.chatLatch.await(2, TimeUnit.SECONDS));
                assertTrue(rb.chat.get().endsWith(":hello Vesper"));
            }
        }
    }

    @Test
    void rejectsWrongCodeAndFullLobby() throws Exception {
        NetHost host = new NetHost("SF-LOCK-9999", "Locked", 1L, 1, false, new byte[] {5}, null);
        try (host) {
            int port = host.startDirect(0);
            NetClient wrong = new NetClient();
            try (wrong) {
                wrong.connectDirect("127.0.0.1", port, "SF-WRONG-0000", "Mallory");
                assertFalse(wrong.joinBlocking(3000));
                assertFalse(wrong.accepted());
                assertTrue(wrong.rejectReason().toLowerCase().contains("code"), wrong.rejectReason());
            }
            NetClient first = new NetClient();
            try (first) {
                first.connectDirect("127.0.0.1", port, "SF-LOCK-9999", "First");
                assertTrue(first.joinBlocking(3000));
                NetClient second = new NetClient();
                try (second) {
                    second.connectDirect("127.0.0.1", port, "SF-LOCK-9999", "Second");
                    assertFalse(second.joinBlocking(3000));
                    assertTrue(second.rejectReason().toLowerCase().contains("full"), second.rejectReason());
                }
                // The original client is unaffected by the rejected slot.
                assertEquals(1, host.playerCount());
            }
        }
    }

    @Test
    void relayJoinWorksWithoutPortForwarding() throws Exception {
        RelayServer relay = new RelayServer().start(0);
        try (relay) {
            String code = LobbyCode.generate();
            CountDownLatch cmdLatch = new CountDownLatch(1);
            AtomicReference<String> got = new AtomicReference<>();
            NetHost.Listener hl = new NetHost.Listener() {
                @Override
                public void onCommand(int playerId, byte[] command) {
                    got.set(playerId + ":" + new String(command, java.nio.charset.StandardCharsets.UTF_8));
                    cmdLatch.countDown();
                }
            };
            NetHost host = new NetHost(code, "Relay World", 42L, 3, false, new byte[] {4, 2}, hl);
            try (host) {
                host.startRelay("127.0.0.1", relay.port());
                assertEquals(1, relay.lobbyCount());
                Recorder r1 = new Recorder();
                NetClient c1 = new NetClient(r1);
                Recorder r2 = new Recorder();
                NetClient c2 = new NetClient(r2);
                try (c1; c2) {
                    c1.connectRelay("127.0.0.1", relay.port(), code, "Relay-Alex");
                    assertTrue(c1.joinBlocking(4000), "relay c1: " + c1.rejectReason());
                    c2.connectRelay("127.0.0.1", relay.port(), code, "Relay-Blake");
                    assertTrue(c2.joinBlocking(4000), "relay c2: " + c2.rejectReason());
                    assertEquals("Relay World", c1.worldName());
                    assertArrayEquals(new byte[] {4, 2}, c1.snapshot());
                    assertArrayEquals(new byte[] {4, 2}, c2.snapshot());
                    Thread.sleep(150);
                    assertEquals(2, host.playerCount());
                    host.broadcastState(new byte[] {7, 7});
                    assertTrue(r1.stateLatch.await(2, TimeUnit.SECONDS));
                    assertTrue(r2.stateLatch.await(2, TimeUnit.SECONDS));
                    assertArrayEquals(new byte[] {7, 7}, r2.state.get());
                    c2.sendCommand("build:hull@0,0");
                    assertTrue(cmdLatch.await(2, TimeUnit.SECONDS));
                    assertTrue(got.get().endsWith(":build:hull@0,0"), got.get());
                    c1.sendChat("hi from relay");
                    assertTrue(r1.chatLatch.await(2, TimeUnit.SECONDS));
                    assertTrue(r2.chatLatch.await(2, TimeUnit.SECONDS));
                }
                // Wrong relay code is rejected without touching the lobby.
                NetClient bad = new NetClient();
                try (bad) {
                    bad.connectRelay("127.0.0.1", relay.port(), "SF-NOPE-0000", "Bad");
                    assertFalse(bad.joinBlocking(3000));
                    assertFalse(bad.accepted());
                }
                // Relay lobby rejects a second host trying to claim the same code? (closed above)
            }
        }
    }

    @Test
    void lanBeaconRoundTrip() {
        String b = LanDiscovery.beacon(7777, "sf-abcd-2345", "Vesper Yard", 2, 8);
        LanDiscovery.LobbyInfo info = LanDiscovery.parseBeacon(b, "192.168.2.50");
        assertNotNull(info);
        assertEquals("192.168.2.50", info.host);
        assertEquals(7777, info.port);
        assertEquals("SF-ABCD-2345", info.code);
        assertEquals("Vesper Yard", info.worldName);
        assertEquals(2, info.players);
        assertEquals(8, info.capacity);
        assertNull(LanDiscovery.parseBeacon("garbage", "x"));
        assertNull(LanDiscovery.parseBeacon("STARFALL1|bad", "x"));
    }
}
