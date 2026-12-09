package com.campuscare.model;

import java.time.LocalDateTime;

/**
 * Represents a persistent in-app notification stored in the {@code notifications} table.
 */
public class Notification {

    private int notificationId;
    private int userId;
    private Integer itemId;
    private Integer claimId;
    private Integer submissionId;
    private NotificationType notificationType;
    private String message;
    private boolean read;
    private LocalDateTime createdAt;

    /**
     * Constructs an unread, unpersisted notification.
     *
     * @param userId           recipient user ID
     * @param itemId           optional related item ID
     * @param claimId          optional related claim ID
     * @param submissionId     optional related finder submission ID
     * @param notificationType event category
     * @param message          notification message text
     */
    public Notification(
            int userId,
            Integer itemId,
            Integer claimId,
            Integer submissionId,
            NotificationType notificationType,
            String message) {
        this(0, userId, itemId, claimId, submissionId, notificationType, message, false, null);
    }

    /**
     * Constructs a notification loaded from the database.
     */
    public Notification(
            int notificationId,
            int userId,
            Integer itemId,
            Integer claimId,
            Integer submissionId,
            NotificationType notificationType,
            String message,
            boolean read,
            LocalDateTime createdAt) {
        this.notificationId = notificationId;
        this.userId = userId;
        this.itemId = itemId;
        this.claimId = claimId;
        this.submissionId = submissionId;
        this.notificationType = notificationType;
        this.message = message;
        this.read = read;
        this.createdAt = createdAt;
    }

    public int getNotificationId() {
        return notificationId;
    }

    public void setNotificationId(int notificationId) {
        this.notificationId = notificationId;
    }

    public int getUserId() {
        return userId;
    }

    public void setUserId(int userId) {
        this.userId = userId;
    }

    public Integer getItemId() {
        return itemId;
    }

    public void setItemId(Integer itemId) {
        this.itemId = itemId;
    }

    public Integer getClaimId() {
        return claimId;
    }

    public void setClaimId(Integer claimId) {
        this.claimId = claimId;
    }

    public Integer getSubmissionId() {
        return submissionId;
    }

    public void setSubmissionId(Integer submissionId) {
        this.submissionId = submissionId;
    }

    public NotificationType getNotificationType() {
        return notificationType;
    }

    public void setNotificationType(NotificationType notificationType) {
        this.notificationType = notificationType;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return "Notification{"
                + "notificationId=" + notificationId
                + ", userId=" + userId
                + ", itemId=" + itemId
                + ", claimId=" + claimId
                + ", submissionId=" + submissionId
                + ", notificationType=" + notificationType
                + ", read=" + read
                + ", createdAt=" + createdAt
                + '}';
    }
}
