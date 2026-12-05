package com.wudjabudja.standalone;

import javafx.application.Application;

/**
 * Main entrypoint for the single-JAR WudjaBudja desktop application.
 * Uses a non-Application class so JavaFX boots cleanly from an executable fat JAR.
 */
public final class StandaloneLauncher {

    private StandaloneLauncher() {}

    public static void main(String[] args) {
        Application.launch(StandaloneApp.class, args);
    }
}
