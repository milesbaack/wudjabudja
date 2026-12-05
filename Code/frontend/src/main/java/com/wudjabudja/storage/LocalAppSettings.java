package com.wudjabudja.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Properties;
import java.util.Set;

/**
 * Persists lightweight local app preferences in ~/.wudjabudja/settings.properties,
 * including first-time onboarding status and the user's optional personal Gemini API key.
 */
public final class LocalAppSettings {

    private static final String KEY_ONBOARDING_COMPLETED = "onboardingCompleted";
    private static final String KEY_GEMINI_API_KEY = "geminiApiKey";
    private static final String SHOW_WELCOME_PROP = "wudjabudja.showWelcome";

    private static final Path SETTINGS_DIR = Path.of(System.getProperty("user.home"), ".wudjabudja");
    private static final Path SETTINGS_FILE = SETTINGS_DIR.resolve("settings.properties");

    private LocalAppSettings() {}

    /**
     * Returns true when the app should show the first-time Welcome screen on launch.
     * Pass -Dwudjabudja.showWelcome=true to force the Welcome screen for testing or demos.
     */
    public static boolean isFirstLaunch() {
        if (Boolean.getBoolean(SHOW_WELCOME_PROP)) {
            return true;
        }
        return !hasCompletedOnboarding();
    }

    /**
     * Returns true if the user has previously clicked past the Welcome screen.
     */
    public static boolean hasCompletedOnboarding() {
        Properties props = load();
        return Boolean.parseBoolean(props.getProperty(KEY_ONBOARDING_COMPLETED, "false"));
    }

    /**
     * Records that the user has completed the first-time Welcome screen so future
     * launches open straight into the main application.
     */
    public static void markOnboardingCompleted() {
        Properties props = load();
        props.setProperty(KEY_ONBOARDING_COMPLETED, "true");
        save(props);
    }

    /**
     * Returns the user's locally saved Gemini API key, or null if not configured.
     */
    public static String getGeminiApiKey() {
        Properties props = load();
        String key = props.getProperty(KEY_GEMINI_API_KEY);
        if (key == null || key.isBlank()) {
            return null;
        }
        return key.trim();
    }

    /**
     * Returns true if a non-blank Gemini API key is saved locally.
     */
    public static boolean hasGeminiApiKey() {
        return getGeminiApiKey() != null;
    }

    /**
     * Saves or clears the user's personal Gemini API key in ~/.wudjabudja/settings.properties.
     */
    public static void setGeminiApiKey(String apiKey) {
        Properties props = load();
        if (apiKey == null || apiKey.isBlank()) {
            props.remove(KEY_GEMINI_API_KEY);
        } else {
            props.setProperty(KEY_GEMINI_API_KEY, apiKey.trim());
        }
        save(props);
    }

    public static Path settingsFilePath() {
        return SETTINGS_FILE;
    }

    /**
     * Returns a masked preview of an API key (e.g. "AIza••••1234") for safe UI display.
     */
    public static String maskApiKey(String key) {
        if (key == null || key.length() <= 8) {
            return "••••";
        }
        return key.substring(0, 4) + "••••" + key.substring(key.length() - 4);
    }

    private static Properties load() {
        Properties props = new Properties();
        if (!Files.exists(SETTINGS_FILE)) {
            return props;
        }
        try (InputStream in = Files.newInputStream(SETTINGS_FILE)) {
            props.load(in);
        } catch (IOException e) {
            System.err.println("LocalAppSettings: Failed to read " + SETTINGS_FILE + ": " + e.getMessage());
        }
        return props;
    }

    private static void save(Properties props) {
        try {
            Files.createDirectories(SETTINGS_DIR);
            try (OutputStream out = Files.newOutputStream(SETTINGS_FILE)) {
                props.store(out, "WudjaBudja local settings — delete this file or set onboardingCompleted=false to show the first-time Welcome screen again.");
            }
            restrictPermissionsIfSupported(SETTINGS_FILE);
        } catch (IOException e) {
            System.err.println("LocalAppSettings: Failed to write " + SETTINGS_FILE + ": " + e.getMessage());
        }
    }

    private static void restrictPermissionsIfSupported(Path path) {
        try {
            Files.setPosixFilePermissions(path, Set.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE
            ));
        } catch (UnsupportedOperationException | IOException ignored) {
            // Non-POSIX filesystems (e.g. Windows) do not support POSIX permissions.
        }
    }
}
