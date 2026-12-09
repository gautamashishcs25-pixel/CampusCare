package com.campuscare.dao;

import com.campuscare.model.Notification;
import com.campuscare.model.NotificationType;
import com.campuscare.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Data Access Object (DAO) for persistent in-app notifications in the
 * {@code notifications} table.
 */
public class NotificationDAO {

    private static final String BASE_SELECT =
            "SELECT notification_id, user_id, item_id, claim_id, submission_id, "
                    + "notification_type, message, is_read, created_at FROM notifications";

    private static final String FIND_DUPLICATE_SQL =
            BASE_SELECT
                    + " WHERE user_id = ? AND notification_type = ? "
                    + "AND item_id <=> ? AND claim_id <=> ? AND submission_id <=> ? "
                    + "LIMIT 1";

    private static final String INSERT_SQL =
            "INSERT INTO notifications (user_id, item_id, claim_id, submission_id, "
                    + "notification_type, message, is_read) VALUES (?, ?, ?, ?, ?, ?, ?)";

    private static final String SELECT_BY_USER_SQL =
            BASE_SELECT + " WHERE user_id = ? ORDER BY created_at DESC, notification_id DESC";
    private static final String COUNT_UNREAD_BY_USER_SQL =
            "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = FALSE";
    private static final String SELECT_CREATED_AT_SQL =
            "SELECT created_at FROM notifications WHERE notification_id = ?";
    private static final String MARK_READ_SQL =
            "UPDATE notifications SET is_read = TRUE WHERE notification_id = ? AND user_id = ?";
    private static final String MARK_ALL_READ_SQL =
            "UPDATE notifications SET is_read = TRUE WHERE user_id = ? AND is_read = FALSE";
    private static final String DELETE_BY_ID_SQL = "DELETE FROM notifications WHERE notification_id = ?";

    /**
     * Inserts a notification if no duplicate exists for the same recipient, event type,
     * and associated IDs inside a caller-managed {@link Connection}.
     *
     * @return the newly created or already-existing {@link Notification}
     */
    public Notification createIfNotExists(Connection connection, Notification notification) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(notification, "Notification must not be null");
        Objects.requireNonNull(notification.getNotificationType(), "Notification type must not be null");

        Optional<Notification> existing = findDuplicate(connection, notification);
        if (existing.isPresent()) {
            return existing.get();
        }

        try (PreparedStatement statement = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, notification.getUserId());
            setNullableInt(statement, 2, notification.getItemId());
            setNullableInt(statement, 3, notification.getClaimId());
            setNullableInt(statement, 4, notification.getSubmissionId());
            statement.setString(5, notification.getNotificationType().name());
            statement.setString(6, notification.getMessage());
            statement.setBoolean(7, notification.isRead());

            int affected = statement.executeUpdate();
            if (affected == 0) {
                throw new SQLException("Creating notification failed, no rows affected.");
            }

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Creating notification failed, no generated notification_id returned.");
                }
                notification.setNotificationId(keys.getInt(1));
                notification.setCreatedAt(fetchCreatedAt(connection, notification.getNotificationId()));
            }
        }
        return notification;
    }

    /**
     * Inserts a notification if no duplicate exists, using its own connection.
     */
    public Notification createIfNotExists(Notification notification) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return createIfNotExists(connection, notification);
        }
    }

    /**
     * Retrieves all notifications for a user, newest first.
     */
    public List<Notification> findByUserId(int userId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_USER_SQL)) {
            statement.setInt(1, userId);
            try (ResultSet rs = statement.executeQuery()) {
                List<Notification> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
                return list;
            }
        }
    }

    /**
     * Counts unread notifications for a user.
     */
    public int countUnreadByUserId(int userId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(COUNT_UNREAD_BY_USER_SQL)) {
            statement.setInt(1, userId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * Marks a specific notification belonging to a user as read.
     */
    public boolean markAsRead(int notificationId, int userId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(MARK_READ_SQL)) {
            statement.setInt(1, notificationId);
            statement.setInt(2, userId);
            return statement.executeUpdate() > 0;
        }
    }

    /**
     * Marks all unread notifications for a user as read.
     */
    public int markAllAsRead(int userId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(MARK_ALL_READ_SQL)) {
            statement.setInt(1, userId);
            return statement.executeUpdate();
        }
    }

    /**
     * Deletes a notification by ID.
     */
    public boolean deleteById(int notificationId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(DELETE_BY_ID_SQL)) {
            statement.setInt(1, notificationId);
            return statement.executeUpdate() > 0;
        }
    }

    private Optional<Notification> findDuplicate(Connection connection, Notification notification)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(FIND_DUPLICATE_SQL)) {
            statement.setInt(1, notification.getUserId());
            statement.setString(2, notification.getNotificationType().name());
            setNullableInt(statement, 3, notification.getItemId());
            setNullableInt(statement, 4, notification.getClaimId());
            setNullableInt(statement, 5, notification.getSubmissionId());

            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
                return Optional.empty();
            }
        }
    }

    private LocalDateTime fetchCreatedAt(Connection connection, int notificationId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(SELECT_CREATED_AT_SQL)) {
            statement.setInt(1, notificationId);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    Timestamp ts = rs.getTimestamp("created_at");
                    return ts != null ? ts.toLocalDateTime() : null;
                }
                return null;
            }
        }
    }

    private void setNullableInt(PreparedStatement statement, int index, Integer value) throws SQLException {
        if (value != null) {
            statement.setInt(index, value);
        } else {
            statement.setNull(index, Types.INTEGER);
        }
    }

    private Notification mapRow(ResultSet rs) throws SQLException {
        int notificationId = rs.getInt("notification_id");
        int userId = rs.getInt("user_id");
        Integer itemId = getNullableInt(rs, "item_id");
        Integer claimId = getNullableInt(rs, "claim_id");
        Integer submissionId = getNullableInt(rs, "submission_id");
        NotificationType type = NotificationType.valueOf(rs.getString("notification_type"));
        String message = rs.getString("message");
        boolean isRead = rs.getBoolean("is_read");
        Timestamp createdTs = rs.getTimestamp("created_at");
        LocalDateTime createdAt = createdTs != null ? createdTs.toLocalDateTime() : null;

        return new Notification(
                notificationId,
                userId,
                itemId,
                claimId,
                submissionId,
                type,
                message,
                isRead,
                createdAt);
    }

    private Integer getNullableInt(ResultSet rs, String columnName) throws SQLException {
        int val = rs.getInt(columnName);
        return rs.wasNull() ? null : val;
    }
}
