package com.codyedwin.aurora.assetgen;

import java.nio.file.Files;
import java.nio.file.Path;

/** Procedural asset generator entry point (scaffold stub; full implementation in t6/t7). */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args.length > 0 ? args[0] : "assets");
        Files.createDirectories(out.resolve("generated"));
        System.out.println("[assetgen] scaffold stub; output root = " + out.toAbsolutePath());
    }
}
