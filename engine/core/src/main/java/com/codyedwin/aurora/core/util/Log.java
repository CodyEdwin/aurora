package com.codyedwin.aurora.core.util;

/**
 * Small logging facade that works both inside a LibGDX application and in plain JVM tests (headless
 * server, unit tests) where {@code Gdx.app} is null.
 */
public final class Log {
    private static volatile boolean quiet = false;

    private Log() {
    }

    public static void setQuiet(boolean value) {
        quiet = value;
    }

    public static void info(String tag, String message) {
        emit("INFO", tag, message, null);
    }

    public static void warn(String tag, String message) {
        emit("WARN", tag, message, null);
    }

    public static void error(String tag, String message) {
        emit("ERROR", tag, message, null);
    }

    public static void error(String tag, String message, Throwable t) {
        emit("ERROR", tag, message, t);
    }

    private static void emit(String level, String tag, String message, Throwable t) {
        if (quiet) {
            return;
        }
        String line = "[" + tag + "] " + message;
        if ("ERROR".equals(level)) {
            System.err.println(line);
            if (t != null) {
                t.printStackTrace(System.err);
            }
        } else if ("WARN".equals(level)) {
            System.err.println(line);
        } else {
            System.out.println(line);
        }
    }
}
