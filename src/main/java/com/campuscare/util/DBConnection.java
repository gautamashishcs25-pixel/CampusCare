package com.campuscare.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Provides JDBC database connections for CampusCare using settings loaded
 * by {@link DatabaseConfig}.
 * <p>
 * Each call to {@link #getConnection()} opens a new {@link Connection} that
 * callers must close promptly, typically using a {@code try-with-resources} block.
 */
public final class DBConnection {

    private DBConnection() {
        throw new UnsupportedOperationException("DBConnection is a utility class and cannot be instantiated.");
    }

    /**
     * Opens and returns a new JDBC connection to the configured MySQL database.
     *
     * @return an active {@link Connection} managed by the caller
     * @throws SQLException          if a database access error occurs or the connection cannot be established
     * @throws IllegalStateException if the database configuration is missing or invalid
     */
    public static Connection getConnection() throws SQLException {
        String url = DatabaseConfig.getUrl();
        String username = DatabaseConfig.getUsername();
        String password = DatabaseConfig.getPassword();

        try {
            return DriverManager.getConnection(url, username, password);
        } catch (SQLException ex) {
            throw new SQLException(
                    "Unable to establish database connection to '" + url + "': " + ex.getMessage(),
                    ex.getSQLState(),
                    ex.getErrorCode(),
                    ex);
        }
    }
}
