package com.campuscare.service;

import com.campuscare.dao.NotificationDAO;
import com.campuscare.model.Notification;
import com.campuscare.model.User;
import com.campuscare.util.ValidationUtils;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/**
 * Service layer for retrieving and managing persistent in-app user notifications.
 */
public class NotificationService {

    private final NotificationDAO notificationDAO;

    /**
     * Constructs a {@code NotificationService} using the default {@link NotificationDAO}.
     */
    public NotificationService() {
        this(new NotificationDAO());
    }

    /**
     * Constructs a {@code NotificationService} with an explicit {@link NotificationDAO}.
     */
    public NotificationService(NotificationDAO notificationDAO) {
        this.notificationDAO = Objects.requireNonNull(notificationDAO, "NotificationDAO must not be null");
    }

    /**
     * Retrieves all notifications for the signed-in user, newest first.
     */
    public List<Notification> getNotificationsForUser(User user) throws ServiceException {
        if (user == null || user.getUserId() <= 0) {
            throw new ServiceException("A signed-in user is required.");
        }
        try {
            return notificationDAO.findByUserId(user.getUserId());
        } catch (SQLException ex) {
            throw new ServiceException("Unable to load notifications.", ex);
        }
    }

    /**
     * Returns the count of unread notifications for the signed-in user.
     */
    public int getUnreadCount(User user) throws ServiceException {
        if (user == null || user.getUserId() <= 0) {
            throw new ServiceException("A signed-in user is required.");
        }
        try {
            return notificationDAO.countUnreadByUserId(user.getUserId());
        } catch (SQLException ex) {
            throw new ServiceException("Unable to count unread notifications.", ex);
        }
    }

    /**
     * Marks a single notification belonging to the user as read.
     */
    public void markAsRead(User user, int notificationId) throws ServiceException {
        if (user == null || user.getUserId() <= 0) {
            throw new ServiceException("A signed-in user is required.");
        }
        try {
            ValidationUtils.requirePositiveId(notificationId, "Notification ID");
            notificationDAO.markAsRead(notificationId, user.getUserId());
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ex.getMessage(), ex);
        } catch (SQLException ex) {
            throw new ServiceException("Unable to mark notification as read.", ex);
        }
    }

    /**
     * Marks all unread notifications belonging to the user as read.
     */
    public void markAllAsRead(User user) throws ServiceException {
        if (user == null || user.getUserId() <= 0) {
            throw new ServiceException("A signed-in user is required.");
        }
        try {
            notificationDAO.markAllAsRead(user.getUserId());
        } catch (SQLException ex) {
            throw new ServiceException("Unable to mark notifications as read.", ex);
        }
    }
}
