package com.codyedwin.aurora.net;

/** One framed network packet: 1-byte type + raw payload. */
public final class Packet {
    public static final byte JOIN_REQUEST = 1, JOIN_ACCEPT = 2, JOIN_REJECT = 3, ROSTER = 4, SNAPSHOT = 5,
            STATE = 6, COMMAND = 7, CHAT = 8, PING = 9, PONG = 10, WELCOME = 11, LEAVE = 12;
    // Relay control frames (handled inside engine:net RelayServer, never seen by game sessions).
    public static final byte RELAY_REGISTER = 40, RELAY_REGISTER_OK = 41, RELAY_JOIN = 42, RELAY_JOIN_OK = 43,
            RELAY_JOIN_ERR = 44, RELAY_CLIENT_JOINED = 45, RELAY_CLIENT_LEFT = 46, RELAY_DATA_HOST_TO_CLIENT = 47,
            RELAY_DATA_CLIENT_TO_HOST = 48;

    public final byte type;
    public final byte[] payload;

    public Packet(byte type, byte[] payload) {
        this.type = type;
        this.payload = payload == null ? new byte[0] : payload;
    }
}
