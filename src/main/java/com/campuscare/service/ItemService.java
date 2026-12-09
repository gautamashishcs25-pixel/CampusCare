package com.campuscare.service;

import com.campuscare.dao.ClaimDAO;
import com.campuscare.dao.ItemDAO;
import com.campuscare.dao.NotificationDAO;
import com.campuscare.model.Claim;
import com.campuscare.model.Item;
import com.campuscare.model.ItemStatus;
import com.campuscare.model.ItemType;
import com.campuscare.model.Notification;
import com.campuscare.model.NotificationType;
import com.campuscare.model.User;
import com.campuscare.model.UserRole;
import com.campuscare.util.DBConnection;
import com.campuscare.util.ValidationUtils;

import java.io.File;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Service layer for reporting (with optional persistent photographs), searching,
 * filtering, marking items returned, viewing returned history, and removing items.
 */
public class ItemService {

    private final ItemDAO itemDAO;
    private final ClaimDAO claimDAO;
    private final NotificationDAO notificationDAO;
    private final PhotoService photoService;

    /**
     * Constructs an {@code ItemService} using default DAO and service collaborators.
     */
    public ItemService() {
        this(new ItemDAO(), new ClaimDAO(), new NotificationDAO(), new PhotoService());
    }

    /**
     * Constructs an {@code ItemService} with an explicit {@link ItemDAO} (backward-compatible constructor).
     */
    public ItemService(ItemDAO itemDAO) {
        this(itemDAO, new ClaimDAO(), new NotificationDAO(), new PhotoService());
    }

    /**
     * Constructs an {@code ItemService} with explicit DAO and service dependencies.
     */
    public ItemService(
            ItemDAO itemDAO,
            ClaimDAO claimDAO,
            NotificationDAO notificationDAO,
            PhotoService photoService) {
        this.itemDAO = Objects.requireNonNull(itemDAO, "ItemDAO must not be null");
        this.claimDAO = Objects.requireNonNull(claimDAO, "ClaimDAO must not be null");
        this.notificationDAO = Objects.requireNonNull(notificationDAO, "NotificationDAO must not be null");
        this.photoService = Objects.requireNonNull(photoService, "PhotoService must not be null");
    }

    /**
     * Reports a new lost or found item without photographs.
     */
    public Item reportItem(
            User reporter,
            String itemName,
            String description,
            String category,
            String location,
            ItemType itemType) throws ServiceException {
        return reportItemWithPhotos(reporter, itemName, description, category, location, itemType, List.of());
    }

    /**
     * Reports a new lost or found item along with up to 3 persistent photographs inside one transaction.
     *
     * @param reporter    the authenticated user reporting the item
     * @param itemName    short title of the item (max 120 characters)
     * @param description detailed description of the item
     * @param category    item category (max 60 characters)
     * @param location    campus location where the item was lost or found (max 150 characters)
     * @param itemType    whether the item is {@link ItemType#LOST} or {@link ItemType#FOUND}
     * @param photos      optional list of up to 3 JPG/JPEG/PNG files (<= 5 MB each)
     * @return the persisted {@link Item}
     * @throws ServiceException if input validation, photo validation, or persistence fails
     */
    public Item reportItemWithPhotos(
            User reporter,
            String itemName,
            String description,
            String category,
            String location,
            ItemType itemType,
            List<File> photos) throws ServiceException {

        if (reporter == null || reporter.getUserId() <= 0) {
            throw new ServiceException("A signed-in user account is required to report an item.");
        }
        if (itemType == null) {
            throw new ServiceException("Item type (LOST or FOUND) is required.");
        }

        String cleanName;
        String cleanDescription;
        String cleanCategory;
        String cleanLocation;
        try {
            cleanName = ValidationUtils.requireText(itemName, "Item name", 120);
            cleanDescription = ValidationUtils.requireNonBlank(description, "Description");
            cleanCategory = ValidationUtils.requireText(category, "Category", 60);
            cleanLocation = ValidationUtils.requireText(location, "Location", 150);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        }

        List<PhotoService.ValidatedPhoto> validatedPhotos = photoService.validateFiles(photos);

        Item item = new Item(
                reporter.getUserId(),
                cleanName,
                cleanDescription,
                cleanCategory,
                cleanLocation,
                itemType);

        try (Connection connection = DBConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            try {
                itemDAO.create(connection, item);
                photoService.savePhotosInTransaction(
                        connection, item.getItemId(), null, reporter.getUserId(), validatedPhotos);
                connection.commit();
                return item;
            } catch (ServiceException | SQLException ex) {
                rollbackQuietly(connection);
                if (ex instanceof ServiceException serviceEx) {
                    throw serviceEx;
                }
                throw new ServiceException("Failed to save reported item.", ex);
            } finally {
                restoreAutoCommit(connection, originalAutoCommit);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Failed to save reported item.", ex);
        }
    }

    /**
     * Retrieves all items ordered by most recent report date first.
     */
    public List<Item> getAllItems() throws ServiceException {
        try {
            return itemDAO.findAll();
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load items.", ex);
        }
    }

    /**
     * Retrieves an item by its ID.
     */
    public Item getItemById(int itemId) throws ServiceException {
        try {
            ValidationUtils.requirePositiveId(itemId, "Item ID");
            return itemDAO.findById(itemId)
                    .orElseThrow(() -> new ServiceException("Item #" + itemId + " was not found."));
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load item #" + itemId + ".", ex);
        }
    }

    /**
     * Retrieves all items reported by the given user.
     */
    public List<Item> getItemsByReporter(int userId) throws ServiceException {
        try {
            ValidationUtils.requirePositiveId(userId, "User ID");
            return itemDAO.findByUserId(userId);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load reported items for user #" + userId + ".", ex);
        }
    }

    /**
     * Searches items by keyword and optionally filters by {@link ItemType} and {@link ItemStatus}.
     */
    public List<Item> searchItems(String keyword, ItemType type, ItemStatus status) throws ServiceException {
        try {
            List<Item> baseResults = itemDAO.searchByKeyword(keyword);
            return baseResults.stream()
                    .filter(item -> type == null || item.getItemType() == type)
                    .filter(item -> status == null || item.getItemStatus() == status)
                    .toList();
        } catch (SQLException ex) {
            throw new ServiceException("Unable to search items.", ex);
        }
    }

    /**
     * Retrieves returned items history scoped by the caller's role and optional search keyword.
     * Administrators receive all returned items; students receive returned items they reported,
     * found, or claimed.
     */
    public List<Item> getReturnedItemsHistory(User actor, String keyword) throws ServiceException {
        if (actor == null || actor.getUserId() <= 0) {
            throw new ServiceException("A signed-in user account is required.");
        }

        try {
            List<Item> base = actor.getRole() == UserRole.ADMIN
                    ? itemDAO.findAllReturned()
                    : itemDAO.findReturnedForUser(actor.getUserId());

            if (keyword == null || keyword.isBlank()) {
                return base;
            }
            String needle = keyword.trim().toLowerCase(Locale.ROOT);
            return base.stream()
                    .filter(item -> containsIgnoreCase(item.getItemName(), needle)
                            || containsIgnoreCase(item.getDescription(), needle)
                            || containsIgnoreCase(item.getCategory(), needle)
                            || containsIgnoreCase(item.getLocation(), needle)
                            || containsIgnoreCase(item.getFoundLocation(), needle)
                            || containsIgnoreCase(item.getReturnNotes(), needle))
                    .toList();
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load returned items history.", ex);
        }
    }

    /**
     * Marks an item as {@link ItemStatus#RETURNED} without notes (backward-compatible overload).
     */
    public void markItemReturned(User actor, int itemId) throws ServiceException {
        markItemReturned(actor, itemId, null);
    }

    /**
     * Atomically marks an item as {@link ItemStatus#RETURNED}, saves return metadata
     * ({@code returned_at}, {@code returned_by_user_id}, {@code return_notes}), and notifies
     * the original reporter, finder, and approved claimant. Restricted to administrators.
     *
     * @param actor       the authenticated administrator
     * @param itemId      the ID of the item to mark as returned
     * @param returnNotes optional notes documenting the handover
     * @throws ServiceException if unauthorized, item not found, already returned, or DB error occurs
     */
    public void markItemReturned(User actor, int itemId, String returnNotes) throws ServiceException {
        if (actor == null || actor.getRole() != UserRole.ADMIN) {
            throw new ServiceException("Only administrators can mark items as returned.");
        }

        try {
            ValidationUtils.requirePositiveId(itemId, "Item ID");
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        }

        String cleanNotes = (returnNotes != null && !returnNotes.isBlank()) ? returnNotes.trim() : null;

        try (Connection connection = DBConnection.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            try {
                Item item = itemDAO.findById(connection, itemId)
                        .orElseThrow(() -> new ServiceException("Item #" + itemId + " was not found."));

                if (item.getItemStatus() == ItemStatus.RETURNED) {
                    throw new ServiceException("Item #" + itemId + " is already marked as RETURNED.");
                }

                LocalDateTime now = LocalDateTime.now();
                boolean updated = itemDAO.markAsReturned(connection, itemId, actor.getUserId(), now, cleanNotes);
                if (!updated) {
                    throw new ServiceException("Item #" + itemId + " could not be updated.");
                }

                String message = "Item '" + item.getItemName() + "' (#" + itemId
                        + ") has been successfully marked RETURNED."
                        + (cleanNotes != null ? " Notes: " + cleanNotes : "");

                // Notify original reporter
                notificationDAO.createIfNotExists(
                        connection,
                        new Notification(
                                item.getUserId(),
                                itemId,
                                null,
                                null,
                                NotificationType.ITEM_RETURNED,
                                message));

                // Notify finder if distinct from reporter
                if (item.getFoundByUserId() != null && item.getFoundByUserId() != item.getUserId()) {
                    notificationDAO.createIfNotExists(
                            connection,
                            new Notification(
                                    item.getFoundByUserId(),
                                    itemId,
                                    null,
                                    null,
                                    NotificationType.ITEM_RETURNED,
                                    message));
                }

                // Notify approved claimant if present and distinct
                Optional<Claim> approvedClaim = claimDAO.findApprovedByItemId(connection, itemId);
                if (approvedClaim.isPresent()) {
                    Claim claim = approvedClaim.get();
                    notificationDAO.createIfNotExists(
                            connection,
                            new Notification(
                                    claim.getClaimantId(),
                                    itemId,
                                    claim.getClaimId(),
                                    null,
                                    NotificationType.ITEM_RETURNED,
                                    message));
                }

                connection.commit();
            } catch (ServiceException | SQLException ex) {
                rollbackQuietly(connection);
                if (ex instanceof ServiceException serviceEx) {
                    throw serviceEx;
                }
                throw new ServiceException("Failed to mark item #" + itemId + " as returned.", ex);
            } finally {
                restoreAutoCommit(connection, originalAutoCommit);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Failed to mark item #" + itemId + " as returned.", ex);
        }
    }

    /**
     * Deletes an item if permitted (administrator or original reporter) and if no claims
     * or finder submissions reference it (respecting {@code ON DELETE RESTRICT}).
     */
    public void deleteItem(User actor, int itemId) throws ServiceException {
        if (actor == null || actor.getUserId() <= 0) {
            throw new ServiceException("A signed-in user account is required.");
        }

        Item item = getItemById(itemId);
        boolean isAdmin = actor.getRole() == UserRole.ADMIN;
        boolean isOwner = item.getUserId() == actor.getUserId();
        if (!isAdmin && !isOwner) {
            throw new ServiceException("You can only delete items that you reported.");
        }
        if (!isAdmin && item.getItemStatus() != ItemStatus.OPEN) {
            throw new ServiceException("Only OPEN items can be deleted by the reporter.");
        }

        try {
            boolean deleted = itemDAO.deleteById(itemId);
            if (!deleted) {
                throw new ServiceException("Item #" + itemId + " was not found.");
            }
        } catch (SQLException ex) {
            if ("23000".equals(ex.getSQLState())) {
                throw new ServiceException(
                        "Item #" + itemId
                                + " cannot be deleted because ownership claims or finder submissions exist for it.",
                        ex);
            }
            throw new ServiceException("Failed to delete item #" + itemId + ".", ex);
        }
    }

    private boolean containsIgnoreCase(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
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
