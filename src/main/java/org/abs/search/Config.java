package org.abs.search;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class Config {
    private static final Properties properties = new Properties();

    static {
        try (InputStream input = Config.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (input == null) {
                throw new RuntimeException("application.properties not found in classpath");
            }
            properties.load(input);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load application.properties", e);
        }
    }

    public static String get(String key) {
        return properties.getProperty(key);
    }

    public static String get(String key, String defaultValue) {
        return properties.getProperty(key, defaultValue);
    }

    public static int getInt(String key, int defaultValue) {
        try {
            return Integer.parseInt(get(key));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    // Specific getters for convenience
    public static String getBaseUrl() {
        return get("abs.base.url");
    }

    public static String getSearchUrl() {
        return get("abs.search.url");
    }

    public static String getUserAgent() {
        return get("abs.user.agent");
    }

    public static int getTimeoutSeconds() {
        return getInt("abs.timeout.seconds", 30);
    }

    public static int getSleepMinMs() {
        return getInt("abs.sleep.min.ms", 600);
    }

    public static int getSleepMaxMs() {
        return getInt("abs.sleep.max.ms", 1200);
    }

    public static String getCacheDir() {
        return get("abs.cache.dir");
    }

    public static String getOutputDir() {
        return get("abs.output.dir");
    }

    public static String getInputDir() {
        return get("abs.input.dir");
    }

    public static String getDefaultCycle() {
        return get("abs.default.cycle");
    }

    public static String getPoaInputFile() {
        return get("abs.poa.input.file", "postal_codes.txt");
    }

    public static String getPoaHealthOutputFile() {
        return get("abs.poa.health.output.file", "health_conditions_output.csv");
    }
}
