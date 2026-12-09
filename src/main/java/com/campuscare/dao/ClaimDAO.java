package com.campuscare.dao;

import com.campuscare.model.Claim;
import com.campuscare.model.ClaimStatus;
import com.campuscare.util.DBConnection;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Data Access Object (DAO) for performing JDBC CRUD operations on the {@code claims} table.
 * Respects the {@code fk_claims_item} and {@code fk_claims_claimant} foreign-key relationships
 * to {@code items(item_id)} and {@code users(user_id)}.
 */
public class ClaimDAO {

    private static final String BASE_SELECT =
            "SELECT claim_id, item_id, claimant_id, claim_date, claim_status FROM claims";

    private static final String DEFAULT_ORDER = " ORDER BY claim_date DESC, claim_id DESC";

    private static final String INSERT_CLAIM_SQL =
            "INSERT INTO claims (item_id, claimant_id, claim_date, claim_status) VALUES (?, ?, ?, ?)";

    private static final String SELECT_BY_ID_SQL = BASE_SELECT + " WHERE claim_id = ?";
    private static final String SELECT_ALL_SQL = BASE_SELECT + DEFAULT_ORDER;
    private static final String SELECT_BY_ITEM_ID_SQL = BASE_SELECT + " WHERE item_id = ?" + DEFAULT_ORDER;
    private static final String SELECT_APPROVED_BY_ITEM_SQL =
            BASE_SELECT + " WHERE item_id = ? AND claim_status = 'APPROVED' ORDER BY claim_id DESC";
    private static final String SELECT_BY_CLAIMANT_ID_SQL = BASE_SELECT + " WHERE claimant_id = ?" + DEFAULT_ORDER;
    private static final String SELECT_BY_STATUS_SQL = BASE_SELECT + " WHERE claim_status = ?" + DEFAULT_ORDER;

    private static final String UPDATE_CLAIM_SQL =
            "UPDATE claims SET item_id = ?, claimant_id = ?, claim_date = ?, claim_status = ? WHERE claim_id = ?";

    private static final String UPDATE_STATUS_SQL = "UPDATE claims SET claim_status = ? WHERE claim_id = ?";
    private static final String REJECT_OTHER_PENDING_SQL =
            "UPDATE claims SET claim_status = ? WHERE item_id = ? AND claim_id <> ? AND claim_status = ?";
    private static final String DELETE_BY_ID_SQL = "DELETE FROM claims WHERE claim_id = ?";

    /**
     * Inserts a new ownership claim into the {@code claims} table and populates its
     * generated {@code claimId}. Defaults {@code claimDate} to {@link LocalDate#now()}
     * and {@code claimStatus} to {@link ClaimStatus#PENDING} if {@code null}.
     *
     * @param claim the claim entity to persist (must reference valid {@code items.item_id}
     *              and {@code users.user_id})
     * @return the persisted claim with populated {@code claimId}
     * @throws SQLException if a database access error or foreign-key constraint violation occurs
     */
    public Claim create(Claim claim) throws SQLException {
        Objects.requireNonNull(claim, "Claim must not be null");

        LocalDate claimDate = claim.getClaimDate() != null ? claim.getClaimDate() : LocalDate.now();
        ClaimStatus status = claim.getClaimStatus() != null ? claim.getClaimStatus() : ClaimStatus.PENDING;

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(INSERT_CLAIM_SQL, Statement.RETURN_GENERATED_KEYS)) {

            statement.setInt(1, claim.getItemId());
            statement.setInt(2, claim.getClaimantId());
            statement.setDate(3, Date.valueOf(claimDate));
            statement.setString(4, status.name());

            int affectedRows = statement.executeUpdate();
            if (affectedRows == 0) {
                throw new SQLException("Creating claim failed, no rows affected.");
            }

            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("Creating claim failed, no generated claim_id returned.");
                }
                claim.setClaimId(generatedKeys.getInt(1));
                claim.setClaimDate(claimDate);
                claim.setClaimStatus(status);
            }
        }

        return claim;
    }

    /**
     * Finds a claim by its unique ID.
     *
     * @param claimId the database claim ID
     * @return an {@link Optional} containing the matching claim, or empty if not found
     * @throws SQLException if a database access error occurs
     */
    public Optional<Claim> findById(int claimId) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return findById(connection, claimId);
        }
    }

    /**
     * Finds a claim by its unique ID using a caller-managed {@link Connection}
     * (for multi-step database transactions).
     *
     * @param connection active JDBC connection managed by the caller
     * @param claimId    the database claim ID
     * @return an {@link Optional} containing the matching claim, or empty if not found
     * @throws SQLException if a database access error occurs
     */
    public Optional<Claim> findById(Connection connection, int claimId) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(SELECT_BY_ID_SQL)) {
            statement.setInt(1, claimId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }
                return Optional.empty();
            }
        }
    }

    /**
     * Retrieves all claims ordered by most recent claim date first.
     *
     * @return list of all persisted claims
     * @throws SQLException if a database access error occurs
     */
    public List<Claim> findAll() throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL_SQL);
             ResultSet resultSet = statement.executeQuery()) {
            return mapResultSet(resultSet);
        }
    }

    /**
     * Retrieves all claims submitted for a specific item.
     *
     * @param itemId the item ID
     * @return list of claims referencing the item
     * @throws SQLException if a database access error occurs
     */
    public List<Claim> findByItemId(int itemId) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return findByItemId(connection, itemId);
        }
    }

    /**
     * Retrieves all claims submitted for a specific item using a caller-managed {@link Connection}.
     *
     * @param connection active caller-managed JDBC connection
     * @param itemId     the item ID
     * @return list of claims referencing the item
     * @throws SQLException if a database access error occurs
     */
    public List<Claim> findByItemId(Connection connection, int itemId) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(SELECT_BY_ITEM_ID_SQL)) {
            statement.setInt(1, itemId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapResultSet(resultSet);
            }
        }
    }

    /**
     * Finds the approved ownership claim for a specific item, if one exists.
     *
     * @param connection active caller-managed JDBC connection
     * @param itemId     the item ID
     * @return an {@link Optional} containing the approved claim, or empty
     * @throws SQLException if a database access error occurs
     */
    public Optional<Claim> findApprovedByItemId(Connection connection, int itemId) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(SELECT_APPROVED_BY_ITEM_SQL)) {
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
     * Retrieves all claims submitted by a specific claimant user.
     *
     * @param claimantId the claimant's user ID
     * @return list of claims submitted by the user
     * @throws SQLException if a database access error occurs
     */
    public List<Claim> findByClaimantId(int claimantId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_CLAIMANT_ID_SQL)) {
            statement.setInt(1, claimantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapResultSet(resultSet);
            }
        }
    }

    /**
     * Retrieves all claims matching the given {@link ClaimStatus}.
     *
     * @param claimStatus the claim status ({@code PENDING}, {@code APPROVED}, or {@code REJECTED})
     * @return list of matching claims
     * @throws SQLException if a database access error occurs
     */
    public List<Claim> findByStatus(ClaimStatus claimStatus) throws SQLException {
        Objects.requireNonNull(claimStatus, "Claim status must not be null");

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_STATUS_SQL)) {
            statement.setString(1, claimStatus.name());
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapResultSet(resultSet);
            }
        }
    }

    /**
     * Updates all mutable fields of an existing claim.
     *
     * @param claim the claim entity containing updated values and a valid {@code claimId}
     * @return {@code true} if the claim record existed and was updated, {@code false} otherwise
     * @throws SQLException if a database access error or foreign-key constraint violation occurs
     */
    public boolean update(Claim claim) throws SQLException {
        Objects.requireNonNull(claim, "Claim must not be null");
        Objects.requireNonNull(claim.getClaimDate(), "Claim date must not be null");
        Objects.requireNonNull(claim.getClaimStatus(), "Claim status must not be null");

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(UPDATE_CLAIM_SQL)) {
            statement.setInt(1, claim.getItemId());
            statement.setInt(2, claim.getClaimantId());
            statement.setDate(3, Date.valueOf(claim.getClaimDate()));
            statement.setString(4, claim.getClaimStatus().name());
            statement.setInt(5, claim.getClaimId());
            return statement.executeUpdate() > 0;
        }
    }

    /**
     * Updates only the review status of a claim.
     *
     * @param claimId   the ID of the claim to update
     * @param newStatus the new {@link ClaimStatus}
     * @return {@code true} if the claim existed and its status was updated, {@code false} otherwise
     * @throws SQLException if a database access error occurs
     */
    public boolean updateStatus(int claimId, ClaimStatus newStatus) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            return updateStatus(connection, claimId, newStatus);
        }
    }

    /**
     * Updates only the review status of a claim using a caller-managed {@link Connection}
     * (for multi-step database transactions).
     *
     * @param connection active JDBC connection managed by the caller
     * @param claimId    the ID of the claim to update
     * @param newStatus  the new {@link ClaimStatus}
     * @return {@code true} if the claim existed and its status was updated, {@code false} otherwise
     * @throws SQLException if a database access error occurs
     */
    public boolean updateStatus(Connection connection, int claimId, ClaimStatus newStatus) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");
        Objects.requireNonNull(newStatus, "Claim status must not be null");

        try (PreparedStatement statement = connection.prepareStatement(UPDATE_STATUS_SQL)) {
            statement.setString(1, newStatus.name());
            statement.setInt(2, claimId);
            return statement.executeUpdate() > 0;
        }
    }

    /**
     * Rejects all other {@link ClaimStatus#PENDING} claims for the same item inside a
     * caller-managed transaction once one claim has been approved.
     *
     * @param connection      active JDBC connection managed by the caller
     * @param itemId          the claimed item ID
     * @param excludedClaimId the approved claim ID to keep untouched
     * @return the number of competing pending claims marked {@link ClaimStatus#REJECTED}
     * @throws SQLException if a database access error occurs
     */
    public int rejectOtherPendingClaims(Connection connection, int itemId, int excludedClaimId) throws SQLException {
        Objects.requireNonNull(connection, "Connection must not be null");

        try (PreparedStatement statement = connection.prepareStatement(REJECT_OTHER_PENDING_SQL)) {
            statement.setString(1, ClaimStatus.REJECTED.name());
            statement.setInt(2, itemId);
            statement.setInt(3, excludedClaimId);
            statement.setString(4, ClaimStatus.PENDING.name());
            return statement.executeUpdate();
        }
    }

    /**
     * Deletes a claim by ID.
     *
     * @param claimId the ID of the claim to delete
     * @return {@code true} if the claim was deleted, {@code false} if no matching claim existed
     * @throws SQLException if a database access error occurs
     */
    public boolean deleteById(int claimId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(DELETE_BY_ID_SQL)) {
            statement.setInt(1, claimId);
            return statement.executeUpdate() > 0;
        }
    }

    private List<Claim> mapResultSet(ResultSet resultSet) throws SQLException {
        List<Claim> claims = new ArrayList<>();
        while (resultSet.next()) {
            claims.add(mapRow(resultSet));
        }
        return claims;
    }

    private Claim mapRow(ResultSet resultSet) throws SQLException {
        int claimId = resultSet.getInt("claim_id");
        int itemId = resultSet.getInt("item_id");
        int claimantId = resultSet.getInt("claimant_id");
        Date sqlDate = resultSet.getDate("claim_date");
        LocalDate claimDate = sqlDate != null ? sqlDate.toLocalDate() : null;
        ClaimStatus claimStatus = ClaimStatus.valueOf(resultSet.getString("claim_status"));

        return new Claim(claimId, itemId, claimantId, claimDate, claimStatus);
    }
}
