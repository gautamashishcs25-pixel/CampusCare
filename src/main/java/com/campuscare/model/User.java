package com.campuscare.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Abstract base class representing a CampusCare system user.
 * Maps to the {@code users} database table and provides common user attributes
 * and behavior shared by concrete user roles.
 */
public abstract class User {

    private int userId;
    private String name;
    private String email;
    private String passwordHash;
    private UserRole role;
    private LocalDateTime createdAt;

    /**
     * Constructs a newly created, unpersisted user.
     * Initializes {@code userId} to {@code 0} and {@code createdAt} to {@code null}
     * until assigned by the database.
     *
     * @param name         the full name of the user
     * @param email        the unique institutional email address
     * @param passwordHash the hashed password string
     * @param role         the fixed role assigned to this user
     */
    protected User(String name, String email, String passwordHash, UserRole role) {
        this(0, name, email, passwordHash, role, null);
    }

    /**
     * Constructs a user loaded from the database with all persisted fields.
     *
     * @param userId       the database-generated user ID
     * @param name         the full name of the user
     * @param email        the unique institutional email address
     * @param passwordHash the hashed password string
     * @param role         the role stored for this user
     * @param createdAt    the timestamp when the user account was created
     */
    protected User(
            int userId,
            String name,
            String email,
            String passwordHash,
            UserRole role,
            LocalDateTime createdAt) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = Objects.requireNonNull(role, "User role must not be null");
        this.createdAt = createdAt;
    }

    /**
     * Returns the dashboard identifier appropriate for this user's concrete type.
     * Subclasses override this method to support runtime polymorphism.
     *
     * @return the dashboard type identifier for the user
     */
    public abstract String getDashboardType();

    /**
     * Returns the unique user ID.
     *
     * @return the user ID, or {@code 0} if not yet persisted
     */
    public int getUserId() {
        return userId;
    }

    /**
     * Sets the unique user ID.
     *
     * @param userId the database-generated user ID
     */
    public void setUserId(int userId) {
        this.userId = userId;
    }

    /**
     * Returns the user's full name.
     *
     * @return the user's name
     */
    public String getName() {
        return name;
    }

    /**
     * Updates the user's full name.
     *
     * @param name the user's name
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * Returns the user's email address.
     *
     * @return the user's email address
     */
    public String getEmail() {
        return email;
    }

    /**
     * Updates the user's email address.
     *
     * @param email the user's email address
     */
    public void setEmail(String email) {
        this.email = email;
    }

    /**
     * Returns the user's hashed password.
     *
     * @return the password hash
     */
    public String getPasswordHash() {
        return passwordHash;
    }

    /**
     * Updates the user's hashed password.
     *
     * @param passwordHash the hashed password string
     */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /**
     * Returns the role assigned to this user.
     *
     * @return the user's role
     */
    public UserRole getRole() {
        return role;
    }

    /**
     * Returns the account creation timestamp.
     *
     * @return the creation timestamp, or {@code null} if not yet persisted
     */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * Sets the account creation timestamp.
     *
     * @param createdAt the creation timestamp assigned by the database
     */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    /**
     * Returns a string representation of this user without exposing {@code passwordHash}.
     *
     * @return a formatted summary of the user's non-sensitive fields
     */
    @Override
    public String toString() {
        return getClass().getSimpleName() + "{"
                + "userId=" + userId
                + ", name='" + name + '\''
                + ", email='" + email + '\''
                + ", role=" + role
                + ", createdAt=" + createdAt
                + '}';
    }
}
