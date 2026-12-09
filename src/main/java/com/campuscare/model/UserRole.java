package com.campuscare.model;

/**
 * Represents the authorization role assigned to a CampusCare user.
 */
public enum UserRole {
    /** Standard student user who can report and claim items. */
    STUDENT,

    /** Administrator who can review claims and manage recovery statuses. */
    ADMIN
}
