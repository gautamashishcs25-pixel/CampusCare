package com.campuscare.model;

/**
 * Represents the lifecycle status of a reported lost or found item.
 */
public enum ItemStatus {
    /** Item is currently open and unresolved. */
    OPEN,

    /** Lost item has been physically found (verified by admin) and is awaiting return. */
    FOUND,

    /** Item has an approved or active ownership claim. */
    CLAIMED,

    /** Item has been verified and returned to its owner. */
    RETURNED
}
