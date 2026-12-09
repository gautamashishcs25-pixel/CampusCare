package com.campuscare.util;

import java.util.regex.Pattern;

/**
 * Shared input validation helpers for enforcing field constraints before persistence.
 */
public final class ValidationUtils {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private ValidationUtils() {
        throw new UnsupportedOperationException("ValidationUtils is a utility class and cannot be instantiated.");
    }

    /**
     * Validates that a string is non-null, non-blank, and within the maximum length.
     *
     * @param value     the input value
     * @param fieldName human-readable field name for error messages
     * @param maxLength maximum allowed length matching the database column
     * @return the trimmed string value
     */
    public static String requireText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(
                    fieldName + " must not exceed " + maxLength + " characters.");
        }
        return trimmed;
    }

    /**
     * Validates that a string is non-null and non-blank (for unbounded {@code TEXT} columns).
     *
     * @param value     the input value
     * @param fieldName human-readable field name for error messages
     * @return the trimmed string value
     */
    public static String requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required.");
        }
        return value.trim();
    }

    /**
     * Validates an email address format and maximum length ({@code VARCHAR(150)}).
     *
     * @param email the raw email input
     * @return the trimmed lowercase email address
     */
    public static String requireValidEmail(String email) {
        String trimmed = requireText(email, "Email", 150).toLowerCase();
        if (!EMAIL_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Please enter a valid email address.");
        }
        return trimmed;
    }

    /**
     * Validates that an integer database identifier is strictly positive.
     *
     * @param id        the identifier to validate
     * @param fieldName human-readable field name for error messages
     */
    public static void requirePositiveId(int id, String fieldName) {
        if (id <= 0) {
            throw new IllegalArgumentException(fieldName + " must be a positive ID.");
        }
    }
}
