package com.codyedwin.aurora.net;

import java.security.SecureRandom;

/** Generates and normalizes Starfall lobby passphrases in the form SF-XXXX-XXXX. */
public final class LobbyCode {
    private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private LobbyCode() {
    }

    public static String generate() {
        StringBuilder sb = new StringBuilder("SF-");
        for (int i = 0; i < 8; i++) {
            if (i == 4) {
                sb.append('-');
            }
            sb.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }

    /** Uppercases and strips spaces; accepts raw 8 chars or SF-XXXX-XXXX. */
    public static String normalize(String code) {
        if (code == null) {
            return "";
        }
        String c = code.trim().toUpperCase().replace(" ", "");
        if (c.startsWith("SF-") && c.length() >= 10) {
            c = c.substring(3).replace("-", "");
        }
        if (c.length() == 8) {
            return "SF-" + c.substring(0, 4) + "-" + c.substring(4);
        }
        return c;
    }

    public static boolean matches(String hostCode, String entered) {
        return normalize(hostCode).equals(normalize(entered));
    }
}
