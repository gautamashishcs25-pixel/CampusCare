package com.campuscare.model;

import java.time.LocalDateTime;

/**
 * Represents a persistent image attached to an item report or a finder submission
 * in the {@code item_photos} table.
 */
public class ItemPhoto {

    private int photoId;
    private int itemId;
    private Integer submissionId;
    private int uploadedByUserId;
    private String fileName;
    private String contentType;
    private byte[] photoData;
    private LocalDateTime uploadedAt;

    /**
     * Constructs an unpersisted photograph for an item or finder submission.
     *
     * @param itemId           associated item ID
     * @param submissionId     optional finder submission ID ({@code null} for original item report photos)
     * @param uploadedByUserId ID of the user uploading the photo
     * @param fileName         original file name
     * @param contentType      MIME type ({@code image/jpeg} or {@code image/png})
     * @param photoData        validated image bytes
     */
    public ItemPhoto(
            int itemId,
            Integer submissionId,
            int uploadedByUserId,
            String fileName,
            String contentType,
            byte[] photoData) {
        this(0, itemId, submissionId, uploadedByUserId, fileName, contentType, photoData, null);
    }

    /**
     * Constructs a photograph loaded from the database.
     */
    public ItemPhoto(
            int photoId,
            int itemId,
            Integer submissionId,
            int uploadedByUserId,
            String fileName,
            String contentType,
            byte[] photoData,
            LocalDateTime uploadedAt) {
        this.photoId = photoId;
        this.itemId = itemId;
        this.submissionId = submissionId;
        this.uploadedByUserId = uploadedByUserId;
        this.fileName = fileName;
        this.contentType = contentType;
        this.photoData = photoData;
        this.uploadedAt = uploadedAt;
    }

    public int getPhotoId() {
        return photoId;
    }

    public void setPhotoId(int photoId) {
        this.photoId = photoId;
    }

    public int getItemId() {
        return itemId;
    }

    public void setItemId(int itemId) {
        this.itemId = itemId;
    }

    public Integer getSubmissionId() {
        return submissionId;
    }

    public void setSubmissionId(Integer submissionId) {
        this.submissionId = submissionId;
    }

    public int getUploadedByUserId() {
        return uploadedByUserId;
    }

    public void setUploadedByUserId(int uploadedByUserId) {
        this.uploadedByUserId = uploadedByUserId;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public byte[] getPhotoData() {
        return photoData;
    }

    public void setPhotoData(byte[] photoData) {
        this.photoData = photoData;
    }

    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(LocalDateTime uploadedAt) {
        this.uploadedAt = uploadedAt;
    }

    @Override
    public String toString() {
        int byteCount = photoData != null ? photoData.length : 0;
        return "ItemPhoto{"
                + "photoId=" + photoId
                + ", itemId=" + itemId
                + ", submissionId=" + submissionId
                + ", uploadedByUserId=" + uploadedByUserId
                + ", fileName='" + fileName + '\''
                + ", contentType='" + contentType + '\''
                + ", sizeBytes=" + byteCount
                + ", uploadedAt=" + uploadedAt
                + '}';
    }
}
