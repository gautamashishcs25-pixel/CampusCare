package com.campuscare.model;

/**
 * Represents the administrator review status of a finder submission on an existing lost item.
 */
public enum SubmissionStatus {
    /** Finder report is awaiting administrator review. */
    PENDING,

    /** Finder report has been verified and approved by an administrator. */
    APPROVED,

    /** Finder report has been rejected by an administrator. */
    REJECTED
}
