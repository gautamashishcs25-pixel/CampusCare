package com.campuscare.service;

import com.campuscare.dao.ClaimDAO;
import com.campuscare.dao.ItemDAO;
import com.campuscare.dao.NotificationDAO;
import com.campuscare.model.Claim;
import com.campuscare.model.ClaimStatus;
import com.campuscare.model.Item;
import com.campuscare.model.ItemStatus;
import com.campuscare.model.Notification;
import com.campuscare.model.NotificationType;
import com.campuscare.model.User;
import com.campuscare.model.UserRole;
import com.campuscare.util.DBConnection;
import com.campuscare.util.ValidationUtils;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Service layer for ownership claim submission, listing, and transactional
 * administrator approval and rejection workflows.
 */
public class ClaimService {

    private final ClaimDAO claimDAO;
    private final ItemDAO itemDAO;
    private final NotificationDAO notificationDAO;

    /**
     * Constructs a {@code ClaimService} using default DAO instances.
     */
    public ClaimService() {
        this(new ClaimDAO(), new ItemDAO(), new NotificationDAO());
    }

    /**
     * Constructs a {@code ClaimService} with explicit claim and item DAO dependencies.
     */
    public ClaimService(ClaimDAO claimDAO, ItemDAO itemDAO) {
        this(claimDAO, itemDAO, new NotificationDAO());
    }

    /**
     * Constructs a {@code ClaimService} with explicit DAO dependencies.
     */
    public ClaimService(ClaimDAO claimDAO, ItemDAO itemDAO, NotificationDAO notificationDAO) {
        this.claimDAO = Objects.requireNonNull(claimDAO, "ClaimDAO must not be null");
        this.itemDAO = Objects.requireNonNull(itemDAO, "ItemDAO must not be null");
        this.notificationDAO = Objects.requireNonNull(notificationDAO, "NotificationDAO must not be null");
    }

    /**
     * Submits a new {@link ClaimStatus#PENDING} ownership claim for an item in
     * {@link ItemStatus#OPEN} or {@link ItemStatus#FOUND} state (as long as no ownership
     * claim has already been approved).
     */
    public Claim submitClaim(User claimant, int itemId) throws ServiceException {
        if (claimant == null || claimant.getUserId() <= 0) {
            throw new ServiceException("A signed-in user account is required to submit a claim.");
        }

        try {
            ValidationUtils.requirePositiveId(itemId, "Item ID");

            Item item = itemDAO.findById(itemId)
                    .orElseThrow(() -> new ServiceException("Item #" + itemId + " was not found."));

            if (item.getItemStatus() != ItemStatus.OPEN && item.getItemStatus() != ItemStatus.FOUND) {
                throw new ServiceException(
                        "Claims can only be submitted for OPEN or FOUND items (current status: "
                                + item.getItemStatus() + ").");
            }

            if (item.getUserId() == claimant.getUserId()) {
                throw new ServiceException("You cannot submit an ownership claim on an item you reported.");
            }

            List<Claim> existingClaims = claimDAO.findByItemId(itemId);
            boolean hasApprovedClaim = existingClaims.stream()
                    .anyMatch(existing -> existing.getClaimStatus() == ClaimStatus.APPROVED);
            if (hasApprovedClaim) {
                throw new ServiceException("Item #" + itemId + " already has an approved ownership claim.");
            }

            boolean hasPendingDuplicate = existingClaims.stream()
                    .anyMatch(existing -> existing.getClaimantId() == claimant.getUserId()
                            && existing.getClaimStatus() == ClaimStatus.PENDING);
            if (hasPendingDuplicate) {
                throw new ServiceException("You already have a pending claim for item #" + itemId + ".");
            }

            Claim newClaim = new Claim(itemId, claimant.getUserId());
            return claimDAO.create(newClaim);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Failed to submit ownership claim.", ex);
        }
    }

    /**
     * Retrieves all claims ordered by most recent claim date first.
     */
    public List<Claim> getAllClaims() throws ServiceException {
        try {
            return claimDAO.findAll();
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load claims.", ex);
        }
    }

    /**
     * Retrieves claims filtered by {@link ClaimStatus} (or all claims if {@code status} is {@code null}).
     */
    public List<Claim> getClaimsByStatus(ClaimStatus status) throws ServiceException {
        try {
            return status == null ? claimDAO.findAll() : claimDAO.findByStatus(status);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load claims.", ex);
        }
    }

    /**
     * Retrieves all claims submitted by a specific claimant.
     */
    public List<Claim> getClaimsByClaimant(int claimantId) throws ServiceException {
        try {
            ValidationUtils.requirePositiveId(claimantId, "Claimant ID");
            return claimDAO.findByClaimantId(claimantId);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load your claims.", ex);
        }
    }

    /**
     * Retrieves all claims associated with a specific item.
     */
    public List<Claim> getClaimsByItem(int itemId) throws ServiceException {
        try {
            ValidationUtils.requirePositiveId(itemId, "Item ID");
            return claimDAO.findByItemId(itemId);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load claims for item #" + itemId + ".", ex);
        }
    }

    /**
     * Finds the approved ownership claim for a specific item, if one exists.
     */
    public Optional<Claim> getApprovedClaimForItem(int itemId) throws ServiceException {
        try {
            ValidationUtils.requirePositiveId(itemId, "Item ID");
            try (Connection connection = DBConnection.getConnection()) {
                return claimDAO.findApprovedByItemId(connection, itemId);
            }
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to check approved claim for item #" + itemId + ".", ex);
        }
    }

    /**
     * Atomically approves a {@link ClaimStatus#PENDING} claim inside a single JDBC transaction:
     * <ul>
     *   <li>Marks the claim {@link ClaimStatus#APPROVED} and rejects competing pending claims.</li>
     *   <li>If the item is {@link ItemStatus#OPEN}, transitions it to {@link ItemStatus#CLAIMED}.</li>
     *   <li>If the item is already {@link ItemStatus#FOUND}, preserves {@link ItemStatus#FOUND}
     *       (awaiting return) and sends a {@link NotificationType#CLAIM_APPROVED_ITEM_FOUND}
     *       notification to the approved claimant.</li>
     * </ul>
     */
    public void approveClaim(User admin, int claimId) throws ServiceException {
        requireAdmin(admin, "approve claims");

        try {
            ValidationUtils.requirePositiveId(claimId, "Claim ID");
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        }

        try (Connection connection = DBConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            try {
                Claim claim = claimDAO.findById(connection, claimId)
                        .orElseThrow(() -> new ServiceException("Claim #" + claimId + " was not found."));

                if (claim.getClaimStatus() != ClaimStatus.PENDING) {
                    throw new ServiceException(
                            "Only PENDING claims can be approved (current status: "
                                    + claim.getClaimStatus() + ").");
                }

                Item item = itemDAO.findById(connection, claim.getItemId())
                        .orElseThrow(() -> new ServiceException("Item #" + claim.getItemId() + " was not found."));

                if (item.getItemStatus() != ItemStatus.OPEN && item.getItemStatus() != ItemStatus.FOUND) {
                    throw new ServiceException(
                            "Cannot approve claim because item #" + item.getItemId()
                                    + " has status " + item.getItemStatus() + ".");
                }

                if (claimDAO.findApprovedByItemId(connection, item.getItemId()).isPresent()) {
                    throw new ServiceException(
                            "Item #" + item.getItemId() + " already has an approved ownership claim.");
                }

                boolean claimUpdated = claimDAO.updateStatus(connection, claimId, ClaimStatus.APPROVED);
                if (!claimUpdated) {
                    throw new ServiceException("Failed to approve claim #" + claimId + ".");
                }

                if (item.getItemStatus() == ItemStatus.OPEN) {
                    boolean itemUpdated = itemDAO.updateStatus(connection, item.getItemId(), ItemStatus.CLAIMED);
                    if (!itemUpdated) {
                        throw new ServiceException("Failed to update item #" + item.getItemId() + " to CLAIMED.");
                    }
                } else if (item.getItemStatus() == ItemStatus.FOUND) {
                    String foundLoc = item.getFoundLocation() != null
                            ? " (found at " + item.getFoundLocation() + ")"
                            : "";
                    notificationDAO.createIfNotExists(
                            connection,
                            new Notification(
                                    claim.getClaimantId(),
                                    item.getItemId(),
                                    claimId,
                                    null,
                                    NotificationType.CLAIM_APPROVED_ITEM_FOUND,
                                    "Your ownership claim #" + claimId + " for '" + item.getItemName()
                                            + "' (#" + item.getItemId() + ") was APPROVED! This item is already FOUND"
                                            + foundLoc + " and awaiting return."));
                }

                claimDAO.rejectOtherPendingClaims(connection, item.getItemId(), claimId);
                connection.commit();
            } catch (ServiceException | SQLException ex) {
                rollbackQuietly(connection);
                if (ex instanceof ServiceException serviceEx) {
                    throw serviceEx;
                }
                throw new ServiceException("Transaction failed while approving claim #" + claimId + ".", ex);
            } finally {
                try {
                    connection.setAutoCommit(originalAutoCommit);
                } catch (SQLException ignored) {
                    // Connection is closing via try-with-resources.
                }
            }
        } catch (SQLException ex) {
            throw new ServiceException("Unable to process claim approval.", ex);
        }
    }

    /**
     * Rejects a {@link ClaimStatus#PENDING} claim. Restricted to administrators.
     */
    public void rejectClaim(User admin, int claimId) throws ServiceException {
        requireAdmin(admin, "reject claims");

        try {
            ValidationUtils.requirePositiveId(claimId, "Claim ID");

            Claim claim = claimDAO.findById(claimId)
                    .orElseThrow(() -> new ServiceException("Claim #" + claimId + " was not found."));

            if (claim.getClaimStatus() != ClaimStatus.PENDING) {
                throw new ServiceException(
                        "Only PENDING claims can be rejected (current status: "
                                + claim.getClaimStatus() + ").");
            }

            if (!claimDAO.updateStatus(claimId, ClaimStatus.REJECTED)) {
                throw new ServiceException("Failed to reject claim #" + claimId + ".");
            }
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Database error while rejecting claim #" + claimId + ".", ex);
        }
    }

    private void requireAdmin(User actor, String actionDescription) throws ServiceException {
        if (actor == null || actor.getRole() != UserRole.ADMIN) {
            throw new ServiceException("Only administrators can " + actionDescription + ".");
        }
    }

    private void rollbackQuietly(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // Preserve the primary exception thrown during the transaction.
        }
    }
}
