package com.campuscare.model;

/**
 * Represents the review status of an ownership claim submitted for an item.
 */
public enum ClaimStatus {
    /** Claim is awaiting administrator review. */
    PENDING,

    /** Claim has been verified and approved by an administrator. */
    APPROVED,

    /** Claim has been rejected by an administrator. */
    REJECTED
}
