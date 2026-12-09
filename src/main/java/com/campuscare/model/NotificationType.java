package com.campuscare.model;

/**
 * Enumerates persistent in-app notification event types across CampusCare workflows.
 */
public enum NotificationType {
    /** Sent to administrators when a student submits a finder report for an existing lost item. */
    FINDER_SUBMISSION_RECEIVED,

    /** Sent to the finder when an administrator approves their finder submission. */
    FINDER_SUBMISSION_APPROVED,

    /** Sent to the finder when an administrator rejects their finder submission. */
    FINDER_SUBMISSION_REJECTED,

    /** Sent to the original lost-item reporter when their item is verified as FOUND. */
    ITEM_FOUND_FOR_REPORTER,

    /** Sent to an already-approved ownership claimant when the item is verified as FOUND. */
    ITEM_FOUND_FOR_CLAIMANT,

    /** Sent to an ownership claimant when their claim is approved after the item is already FOUND. */
    CLAIM_APPROVED_ITEM_FOUND,

    /** Sent to relevant participants when an item is marked RETURNED. */
    ITEM_RETURNED
}
