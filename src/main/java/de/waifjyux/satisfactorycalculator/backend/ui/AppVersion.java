package de.waifjyux.satisfactorycalculator.backend.ui;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Version of PioneerLab (from the pom, Maven writes it into application.properties: pioneerlab.version). Written into
 * every save, a save of another major / minor version gets a warning on load. "dev" when started without the Maven
 * resource filtering (e.g. some IDE runs).
 */
public final class AppVersion {

    public static final String CURRENT = read();

    private AppVersion() {
    }

    private static String read() {
        try (InputStream in = AppVersion.class.getResourceAsStream("/application.properties")) {
            if (in != null) {
                Properties properties = new Properties();
                properties.load(in);
                String version = properties.getProperty("pioneerlab.version", "");
                if (!version.isBlank() && !version.startsWith("@")) {
                    return version;
                }
            }
        } catch (IOException ignored) {
            // no version then
        }
        return "dev";
    }

    // null if a save of this version loads without problems, otherwise a warning for the user
    public static String mismatch(String saveVersion) {
        if (saveVersion == null || saveVersion.isBlank()) {
            return "This save is from an older PioneerLab without version, some things may not load correctly";
        }
        if (CURRENT.equals("dev") || saveVersion.equals("dev") || minor(saveVersion).equals(minor(CURRENT))) {
            return null;
        }
        return "This save was made with PioneerLab " + saveVersion + ", this is " + CURRENT
                + ". Some things may not load correctly";
    }

    // "0.1.3" -> "0.1", "1.2.0-beta" -> "1.2"
    private static String minor(String version) {
        String[] parts = version.split("[.-]");
        return parts.length >= 2 ? parts[0] + "." + parts[1] : version;
    }

}
