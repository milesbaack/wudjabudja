package com.wudjabudja;

/**
 * Non-Application entrypoint required for launching a shaded JavaFX executable JAR
 * directly via {@code java -jar WudjaBudja-mac.jar} on macOS.
 */
public final class Launcher {

    private Launcher() {}

    public static void main(String[] args) {
        App.main(args);
    }
}
