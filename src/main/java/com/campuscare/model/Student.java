package com.campuscare.model;

import java.time.LocalDateTime;

/**
 * Represents a student user in CampusCare.
 * Students always have the {@link UserRole#STUDENT} role and can report
 * lost or found items and submit ownership claims.
 */
public class Student extends User {

    /**
     * Constructs a newly created, unpersisted student user.
     *
     * @param name         the student's full name
     * @param email        the student's email address
     * @param passwordHash the student's hashed password
     */
    public Student(String name, String email, String passwordHash) {
        super(name, email, passwordHash, UserRole.STUDENT);
    }

    /**
     * Constructs a student user loaded from the database.
     *
     * @param userId       the database-generated user ID
     * @param name         the student's full name
     * @param email        the student's email address
     * @param passwordHash the student's hashed password
     * @param createdAt    the account creation timestamp
     */
    public Student(
            int userId,
            String name,
            String email,
            String passwordHash,
            LocalDateTime createdAt) {
        super(userId, name, email, passwordHash, UserRole.STUDENT, createdAt);
    }

    /**
     * Returns the dashboard type identifier for a student user.
     *
     * @return {@code "STUDENT_DASHBOARD"}
     */
    @Override
    public String getDashboardType() {
        return "STUDENT_DASHBOARD";
    }
}
