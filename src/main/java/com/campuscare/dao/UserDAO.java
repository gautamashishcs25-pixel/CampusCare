package com.campuscare.dao;

import com.campuscare.model.Admin;
import com.campuscare.model.Student;
import com.campuscare.model.User;
import com.campuscare.model.UserRole;
import com.campuscare.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Data Access Object (DAO) for performing JDBC CRUD operations on the {@code users} table.
 * Maps database rows to concrete {@link Student} and {@link Admin} model instances.
 */
public class UserDAO {

    private static final String BASE_SELECT =
            "SELECT user_id, name, email, password_hash, role, created_at FROM users";

    private static final String INSERT_USER_DEFAULT_TIMESTAMP_SQL =
            "INSERT INTO users (name, email, password_hash, role) VALUES (?, ?, ?, ?)";

    private static final String INSERT_USER_WITH_TIMESTAMP_SQL =
            "INSERT INTO users (name, email, password_hash, role, created_at) VALUES (?, ?, ?, ?, ?)";

    private static final String SELECT_BY_ID_SQL = BASE_SELECT + " WHERE user_id = ?";
    private static final String SELECT_BY_EMAIL_SQL = BASE_SELECT + " WHERE email = ?";
    private static final String SELECT_ALL_SQL = BASE_SELECT + " ORDER BY user_id ASC";
    private static final String SELECT_BY_ROLE_SQL = BASE_SELECT + " WHERE role = ? ORDER BY user_id ASC";
    private static final String SELECT_CREATED_AT_SQL = "SELECT created_at FROM users WHERE user_id = ?";

    private static final String UPDATE_USER_SQL =
            "UPDATE users SET name = ?, email = ?, password_hash = ?, role = ? WHERE user_id = ?";

    private static final String DELETE_BY_ID_SQL = "DELETE FROM users WHERE user_id = ?";

    /**
     * Inserts a new user into the {@code users} table and populates its generated
     * {@code userId} and database-assigned {@code createdAt} timestamp.
     *
     * @param user the user entity to persist (must not be {@code null})
     * @return the persisted user instance with populated {@code userId} and {@code createdAt}
     * @throws SQLException if a database error occurs or a constraint (such as duplicate email) is violated
     */
    public User create(User user) throws SQLException {
        Objects.requireNonNull(user, "User must not be null");
        Objects.requireNonNull(user.getRole(), "User role must not be null");

        boolean hasExplicitTimestamp = user.getCreatedAt() != null;
        String sql = hasExplicitTimestamp ? INSERT_USER_WITH_TIMESTAMP_SQL : INSERT_USER_DEFAULT_TIMESTAMP_SQL;

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            statement.setString(1, user.getName());
            statement.setString(2, user.getEmail());
            statement.setString(3, user.getPasswordHash());
            statement.setString(4, user.getRole().name());
            if (hasExplicitTimestamp) {
                statement.setTimestamp(5, Timestamp.valueOf(user.getCreatedAt()));
            }

            int affectedRows = statement.executeUpdate();
            if (affectedRows == 0) {
                throw new SQLException("Creating user failed, no rows affected.");
            }

            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("Creating user failed, no generated user_id returned.");
                }
                user.setUserId(generatedKeys.getInt(1));
            }

            if (!hasExplicitTimestamp) {
                user.setCreatedAt(fetchCreatedAt(connection, user.getUserId()));
            }
        }

        return user;
    }

    /**
     * Finds a user by their unique ID.
     *
     * @param userId the database user ID
     * @return an {@link Optional} containing the matching user, or empty if not found
     * @throws SQLException if a database access error occurs
     */
    public Optional<User> findById(int userId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_ID_SQL)) {
            statement.setInt(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }
                return Optional.empty();
            }
        }
    }

    /**
     * Finds a user by their unique institutional email address.
     *
     * @param email the user's email address
     * @return an {@link Optional} containing the matching user, or empty if not found
     * @throws SQLException if a database access error occurs
     */
    public Optional<User> findByEmail(String email) throws SQLException {
        Objects.requireNonNull(email, "Email must not be null");

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_EMAIL_SQL)) {
            statement.setString(1, email);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }
                return Optional.empty();
            }
        }
    }

    /**
     * Retrieves all users ordered by {@code user_id} ascending.
     *
     * @return list of all persisted users
     * @throws SQLException if a database access error occurs
     */
    public List<User> findAll() throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL_SQL);
             ResultSet resultSet = statement.executeQuery()) {
            return mapResultSet(resultSet);
        }
    }

    /**
     * Retrieves all users holding the specified role.
     *
     * @param role the {@link UserRole} to filter by
     * @return list of matching users
     * @throws SQLException if a database access error occurs
     */
    public List<User> findByRole(UserRole role) throws SQLException {
        Objects.requireNonNull(role, "User role must not be null");

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_ROLE_SQL)) {
            statement.setString(1, role.name());
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapResultSet(resultSet);
            }
        }
    }

    /**
     * Updates an existing user's mutable profile and credential fields.
     *
     * @param user the user entity containing updated values and a valid {@code userId}
     * @return {@code true} if the user record existed and was updated, {@code false} otherwise
     * @throws SQLException if a database access error or constraint violation occurs
     */
    public boolean update(User user) throws SQLException {
        Objects.requireNonNull(user, "User must not be null");
        Objects.requireNonNull(user.getRole(), "User role must not be null");

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(UPDATE_USER_SQL)) {
            statement.setString(1, user.getName());
            statement.setString(2, user.getEmail());
            statement.setString(3, user.getPasswordHash());
            statement.setString(4, user.getRole().name());
            statement.setInt(5, user.getUserId());
            return statement.executeUpdate() > 0;
        }
    }

    /**
     * Deletes a user by ID.
     * Fails with {@link SQLException} if referenced by existing {@code items} or {@code claims}
     * due to {@code ON DELETE RESTRICT} foreign-key constraints.
     *
     * @param userId the ID of the user to delete
     * @return {@code true} if the user was deleted, {@code false} if no matching user existed
     * @throws SQLException if a database access error or foreign-key restriction occurs
     */
    public boolean deleteById(int userId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(DELETE_BY_ID_SQL)) {
            statement.setInt(1, userId);
            return statement.executeUpdate() > 0;
        }
    }

    private LocalDateTime fetchCreatedAt(Connection connection, int userId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(SELECT_CREATED_AT_SQL)) {
            statement.setInt(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    Timestamp timestamp = resultSet.getTimestamp("created_at");
                    return timestamp != null ? timestamp.toLocalDateTime() : null;
                }
                return null;
            }
        }
    }

    private List<User> mapResultSet(ResultSet resultSet) throws SQLException {
        List<User> users = new ArrayList<>();
        while (resultSet.next()) {
            users.add(mapRow(resultSet));
        }
        return users;
    }

    private User mapRow(ResultSet resultSet) throws SQLException {
        int userId = resultSet.getInt("user_id");
        String name = resultSet.getString("name");
        String email = resultSet.getString("email");
        String passwordHash = resultSet.getString("password_hash");
        UserRole role = UserRole.valueOf(resultSet.getString("role"));
        Timestamp timestamp = resultSet.getTimestamp("created_at");
        LocalDateTime createdAt = timestamp != null ? timestamp.toLocalDateTime() : null;

        return switch (role) {
            case STUDENT -> new Student(userId, name, email, passwordHash, createdAt);
            case ADMIN -> new Admin(userId, name, email, passwordHash, createdAt);
        };
    }
}
