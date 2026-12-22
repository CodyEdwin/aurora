package com.codyedwin.aurora.relay;

import com.codyedwin.aurora.net.RelayServer;

/** Standalone Starfall rendezvous relay: `./gradlew :tools:relay:run --args="7777"`. */
public final class RelayMain {
    private RelayMain() {
    }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 7777;
        RelayServer server = new RelayServer().start(port);
        System.out.println("Starfall relay listening on port " + server.port());
        Thread.currentThread().join();
    }
}
