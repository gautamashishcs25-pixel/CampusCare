package com.campuscare.model;

import java.time.LocalDateTime;

/**
 * Represents an administrator user in CampusCare.
 * Administrators always have the {@link UserRole#ADMIN} role and review
 * ownership claims and oversee item recovery statuses.
 */
public class Admin extends User {

    /**
     * Constructs a newly created, unpersisted administrator user.
     *
     * @param name         the administrator's full name
     * @param email        the administrator's email address
     * @param passwordHash the administrator's hashed password
     */
    public Admin(String name, String email, String passwordHash) {
        super(name, email, passwordHash, UserRole.ADMIN);
    }

    /**
     * Constructs an administrator user loaded from the database.
     *
     * @param userId       the database-generated user ID
     * @param name         the administrator's full name
     * @param email        the administrator's email address
     * @param passwordHash the administrator's hashed password
     * @param createdAt    the account creation timestamp
     */
    public Admin(
            int userId,
            String name,
            String email,
            String passwordHash,
            LocalDateTime createdAt) {
        super(userId, name, email, passwordHash, UserRole.ADMIN, createdAt);
    }

    /**
     * Returns the dashboard type identifier for an administrator user.
     *
     * @return {@code "ADMIN_DASHBOARD"}
     */
    @Override
    public String getDashboardType() {
        return "ADMIN_DASHBOARD";
    }
}
