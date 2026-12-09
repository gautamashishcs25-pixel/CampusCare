package com.campuscare.dao;

import com.campuscare.model.FoundItemSubmission;
import com.campuscare.model.SubmissionStatus;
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
 * Data Access Object (DAO) for performing JDBC operations on the
 * {@code found_item_submissions} table.
 */
public class FoundItemSubmissionDAO {

    private static final String BASE_SELECT =
            "SELECT submission_id, item_id, finder_user_id, found_location, found_at, notes, "
                    + "admin_message, contact_info, submission_status, reviewed_by_admin_id, "
                    + "reviewed_at, rejection_reason, created_at FROM found_item_submissions";

    private static final String DEFAULT_ORDER = " ORDER BY created_at DESC, submission_id DESC";

    private static final String INSERT_SQL =
            "INSERT INTO found_item_submissions "
                    + "(item_id, finder_user_id, found_location, found_at, notes, "
                    + "admin_message, contact_info, submission_status) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

    private static final String SELECT_BY_ID_SQL = BASE_SELECT + " WHERE submission_id = ?";
    private static final String SELECT_ALL_SQL = BASE_SELECT + DEFAULT_ORDER;
    private static final String SELECT_BY_STATUS_SQL = BASE_SELECT + " WHERE submission_status = ?" + DEFAULT_ORDER;
    private static final String SELECT_BY_ITEM_SQL = BASE_SELECT + " WHERE item_id = ?" + DEFAULT_ORDER;
    private static final String SELECT_BY_FINDER_SQL = BASE_SELECT + " WHERE finder_user_id = ?" + DEFAULT_ORDER;
    private static final String SELECT_CREATED_AT_SQL =
            "SELECT created_at FROM found_item_submissions WHERE submission_id = ?";

    private static final String COUNT_APPROVED_FOR_ITEM_SQL =
            "SELECT COUNT(*) FROM found_item_submissions WHERE item_id = ? AND submission_status = 'APPROVED'";
    private static final String COUNT_PENDING_BY_FINDER_SQL =
            "SELECT COUNT(*) FROM found_item_submissions "
                    + "WHERE item_id = ? AND finder_user_id = ? AND submission_status = 'PENDING'";

    private static final String APPROVE_SQL =
            "UPDATE found_item_submissions "
                    + "SET submission_status = 'APPROVED', reviewed_by_admin_id = ?, "
                    + "reviewed_at = ?, rejection_reason = NULL "
                    + "WHERE submission_id = ? AND submission_status = 'PENDING'";

    private static final String REJECT_SQL =
            "UPDATE found_item_submissions "
                    + "SET submission_status = 'REJECTED', reviewed_by_admin_id = ?, "
                    + "reviewed_at = ?, rejection_reason = ? "
                    + "WHERE submission_id = ? AND submission_status = 'PENDING'";

    private static final String REJECT_OTHER_PENDING_SQL =
            "UPDATE found_item_submissions "
                    + "SET submission_status = 'REJECTED', reviewed_by_admin_id = ?, "
                    + "reviewed_at = ?, rejection_reason = ? "
                    + "WHERE item_id = ? AND submission_id <> ? AND submission_status = 'PENDING'";

    private static final String DELETE_BY_ID_SQL = "DELETE FROM found_item_submissions WHERE submission_id = ?";

    /**
     * Inserts a new finder submission using a caller-managed {@link Connection}.
     */
    public FoundItemSubmission create(Connection connection, FoundItemSubmission submission) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(submission, "Submission must not be null");
        Objects.requireNonNull(submission.getFoundAt(), "foundAt must not be null");

        SubmissionStatus status = submission.getSubmissionStatus() != null
                ? submission.getSubmissionStatus()
                : SubmissionStatus.PENDING;

        try (PreparedStatement statement = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, submission.getItemId());
            statement.setInt(2, submission.getFinderUserId());
            statement.setString(3, submission.getFoundLocation());
            statement.setTimestamp(4, Timestamp.valueOf(submission.getFoundAt()));
            statement.setString(5, submission.getNotes());
            statement.setString(6, submission.getAdminMessage());
            statement.setString(7, submission.getContactInfo());
            statement.setString(8, status.name());

            int affected = statement.executeUpdate();
            if (affected == 0) {
                throw new SQLException("Creating finder submission failed, no rows affected.");
            }

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Creating finder submission failed, no generated submission_id returned.");
                }
                submission.setSubmissionId(keys.getInt(1));
                submission.setSubmissionStatus(status);
                submission.setCreatedAt(fetchCreatedAt(connection, submission.getSubmissionId()));
            }
        }
        return submission;
    }

    /**
     * Inserts a new finder submission using its own connection.
     */
    public FoundItemSubmission create(FoundItemSubmission submission) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return create(connection, submission);
        }
    }

    /**
     * Finds a finder submission by ID using a caller-managed {@link Connection}.
     */
    public Optional<FoundItemSubmission> findById(Connection connection, int submissionId) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(SELECT_BY_ID_SQL)) {
            statement.setInt(1, submissionId);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
                return Optional.empty();
            }
        }
    }

    /**
     * Finds a finder submission by ID.
     */
    public Optional<FoundItemSubmission> findById(int submissionId) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return findById(connection, submissionId);
        }
    }

    /**
     * Retrieves all finder submissions ordered newest first.
     */
    public List<FoundItemSubmission> findAll() throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL_SQL);
             ResultSet rs = statement.executeQuery()) {
            return mapResultSet(rs);
        }
    }

    /**
     * Retrieves finder submissions filtered by status.
     */
    public List<FoundItemSubmission> findByStatus(SubmissionStatus status) throws SQLException {
        Objects.requireNonNull(status, "Submission status must not be null");

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_STATUS_SQL)) {
            statement.setString(1, status.name());
            try (ResultSet rs = statement.executeQuery()) {
                return mapResultSet(rs);
            }
        }
    }

    /**
     * Retrieves all finder submissions associated with an item using a caller-managed {@link Connection}.
     */
    public List<FoundItemSubmission> findByItemId(Connection connection, int itemId) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(SELECT_BY_ITEM_SQL)) {
            statement.setInt(1, itemId);
            try (ResultSet rs = statement.executeQuery()) {
                return mapResultSet(rs);
            }
        }
    }

    /**
     * Retrieves all finder submissions associated with an item.
     */
    public List<FoundItemSubmission> findByItemId(int itemId) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return findByItemId(connection, itemId);
        }
    }

    /**
     * Retrieves all finder submissions created by a specific user.
     */
    public List<FoundItemSubmission> findByFinderUserId(int finderUserId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_FINDER_SQL)) {
            statement.setInt(1, finderUserId);
            try (ResultSet rs = statement.executeQuery()) {
                return mapResultSet(rs);
            }
        }
    }

    /**
     * Checks whether an item already has an {@link SubmissionStatus#APPROVED} finder submission.
     */
    public boolean hasApprovedSubmissionForItem(Connection connection, int itemId) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(COUNT_APPROVED_FOR_ITEM_SQL)) {
            statement.setInt(1, itemId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    /**
     * Checks whether the same finder already has a {@link SubmissionStatus#PENDING} submission for this item.
     */
    public boolean hasPendingSubmissionByFinder(Connection connection, int itemId, int finderUserId)
            throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(COUNT_PENDING_BY_FINDER_SQL)) {
            statement.setInt(1, itemId);
            statement.setInt(2, finderUserId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    /**
     * Approves a pending finder submission inside a transaction.
     */
    public boolean approveSubmission(
            Connection connection, int submissionId, int adminId, LocalDateTime reviewedAt) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(reviewedAt, "reviewedAt must not be null");

        try (PreparedStatement statement = connection.prepareStatement(APPROVE_SQL)) {
            statement.setInt(1, adminId);
            statement.setTimestamp(2, Timestamp.valueOf(reviewedAt));
            statement.setInt(3, submissionId);
            return statement.executeUpdate() > 0;
        }
    }

    /**
     * Rejects a pending finder submission inside a transaction.
     */
    public boolean rejectSubmission(
            Connection connection,
            int submissionId,
            int adminId,
            LocalDateTime reviewedAt,
            String rejectionReason) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(reviewedAt, "reviewedAt must not be null");

        try (PreparedStatement statement = connection.prepareStatement(REJECT_SQL)) {
            statement.setInt(1, adminId);
            statement.setTimestamp(2, Timestamp.valueOf(reviewedAt));
            statement.setString(3, rejectionReason);
            statement.setInt(4, submissionId);
            return statement.executeUpdate() > 0;
        }
    }

    /**
     * Rejects any competing pending submissions for the same item once one is approved.
     */
    public int rejectOtherPendingSubmissions(
            Connection connection,
            int itemId,
            int approvedSubmissionId,
            int adminId,
            LocalDateTime reviewedAt,
            String reason) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(reviewedAt, "reviewedAt must not be null");

        try (PreparedStatement statement = connection.prepareStatement(REJECT_OTHER_PENDING_SQL)) {
            statement.setInt(1, adminId);
            statement.setTimestamp(2, Timestamp.valueOf(reviewedAt));
            statement.setString(3, reason);
            statement.setInt(4, itemId);
            statement.setInt(5, approvedSubmissionId);
            return statement.executeUpdate();
        }
    }

    /**
     * Deletes a finder submission by ID.
     */
    public boolean deleteById(int submissionId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(DELETE_BY_ID_SQL)) {
            statement.setInt(1, submissionId);
            return statement.executeUpdate() > 0;
        }
    }

    private LocalDateTime fetchCreatedAt(Connection connection, int submissionId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(SELECT_CREATED_AT_SQL)) {
            statement.setInt(1, submissionId);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    Timestamp ts = rs.getTimestamp("created_at");
                    return ts != null ? ts.toLocalDateTime() : null;
                }
                return null;
            }
        }
    }

    private List<FoundItemSubmission> mapResultSet(ResultSet rs) throws SQLException {
        List<FoundItemSubmission> list = new ArrayList<>();
        while (rs.next()) {
            list.add(mapRow(rs));
        }
        return list;
    }

    private FoundItemSubmission mapRow(ResultSet rs) throws SQLException {
        int submissionId = rs.getInt("submission_id");
        int itemId = rs.getInt("item_id");
        int finderUserId = rs.getInt("finder_user_id");
        String foundLocation = rs.getString("found_location");
        Timestamp foundTs = rs.getTimestamp("found_at");
        LocalDateTime foundAt = foundTs != null ? foundTs.toLocalDateTime() : null;
        String notes = rs.getString("notes");
        String adminMessage = rs.getString("admin_message");
        String contactInfo = rs.getString("contact_info");
        SubmissionStatus status = SubmissionStatus.valueOf(rs.getString("submission_status"));

        int adminVal = rs.getInt("reviewed_by_admin_id");
        Integer reviewedByAdminId = rs.wasNull() ? null : adminVal;

        Timestamp reviewedTs = rs.getTimestamp("reviewed_at");
        LocalDateTime reviewedAt = reviewedTs != null ? reviewedTs.toLocalDateTime() : null;
        String rejectionReason = rs.getString("rejection_reason");

        Timestamp createdTs = rs.getTimestamp("created_at");
        LocalDateTime createdAt = createdTs != null ? createdTs.toLocalDateTime() : null;

        return new FoundItemSubmission(
                submissionId,
                itemId,
                finderUserId,
                foundLocation,
                foundAt,
                notes,
                adminMessage,
                contactInfo,
                status,
                reviewedByAdminId,
                reviewedAt,
                rejectionReason,
                createdAt);
    }
}
