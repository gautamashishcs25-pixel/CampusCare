package com.campuscare.util;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Manual smoke test for verifying JDBC connectivity to the {@code campuscare_db}
 * MySQL database using {@link DBConnection#getConnection()}.
 */
public class DatabaseConnectionSmokeTest {

    private static final String EXPECTED_DATABASE = "campuscare_db";

    /**
     * Connects to the database, checks {@code SELECT DATABASE()} and {@code SELECT VERSION()},
     * and verifies that the active schema matches {@code campuscare_db}.
     *
     * @param args command-line arguments (unused)
     */
    public static void main(String[] args) {
        System.out.println("Running CampusCare JDBC connection smoke test...");

        try (Connection connection = DBConnection.getConnection()) {
            String activeDatabase = executeScalarQuery(connection, "SELECT DATABASE()");
            String serverVersion = executeScalarQuery(connection, "SELECT VERSION()");

            if (!EXPECTED_DATABASE.equals(activeDatabase)) {
                System.err.println(
                        "FAILURE: Connected, but active database is '"
                                + activeDatabase
                                + "' instead of expected '"
                                + EXPECTED_DATABASE
                                + "'.");
                System.exit(1);
                return;
            }

            System.out.println("SUCCESS: Connected to MySQL database '" + activeDatabase + "'.");
            System.out.println("MySQL Server Version: " + serverVersion);
        } catch (IllegalStateException ex) {
            System.err.println("FAILURE: Invalid database configuration - " + ex.getMessage());
            System.exit(1);
        } catch (SQLException ex) {
            System.err.println(
                    "FAILURE: Database connection or query failed (SQLState="
                            + ex.getSQLState()
                            + ", ErrorCode="
                            + ex.getErrorCode()
                            + ") - "
                            + ex.getMessage());
            System.exit(1);
        }
    }

    private static String executeScalarQuery(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            if (resultSet.next()) {
                return resultSet.getString(1);
            }
            return null;
        }
    }
}
