package com.campuscare.service;

import com.campuscare.dao.ClaimDAO;
import com.campuscare.dao.FoundItemSubmissionDAO;
import com.campuscare.dao.ItemDAO;
import com.campuscare.dao.NotificationDAO;
import com.campuscare.dao.UserDAO;
import com.campuscare.model.Claim;
import com.campuscare.model.FoundItemSubmission;
import com.campuscare.model.Item;
import com.campuscare.model.ItemStatus;
import com.campuscare.model.ItemType;
import com.campuscare.model.Notification;
import com.campuscare.model.NotificationType;
import com.campuscare.model.SubmissionStatus;
import com.campuscare.model.User;
import com.campuscare.model.UserRole;
import com.campuscare.util.DBConnection;
import com.campuscare.util.ValidationUtils;

import java.io.File;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Service layer orchestrating the "I Found This Item" workflow:
 * submitting finder reports on existing {@link ItemType#LOST} items, attaching evidence photos,
 * and transactional administrator approval/rejection with in-app notifications.
 */
public class FoundSubmissionService {

    private final FoundItemSubmissionDAO submissionDAO;
    private final ItemDAO itemDAO;
    private final ClaimDAO claimDAO;
    private final UserDAO userDAO;
    private final NotificationDAO notificationDAO;
    private final PhotoService photoService;

    /**
     * Constructs a {@code FoundSubmissionService} using default DAO and service collaborators.
     */
    public FoundSubmissionService() {
        this(
                new FoundItemSubmissionDAO(),
                new ItemDAO(),
                new ClaimDAO(),
                new UserDAO(),
                new NotificationDAO(),
                new PhotoService());
    }

    /**
     * Constructs a {@code FoundSubmissionService} with explicit dependencies.
     */
    public FoundSubmissionService(
            FoundItemSubmissionDAO submissionDAO,
            ItemDAO itemDAO,
            ClaimDAO claimDAO,
            UserDAO userDAO,
            NotificationDAO notificationDAO,
            PhotoService photoService) {
        this.submissionDAO = Objects.requireNonNull(submissionDAO, "FoundItemSubmissionDAO must not be null");
        this.itemDAO = Objects.requireNonNull(itemDAO, "ItemDAO must not be null");
        this.claimDAO = Objects.requireNonNull(claimDAO, "ClaimDAO must not be null");
        this.userDAO = Objects.requireNonNull(userDAO, "UserDAO must not be null");
        this.notificationDAO = Objects.requireNonNull(notificationDAO, "NotificationDAO must not be null");
        this.photoService = Objects.requireNonNull(photoService, "PhotoService must not be null");
    }

    /**
     * Submits a finder report referencing an existing {@link ItemType#LOST} item without creating
     * a duplicate entry in {@code items}.
     *
     * @param finder         signed-in finder user
     * @param itemId         ID of the existing LOST item
     * @param foundLocation  location where the item was found
     * @param foundAt        date/time the item was found
     * @param notes          observations/details about the found item
     * @param adminMessage   optional message for the administrator
     * @param contactInfo    optional contact information for coordination
     * @param evidencePhotos optional evidence photos (0 to 3 JPG/PNG files, <= 5 MB each)
     * @return the persisted {@link FoundItemSubmission}
     * @throws ServiceException if validation, business rules, or persistence fails
     */
    public FoundItemSubmission submitFoundReport(
            User finder,
            int itemId,
            String foundLocation,
            LocalDateTime foundAt,
            String notes,
            String adminMessage,
            String contactInfo,
            List<File> evidencePhotos) throws ServiceException {

        if (finder == null || finder.getUserId() <= 0) {
            throw new ServiceException("A signed-in user account is required to submit a found report.");
        }
        if (foundAt == null) {
            throw new ServiceException("Date and time found are required.");
        }

        String cleanLocation;
        String cleanNotes;
        String cleanAdminMsg = adminMessage != null && !adminMessage.isBlank() ? adminMessage.trim() : null;
        String cleanContact = null;
        try {
            ValidationUtils.requirePositiveId(itemId, "Item ID");
            cleanLocation = ValidationUtils.requireText(foundLocation, "Found location", 150);
            cleanNotes = ValidationUtils.requireNonBlank(notes, "Details / observations");
            if (contactInfo != null && !contactInfo.isBlank()) {
                cleanContact = ValidationUtils.requireText(contactInfo, "Contact information", 150);
            }
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        }

        List<PhotoService.ValidatedPhoto> validatedPhotos = photoService.validateFiles(evidencePhotos);

        try (Connection connection = DBConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            try {
                Item item = itemDAO.findById(connection, itemId)
                        .orElseThrow(() -> new ServiceException("Item #" + itemId + " was not found."));

                if (item.getItemType() != ItemType.LOST) {
                    throw new ServiceException(
                            "Finder submissions can only be submitted against LOST item reports.");
                }
                if (item.getItemStatus() == ItemStatus.RETURNED) {
                    throw new ServiceException("Item #" + itemId + " has already been returned.");
                }
                if (item.getItemStatus() == ItemStatus.FOUND
                        || item.getFoundByUserId() != null
                        || submissionDAO.hasApprovedSubmissionForItem(connection, itemId)) {
                    throw new ServiceException(
                            "Item #" + itemId + " already has an approved finder submission.");
                }
                if (item.getUserId() == finder.getUserId()) {
                    throw new ServiceException(
                            "You cannot submit a finder report on your own lost item listing.");
                }
                if (submissionDAO.hasPendingSubmissionByFinder(connection, itemId, finder.getUserId())) {
                    throw new ServiceException(
                            "You already have a pending finder submission for item #" + itemId + ".");
                }

                FoundItemSubmission submission = new FoundItemSubmission(
                        itemId,
                        finder.getUserId(),
                        cleanLocation,
                        foundAt,
                        cleanNotes,
                        cleanAdminMsg,
                        cleanContact);
                submissionDAO.create(connection, submission);

                photoService.savePhotosInTransaction(
                        connection,
                        itemId,
                        submission.getSubmissionId(),
                        finder.getUserId(),
                        validatedPhotos);

                List<User> admins = userDAO.findByRole(UserRole.ADMIN);
                for (User admin : admins) {
                    notificationDAO.createIfNotExists(
                            connection,
                            new Notification(
                                    admin.getUserId(),
                                    itemId,
                                    null,
                                    submission.getSubmissionId(),
                                    NotificationType.FINDER_SUBMISSION_RECEIVED,
                                    "New finder submission #" + submission.getSubmissionId()
                                            + " by " + finder.getName()
                                            + " for lost item '" + item.getItemName() + "' (#" + itemId + ")."));
                }

                connection.commit();
                return submission;
            } catch (ServiceException | SQLException ex) {
                rollbackQuietly(connection);
                if (ex instanceof ServiceException serviceEx) {
                    throw serviceEx;
                }
                throw new ServiceException("Failed to submit found item report.", ex);
            } finally {
                restoreAutoCommit(connection, originalAutoCommit);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Unable to submit found item report.", ex);
        }
    }

    /**
     * Atomically approves a pending finder submission:
     * <ul>
     *   <li>Updates the existing item's status to {@link ItemStatus#FOUND} while preserving
     *       original reporter details and photos.</li>
     *   <li>Records finder details and admin approval metadata.</li>
     *   <li>Marks the submission {@link SubmissionStatus#APPROVED} and rejects competing pending submissions.</li>
     *   <li>Notifies the original reporter, the finder, and any already-approved ownership claimant.</li>
     * </ul>
     */
    public void approveSubmission(User admin, int submissionId) throws ServiceException {
        requireAdmin(admin, "approve finder submissions");

        try {
            ValidationUtils.requirePositiveId(submissionId, "Submission ID");
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        }

        try (Connection connection = DBConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            try {
                FoundItemSubmission submission = submissionDAO.findById(connection, submissionId)
                        .orElseThrow(() -> new ServiceException(
                                "Finder submission #" + submissionId + " was not found."));

                if (submission.getSubmissionStatus() != SubmissionStatus.PENDING) {
                    throw new ServiceException(
                            "Only PENDING finder submissions can be approved (current status: "
                                    + submission.getSubmissionStatus() + ").");
                }

                int itemId = submission.getItemId();
                Item item = itemDAO.findById(connection, itemId)
                        .orElseThrow(() -> new ServiceException("Item #" + itemId + " was not found."));

                if (item.getItemStatus() == ItemStatus.RETURNED) {
                    throw new ServiceException("Item #" + itemId + " is already marked RETURNED.");
                }
                if (item.getFoundByUserId() != null
                        || submissionDAO.hasApprovedSubmissionForItem(connection, itemId)) {
                    throw new ServiceException(
                            "Item #" + itemId + " already has an approved finder submission.");
                }

                LocalDateTime now = LocalDateTime.now();
                boolean approved = submissionDAO.approveSubmission(
                        connection, submissionId, admin.getUserId(), now);
                if (!approved) {
                    throw new ServiceException("Finder submission #" + submissionId + " could not be approved.");
                }

                boolean itemMarkedFound = itemDAO.markAsFound(
                        connection,
                        itemId,
                        submission.getFinderUserId(),
                        submission.getFoundLocation(),
                        submission.getFoundAt(),
                        admin.getUserId(),
                        now);
                if (!itemMarkedFound) {
                    throw new ServiceException("Item #" + itemId + " could not be updated to FOUND.");
                }

                // Reject competing pending finder submissions for this item and notify those finders.
                List<FoundItemSubmission> allForItem = submissionDAO.findByItemId(connection, itemId);
                String autoRejectReason = "Another finder submission for this item was approved.";
                submissionDAO.rejectOtherPendingSubmissions(
                        connection, itemId, submissionId, admin.getUserId(), now, autoRejectReason);
                for (FoundItemSubmission other : allForItem) {
                    if (other.getSubmissionId() != submissionId
                            && other.getSubmissionStatus() == SubmissionStatus.PENDING) {
                        notificationDAO.createIfNotExists(
                                connection,
                                new Notification(
                                        other.getFinderUserId(),
                                        itemId,
                                        null,
                                        other.getSubmissionId(),
                                        NotificationType.FINDER_SUBMISSION_REJECTED,
                                        "Your finder submission #" + other.getSubmissionId()
                                                + " for '" + item.getItemName() + "' (#" + itemId
                                                + ") was closed: " + autoRejectReason));
                    }
                }

                // Notify original reporter
                notificationDAO.createIfNotExists(
                        connection,
                        new Notification(
                                item.getUserId(),
                                itemId,
                                null,
                                submissionId,
                                NotificationType.ITEM_FOUND_FOR_REPORTER,
                                "Good news! Your lost item '" + item.getItemName() + "' (#" + itemId
                                        + ") has been verified as FOUND at " + submission.getFoundLocation()
                                        + " and is awaiting return."));

                // Notify approved finder
                notificationDAO.createIfNotExists(
                        connection,
                        new Notification(
                                submission.getFinderUserId(),
                                itemId,
                                null,
                                submissionId,
                                NotificationType.FINDER_SUBMISSION_APPROVED,
                                "Your finder submission #" + submissionId
                                        + " for '" + item.getItemName() + "' (#" + itemId
                                        + ") was APPROVED by an administrator."));

                // Notify any already-approved ownership claimant (without altering or creating claims)
                Optional<Claim> approvedClaim = claimDAO.findApprovedByItemId(connection, itemId);
                if (approvedClaim.isPresent()) {
                    Claim claim = approvedClaim.get();
                    notificationDAO.createIfNotExists(
                            connection,
                            new Notification(
                                    claim.getClaimantId(),
                                    itemId,
                                    claim.getClaimId(),
                                    submissionId,
                                    NotificationType.ITEM_FOUND_FOR_CLAIMANT,
                                    "Update on your approved claim #" + claim.getClaimId()
                                            + ": '" + item.getItemName() + "' (#" + itemId
                                            + ") has been verified as FOUND and is awaiting return."));
                }

                connection.commit();
            } catch (ServiceException | SQLException ex) {
                rollbackQuietly(connection);
                if (ex instanceof ServiceException serviceEx) {
                    throw serviceEx;
                }
                throw new ServiceException("Transaction failed while approving finder submission.", ex);
            } finally {
                restoreAutoCommit(connection, originalAutoCommit);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Unable to approve finder submission.", ex);
        }
    }

    /**
     * Rejects a pending finder submission without modifying the original {@link Item}.
     */
    public void rejectSubmission(User admin, int submissionId, String rejectionReason) throws ServiceException {
        requireAdmin(admin, "reject finder submissions");

        try {
            ValidationUtils.requirePositiveId(submissionId, "Submission ID");
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        }

        String cleanReason = (rejectionReason != null && !rejectionReason.isBlank())
                ? rejectionReason.trim()
                : null;

        try (Connection connection = DBConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            try {
                FoundItemSubmission submission = submissionDAO.findById(connection, submissionId)
                        .orElseThrow(() -> new ServiceException(
                                "Finder submission #" + submissionId + " was not found."));

                if (submission.getSubmissionStatus() != SubmissionStatus.PENDING) {
                    throw new ServiceException(
                            "Only PENDING finder submissions can be rejected (current status: "
                                    + submission.getSubmissionStatus() + ").");
                }

                LocalDateTime now = LocalDateTime.now();
                if (!submissionDAO.rejectSubmission(
                        connection, submissionId, admin.getUserId(), now, cleanReason)) {
                    throw new ServiceException("Finder submission #" + submissionId + " could not be rejected.");
                }

                Item item = itemDAO.findById(connection, submission.getItemId()).orElse(null);
                String itemLabel = item != null
                        ? "'" + item.getItemName() + "' (#" + item.getItemId() + ")"
                        : "item #" + submission.getItemId();
                String reasonSuffix = cleanReason != null ? " Reason: " + cleanReason : "";

                notificationDAO.createIfNotExists(
                        connection,
                        new Notification(
                                submission.getFinderUserId(),
                                submission.getItemId(),
                                null,
                                submissionId,
                                NotificationType.FINDER_SUBMISSION_REJECTED,
                                "Your finder submission #" + submissionId + " for " + itemLabel
                                        + " was rejected." + reasonSuffix));

                connection.commit();
            } catch (ServiceException | SQLException ex) {
                rollbackQuietly(connection);
                if (ex instanceof ServiceException serviceEx) {
                    throw serviceEx;
                }
                throw new ServiceException("Transaction failed while rejecting finder submission.", ex);
            } finally {
                restoreAutoCommit(connection, originalAutoCommit);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Unable to reject finder submission.", ex);
        }
    }

    /**
     * Retrieves all finder submissions filtered by optional status (admin-only).
     */
    public List<FoundItemSubmission> getSubmissions(User admin, SubmissionStatus status) throws ServiceException {
        requireAdmin(admin, "review finder submissions");
        try {
            return status == null ? submissionDAO.findAll() : submissionDAO.findByStatus(status);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load finder submissions.", ex);
        }
    }

    /**
     * Retrieves all finder submissions for a specific item.
     */
    public List<FoundItemSubmission> getSubmissionsForItem(int itemId) throws ServiceException {
        try {
            ValidationUtils.requirePositiveId(itemId, "Item ID");
            return submissionDAO.findByItemId(itemId);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load finder submissions for item #" + itemId + ".", ex);
        }
    }

    /**
     * Retrieves all finder submissions created by a specific finder user.
     */
    public List<FoundItemSubmission> getSubmissionsByFinder(int finderUserId) throws ServiceException {
        try {
            ValidationUtils.requirePositiveId(finderUserId, "Finder user ID");
            return submissionDAO.findByFinderUserId(finderUserId);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load your finder submissions.", ex);
        }
    }

    private void requireAdmin(User actor, String action) throws ServiceException {
        if (actor == null || actor.getRole() != UserRole.ADMIN) {
            throw new ServiceException("Only administrators can " + action + ".");
        }
    }

    private void rollbackQuietly(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // Preserve primary exception.
        }
    }

    private void restoreAutoCommit(Connection connection, boolean originalAutoCommit) {
        try {
            connection.setAutoCommit(originalAutoCommit);
        } catch (SQLException ignored) {
            // Closing via try-with-resources.
        }
    }
}
