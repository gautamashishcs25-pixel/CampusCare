package com.campuscare.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Represents a lost or found item report in CampusCare.
 * Maps directly to the {@code items} database table, including found-verification
 * and return-history lifecycle metadata.
 */
public class Item {

    private int itemId;
    private int userId;
    private String itemName;
    private String description;
    private String category;
    private String location;
    private ItemType itemType;
    private ItemStatus itemStatus;
    private LocalDate reportDate;
    private Integer foundByUserId;
    private String foundLocation;
    private LocalDateTime foundAt;
    private Integer foundApprovedByAdminId;
    private LocalDateTime foundApprovedAt;
    private LocalDateTime returnedAt;
    private Integer returnedByUserId;
    private String returnNotes;

    /**
     * Constructs a newly reported, unpersisted item with default status
     * {@link ItemStatus#OPEN} and the current date.
     *
     * @param userId      the ID of the user reporting the item
     * @param itemName    the short name of the item
     * @param description the detailed description of the item
     * @param category    the item category
     * @param location    the campus location where the item was lost or found
     * @param itemType    whether the item is {@link ItemType#LOST} or {@link ItemType#FOUND}
     */
    public Item(
            int userId,
            String itemName,
            String description,
            String category,
            String location,
            ItemType itemType) {
        this(0, userId, itemName, description, category, location, itemType, ItemStatus.OPEN, LocalDate.now());
    }

    /**
     * Constructs a newly reported, unpersisted item with an explicit status and report date.
     *
     * @param userId      the ID of the user reporting the item
     * @param itemName    the short name of the item
     * @param description the detailed description of the item
     * @param category    the item category
     * @param location    the campus location where the item was lost or found
     * @param itemType    whether the item is {@link ItemType#LOST} or {@link ItemType#FOUND}
     * @param itemStatus  the initial lifecycle status of the item
     * @param reportDate  the date the item was reported
     */
    public Item(
            int userId,
            String itemName,
            String description,
            String category,
            String location,
            ItemType itemType,
            ItemStatus itemStatus,
            LocalDate reportDate) {
        this(0, userId, itemName, description, category, location, itemType, itemStatus, reportDate);
    }

    /**
     * Constructs an item loaded from the database with all persisted fields.
     *
     * @param itemId      the database-generated item ID
     * @param userId      the ID of the user who reported the item
     * @param itemName    the short name of the item
     * @param description the detailed description of the item
     * @param category    the item category
     * @param location    the campus location where the item was lost or found
     * @param itemType    whether the item is {@link ItemType#LOST} or {@link ItemType#FOUND}
     * @param itemStatus  the current lifecycle status of the item
     * @param reportDate  the date the item was reported
     */
    public Item(
            int itemId,
            int userId,
            String itemName,
            String description,
            String category,
            String location,
            ItemType itemType,
            ItemStatus itemStatus,
            LocalDate reportDate) {
        this(
                itemId,
                userId,
                itemName,
                description,
                category,
                location,
                itemType,
                itemStatus,
                reportDate,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
    }

    /**
     * Constructs an item loaded from the database with full lifecycle metadata.
     *
     * @param itemId                 the database-generated item ID
     * @param userId                 the ID of the original reporter
     * @param itemName               the short name of the item
     * @param description            the detailed description of the item
     * @param category               the item category
     * @param location               the original reported campus location
     * @param itemType               whether originally reported as {@link ItemType#LOST} or {@link ItemType#FOUND}
     * @param itemStatus             the current lifecycle status of the item
     * @param reportDate             the date the item was reported
     * @param foundByUserId          the finder user ID (nullable)
     * @param foundLocation          where the item was found (nullable)
     * @param foundAt                when the item was found (nullable)
     * @param foundApprovedByAdminId the approving admin user ID (nullable)
     * @param foundApprovedAt        when the found submission was approved (nullable)
     * @param returnedAt             when the item was returned (nullable)
     * @param returnedByUserId       the admin user ID who completed the return (nullable)
     * @param returnNotes            notes recorded upon return (nullable)
     */
    public Item(
            int itemId,
            int userId,
            String itemName,
            String description,
            String category,
            String location,
            ItemType itemType,
            ItemStatus itemStatus,
            LocalDate reportDate,
            Integer foundByUserId,
            String foundLocation,
            LocalDateTime foundAt,
            Integer foundApprovedByAdminId,
            LocalDateTime foundApprovedAt,
            LocalDateTime returnedAt,
            Integer returnedByUserId,
            String returnNotes) {
        this.itemId = itemId;
        this.userId = userId;
        this.itemName = itemName;
        this.description = description;
        this.category = category;
        this.location = location;
        this.itemType = itemType;
        this.itemStatus = itemStatus;
        this.reportDate = reportDate;
        this.foundByUserId = foundByUserId;
        this.foundLocation = foundLocation;
        this.foundAt = foundAt;
        this.foundApprovedByAdminId = foundApprovedByAdminId;
        this.foundApprovedAt = foundApprovedAt;
        this.returnedAt = returnedAt;
        this.returnedByUserId = returnedByUserId;
        this.returnNotes = returnNotes;
    }

    /**
     * Returns the unique item ID.
     *
     * @return the item ID, or {@code 0} if not yet persisted
     */
    public int getItemId() {
        return itemId;
    }

    /**
     * Sets the unique item ID.
     *
     * @param itemId the database-generated item ID
     */
    public void setItemId(int itemId) {
        this.itemId = itemId;
    }

    /**
     * Returns the ID of the user who reported this item.
     *
     * @return the reporter's user ID
     */
    public int getUserId() {
        return userId;
    }

    /**
     * Sets the ID of the user who reported this item.
     *
     * @param userId the reporter's user ID
     */
    public void setUserId(int userId) {
        this.userId = userId;
    }

    /**
     * Returns the short name of the item.
     *
     * @return the item name
     */
    public String getItemName() {
        return itemName;
    }

    /**
     * Updates the short name of the item.
     *
     * @param itemName the item name
     */
    public void setItemName(String itemName) {
        this.itemName = itemName;
    }

    /**
     * Returns the detailed description of the item.
     *
     * @return the item description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Updates the detailed description of the item.
     *
     * @param description the item description
     */
    public void setDescription(String description) {
        this.description = description;
    }

    /**
     * Returns the category of the item.
     *
     * @return the item category
     */
    public String getCategory() {
        return category;
    }

    /**
     * Updates the category of the item.
     *
     * @param category the item category
     */
    public void setCategory(String category) {
        this.category = category;
    }

    /**
     * Returns the campus location where the item was lost or found.
     *
     * @return the campus location
     */
    public String getLocation() {
        return location;
    }

    /**
     * Updates the campus location where the item was lost or found.
     *
     * @param location the campus location
     */
    public void setLocation(String location) {
        this.location = location;
    }

    /**
     * Returns whether the item was reported as lost or found.
     *
     * @return the item type
     */
    public ItemType getItemType() {
        return itemType;
    }

    /**
     * Updates whether the item is classified as lost or found.
     *
     * @param itemType the item type
     */
    public void setItemType(ItemType itemType) {
        this.itemType = itemType;
    }

    /**
     * Returns the current lifecycle status of the item.
     *
     * @return the item status
     */
    public ItemStatus getItemStatus() {
        return itemStatus;
    }

    /**
     * Updates the lifecycle status of the item.
     *
     * @param itemStatus the updated item status
     */
    public void setItemStatus(ItemStatus itemStatus) {
        this.itemStatus = itemStatus;
    }

    /**
     * Returns the date when the item was reported.
     *
     * @return the report date
     */
    public LocalDate getReportDate() {
        return reportDate;
    }

    /**
     * Sets the date when the item was reported.
     *
     * @param reportDate the report date
     */
    public void setReportDate(LocalDate reportDate) {
        this.reportDate = reportDate;
    }

    /** Returns the user ID of the finder who recovered a lost item, or {@code null}. */
    public Integer getFoundByUserId() {
        return foundByUserId;
    }

    /** Sets the finder user ID. */
    public void setFoundByUserId(Integer foundByUserId) {
        this.foundByUserId = foundByUserId;
    }

    /** Returns the location where the item was found, or {@code null}. */
    public String getFoundLocation() {
        return foundLocation;
    }

    /** Sets the location where the item was found. */
    public void setFoundLocation(String foundLocation) {
        this.foundLocation = foundLocation;
    }

    /** Returns the date/time when the item was found, or {@code null}. */
    public LocalDateTime getFoundAt() {
        return foundAt;
    }

    /** Sets the date/time when the item was found. */
    public void setFoundAt(LocalDateTime foundAt) {
        this.foundAt = foundAt;
    }

    /** Returns the administrator user ID who approved the found submission, or {@code null}. */
    public Integer getFoundApprovedByAdminId() {
        return foundApprovedByAdminId;
    }

    /** Sets the approving administrator user ID. */
    public void setFoundApprovedByAdminId(Integer foundApprovedByAdminId) {
        this.foundApprovedByAdminId = foundApprovedByAdminId;
    }

    /** Returns the timestamp when the found submission was approved, or {@code null}. */
    public LocalDateTime getFoundApprovedAt() {
        return foundApprovedAt;
    }

    /** Sets the timestamp when the found submission was approved. */
    public void setFoundApprovedAt(LocalDateTime foundApprovedAt) {
        this.foundApprovedAt = foundApprovedAt;
    }

    /** Returns the timestamp when the item was returned, or {@code null}. */
    public LocalDateTime getReturnedAt() {
        return returnedAt;
    }

    /** Sets the timestamp when the item was returned. */
    public void setReturnedAt(LocalDateTime returnedAt) {
        this.returnedAt = returnedAt;
    }

    /** Returns the administrator user ID who completed the return, or {@code null}. */
    public Integer getReturnedByUserId() {
        return returnedByUserId;
    }

    /** Sets the administrator user ID who completed the return. */
    public void setReturnedByUserId(Integer returnedByUserId) {
        this.returnedByUserId = returnedByUserId;
    }

    /** Returns notes recorded when the item was returned, or {@code null}. */
    public String getReturnNotes() {
        return returnNotes;
    }

    /** Sets notes recorded when the item was returned. */
    public void setReturnNotes(String returnNotes) {
        this.returnNotes = returnNotes;
    }

    /**
     * Returns a human-readable status label distinguishing {@link ItemStatus#FOUND}.
     *
     * @return formatted lifecycle status string
     */
    public String getDisplayStatus() {
        if (itemStatus == ItemStatus.FOUND) {
            return "FOUND — Awaiting Return";
        }
        return itemStatus != null ? itemStatus.name() : "";
    }

    /**
     * Returns a formatted string representation of this item.
     *
     * @return a summary string containing the item's fields
     */
    @Override
    public String toString() {
        return "Item{"
                + "itemId=" + itemId
                + ", userId=" + userId
                + ", itemName='" + itemName + '\''
                + ", description='" + description + '\''
                + ", category='" + category + '\''
                + ", location='" + location + '\''
                + ", itemType=" + itemType
                + ", itemStatus=" + itemStatus
                + ", reportDate=" + reportDate
                + '}';
    }
}
