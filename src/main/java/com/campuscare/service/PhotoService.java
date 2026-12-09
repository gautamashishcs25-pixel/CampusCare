package com.campuscare.service;

import com.campuscare.dao.ItemPhotoDAO;
import com.campuscare.model.ItemPhoto;
import com.campuscare.util.ValidationUtils;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Service layer for validating, storing, and retrieving item and finder-evidence
 * photographs backed by the {@code item_photos} MySQL table.
 */
public class PhotoService {

    /** Maximum allowed image count per report or finder submission. */
    public static final int MAX_PHOTOS_PER_SUBMISSION = 3;

    /** Maximum allowed file size per image (5 MB). */
    public static final long MAX_PHOTO_SIZE_BYTES = 5L * 1024 * 1024;

    private final ItemPhotoDAO itemPhotoDAO;

    /**
     * Validated image payload ready for persistent storage.
     *
     * @param fileName    sanitized file name
     * @param contentType detected MIME type ({@code image/jpeg} or {@code image/png})
     * @param data        image bytes
     */
    public record ValidatedPhoto(String fileName, String contentType, byte[] data) {
    }

    /**
     * Constructs a {@code PhotoService} with the default {@link ItemPhotoDAO}.
     */
    public PhotoService() {
        this(new ItemPhotoDAO());
    }

    /**
     * Constructs a {@code PhotoService} with an explicit {@link ItemPhotoDAO}.
     */
    public PhotoService(ItemPhotoDAO itemPhotoDAO) {
        this.itemPhotoDAO = Objects.requireNonNull(itemPhotoDAO, "ItemPhotoDAO must not be null");
    }

    /**
     * Validates a list of selected image files (up to 3, <= 5 MB each, valid JPEG or PNG).
     *
     * @param files list of selected files (may be {@code null} or empty)
     * @return list of validated image payloads
     * @throws ServiceException if count, file type, size, or image integrity checks fail
     */
    public List<ValidatedPhoto> validateFiles(List<File> files) throws ServiceException {
        if (files == null || files.isEmpty()) {
            return List.of();
        }
        if (files.size() > MAX_PHOTOS_PER_SUBMISSION) {
            throw new ServiceException(
                    "You can attach at most " + MAX_PHOTOS_PER_SUBMISSION + " photographs.");
        }

        List<ValidatedPhoto> validated = new ArrayList<>(files.size());
        for (File file : files) {
            validated.add(validateFile(file));
        }
        return validated;
    }

    /**
     * Validates a single image file for existence, size, extension, format, and image decodability.
     *
     * @param file selected image file
     * @return validated photo payload
     * @throws ServiceException if validation fails
     */
    public ValidatedPhoto validateFile(File file) throws ServiceException {
        if (file == null || !file.exists() || !file.isFile()) {
            throw new ServiceException("Selected image file does not exist.");
        }

        String fileName = file.getName();
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".jpg") && !lower.endsWith(".jpeg") && !lower.endsWith(".png")) {
            throw new ServiceException(
                    "Unsupported image format for '" + fileName + "'. Only JPG, JPEG, and PNG are allowed.");
        }

        long size = file.length();
        if (size <= 0) {
            throw new ServiceException("Image file '" + fileName + "' is empty.");
        }
        if (size > MAX_PHOTO_SIZE_BYTES) {
            throw new ServiceException(
                    "Image file '" + fileName + "' exceeds the 5 MB maximum limit.");
        }

        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file.toPath());
        } catch (IOException ex) {
            throw new ServiceException("Unable to read image file '" + fileName + "'.", ex);
        }

        if (bytes.length > MAX_PHOTO_SIZE_BYTES) {
            throw new ServiceException("Image file '" + fileName + "' exceeds the 5 MB maximum limit.");
        }

        String detectedContentType = verifyImageIntegrity(fileName, bytes);
        return new ValidatedPhoto(fileName, detectedContentType, bytes);
    }

    /**
     * Persists validated photographs inside an active transaction.
     */
    public void savePhotosInTransaction(
            Connection connection,
            int itemId,
            Integer submissionId,
            int uploaderUserId,
            List<ValidatedPhoto> photos) throws SQLException, ServiceException {
        Objects.requireNonNull(connection, "Connection must not be null");
        if (photos == null || photos.isEmpty()) {
            return;
        }

        int existingCount = submissionId == null
                ? itemPhotoDAO.countReportPhotosByItemId(connection, itemId)
                : itemPhotoDAO.countBySubmissionId(connection, submissionId);

        if (existingCount + photos.size() > MAX_PHOTOS_PER_SUBMISSION) {
            throw new ServiceException(
                    "Cannot attach more than " + MAX_PHOTOS_PER_SUBMISSION + " photographs.");
        }

        for (ValidatedPhoto photo : photos) {
            itemPhotoDAO.create(
                    connection,
                    new ItemPhoto(
                            itemId,
                            submissionId,
                            uploaderUserId,
                            photo.fileName(),
                            photo.contentType(),
                            photo.data()));
        }
    }

    /**
     * Retrieves original report photographs for an item ({@code submission_id IS NULL}).
     */
    public List<ItemPhoto> getReportPhotos(int itemId) throws ServiceException {
        try {
            ValidationUtils.requirePositiveId(itemId, "Item ID");
            return itemPhotoDAO.findReportPhotosByItemId(itemId);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load photographs for item #" + itemId + ".", ex);
        }
    }

    /**
     * Retrieves evidence photographs attached to a finder submission.
     */
    public List<ItemPhoto> getSubmissionPhotos(int submissionId) throws ServiceException {
        try {
            ValidationUtils.requirePositiveId(submissionId, "Submission ID");
            return itemPhotoDAO.findBySubmissionId(submissionId);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load photographs for submission #" + submissionId + ".", ex);
        }
    }

    /**
     * Retrieves all photographs linked to an item (report photos and submission evidence photos).
     */
    public List<ItemPhoto> getAllPhotosForItem(int itemId) throws ServiceException {
        try {
            ValidationUtils.requirePositiveId(itemId, "Item ID");
            return itemPhotoDAO.findAllByItemId(itemId);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load photographs for item #" + itemId + ".", ex);
        }
    }

    private String verifyImageIntegrity(String fileName, byte[] bytes) throws ServiceException {
        try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes);
             ImageInputStream iis = ImageIO.createImageInputStream(bais)) {
            if (iis == null) {
                throw new ServiceException("File '" + fileName + "' is not a valid image.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new ServiceException(
                        "File '" + fileName + "' is corrupt or not a supported JPG/PNG image.");
            }
            ImageReader reader = readers.next();
            try {
                String formatName = reader.getFormatName().toUpperCase(Locale.ROOT);
                String contentType;
                if ("JPEG".equals(formatName) || "JPG".equals(formatName)) {
                    contentType = "image/jpeg";
                } else if ("PNG".equals(formatName)) {
                    contentType = "image/png";
                } else {
                    throw new ServiceException(
                            "Unsupported image encoding '" + formatName + "' in '" + fileName + "'.");
                }

                reader.setInput(iis, true, true);
                BufferedImage decoded = reader.read(0);
                if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
                    throw new ServiceException("Image file '" + fileName + "' could not be decoded.");
                }
                return contentType;
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw new ServiceException("Image file '" + fileName + "' is unreadable or corrupt.", ex);
        }
    }
}
