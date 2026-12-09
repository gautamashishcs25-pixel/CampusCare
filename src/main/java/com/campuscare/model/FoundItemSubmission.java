package com.campuscare.model;

import java.time.LocalDateTime;

/**
 * Represents a finder submission linked to an existing {@link ItemType#LOST} item
 * in the {@code found_item_submissions} table.
 */
public class FoundItemSubmission {

    private int submissionId;
    private int itemId;
    private int finderUserId;
    private String foundLocation;
    private LocalDateTime foundAt;
    private String notes;
    private String adminMessage;
    private String contactInfo;
    private SubmissionStatus submissionStatus;
    private Integer reviewedByAdminId;
    private LocalDateTime reviewedAt;
    private String rejectionReason;
    private LocalDateTime createdAt;

    /**
     * Constructs a newly created, unpersisted finder submission with {@link SubmissionStatus#PENDING}.
     *
     * @param itemId        ID of the existing LOST item
     * @param finderUserId  user ID of the student who found the item
     * @param foundLocation campus location where the item was found
     * @param foundAt       date and time the item was found
     * @param notes         details or observations about the found item
     * @param adminMessage  optional message for the administrator
     * @param contactInfo   optional contact information provided by the finder
     */
    public FoundItemSubmission(
            int itemId,
            int finderUserId,
            String foundLocation,
            LocalDateTime foundAt,
            String notes,
            String adminMessage,
            String contactInfo) {
        this(
                0,
                itemId,
                finderUserId,
                foundLocation,
                foundAt,
                notes,
                adminMessage,
                contactInfo,
                SubmissionStatus.PENDING,
                null,
                null,
                null,
                null);
    }

    /**
     * Constructs a finder submission loaded from the database.
     */
    public FoundItemSubmission(
            int submissionId,
            int itemId,
            int finderUserId,
            String foundLocation,
            LocalDateTime foundAt,
            String notes,
            String adminMessage,
            String contactInfo,
            SubmissionStatus submissionStatus,
            Integer reviewedByAdminId,
            LocalDateTime reviewedAt,
            String rejectionReason,
            LocalDateTime createdAt) {
        this.submissionId = submissionId;
        this.itemId = itemId;
        this.finderUserId = finderUserId;
        this.foundLocation = foundLocation;
        this.foundAt = foundAt;
        this.notes = notes;
        this.adminMessage = adminMessage;
        this.contactInfo = contactInfo;
        this.submissionStatus = submissionStatus;
        this.reviewedByAdminId = reviewedByAdminId;
        this.reviewedAt = reviewedAt;
        this.rejectionReason = rejectionReason;
        this.createdAt = createdAt;
    }

    public int getSubmissionId() {
        return submissionId;
    }

    public void setSubmissionId(int submissionId) {
        this.submissionId = submissionId;
    }

    public int getItemId() {
        return itemId;
    }

    public void setItemId(int itemId) {
        this.itemId = itemId;
    }

    public int getFinderUserId() {
        return finderUserId;
    }

    public void setFinderUserId(int finderUserId) {
        this.finderUserId = finderUserId;
    }

    public String getFoundLocation() {
        return foundLocation;
    }

    public void setFoundLocation(String foundLocation) {
        this.foundLocation = foundLocation;
    }

    public LocalDateTime getFoundAt() {
        return foundAt;
    }

    public void setFoundAt(LocalDateTime foundAt) {
        this.foundAt = foundAt;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getAdminMessage() {
        return adminMessage;
    }

    public void setAdminMessage(String adminMessage) {
        this.adminMessage = adminMessage;
    }

    public String getContactInfo() {
        return contactInfo;
    }

    public void setContactInfo(String contactInfo) {
        this.contactInfo = contactInfo;
    }

    public SubmissionStatus getSubmissionStatus() {
        return submissionStatus;
    }

    public void setSubmissionStatus(SubmissionStatus submissionStatus) {
        this.submissionStatus = submissionStatus;
    }

    public Integer getReviewedByAdminId() {
        return reviewedByAdminId;
    }

    public void setReviewedByAdminId(Integer reviewedByAdminId) {
        this.reviewedByAdminId = reviewedByAdminId;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(LocalDateTime reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return "FoundItemSubmission{"
                + "submissionId=" + submissionId
                + ", itemId=" + itemId
                + ", finderUserId=" + finderUserId
                + ", foundLocation='" + foundLocation + '\''
                + ", foundAt=" + foundAt
                + ", submissionStatus=" + submissionStatus
                + ", reviewedByAdminId=" + reviewedByAdminId
                + ", reviewedAt=" + reviewedAt
                + ", createdAt=" + createdAt
                + '}';
    }
}
