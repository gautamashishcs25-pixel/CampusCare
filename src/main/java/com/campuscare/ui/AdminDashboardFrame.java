package com.campuscare.ui;

import com.campuscare.model.Claim;
import com.campuscare.model.ClaimStatus;
import com.campuscare.model.FoundItemSubmission;
import com.campuscare.model.Item;
import com.campuscare.model.ItemPhoto;
import com.campuscare.model.ItemStatus;
import com.campuscare.model.ItemType;
import com.campuscare.model.SubmissionStatus;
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
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Administrator workspace exposing:
 * Finder Submissions review, FOUND items awaiting return, Ownership Claims review,
 * Lost & Found item management, photo-enabled reporting, Returned Items History,
 * Users directory, and in-app notifications.
 */
public final class AdminDashboardFrame extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final String FILTER_ALL = "ALL";

    private final transient User currentAdmin;
    private final transient AuthService authService;
    private final transient ItemService itemService;
    private final transient ClaimService claimService;
    private final transient FoundSubmissionService foundSubmissionService;
    private final transient PhotoService photoService;
    private final transient NotificationService notificationService;

    private final JButton notificationsButton = new JButton("Notifications (0)");
    private final JTabbedPane tabs = new JTabbedPane();

    // Tab 1: Finder Submissions
    private final JComboBox<String> submissionStatusFilterBox =
            new JComboBox<>(new String[]{"PENDING", FILTER_ALL, "APPROVED", "REJECTED"});
    private final DefaultTableModel submissionsTableModel = UITheme.createReadOnlyTableModel(
            "Sub ID", "Item ID", "Item Name", "Orig. Reporter", "Finder", "Found Location", "Found At", "Status");
    private final JTable submissionsTable = new JTable(submissionsTableModel);
    private final JTextArea submissionDetailsArea = new JTextArea(4, 40);
    private final PhotoGalleryPanel submissionEvidenceGallery = new PhotoGalleryPanel();
    private transient Map<Integer, FoundItemSubmission> submissionIndex = new HashMap<>();

    // Tab 2: FOUND Items Awaiting Return
    private final DefaultTableModel foundQueueTableModel = UITheme.createReadOnlyTableModel(
            "Item ID", "Name", "Reporter", "Finder", "Found Location", "Found At", "Approved Claim");
    private final JTable foundQueueTable = new JTable(foundQueueTableModel);

    // Tab 3: Ownership Claims
    private final JComboBox<String> claimStatusFilterBox =
            new JComboBox<>(new String[]{FILTER_ALL, "PENDING", "APPROVED", "REJECTED"});
    private final DefaultTableModel claimsTableModel = UITheme.createReadOnlyTableModel(
            "Claim ID", "Item ID", "Item Name", "Claimant", "Claim Date", "Status");
    private final JTable claimsTable = new JTable(claimsTableModel);

    // Tab 4: Manage Items
    private final JTextField itemSearchField = new JTextField(14);
    private final JComboBox<String> itemTypeFilterBox = new JComboBox<>(new String[]{FILTER_ALL, "LOST", "FOUND"});
    private final JComboBox<String> itemStatusFilterBox =
            new JComboBox<>(new String[]{FILTER_ALL, "OPEN", "FOUND", "CLAIMED", "RETURNED"});
    private final DefaultTableModel itemsTableModel = UITheme.createReadOnlyTableModel(
            "Item ID", "Name", "Orig. Type", "Category", "Location", "Status", "Report Date", "Reporter");
    private final JTable itemsTable = new JTable(itemsTableModel);

    // Tab 5: Report Item
    private final JTextField reportNameField = new JTextField(24);
    private final JComboBox<ItemType> reportTypeBox = new JComboBox<>(ItemType.values());
    private final JComboBox<String> reportCategoryBox = new JComboBox<>(UITheme.DEFAULT_ITEM_CATEGORIES);
    private final JTextField reportLocationField = new JTextField(24);
    private final JTextArea reportDescriptionArea = new JTextArea(4, 24);
    private final PhotoPickerPanel reportPhotoPicker;

    // Tab 6: Returned Items History
    private final ReturnedHistoryPanel returnedHistoryPanel;

    // Tab 7: Users Directory
    private final DefaultTableModel usersTableModel = UITheme.createReadOnlyTableModel(
            "User ID", "Name", "Email", "Role", "Created At");
    private final JTable usersTable = new JTable(usersTableModel);

    /**
     * Constructs the administrator dashboard window.
     */
    public AdminDashboardFrame(
            User currentAdmin,
            AuthService authService,
            ItemService itemService,
            ClaimService claimService,
            FoundSubmissionService foundSubmissionService,
            PhotoService photoService,
            NotificationService notificationService) {
        this.currentAdmin = Objects.requireNonNull(currentAdmin, "Current admin must not be null");
        this.authService = Objects.requireNonNull(authService, "AuthService must not be null");
        this.itemService = Objects.requireNonNull(itemService, "ItemService must not be null");
        this.claimService = Objects.requireNonNull(claimService, "ClaimService must not be null");
        this.foundSubmissionService =
                Objects.requireNonNull(foundSubmissionService, "FoundSubmissionService must not be null");
        this.photoService = Objects.requireNonNull(photoService, "PhotoService must not be null");
        this.notificationService =
                Objects.requireNonNull(notificationService, "NotificationService must not be null");
        this.reportPhotoPicker = new PhotoPickerPanel(photoService);
        this.returnedHistoryPanel = new ReturnedHistoryPanel(
                currentAdmin, authService, itemService, claimService, foundSubmissionService, photoService);

        setTitle("CampusCare — Administrator Dashboard");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1120, 720));
        setLocationRelativeTo(null);

        initLayout();
        refreshAllData();
    }

    private void initLayout() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UITheme.BACKGROUND);

        notificationsButton.addActionListener(e -> openNotificationsDialog());
        JButton logoutButton = new JButton("Logout");
        logoutButton.addActionListener(e -> handleLogout());
        JPanel header = UITheme.createHeaderPanel(
                "Administrator Dashboard",
                "Signed in as " + currentAdmin.getName() + " (" + currentAdmin.getEmail() + ")",
                notificationsButton,
                logoutButton);

        tabs.setFont(UITheme.SECTION_FONT);
        tabs.setBorder(BorderFactory.createEmptyBorder(12, 14, 14, 14));
        tabs.addTab("Pending Found Reports", buildSubmissionsPanel());
        tabs.addTab("FOUND — Awaiting Return", buildFoundQueuePanel());
        tabs.addTab("Ownership Claims", buildClaimsPanel());
        tabs.addTab("Manage Items", buildItemsPanel());
        tabs.addTab("Report Item", buildReportItemPanel());
        tabs.addTab("Returned Items History", returnedHistoryPanel);
        tabs.addTab("Users Directory", buildUsersPanel());

        root.add(header, BorderLayout.NORTH);
        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);
    }

    private JPanel buildSubmissionsPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        topBar.setOpaque(false);
        topBar.add(new JLabel("Submission Status:"));
        topBar.add(submissionStatusFilterBox);

        JButton filterBtn = new JButton("Apply Filter");
        UITheme.styleSecondaryButton(filterBtn);
        filterBtn.addActionListener(e -> refreshSubmissionsTable());
        topBar.add(filterBtn);

        UITheme.configureTable(submissionsTable);
        submissionsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateSelectedSubmissionPreview();
            }
        });

        submissionDetailsArea.setEditable(false);
        submissionDetailsArea.setLineWrap(true);
        submissionDetailsArea.setWrapStyleWord(true);
        submissionDetailsArea.setFont(UITheme.BODY_FONT);
        submissionDetailsArea.setText("Select a finder submission above to inspect details and evidence photos.");

        JPanel evidenceContainer = new JPanel(new BorderLayout(0, 6));
        evidenceContainer.setOpaque(false);
        evidenceContainer.add(new JScrollPane(submissionDetailsArea), BorderLayout.CENTER);
        JScrollPane galleryScroll = new JScrollPane(submissionEvidenceGallery);
        galleryScroll.setPreferredSize(new Dimension(500, 150));
        evidenceContainer.add(galleryScroll, BorderLayout.SOUTH);

        JButton inspectOriginalBtn = new JButton("Open Original LOST Item");
        UITheme.styleSecondaryButton(inspectOriginalBtn);
        inspectOriginalBtn.addActionListener(e -> {
            int row = submissionsTable.getSelectedRow();
            if (row < 0) {
                UITheme.showError(this, "Please select a finder submission first.");
                return;
            }
            int itemId = (Integer) submissionsTableModel.getValueAt(row, 1);
            openItemDetailsById(itemId);
        });

        JButton approveBtn = new JButton("Approve Finder Submission");
        UITheme.styleSuccessButton(approveBtn);
        approveBtn.addActionListener(e -> handleApproveSubmission());

        JButton rejectBtn = new JButton("Reject Finder Submission");
        UITheme.styleDangerButton(rejectBtn);
        rejectBtn.addActionListener(e -> handleRejectSubmission());

        JButton refreshBtn = new JButton("Refresh");
        UITheme.styleSecondaryButton(refreshBtn);
        refreshBtn.addActionListener(e -> refreshAllData());

        JPanel actionBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actionBar.setOpaque(false);
        actionBar.add(refreshBtn);
        actionBar.add(inspectOriginalBtn);
        actionBar.add(rejectBtn);
        actionBar.add(approveBtn);

        JPanel bottomPanel = new JPanel(new BorderLayout(0, 8));
        bottomPanel.setOpaque(false);
        bottomPanel.add(evidenceContainer, BorderLayout.CENTER);
        bottomPanel.add(actionBar, BorderLayout.SOUTH);

        panel.add(topBar, BorderLayout.NORTH);
        panel.add(new JScrollPane(submissionsTable), BorderLayout.CENTER);
        panel.add(bottomPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildFoundQueuePanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        UITheme.configureTable(foundQueueTable);

        JButton viewBtn = new JButton("View Full History & Photos");
        UITheme.styleSecondaryButton(viewBtn);
        viewBtn.addActionListener(e -> {
            int row = foundQueueTable.getSelectedRow();
            if (row < 0) {
                UITheme.showError(this, "Please select an item first.");
                return;
            }
            openItemDetailsById((Integer) foundQueueTableModel.getValueAt(row, 0));
        });

        JButton completeReturnBtn = new JButton("Complete Return (Mark RETURNED)");
        UITheme.styleSuccessButton(completeReturnBtn);
        completeReturnBtn.addActionListener(e -> handleMarkReturnedFromTable(foundQueueTable, foundQueueTableModel));

        JButton refreshBtn = new JButton("Refresh");
        UITheme.styleSecondaryButton(refreshBtn);
        refreshBtn.addActionListener(e -> refreshAllData());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshBtn);
        actions.add(viewBtn);
        actions.add(completeReturnBtn);

        panel.add(new JScrollPane(foundQueueTable), BorderLayout.CENTER);
        panel.add(actions, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildClaimsPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        topBar.setOpaque(false);
        topBar.add(new JLabel("Claim Status:"));
        topBar.add(claimStatusFilterBox);

        JButton filterButton = new JButton("Apply Filter");
        UITheme.styleSecondaryButton(filterButton);
        filterButton.addActionListener(e -> refreshClaimsTable());
        topBar.add(filterButton);

        UITheme.configureTable(claimsTable);

        JButton viewItemBtn = new JButton("View Item & Photos");
        UITheme.styleSecondaryButton(viewItemBtn);
        viewItemBtn.addActionListener(e -> {
            int row = claimsTable.getSelectedRow();
            if (row < 0) {
                UITheme.showError(this, "Please select a claim first.");
                return;
            }
            openItemDetailsById((Integer) claimsTableModel.getValueAt(row, 1));
        });

        JButton approveButton = new JButton("Approve Claim");
        UITheme.styleSuccessButton(approveButton);
        approveButton.addActionListener(e -> handleApproveClaim());

        JButton rejectButton = new JButton("Reject Claim");
        UITheme.styleDangerButton(rejectButton);
        rejectButton.addActionListener(e -> handleRejectClaim());

        JButton refreshButton = new JButton("Refresh");
        UITheme.styleSecondaryButton(refreshButton);
        refreshButton.addActionListener(e -> refreshAllData());

        JPanel actionBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actionBar.setOpaque(false);
        actionBar.add(refreshButton);
        actionBar.add(viewItemBtn);
        actionBar.add(rejectButton);
        actionBar.add(approveButton);

        panel.add(topBar, BorderLayout.NORTH);
        panel.add(new JScrollPane(claimsTable), BorderLayout.CENTER);
        panel.add(actionBar, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildItemsPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        filterBar.setOpaque(false);
        filterBar.add(new JLabel("Keyword:"));
        filterBar.add(itemSearchField);
        filterBar.add(new JLabel("Type:"));
        filterBar.add(itemTypeFilterBox);
        filterBar.add(new JLabel("Status:"));
        filterBar.add(itemStatusFilterBox);

        JButton searchButton = new JButton("Search");
        UITheme.stylePrimaryButton(searchButton);
        searchButton.addActionListener(e -> refreshItemsTable());

        JButton resetButton = new JButton("Reset");
        UITheme.styleSecondaryButton(resetButton);
        resetButton.addActionListener(e -> {
            itemSearchField.setText("");
            itemTypeFilterBox.setSelectedIndex(0);
            itemStatusFilterBox.setSelectedIndex(0);
            refreshItemsTable();
        });

        JButton historyButton = new JButton("RETURNED ITEMS HISTORY");
        UITheme.styleSecondaryButton(historyButton);
        historyButton.setFont(UITheme.SECTION_FONT);
        historyButton.addActionListener(e -> tabs.setSelectedComponent(returnedHistoryPanel));

        filterBar.add(searchButton);
        filterBar.add(resetButton);
        filterBar.add(historyButton);

        UITheme.configureTable(itemsTable);

        JButton viewDetailsButton = new JButton("View History & Photos");
        UITheme.styleSecondaryButton(viewDetailsButton);
        viewDetailsButton.addActionListener(e -> {
            int row = itemsTable.getSelectedRow();
            if (row < 0) {
                UITheme.showError(this, "Please select an item first.");
                return;
            }
            openItemDetailsById((Integer) itemsTableModel.getValueAt(row, 0));
        });

        JButton markReturnedButton = new JButton("Mark as Returned");
        UITheme.styleSuccessButton(markReturnedButton);
        markReturnedButton.addActionListener(e -> handleMarkReturnedFromTable(itemsTable, itemsTableModel));

        JButton deleteItemButton = new JButton("Delete Item");
        UITheme.styleDangerButton(deleteItemButton);
        deleteItemButton.addActionListener(e -> handleDeleteItem());

        JPanel actionBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actionBar.setOpaque(false);
        actionBar.add(viewDetailsButton);
        actionBar.add(deleteItemButton);
        actionBar.add(markReturnedButton);

        panel.add(filterBar, BorderLayout.NORTH);
        panel.add(new JScrollPane(itemsTable), BorderLayout.CENTER);
        panel.add(actionBar, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildReportItemPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(7, 8, 7, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        reportCategoryBox.setEditable(true);
        reportDescriptionArea.setLineWrap(true);
        reportDescriptionArea.setWrapStyleWord(true);
        reportDescriptionArea.setFont(UITheme.BODY_FONT);

        UITheme.addFormRow(panel, gbc, 0, "Item Name *:", reportNameField);
        UITheme.addFormRow(panel, gbc, 1, "Report Type *:", reportTypeBox);
        UITheme.addFormRow(panel, gbc, 2, "Category *:", reportCategoryBox);
        UITheme.addFormRow(panel, gbc, 3, "Campus Location *:", reportLocationField);

        gbc.gridx = 0;
        gbc.gridy = 4;
        gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        panel.add(new JLabel("Description *:"), gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.weighty = 1.0;
        gbc.fill = GridBagConstraints.BOTH;
        panel.add(new JScrollPane(reportDescriptionArea), gbc);

        gbc.gridx = 0;
        gbc.gridy = 5;
        gbc.weightx = 0;
        gbc.weighty = 0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(new JLabel("Photographs (optional):"), gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        panel.add(reportPhotoPicker, gbc);

        JButton clearButton = new JButton("Clear");
        UITheme.styleSecondaryButton(clearButton);
        clearButton.addActionListener(e -> clearReportForm());

        JButton submitButton = new JButton("Submit Report");
        UITheme.stylePrimaryButton(submitButton);
        submitButton.addActionListener(e -> handleReportItem());

        JPanel buttonRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttonRow.setOpaque(false);
        buttonRow.add(clearButton);
        buttonRow.add(submitButton);

        gbc.gridx = 1;
        gbc.gridy = 6;
        gbc.weighty = 0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(buttonRow, gbc);

        return panel;
    }

    private JPanel buildUsersPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        UITheme.configureTable(usersTable);

        JButton refreshButton = new JButton("Refresh");
        UITheme.styleSecondaryButton(refreshButton);
        refreshButton.addActionListener(e -> refreshUsersTable());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.setOpaque(false);
        actions.add(refreshButton);

        panel.add(new JScrollPane(usersTable), BorderLayout.CENTER);
        panel.add(actions, BorderLayout.SOUTH);
        return panel;
    }

    private void refreshAllData() {
        refreshSubmissionsTable();
        refreshFoundQueueTable();
        refreshClaimsTable();
        refreshItemsTable();
        returnedHistoryPanel.refreshData();
        refreshUsersTable();
        refreshNotificationBadge();
    }

    private void refreshNotificationBadge() {
        try {
            int unread = notificationService.getUnreadCount(currentAdmin);
            notificationsButton.setText("Notifications (" + unread + ")");
        } catch (ServiceException ignored) {
            notificationsButton.setText("Notifications");
        }
    }

    private void refreshSubmissionsTable() {
        String selected = (String) submissionStatusFilterBox.getSelectedItem();
        SubmissionStatus filter = (selected == null || FILTER_ALL.equals(selected))
                ? null : SubmissionStatus.valueOf(selected);

        try {
            List<FoundItemSubmission> submissions = foundSubmissionService.getSubmissions(currentAdmin, filter);
            Map<Integer, Item> itemIndex = buildItemIndex();
            Map<Integer, User> userIndex = buildUserIndex();

            submissionsTableModel.setRowCount(0);
            Map<Integer, FoundItemSubmission> index = new HashMap<>();
            for (FoundItemSubmission sub : submissions) {
                index.put(sub.getSubmissionId(), sub);
                Item item = itemIndex.get(sub.getItemId());
                User reporter = item != null ? userIndex.get(item.getUserId()) : null;
                User finder = userIndex.get(sub.getFinderUserId());

                submissionsTableModel.addRow(new Object[]{
                        sub.getSubmissionId(),
                        sub.getItemId(),
                        item != null ? item.getItemName() : "Item #" + sub.getItemId(),
                        reporter != null ? reporter.getName() + " (#" + reporter.getUserId() + ")" : "-",
                        finder != null ? finder.getName() + " (#" + finder.getUserId() + ")" : "User #" + sub.getFinderUserId(),
                        sub.getFoundLocation(),
                        sub.getFoundAt(),
                        sub.getSubmissionStatus()
                });
            }
            submissionIndex = index;
            submissionDetailsArea.setText("Select a finder submission above to inspect details and evidence photos.");
            submissionEvidenceGallery.setPhotos(List.of());
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void updateSelectedSubmissionPreview() {
        int row = submissionsTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        int submissionId = (Integer) submissionsTableModel.getValueAt(row, 0);
        FoundItemSubmission sub = submissionIndex.get(submissionId);
        if (sub == null) {
            return;
        }

        try {
            Item item = itemService.getItemById(sub.getItemId());
            String reporterLabel = authService.getUserDisplayLabel(item.getUserId());
            String finderLabel = authService.getUserDisplayLabel(sub.getFinderUserId());

            StringBuilder sb = new StringBuilder();
            sb.append("Submission #").append(sub.getSubmissionId())
                    .append(" [").append(sub.getSubmissionStatus()).append("] for Item #")
                    .append(item.getItemId()).append(" (").append(item.getItemName()).append(")\n");
            sb.append("Original Reporter: ").append(reporterLabel)
                    .append(" | Finder: ").append(finderLabel)
                    .append(" | Contact: ").append(sub.getContactInfo() != null ? sub.getContactInfo() : "-")
                    .append('\n');
            sb.append("Found Location: ").append(sub.getFoundLocation())
                    .append(" | Found At: ").append(sub.getFoundAt()).append('\n');
            sb.append("Finder Notes: ").append(sub.getNotes());
            if (sub.getAdminMessage() != null) {
                sb.append(" | Admin Msg: ").append(sub.getAdminMessage());
            }
            if (sub.getRejectionReason() != null) {
                sb.append(" | Rejection Reason: ").append(sub.getRejectionReason());
            }
            submissionDetailsArea.setText(sb.toString());

            List<ItemPhoto> evidence = photoService.getSubmissionPhotos(sub.getSubmissionId());
            submissionEvidenceGallery.setPhotos(evidence);
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void refreshFoundQueueTable() {
        try {
            List<Item> foundItems = itemService.searchItems(null, null, ItemStatus.FOUND);
            Map<Integer, User> userIndex = buildUserIndex();
            foundQueueTableModel.setRowCount(0);
            for (Item item : foundItems) {
                User reporter = userIndex.get(item.getUserId());
                User finder = item.getFoundByUserId() != null ? userIndex.get(item.getFoundByUserId()) : null;
                Optional<Claim> approvedClaim = claimService.getApprovedClaimForItem(item.getItemId());
                String claimLabel = approvedClaim.isPresent()
                        ? "Claim #" + approvedClaim.get().getClaimId()
                                + " (" + authService.getUserDisplayLabel(approvedClaim.get().getClaimantId()) + ")"
                        : "None";

                foundQueueTableModel.addRow(new Object[]{
                        item.getItemId(),
                        item.getItemName(),
                        reporter != null ? reporter.getName() + " (#" + reporter.getUserId() + ")" : "User #" + item.getUserId(),
                        finder != null ? finder.getName() + " (#" + finder.getUserId() + ")" : "-",
                        item.getFoundLocation() != null ? item.getFoundLocation() : "-",
                        item.getFoundAt(),
                        claimLabel
                });
            }
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void refreshClaimsTable() {
        String selected = (String) claimStatusFilterBox.getSelectedItem();
        ClaimStatus filter = (selected == null || FILTER_ALL.equals(selected))
                ? null : ClaimStatus.valueOf(selected);

        try {
            List<Claim> claims = claimService.getClaimsByStatus(filter);
            Map<Integer, Item> itemIndex = buildItemIndex();
            Map<Integer, User> userIndex = buildUserIndex();

            claimsTableModel.setRowCount(0);
            for (Claim claim : claims) {
                Item item = itemIndex.get(claim.getItemId());
                User claimant = userIndex.get(claim.getClaimantId());
                String itemName = item != null ? item.getItemName() : "Item #" + claim.getItemId();
                String claimantLabel = claimant != null
                        ? claimant.getName() + " (#" + claimant.getUserId() + ")"
                        : "User #" + claim.getClaimantId();

                claimsTableModel.addRow(new Object[]{
                        claim.getClaimId(),
                        claim.getItemId(),
                        itemName,
                        claimantLabel,
                        claim.getClaimDate(),
                        claim.getClaimStatus()
                });
            }
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void refreshItemsTable() {
        String keyword = itemSearchField.getText();
        String typeSelected = (String) itemTypeFilterBox.getSelectedItem();
        String statusSelected = (String) itemStatusFilterBox.getSelectedItem();

        ItemType typeFilter = (typeSelected == null || FILTER_ALL.equals(typeSelected))
                ? null : ItemType.valueOf(typeSelected);
        ItemStatus statusFilter = (statusSelected == null || FILTER_ALL.equals(statusSelected))
                ? null : ItemStatus.valueOf(statusSelected);

        try {
            List<Item> items = itemService.searchItems(keyword, typeFilter, statusFilter);
            Map<Integer, User> userIndex = buildUserIndex();

            itemsTableModel.setRowCount(0);
            for (Item item : items) {
                User reporter = userIndex.get(item.getUserId());
                String reporterLabel = reporter != null
                        ? reporter.getName() + " (#" + reporter.getUserId() + ")"
                        : "User #" + item.getUserId();

                itemsTableModel.addRow(new Object[]{
                        item.getItemId(),
                        item.getItemName(),
                        item.getItemType(),
                        item.getCategory(),
                        item.getLocation(),
                        item.getDisplayStatus(),
                        item.getReportDate(),
                        reporterLabel
                });
            }
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void refreshUsersTable() {
        try {
            List<User> users = authService.getAllUsers(currentAdmin);
            usersTableModel.setRowCount(0);
            for (User user : users) {
                usersTableModel.addRow(new Object[]{
                        user.getUserId(),
                        user.getName(),
                        user.getEmail(),
                        user.getRole(),
                        user.getCreatedAt()
                });
            }
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void handleApproveSubmission() {
        int row = submissionsTable.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select a pending finder submission first.");
            return;
        }
        int submissionId = (Integer) submissionsTableModel.getValueAt(row, 0);
        if (!UITheme.confirm(
                this,
                "Approve Finder Submission",
                "Approve Finder Submission #" + submissionId + "?\n"
                        + "This transitions the existing item to FOUND — Awaiting Return and notifies the reporter, finder, and any approved claimant.")) {
            return;
        }

        try {
            foundSubmissionService.approveSubmission(currentAdmin, submissionId);
            UITheme.showInfo(this, "Finder submission #" + submissionId + " approved. Item is now FOUND — Awaiting Return.");
            refreshAllData();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void handleRejectSubmission() {
        int row = submissionsTable.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select a pending finder submission first.");
            return;
        }
        int submissionId = (Integer) submissionsTableModel.getValueAt(row, 0);
        String reason = JOptionPane.showInputDialog(
                this,
                "Optional rejection reason for Finder Submission #" + submissionId + ":",
                "Reject Finder Submission",
                JOptionPane.QUESTION_MESSAGE);
        if (reason == null) {
            return;
        }

        try {
            foundSubmissionService.rejectSubmission(currentAdmin, submissionId, reason);
            UITheme.showInfo(this, "Finder submission #" + submissionId + " rejected.");
            refreshAllData();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void handleApproveClaim() {
        int row = claimsTable.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select a claim to approve.");
            return;
        }
        int claimId = (Integer) claimsTableModel.getValueAt(row, 0);
        if (!UITheme.confirm(
                this,
                "Approve Claim",
                "Approve Claim #" + claimId + "? Competing pending claims for the item will be rejected.")) {
            return;
        }

        try {
            claimService.approveClaim(currentAdmin, claimId);
            UITheme.showInfo(this, "Claim #" + claimId + " approved.");
            refreshAllData();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void handleRejectClaim() {
        int row = claimsTable.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select a claim to reject.");
            return;
        }
        int claimId = (Integer) claimsTableModel.getValueAt(row, 0);
        if (!UITheme.confirm(this, "Reject Claim", "Reject Claim #" + claimId + "?")) {
            return;
        }

        try {
            claimService.rejectClaim(currentAdmin, claimId);
            UITheme.showInfo(this, "Claim #" + claimId + " rejected.");
            refreshAllData();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void handleMarkReturnedFromTable(JTable table, DefaultTableModel model) {
        int row = table.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select an item to mark as RETURNED.");
            return;
        }
        int itemId = (Integer) model.getValueAt(row, 0);
        String notes = JOptionPane.showInputDialog(
                this,
                "Optional return notes for Item #" + itemId + " (e.g., handover ID verified):",
                "Complete Item Return",
                JOptionPane.QUESTION_MESSAGE);
        if (notes == null) {
            return;
        }

        try {
            itemService.markItemReturned(currentAdmin, itemId, notes);
            UITheme.showInfo(this, "Item #" + itemId + " marked as RETURNED and archived in Returned Items History.");
            refreshAllData();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void handleDeleteItem() {
        int row = itemsTable.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select an item to delete.");
            return;
        }
        int itemId = (Integer) itemsTableModel.getValueAt(row, 0);
        if (!UITheme.confirm(this, "Delete Item", "Delete Item #" + itemId + "?")) {
            return;
        }

        try {
            itemService.deleteItem(currentAdmin, itemId);
            UITheme.showInfo(this, "Item #" + itemId + " deleted.");
            refreshAllData();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void handleReportItem() {
        String name = reportNameField.getText();
        ItemType type = (ItemType) reportTypeBox.getSelectedItem();
        Object categoryObj = reportCategoryBox.getSelectedItem();
        String category = categoryObj != null ? categoryObj.toString() : "";
        String location = reportLocationField.getText();
        String description = reportDescriptionArea.getText();

        try {
            Item saved = itemService.reportItemWithPhotos(
                    currentAdmin,
                    name,
                    description,
                    category,
                    location,
                    type,
                    reportPhotoPicker.getSelectedFiles());
            UITheme.showInfo(this, "Reported item #" + saved.getItemId() + " (" + saved.getItemName() + ").");
            clearReportForm();
            refreshAllData();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void openItemDetailsById(int itemId) {
        try {
            ItemDetailsDialog dialog = new ItemDetailsDialog(
                    this,
                    currentAdmin,
                    itemId,
                    authService,
                    itemService,
                    claimService,
                    foundSubmissionService,
                    photoService,
                    false);
            dialog.setVisible(true);
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void openNotificationsDialog() {
        NotificationsDialog dialog = new NotificationsDialog(
                this,
                currentAdmin,
                notificationService,
                authService,
                itemService,
                claimService,
                foundSubmissionService,
                photoService,
                false);
        dialog.setVisible(true);
        refreshAllData();
    }

    private Map<Integer, Item> buildItemIndex() throws ServiceException {
        Map<Integer, Item> map = new HashMap<>();
        for (Item item : itemService.getAllItems()) {
            map.put(item.getItemId(), item);
        }
        return map;
    }

    private Map<Integer, User> buildUserIndex() throws ServiceException {
        Map<Integer, User> map = new HashMap<>();
        for (User user : authService.getAllUsers(currentAdmin)) {
            map.put(user.getUserId(), user);
        }
        return map;
    }

    private void clearReportForm() {
        reportNameField.setText("");
        reportTypeBox.setSelectedIndex(0);
        reportCategoryBox.setSelectedIndex(0);
        reportLocationField.setText("");
        reportDescriptionArea.setText("");
        reportPhotoPicker.clear();
    }

    private void handleLogout() {
        new LoginFrame(
                authService,
                itemService,
                claimService,
                foundSubmissionService,
                photoService,
                notificationService).setVisible(true);
        dispose();
    }
}
