package com.campuscare.dao;

import com.campuscare.model.Item;
import com.campuscare.model.ItemStatus;
import com.campuscare.model.ItemType;
import com.campuscare.util.DBConnection;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Data Access Object (DAO) for performing JDBC CRUD operations on the {@code items} table.
 * Respects the {@code fk_items_reporter} foreign-key relationship to {@code users(user_id)}.
 */
public class ItemDAO {

    private static final String BASE_SELECT =
            "SELECT item_id, user_id, item_name, description, category, location, "
                    + "item_type, item_status, report_date, "
                    + "found_by_user_id, found_location, found_at, "
                    + "found_approved_by_admin_id, found_approved_at, "
                    + "returned_at, returned_by_user_id, return_notes FROM items";

    private static final String DEFAULT_ORDER = " ORDER BY report_date DESC, item_id DESC";
    private static final String RETURNED_ORDER = " ORDER BY returned_at DESC, item_id DESC";

    private static final String INSERT_ITEM_SQL =
            "INSERT INTO items (user_id, item_name, description, category, location, "
                    + "item_type, item_status, report_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

    private static final String SELECT_BY_ID_SQL = BASE_SELECT + " WHERE item_id = ?";
    private static final String SELECT_ALL_SQL = BASE_SELECT + DEFAULT_ORDER;
    private static final String SELECT_BY_USER_ID_SQL = BASE_SELECT + " WHERE user_id = ?" + DEFAULT_ORDER;
    private static final String SELECT_BY_TYPE_SQL = BASE_SELECT + " WHERE item_type = ?" + DEFAULT_ORDER;
    private static final String SELECT_BY_STATUS_SQL = BASE_SELECT + " WHERE item_status = ?" + DEFAULT_ORDER;
    private static final String SELECT_RETURNED_ALL_SQL =
            BASE_SELECT + " WHERE item_status = 'RETURNED'" + RETURNED_ORDER;
    private static final String SELECT_RETURNED_FOR_USER_SQL =
            BASE_SELECT
                    + " WHERE item_status = 'RETURNED' "
                    + "AND (user_id = ? OR found_by_user_id = ? "
                    + "OR item_id IN (SELECT item_id FROM claims WHERE claimant_id = ?))"
                    + RETURNED_ORDER;
    private static final String SEARCH_BY_KEYWORD_SQL =
            BASE_SELECT
                    + " WHERE item_name LIKE ? ESCAPE '!' OR description LIKE ? ESCAPE '!' "
                    + "OR category LIKE ? ESCAPE '!' OR location LIKE ? ESCAPE '!'"
                    + DEFAULT_ORDER;

    private static final String UPDATE_ITEM_SQL =
            "UPDATE items SET user_id = ?, item_name = ?, description = ?, category = ?, "
                    + "location = ?, item_type = ?, item_status = ?, report_date = ? WHERE item_id = ?";

    private static final String UPDATE_STATUS_SQL = "UPDATE items SET item_status = ? WHERE item_id = ?";
    private static final String MARK_AS_FOUND_SQL =
            "UPDATE items SET item_status = ?, found_by_user_id = ?, found_location = ?, "
                    + "found_at = ?, found_approved_by_admin_id = ?, found_approved_at = ? WHERE item_id = ?";
    private static final String MARK_AS_RETURNED_SQL =
            "UPDATE items SET item_status = ?, returned_at = ?, returned_by_user_id = ?, "
                    + "return_notes = ? WHERE item_id = ?";
    private static final String DELETE_BY_ID_SQL = "DELETE FROM items WHERE item_id = ?";

    /**
     * Inserts a new lost or found item into the {@code items} table and populates its
     * generated {@code itemId}. Defaults {@code itemStatus} to {@link ItemStatus#OPEN}
     * and {@code reportDate} to {@link LocalDate#now()} if {@code null}.
     *
     * @param item the item entity to persist (must reference a valid {@code users.user_id})
     * @return the persisted item with populated {@code itemId}
     * @throws SQLException if a database access error or foreign-key constraint violation occurs
     */
    public Item create(Item item) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return create(connection, item);
        }
    }

    /**
     * Inserts a new lost or found item using a caller-managed {@link Connection}
     * (for atomic item + photo persistence).
     *
     * @param connection active caller-managed JDBC connection
     * @param item       the item entity to persist
     * @return the persisted item with populated {@code itemId}
     * @throws SQLException if a database error occurs
     */
    public Item create(Connection connection, Item item) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(item, "Item must not be null");
        Objects.requireNonNull(item.getItemType(), "Item type must not be null");

        ItemStatus status = item.getItemStatus() != null ? item.getItemStatus() : ItemStatus.OPEN;
        LocalDate reportDate = item.getReportDate() != null ? item.getReportDate() : LocalDate.now();

        try (PreparedStatement statement = connection.prepareStatement(INSERT_ITEM_SQL, Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, item.getUserId());
            statement.setString(2, item.getItemName());
            statement.setString(3, item.getDescription());
            statement.setString(4, item.getCategory());
            statement.setString(5, item.getLocation());
            statement.setString(6, item.getItemType().name());
            statement.setString(7, status.name());
            statement.setDate(8, Date.valueOf(reportDate));

            int affectedRows = statement.executeUpdate();
            if (affectedRows == 0) {
                throw new SQLException("Creating item failed, no rows affected.");
            }

            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("Creating item failed, no generated item_id returned.");
                }
                item.setItemId(generatedKeys.getInt(1));
                item.setItemStatus(status);
                item.setReportDate(reportDate);
            }
        }

        return item;
    }

    /**
     * Finds an item by its unique ID.
     *
     * @param itemId the database item ID
     * @return an {@link Optional} containing the matching item, or empty if not found
     * @throws SQLException if a database access error occurs
     */
    public Optional<Item> findById(int itemId) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return findById(connection, itemId);
        }
    }

    /**
     * Finds an item by its unique ID using a caller-managed {@link Connection}
     * (for multi-step database transactions).
     *
     * @param connection active JDBC connection managed by the caller
     * @param itemId     the database item ID
     * @return an {@link Optional} containing the matching item, or empty if not found
     * @throws SQLException if a database access error occurs
     */
    public Optional<Item> findById(Connection connection, int itemId) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(SELECT_BY_ID_SQL)) {
            statement.setInt(1, itemId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }
                return Optional.empty();
            }
        }
    }

    /**
     * Retrieves all reported items ordered by most recent report date first.
     *
     * @return list of all persisted items
     * @throws SQLException if a database access error occurs
     */
    public List<Item> findAll() throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL_SQL);
             ResultSet resultSet = statement.executeQuery()) {
            return mapResultSet(resultSet);
        }
    }

    /**
     * Retrieves all items reported by a specific user.
     *
     * @param userId the reporter's user ID
     * @return list of items reported by the user
     * @throws SQLException if a database access error occurs
     */
    public List<Item> findByUserId(int userId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_USER_ID_SQL)) {
            statement.setInt(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapResultSet(resultSet);
            }
        }
    }

    /**
     * Retrieves all items matching the given {@link ItemType}.
     *
     * @param itemType the item type ({@code LOST} or {@code FOUND})
     * @return list of matching items
     * @throws SQLException if a database access error occurs
     */
    public List<Item> findByType(ItemType itemType) throws SQLException {
        Objects.requireNonNull(itemType, "Item type must not be null");

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_TYPE_SQL)) {
            statement.setString(1, itemType.name());
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapResultSet(resultSet);
            }
        }
    }

    /**
     * Retrieves all items matching the given {@link ItemStatus}.
     *
     * @param itemStatus the item status ({@code OPEN}, {@code CLAIMED}, or {@code RETURNED})
     * @return list of matching items
     * @throws SQLException if a database access error occurs
     */
    public List<Item> findByStatus(ItemStatus itemStatus) throws SQLException {
        Objects.requireNonNull(itemStatus, "Item status must not be null");

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_STATUS_SQL)) {
            statement.setString(1, itemStatus.name());
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapResultSet(resultSet);
            }
        }
    }

    /**
     * Searches items whose name, description, category, or location contains the given keyword.
     * Returns all items if the keyword is {@code null} or blank.
     *
     * @param keyword the search text
     * @return list of matching items
     * @throws SQLException if a database access error occurs
     */
    public List<Item> searchByKeyword(String keyword) throws SQLException {
        if (keyword == null || keyword.isBlank()) {
            return findAll();
        }

        String escaped = keyword.trim()
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        String pattern = "%" + escaped + "%";

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SEARCH_BY_KEYWORD_SQL)) {
            statement.setString(1, pattern);
            statement.setString(2, pattern);
            statement.setString(3, pattern);
            statement.setString(4, pattern);
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapResultSet(resultSet);
            }
        }
    }

    /**
     * Updates all mutable fields of an existing item.
     *
     * @param item the item entity containing updated values and a valid {@code itemId}
     * @return {@code true} if the item record existed and was updated, {@code false} otherwise
     * @throws SQLException if a database access error or foreign-key constraint violation occurs
     */
    public boolean update(Item item) throws SQLException {
        Objects.requireNonNull(item, "Item must not be null");
        Objects.requireNonNull(item.getItemType(), "Item type must not be null");
        Objects.requireNonNull(item.getItemStatus(), "Item status must not be null");
        Objects.requireNonNull(item.getReportDate(), "Report date must not be null");

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(UPDATE_ITEM_SQL)) {
            statement.setInt(1, item.getUserId());
            statement.setString(2, item.getItemName());
            statement.setString(3, item.getDescription());
            statement.setString(4, item.getCategory());
            statement.setString(5, item.getLocation());
            statement.setString(6, item.getItemType().name());
            statement.setString(7, item.getItemStatus().name());
            statement.setDate(8, Date.valueOf(item.getReportDate()));
            statement.setInt(9, item.getItemId());
            return statement.executeUpdate() > 0;
        }
    }

    /**
     * Updates only the lifecycle status of a reported item.
     *
     * @param itemId    the ID of the item to update
     * @param newStatus the new {@link ItemStatus}
     * @return {@code true} if the item existed and its status was updated, {@code false} otherwise
     * @throws SQLException if a database access error occurs
     */
    public boolean updateStatus(int itemId, ItemStatus newStatus) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return updateStatus(connection, itemId, newStatus);
        }
    }

    /**
     * Updates only the lifecycle status of a reported item using a caller-managed
     * {@link Connection} (for multi-step database transactions).
     *
     * @param connection active JDBC connection managed by the caller
     * @param itemId     the ID of the item to update
     * @param newStatus  the new {@link ItemStatus}
     * @return {@code true} if the item existed and its status was updated, {@code false} otherwise
     * @throws SQLException if a database access error occurs
     */
    public boolean updateStatus(Connection connection, int itemId, ItemStatus newStatus) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(newStatus, "Item status must not be null");

        try (PreparedStatement statement = connection.prepareStatement(UPDATE_STATUS_SQL)) {
            statement.setString(1, newStatus.name());
            statement.setInt(2, itemId);
            return statement.executeUpdate() > 0;
        }
    }

    /**
     * Transitions an existing {@link ItemType#LOST} item to {@link ItemStatus#FOUND}
     * while preserving original reporter and report details.
     *
     * @param connection        active caller-managed JDBC connection
     * @param itemId            the existing item ID
     * @param foundByUserId     finder user ID
     * @param foundLocation     where the item was found
     * @param foundAt           when the item was found
     * @param approvedByAdminId approving administrator user ID
     * @param approvedAt        approval timestamp
     * @return {@code true} if the item row was updated
     * @throws SQLException if a database error occurs
     */
    public boolean markAsFound(
            Connection connection,
            int itemId,
            int foundByUserId,
            String foundLocation,
            LocalDateTime foundAt,
            int approvedByAdminId,
            LocalDateTime approvedAt) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(foundAt, "foundAt must not be null");
        Objects.requireNonNull(approvedAt, "approvedAt must not be null");

        try (PreparedStatement statement = connection.prepareStatement(MARK_AS_FOUND_SQL)) {
            statement.setString(1, ItemStatus.FOUND.name());
            statement.setInt(2, foundByUserId);
            statement.setString(3, foundLocation);
            statement.setTimestamp(4, Timestamp.valueOf(foundAt));
            statement.setInt(5, approvedByAdminId);
            statement.setTimestamp(6, Timestamp.valueOf(approvedAt));
            statement.setInt(7, itemId);
            return statement.executeUpdate() > 0;
        }
    }

    /**
     * Marks an item as {@link ItemStatus#RETURNED} with return timestamp, admin ID, and notes.
     *
     * @param connection       active caller-managed JDBC connection
     * @param itemId           item ID to mark returned
     * @param returnedByUserId administrator user ID completing the return
     * @param returnedAt       return timestamp
     * @param returnNotes      optional return notes
     * @return {@code true} if the item row was updated
     * @throws SQLException if a database error occurs
     */
    public boolean markAsReturned(
            Connection connection,
            int itemId,
            int returnedByUserId,
            LocalDateTime returnedAt,
            String returnNotes) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(returnedAt, "returnedAt must not be null");

        try (PreparedStatement statement = connection.prepareStatement(MARK_AS_RETURNED_SQL)) {
            statement.setString(1, ItemStatus.RETURNED.name());
            statement.setTimestamp(2, Timestamp.valueOf(returnedAt));
            statement.setInt(3, returnedByUserId);
            statement.setString(4, returnNotes);
            statement.setInt(5, itemId);
            return statement.executeUpdate() > 0;
        }
    }

    /**
     * Retrieves all items with {@link ItemStatus#RETURNED} status, newest return first.
     *
     * @return list of returned items
     * @throws SQLException if a database error occurs
     */
    public List<Item> findAllReturned() throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_RETURNED_ALL_SQL);
             ResultSet resultSet = statement.executeQuery()) {
            return mapResultSet(resultSet);
        }
    }

    /**
     * Retrieves all {@link ItemStatus#RETURNED} items relevant to a specific student
     * (items they reported, found, or claimed).
     *
     * @param userId student user ID
     * @return list of relevant returned items
     * @throws SQLException if a database error occurs
     */
    public List<Item> findReturnedForUser(int userId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_RETURNED_FOR_USER_SQL)) {
            statement.setInt(1, userId);
            statement.setInt(2, userId);
            statement.setInt(3, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapResultSet(resultSet);
            }
        }
    }

    /**
     * Deletes an item by ID.
     * Fails with {@link SQLException} if referenced by existing {@code claims}
     * due to the {@code ON DELETE RESTRICT} foreign-key constraint.
     *
     * @param itemId the ID of the item to delete
     * @return {@code true} if the item was deleted, {@code false} if no matching item existed
     * @throws SQLException if a database access error or foreign-key restriction occurs
     */
    public boolean deleteById(int itemId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(DELETE_BY_ID_SQL)) {
            statement.setInt(1, itemId);
            return statement.executeUpdate() > 0;
        }
    }

    private List<Item> mapResultSet(ResultSet resultSet) throws SQLException {
        List<Item> items = new ArrayList<>();
        while (resultSet.next()) {
            items.add(mapRow(resultSet));
        }
        return items;
    }

    private Item mapRow(ResultSet resultSet) throws SQLException {
        int itemId = resultSet.getInt("item_id");
        int userId = resultSet.getInt("user_id");
        String itemName = resultSet.getString("item_name");
        String description = resultSet.getString("description");
        String category = resultSet.getString("category");
        String location = resultSet.getString("location");
        ItemType itemType = ItemType.valueOf(resultSet.getString("item_type"));
        ItemStatus itemStatus = ItemStatus.valueOf(resultSet.getString("item_status"));
        Date sqlDate = resultSet.getDate("report_date");
        LocalDate reportDate = sqlDate != null ? sqlDate.toLocalDate() : null;

        Integer foundByUserId = getNullableInt(resultSet, "found_by_user_id");
        String foundLocation = resultSet.getString("found_location");
        LocalDateTime foundAt = getNullableDateTime(resultSet, "found_at");
        Integer foundApprovedByAdminId = getNullableInt(resultSet, "found_approved_by_admin_id");
        LocalDateTime foundApprovedAt = getNullableDateTime(resultSet, "found_approved_at");
        LocalDateTime returnedAt = getNullableDateTime(resultSet, "returned_at");
        Integer returnedByUserId = getNullableInt(resultSet, "returned_by_user_id");
        String returnNotes = resultSet.getString("return_notes");

        return new Item(
                itemId,
                userId,
                itemName,
                description,
                category,
                location,
                itemType,
                itemStatus,
                reportDate,
                foundByUserId,
                foundLocation,
                foundAt,
                foundApprovedByAdminId,
                foundApprovedAt,
                returnedAt,
                returnedByUserId,
                returnNotes);
    }

    private Integer getNullableInt(ResultSet resultSet, String columnName) throws SQLException {
        int value = resultSet.getInt(columnName);
        return resultSet.wasNull() ? null : value;
    }

    private LocalDateTime getNullableDateTime(ResultSet resultSet, String columnName) throws SQLException {
        Timestamp ts = resultSet.getTimestamp(columnName);
        return ts != null ? ts.toLocalDateTime() : null;
    }
}
