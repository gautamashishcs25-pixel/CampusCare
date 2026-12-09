package com.campuscare.service;

/**
 * Checked application exception thrown by the CampusCare service layer for
 * validation errors, authorization failures, business-rule violations, or
 * wrapped persistence errors.
 */
public class ServiceException extends Exception {

    private static final long serialVersionUID = 1L;

    /**
     * Constructs a {@code ServiceException} with a user-facing error message.
     *
     * @param message explanation of the failure
     */
    public ServiceException(String message) {
        super(message);
    }

    /**
     * Constructs a {@code ServiceException} with a message and underlying cause.
     *
     * @param message explanation of the failure
     * @param cause   the underlying exception
     */
    public ServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
