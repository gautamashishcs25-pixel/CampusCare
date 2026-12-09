package com.campuscare.ui;

import com.campuscare.model.Notification;
import com.campuscare.model.User;
import com.campuscare.service.AuthService;
import com.campuscare.service.ClaimService;
import com.campuscare.service.FoundSubmissionService;
import com.campuscare.service.ItemService;
import com.campuscare.service.NotificationService;
import com.campuscare.service.PhotoService;
import com.campuscare.service.ServiceException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.List;
import java.util.Objects;

/**
 * Modal in-app notifications viewer with unread/read status, mark-as-read controls,
 * and quick navigation to the associated item.
 */
public final class NotificationsDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final transient User currentUser;
    private final transient NotificationService notificationService;
    private final transient AuthService authService;
    private final transient ItemService itemService;
    private final transient ClaimService claimService;
    private final transient FoundSubmissionService foundSubmissionService;
    private final transient PhotoService photoService;
    private final boolean allowStudentActions;

    private final DefaultTableModel tableModel = UITheme.createReadOnlyTableModel(
            "ID", "Status", "Type", "Message", "Item #", "Created At");
    private final JTable table = new JTable(tableModel);
    private transient List<Notification> currentNotifications = List.of();

    /**
     * Constructs the notifications dialog.
     */
    public NotificationsDialog(
            Window owner,
            User currentUser,
            NotificationService notificationService,
            AuthService authService,
            ItemService itemService,
            ClaimService claimService,
            FoundSubmissionService foundSubmissionService,
            PhotoService photoService,
            boolean allowStudentActions) {
        super(owner, "In-App Notifications", ModalityType.APPLICATION_MODAL);
        this.currentUser = Objects.requireNonNull(currentUser, "Current user must not be null");
        this.notificationService = Objects.requireNonNull(notificationService, "NotificationService must not be null");
        this.authService = Objects.requireNonNull(authService, "AuthService must not be null");
        this.itemService = Objects.requireNonNull(itemService, "ItemService must not be null");
        this.claimService = Objects.requireNonNull(claimService, "ClaimService must not be null");
        this.foundSubmissionService =
                Objects.requireNonNull(foundSubmissionService, "FoundSubmissionService must not be null");
        this.photoService = Objects.requireNonNull(photoService, "PhotoService must not be null");
        this.allowStudentActions = allowStudentActions;

        setMinimumSize(new Dimension(840, 480));
        setLocationRelativeTo(owner);
        initLayout();
        refreshTable();
    }

    private void initLayout() {
        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(UITheme.SURFACE);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        UITheme.configureTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(45);
        table.getColumnModel().getColumn(1).setPreferredWidth(75);
        table.getColumnModel().getColumn(2).setPreferredWidth(180);
        table.getColumnModel().getColumn(3).setPreferredWidth(360);
        table.getColumnModel().getColumn(4).setPreferredWidth(60);

        JButton openItemButton = new JButton("Open Associated Item");
        UITheme.stylePrimaryButton(openItemButton);
        openItemButton.addActionListener(e -> openSelectedItem());

        JButton markReadButton = new JButton("Mark Selected Read");
        UITheme.styleSecondaryButton(markReadButton);
        markReadButton.addActionListener(e -> markSelectedRead());

        JButton markAllReadButton = new JButton("Mark All Read");
        UITheme.styleSuccessButton(markAllReadButton);
        markAllReadButton.addActionListener(e -> markAllRead());

        JButton refreshButton = new JButton("Refresh");
        UITheme.styleSecondaryButton(refreshButton);
        refreshButton.addActionListener(e -> refreshTable());

        JButton closeButton = new JButton("Close");
        UITheme.styleSecondaryButton(closeButton);
        closeButton.addActionListener(e -> dispose());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshButton);
        actions.add(markReadButton);
        actions.add(markAllReadButton);
        actions.add(openItemButton);
        actions.add(closeButton);

        root.add(new JScrollPane(table), BorderLayout.CENTER);
        root.add(actions, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void refreshTable() {
        try {
            currentNotifications = notificationService.getNotificationsForUser(currentUser);
            tableModel.setRowCount(0);
            for (Notification n : currentNotifications) {
                tableModel.addRow(new Object[]{
                        n.getNotificationId(),
                        n.isRead() ? "Read" : "UNREAD",
                        n.getNotificationType(),
                        n.getMessage(),
                        n.getItemId() != null ? n.getItemId() : "-",
                        n.getCreatedAt()
                });
            }
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void markSelectedRead() {
        int row = table.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select a notification first.");
            return;
        }
        Notification selected = currentNotifications.get(row);
        try {
            notificationService.markAsRead(currentUser, selected.getNotificationId());
            refreshTable();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void markAllRead() {
        try {
            notificationService.markAllAsRead(currentUser);
            refreshTable();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void openSelectedItem() {
        int row = table.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select a notification first.");
            return;
        }
        Notification selected = currentNotifications.get(row);
        if (selected.getItemId() == null) {
            UITheme.showInfo(this, "This notification is not linked to a specific item.");
            return;
        }

        try {
            notificationService.markAsRead(currentUser, selected.getNotificationId());
            ItemDetailsDialog detailsDialog = new ItemDetailsDialog(
                    this,
                    currentUser,
                    selected.getItemId(),
                    authService,
                    itemService,
                    claimService,
                    foundSubmissionService,
                    photoService,
                    allowStudentActions);
            detailsDialog.setVisible(true);
            refreshTable();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }
}
