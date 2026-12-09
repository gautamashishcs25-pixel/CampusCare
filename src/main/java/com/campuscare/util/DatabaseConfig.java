package com.campuscare.util;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Loads and validates MySQL database connection settings from {@code db.properties}
 * on the application classpath.
 */
public final class DatabaseConfig {

    private static final String CONFIG_RESOURCE = "db.properties";
    private static final String KEY_URL = "db.url";
    private static final String KEY_USERNAME = "db.username";
    private static final String KEY_PASSWORD = "db.password";
    private static final String MYSQL_URL_PREFIX = "jdbc:mysql://";

    private static volatile Properties cachedProperties;

    private DatabaseConfig() {
        throw new UnsupportedOperationException("DatabaseConfig is a utility class and cannot be instantiated.");
    }

    /**
     * Returns the validated JDBC URL configured in {@code db.properties}.
     *
     * @return the MySQL JDBC URL
     * @throws IllegalStateException if {@code db.properties} is missing, unreadable,
     *                               or contains an invalid {@code db.url}
     */
    public static String getUrl() {
        return getRequiredProperty(KEY_URL).trim();
    }

    /**
     * Returns the validated database username configured in {@code db.properties}.
     *
     * @return the database username
     * @throws IllegalStateException if {@code db.properties} is missing, unreadable,
     *                               or {@code db.username} is missing or blank
     */
    public static String getUsername() {
        return getRequiredProperty(KEY_USERNAME).trim();
    }

    /**
     * Returns the validated database password configured in {@code db.properties}.
     *
     * @return the database password
     * @throws IllegalStateException if {@code db.properties} is missing, unreadable,
     *                               or {@code db.password} is missing or blank
     */
    public static String getPassword() {
        return getRequiredProperty(KEY_PASSWORD);
    }

    private static String getRequiredProperty(String key) {
        return requireNonBlank(loadAndValidateProperties(), key);
    }

    private static Properties loadAndValidateProperties() {
        Properties existing = cachedProperties;
        if (existing != null) {
            return existing;
        }

        synchronized (DatabaseConfig.class) {
            if (cachedProperties != null) {
                return cachedProperties;
            }

            Properties loaded = new Properties();
            try (InputStream inputStream = DatabaseConfig.class.getClassLoader().getResourceAsStream(CONFIG_RESOURCE)) {
                if (inputStream == null) {
                    throw new IllegalStateException(
                            "Database configuration file '" + CONFIG_RESOURCE
                                    + "' was not found on the classpath. Copy src/main/resources/db.properties.example "
                                    + "to src/main/resources/db.properties and configure your local credentials.");
                }
                loaded.load(inputStream);
            } catch (IOException ex) {
                throw new IllegalStateException(
                        "Failed to read database configuration from '" + CONFIG_RESOURCE + "'.", ex);
            }

            validateProperties(loaded);
            cachedProperties = loaded;
            return loaded;
        }
    }

    private static void validateProperties(Properties properties) {
        String url = requireNonBlank(properties, KEY_URL);
        if (!url.trim().startsWith(MYSQL_URL_PREFIX)) {
            throw new IllegalStateException(
                    "Invalid property '" + KEY_URL + "' in " + CONFIG_RESOURCE
                            + ": expected a JDBC URL starting with '" + MYSQL_URL_PREFIX + "'.");
        }
        requireNonBlank(properties, KEY_USERNAME);
        requireNonBlank(properties, KEY_PASSWORD);
    }

    private static String requireNonBlank(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Missing or blank required property '" + key + "' in " + CONFIG_RESOURCE + ".");
        }
        return value;
    }
}
