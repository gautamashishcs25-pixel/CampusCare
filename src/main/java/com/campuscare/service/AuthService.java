package com.campuscare.service;

import com.campuscare.dao.UserDAO;
import com.campuscare.model.Admin;
import com.campuscare.model.Student;
import com.campuscare.model.User;
import com.campuscare.model.UserRole;
import com.campuscare.util.PasswordHasher;
import com.campuscare.util.ValidationUtils;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Service layer responsible for user registration, authentication, and
 * user-lookup workflows.
 */
public class AuthService {

    private static final int MIN_PASSWORD_LENGTH = 6;

    private final UserDAO userDAO;

    /**
     * Constructs an {@code AuthService} using the default {@link UserDAO}.
     */
    public AuthService() {
        this(new UserDAO());
    }

    /**
     * Constructs an {@code AuthService} with an explicit {@link UserDAO}.
     *
     * @param userDAO the user DAO instance
     */
    public AuthService(UserDAO userDAO) {
        this.userDAO = Objects.requireNonNull(userDAO, "UserDAO must not be null");
    }

    /**
     * Registers a new {@link Student} account after validating profile fields,
     * checking email uniqueness, and hashing the password with PBKDF2.
     *
     * @param name        the student's full name
     * @param email       the student's institutional email address
     * @param rawPassword the plaintext password chosen by the student
     * @return the persisted {@link Student} instance
     * @throws ServiceException if validation fails, the email is already registered, or persistence fails
     */
    public Student registerStudent(String name, String email, String rawPassword) throws ServiceException {
        return registerUser(name, email, rawPassword, UserRole.STUDENT, Student.class);
    }

    /**
     * Registers a new {@link Admin} account after validating profile fields,
     * checking email uniqueness, and hashing the password with PBKDF2.
     *
     * @param name        the administrator's full name
     * @param email       the administrator's institutional email address
     * @param rawPassword the plaintext password
     * @return the persisted {@link Admin} instance
     * @throws ServiceException if validation fails, the email is already registered, or persistence fails
     */
    public Admin registerAdmin(String name, String email, String rawPassword) throws ServiceException {
        return registerUser(name, email, rawPassword, UserRole.ADMIN, Admin.class);
    }

    /**
     * Authenticates a user by email and plaintext password.
     *
     * @param email       the user's email address
     * @param rawPassword the plaintext password
     * @return the authenticated {@link Student} or {@link Admin}
     * @throws ServiceException if credentials are invalid or a database error occurs
     */
    public User login(String email, String rawPassword) throws ServiceException {
        String normalizedEmail;
        try {
            normalizedEmail = ValidationUtils.requireValidEmail(email);
            ValidationUtils.requireNonBlank(rawPassword, "Password");
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        }

        try {
            User user = userDAO.findByEmail(normalizedEmail)
                    .orElseThrow(() -> new ServiceException("Invalid email or password."));

            if (!PasswordHasher.verify(rawPassword, user.getPasswordHash())) {
                throw new ServiceException("Invalid email or password.");
            }
            return user;
        } catch (SQLException ex) {
            throw new ServiceException("Unable to authenticate due to a database error.", ex);
        }
    }

    /**
     * Retrieves all registered users (intended for administrator overview).
     *
     * @param actor the authenticated administrator requesting the list
     * @return list of all users ordered by ID
     * @throws ServiceException if the actor is not an administrator or a database error occurs
     */
    public List<User> getAllUsers(User actor) throws ServiceException {
        if (actor == null || actor.getRole() != UserRole.ADMIN) {
            throw new ServiceException("Only administrators can view the user directory.");
        }
        try {
            return userDAO.findAll();
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load users from the database.", ex);
        }
    }

    /**
     * Resolves a safe display label (name and ID) for a user without exposing credentials.
     *
     * @param userId target user ID
     * @return formatted display label such as {@code "Alice (#12)"}
     * @throws ServiceException if a database error occurs
     */
    public String getUserDisplayLabel(int userId) throws ServiceException {
        try {
            Optional<User> user = userDAO.findById(userId);
            return user.map(u -> u.getName() + " (#" + u.getUserId() + ")")
                    .orElse("User #" + userId);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to resolve user #" + userId + ".", ex);
        }
    }

    private <T extends User> T registerUser(
            String name,
            String email,
            String rawPassword,
            UserRole role,
            Class<T> expectedType) throws ServiceException {

        String cleanName;
        String cleanEmail;
        try {
            cleanName = ValidationUtils.requireText(name, "Full name", 100);
            cleanEmail = ValidationUtils.requireValidEmail(email);
            ValidationUtils.requireNonBlank(rawPassword, "Password");
            if (rawPassword.length() < MIN_PASSWORD_LENGTH) {
                throw new IllegalArgumentException(
                        "Password must be at least " + MIN_PASSWORD_LENGTH + " characters long.");
            }
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        }

        try {
            if (userDAO.findByEmail(cleanEmail).isPresent()) {
                throw new ServiceException("An account with email '" + cleanEmail + "' already exists.");
            }

            String passwordHash = PasswordHasher.hash(rawPassword);
            User newUser = (role == UserRole.ADMIN)
                    ? new Admin(cleanName, cleanEmail, passwordHash)
                    : new Student(cleanName, cleanEmail, passwordHash);

            User savedUser = userDAO.create(newUser);
            return expectedType.cast(savedUser);
        } catch (SQLException ex) {
            if ("23000".equals(ex.getSQLState())) {
                throw new ServiceException("An account with email '" + cleanEmail + "' already exists.", ex);
            }
            throw new ServiceException("Failed to register user account.", ex);
        }
    }
}
