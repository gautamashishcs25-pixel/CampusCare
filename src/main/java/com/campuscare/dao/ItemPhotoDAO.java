package com.campuscare.dao;

import com.campuscare.model.ItemPhoto;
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
 * Data Access Object (DAO) for storing and retrieving persistent photographs
 * in the {@code item_photos} table.
 */
public class ItemPhotoDAO {

    private static final String BASE_SELECT =
            "SELECT photo_id, item_id, submission_id, uploaded_by_user_id, "
                    + "file_name, content_type, photo_data, uploaded_at FROM item_photos";

    private static final String INSERT_SQL =
            "INSERT INTO item_photos (item_id, submission_id, uploaded_by_user_id, "
                    + "file_name, content_type, photo_data) VALUES (?, ?, ?, ?, ?, ?)";

    private static final String SELECT_BY_ID_SQL = BASE_SELECT + " WHERE photo_id = ?";
    private static final String SELECT_REPORT_PHOTOS_SQL =
            BASE_SELECT + " WHERE item_id = ? AND submission_id IS NULL ORDER BY photo_id ASC";
    private static final String SELECT_BY_SUBMISSION_SQL =
            BASE_SELECT + " WHERE submission_id = ? ORDER BY photo_id ASC";
    private static final String SELECT_ALL_BY_ITEM_SQL =
            BASE_SELECT + " WHERE item_id = ? ORDER BY submission_id IS NULL DESC, photo_id ASC";
    private static final String SELECT_UPLOADED_AT_SQL = "SELECT uploaded_at FROM item_photos WHERE photo_id = ?";
    private static final String COUNT_REPORT_PHOTOS_SQL =
            "SELECT COUNT(*) FROM item_photos WHERE item_id = ? AND submission_id IS NULL";
    private static final String COUNT_SUBMISSION_PHOTOS_SQL =
            "SELECT COUNT(*) FROM item_photos WHERE submission_id = ?";
    private static final String DELETE_BY_ID_SQL = "DELETE FROM item_photos WHERE photo_id = ?";

    /**
     * Persists a photograph inside a caller-managed {@link Connection}.
     */
    public ItemPhoto create(Connection connection, ItemPhoto photo) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(photo, "ItemPhoto must not be null");

        try (PreparedStatement statement = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, photo.getItemId());
            if (photo.getSubmissionId() != null) {
                statement.setInt(2, photo.getSubmissionId());
            } else {
                statement.setNull(2, Types.INTEGER);
            }
            statement.setInt(3, photo.getUploadedByUserId());
            statement.setString(4, photo.getFileName());
            statement.setString(5, photo.getContentType());
            statement.setBytes(6, photo.getPhotoData());

            int affected = statement.executeUpdate();
            if (affected == 0) {
                throw new SQLException("Creating item photo failed, no rows affected.");
            }

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Creating item photo failed, no generated photo_id returned.");
                }
                photo.setPhotoId(keys.getInt(1));
                photo.setUploadedAt(fetchUploadedAt(connection, photo.getPhotoId()));
            }
        }
        return photo;
    }

    /**
     * Persists a photograph using its own database connection.
     */
    public ItemPhoto create(ItemPhoto photo) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return create(connection, photo);
        }
    }

    /**
     * Finds a photograph by its primary key.
     */
    public Optional<ItemPhoto> findById(int photoId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_ID_SQL)) {
            statement.setInt(1, photoId);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
                return Optional.empty();
            }
        }
    }

    /**
     * Retrieves only the original report photographs for an item ({@code submission_id IS NULL}).
     */
    public List<ItemPhoto> findReportPhotosByItemId(int itemId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_REPORT_PHOTOS_SQL)) {
            statement.setInt(1, itemId);
            try (ResultSet rs = statement.executeQuery()) {
                return mapResultSet(rs);
            }
        }
    }

    /**
     * Retrieves all evidence photographs attached to a specific finder submission.
     */
    public List<ItemPhoto> findBySubmissionId(int submissionId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_SUBMISSION_SQL)) {
            statement.setInt(1, submissionId);
            try (ResultSet rs = statement.executeQuery()) {
                return mapResultSet(rs);
            }
        }
    }

    /**
     * Retrieves all photographs associated with an item (original report photos first,
     * followed by any submission evidence photos).
     */
    public List<ItemPhoto> findAllByItemId(int itemId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL_BY_ITEM_SQL)) {
            statement.setInt(1, itemId);
            try (ResultSet rs = statement.executeQuery()) {
                return mapResultSet(rs);
            }
        }
    }

    /**
     * Counts existing original report photos for an item.
     */
    public int countReportPhotosByItemId(Connection connection, int itemId) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(COUNT_REPORT_PHOTOS_SQL)) {
            statement.setInt(1, itemId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * Counts existing evidence photos for a finder submission.
     */
    public int countBySubmissionId(Connection connection, int submissionId) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(COUNT_SUBMISSION_PHOTOS_SQL)) {
            statement.setInt(1, submissionId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * Deletes a photograph by ID.
     */
    public boolean deleteById(int photoId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(DELETE_BY_ID_SQL)) {
            statement.setInt(1, photoId);
            return statement.executeUpdate() > 0;
        }
    }

    private LocalDateTime fetchUploadedAt(Connection connection, int photoId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(SELECT_UPLOADED_AT_SQL)) {
            statement.setInt(1, photoId);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    Timestamp ts = rs.getTimestamp("uploaded_at");
                    return ts != null ? ts.toLocalDateTime() : null;
                }
                return null;
            }
        }
    }

    private List<ItemPhoto> mapResultSet(ResultSet rs) throws SQLException {
        List<ItemPhoto> photos = new ArrayList<>();
        while (rs.next()) {
            photos.add(mapRow(rs));
        }
        return photos;
    }

    private ItemPhoto mapRow(ResultSet rs) throws SQLException {
        int photoId = rs.getInt("photo_id");
        int itemId = rs.getInt("item_id");
        int subVal = rs.getInt("submission_id");
        Integer submissionId = rs.wasNull() ? null : subVal;
        int uploadedByUserId = rs.getInt("uploaded_by_user_id");
        String fileName = rs.getString("file_name");
        String contentType = rs.getString("content_type");
        byte[] photoData = rs.getBytes("photo_data");
        Timestamp uploadedTs = rs.getTimestamp("uploaded_at");
        LocalDateTime uploadedAt = uploadedTs != null ? uploadedTs.toLocalDateTime() : null;

        return new ItemPhoto(
                photoId,
                itemId,
                submissionId,
                uploadedByUserId,
                fileName,
                contentType,
                photoData,
                uploadedAt);
    }
}
