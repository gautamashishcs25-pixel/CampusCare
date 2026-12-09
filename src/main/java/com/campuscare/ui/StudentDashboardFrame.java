package com.campuscare.ui;

import com.campuscare.model.Claim;
import com.campuscare.model.Item;
import com.campuscare.model.ItemStatus;
import com.campuscare.model.ItemType;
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
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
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

/**
 * Student workspace allowing students to browse listings, respond to LOST reports with
 * "I FOUND THIS ITEM", upload/view photos, submit ownership claims, view in-app notifications,
 * and open Returned Items History.
 */
public final class StudentDashboardFrame extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final String FILTER_ALL = "ALL";

    private final transient User currentUser;
    private final transient AuthService authService;
    private final transient ItemService itemService;
    private final transient ClaimService claimService;
    private final transient FoundSubmissionService foundSubmissionService;
    private final transient PhotoService photoService;
    private final transient NotificationService notificationService;

    private final JButton notificationsButton = new JButton("Notifications (0)");
    private final JTextField searchField = new JTextField(16);
    private final JComboBox<String> typeFilterBox = new JComboBox<>(new String[]{FILTER_ALL, "LOST", "FOUND"});
    private final JComboBox<String> statusFilterBox =
            new JComboBox<>(new String[]{FILTER_ALL, "OPEN", "FOUND", "CLAIMED", "RETURNED"});

    private final DefaultTableModel browseTableModel = UITheme.createReadOnlyTableModel(
            "Item ID", "Name", "Orig. Type", "Category", "Location", "Status", "Report Date", "Reporter ID");
    private final JTable browseTable = new JTable(browseTableModel);
    private final JTextArea itemDetailsArea = new JTextArea(3, 40);

    private final DefaultTableModel myItemsTableModel = UITheme.createReadOnlyTableModel(
            "Item ID", "Name", "Orig. Type", "Category", "Location", "Status", "Report Date");
    private final JTable myItemsTable = new JTable(myItemsTableModel);

    private final DefaultTableModel myClaimsTableModel = UITheme.createReadOnlyTableModel(
            "Claim ID", "Item ID", "Item Name", "Claim Date", "Status");
    private final JTable myClaimsTable = new JTable(myClaimsTableModel);

    private final JTextField reportNameField = new JTextField(24);
    private final JComboBox<ItemType> reportTypeBox = new JComboBox<>(ItemType.values());
    private final JComboBox<String> reportCategoryBox = new JComboBox<>(UITheme.DEFAULT_ITEM_CATEGORIES);
    private final JTextField reportLocationField = new JTextField(24);
    private final JTextArea reportDescriptionArea = new JTextArea(4, 24);
    private final PhotoPickerPanel reportPhotoPicker;

    private transient Map<Integer, Item> browseItemIndex = new HashMap<>();

    /**
     * Constructs the student dashboard window.
     */
    public StudentDashboardFrame(
            User currentUser,
            AuthService authService,
            ItemService itemService,
            ClaimService claimService,
            FoundSubmissionService foundSubmissionService,
            PhotoService photoService,
            NotificationService notificationService) {
        this.currentUser = Objects.requireNonNull(currentUser, "Current user must not be null");
        this.authService = Objects.requireNonNull(authService, "AuthService must not be null");
        this.itemService = Objects.requireNonNull(itemService, "ItemService must not be null");
        this.claimService = Objects.requireNonNull(claimService, "ClaimService must not be null");
        this.foundSubmissionService =
                Objects.requireNonNull(foundSubmissionService, "FoundSubmissionService must not be null");
        this.photoService = Objects.requireNonNull(photoService, "PhotoService must not be null");
        this.notificationService =
                Objects.requireNonNull(notificationService, "NotificationService must not be null");
        this.reportPhotoPicker = new PhotoPickerPanel(photoService);

        setTitle("CampusCare — Student Dashboard");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1040, 680));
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
                "Student Dashboard",
                "Signed in as " + currentUser.getName() + " (" + currentUser.getEmail() + ")",
                notificationsButton,
                logoutButton);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UITheme.SECTION_FONT);
        tabs.setBorder(BorderFactory.createEmptyBorder(12, 14, 14, 14));
        tabs.addTab("Lost & Found Listings", buildBrowsePanel());
        tabs.addTab("Report Lost / Found Item", buildReportItemPanel());
        tabs.addTab("My Reported Items", buildMyItemsPanel());
        tabs.addTab("My Claims", buildMyClaimsPanel());

        root.add(header, BorderLayout.NORTH);
        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);
    }

    private JPanel buildBrowsePanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        filterBar.setOpaque(false);
        filterBar.add(new JLabel("Keyword:"));
        filterBar.add(searchField);
        filterBar.add(new JLabel("Type:"));
        filterBar.add(typeFilterBox);
        filterBar.add(new JLabel("Status:"));
        filterBar.add(statusFilterBox);

        JButton searchButton = new JButton("Search");
        UITheme.stylePrimaryButton(searchButton);
        searchButton.addActionListener(e -> refreshBrowseTable());

        JButton resetButton = new JButton("Reset");
        UITheme.styleSecondaryButton(resetButton);
        resetButton.addActionListener(e -> {
            searchField.setText("");
            typeFilterBox.setSelectedIndex(0);
            statusFilterBox.setSelectedIndex(0);
            refreshBrowseTable();
        });

        JButton historyButton = new JButton("RETURNED ITEMS HISTORY");
        UITheme.styleSecondaryButton(historyButton);
        historyButton.setFont(UITheme.SECTION_FONT);
        historyButton.addActionListener(e -> openReturnedHistoryDialog());

        filterBar.add(searchButton);
        filterBar.add(resetButton);
        filterBar.add(historyButton);

        UITheme.configureTable(browseTable);
        browseTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateSelectedBrowseDetails();
            }
        });

        itemDetailsArea.setEditable(false);
        itemDetailsArea.setLineWrap(true);
        itemDetailsArea.setWrapStyleWord(true);
        itemDetailsArea.setFont(UITheme.BODY_FONT);
        itemDetailsArea.setText("Select an item above to view details, photos, or submit a found/claim report.");

        JButton viewDetailsButton = new JButton("View Details & Photos");
        UITheme.styleSecondaryButton(viewDetailsButton);
        viewDetailsButton.addActionListener(e -> openSelectedItemDetails(browseTable, browseTableModel, true));

        JButton foundThisButton = new JButton("I FOUND THIS ITEM");
        UITheme.styleSuccessButton(foundThisButton);
        foundThisButton.addActionListener(e -> handleIFoundSelectedItem());

        JButton claimButton = new JButton("Submit Ownership Claim");
        UITheme.stylePrimaryButton(claimButton);
        claimButton.addActionListener(e -> handleSubmitClaim());

        JPanel bottomPanel = new JPanel(new BorderLayout(0, 8));
        bottomPanel.setOpaque(false);
        bottomPanel.add(new JScrollPane(itemDetailsArea), BorderLayout.CENTER);

        JPanel actionBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actionBar.setOpaque(false);
        actionBar.add(viewDetailsButton);
        actionBar.add(foundThisButton);
        actionBar.add(claimButton);
        bottomPanel.add(actionBar, BorderLayout.SOUTH);

        panel.add(filterBar, BorderLayout.NORTH);
        panel.add(new JScrollPane(browseTable), BorderLayout.CENTER);
        panel.add(bottomPanel, BorderLayout.SOUTH);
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

    private JPanel buildMyItemsPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        UITheme.configureTable(myItemsTable);

        JButton viewButton = new JButton("View Details & Photos");
        UITheme.stylePrimaryButton(viewButton);
        viewButton.addActionListener(e -> openSelectedItemDetails(myItemsTable, myItemsTableModel, false));

        JButton refreshButton = new JButton("Refresh");
        UITheme.styleSecondaryButton(refreshButton);
        refreshButton.addActionListener(e -> refreshMyItemsTable());

        JButton deleteButton = new JButton("Delete Selected Open Item");
        UITheme.styleDangerButton(deleteButton);
        deleteButton.addActionListener(e -> handleDeleteMyItem());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshButton);
        actions.add(viewButton);
        actions.add(deleteButton);

        panel.add(new JScrollPane(myItemsTable), BorderLayout.CENTER);
        panel.add(actions, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildMyClaimsPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        UITheme.configureTable(myClaimsTable);

        JButton viewItemButton = new JButton("View Item & Photos");
        UITheme.stylePrimaryButton(viewItemButton);
        viewItemButton.addActionListener(e -> {
            int row = myClaimsTable.getSelectedRow();
            if (row < 0) {
                UITheme.showError(this, "Please select a claim first.");
                return;
            }
            int itemId = (Integer) myClaimsTableModel.getValueAt(row, 1);
            openItemDetailsById(itemId, false);
        });

        JButton refreshButton = new JButton("Refresh");
        UITheme.styleSecondaryButton(refreshButton);
        refreshButton.addActionListener(e -> refreshMyClaimsTable());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshButton);
        actions.add(viewItemButton);

        panel.add(new JScrollPane(myClaimsTable), BorderLayout.CENTER);
        panel.add(actions, BorderLayout.SOUTH);
        return panel;
    }

    private void refreshAllData() {
        refreshBrowseTable();
        refreshMyItemsTable();
        refreshMyClaimsTable();
        refreshNotificationBadge();
    }

    private void refreshNotificationBadge() {
        try {
            int unread = notificationService.getUnreadCount(currentUser);
            notificationsButton.setText("Notifications (" + unread + ")");
        } catch (ServiceException ignored) {
            notificationsButton.setText("Notifications");
        }
    }

    private void refreshBrowseTable() {
        String keyword = searchField.getText();
        String typeSelected = (String) typeFilterBox.getSelectedItem();
        String statusSelected = (String) statusFilterBox.getSelectedItem();

        ItemType typeFilter = (typeSelected == null || FILTER_ALL.equals(typeSelected))
                ? null : ItemType.valueOf(typeSelected);
        ItemStatus statusFilter = (statusSelected == null || FILTER_ALL.equals(statusSelected))
                ? null : ItemStatus.valueOf(statusSelected);

        try {
            List<Item> items = itemService.searchItems(keyword, typeFilter, statusFilter);
            browseTableModel.setRowCount(0);
            Map<Integer, Item> index = new HashMap<>();
            for (Item item : items) {
                index.put(item.getItemId(), item);
                browseTableModel.addRow(new Object[]{
                        item.getItemId(),
                        item.getItemName(),
                        item.getItemType(),
                        item.getCategory(),
                        item.getLocation(),
                        item.getDisplayStatus(),
                        item.getReportDate(),
                        item.getUserId()
                });
            }
            browseItemIndex = index;
            itemDetailsArea.setText("Select an item above to view details, photos, or submit a found/claim report.");
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void refreshMyItemsTable() {
        try {
            List<Item> items = itemService.getItemsByReporter(currentUser.getUserId());
            myItemsTableModel.setRowCount(0);
            for (Item item : items) {
                myItemsTableModel.addRow(new Object[]{
                        item.getItemId(),
                        item.getItemName(),
                        item.getItemType(),
                        item.getCategory(),
                        item.getLocation(),
                        item.getDisplayStatus(),
                        item.getReportDate()
                });
            }
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void refreshMyClaimsTable() {
        try {
            List<Claim> claims = claimService.getClaimsByClaimant(currentUser.getUserId());
            Map<Integer, String> itemNames = new HashMap<>();
            for (Item item : itemService.getAllItems()) {
                itemNames.put(item.getItemId(), item.getItemName());
            }

            myClaimsTableModel.setRowCount(0);
            for (Claim claim : claims) {
                myClaimsTableModel.addRow(new Object[]{
                        claim.getClaimId(),
                        claim.getItemId(),
                        itemNames.getOrDefault(claim.getItemId(), "Item #" + claim.getItemId()),
                        claim.getClaimDate(),
                        claim.getClaimStatus()
                });
            }
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void updateSelectedBrowseDetails() {
        int row = browseTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        int itemId = (Integer) browseTableModel.getValueAt(row, 0);
        Item item = browseItemIndex.get(itemId);
        if (item != null) {
            StringBuilder text = new StringBuilder();
            text.append("Item #").append(item.getItemId()).append(" — ").append(item.getItemName())
                    .append(" (Original Report: ").append(item.getItemType())
                    .append(" | Current State: ").append(item.getDisplayStatus()).append(")\n")
                    .append("Location: ").append(item.getLocation())
                    .append(" | Category: ").append(item.getCategory()).append('\n')
                    .append("Description: ").append(item.getDescription());
            if (item.getFoundLocation() != null) {
                text.append("\nFound At: ").append(item.getFoundLocation())
                        .append(" on ").append(item.getFoundAt());
            }
            itemDetailsArea.setText(text.toString());
        }
    }

    private void handleIFoundSelectedItem() {
        int row = browseTable.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select a LOST item listing first.");
            return;
        }
        int itemId = (Integer) browseTableModel.getValueAt(row, 0);
        Item item = browseItemIndex.get(itemId);
        if (item == null) {
            return;
        }
        if (item.getItemType() != ItemType.LOST) {
            UITheme.showError(this, "\"I FOUND THIS ITEM\" only applies to LOST item listings.");
            return;
        }
        if (item.getUserId() == currentUser.getUserId()) {
            UITheme.showError(this, "You cannot submit a finder report for your own lost item listing.");
            return;
        }
        if (item.getFoundByUserId() != null || item.getItemStatus() == ItemStatus.FOUND
                || item.getItemStatus() == ItemStatus.RETURNED) {
            UITheme.showError(
                    this,
                    "This item is already marked " + item.getDisplayStatus() + ".");
            return;
        }

        FoundSubmissionDialog dialog = new FoundSubmissionDialog(
                this, currentUser, item, foundSubmissionService, photoService);
        dialog.setVisible(true);
        if (dialog.isSubmitted()) {
            refreshAllData();
        }
    }

    private void handleSubmitClaim() {
        int row = browseTable.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select an item from the table first.");
            return;
        }
        int itemId = (Integer) browseTableModel.getValueAt(row, 0);
        String itemName = String.valueOf(browseTableModel.getValueAt(row, 1));

        if (!UITheme.confirm(
                this,
                "Confirm Claim",
                "Submit an ownership claim for \"" + itemName + "\" (Item #" + itemId + ")?")) {
            return;
        }

        try {
            Claim claim = claimService.submitClaim(currentUser, itemId);
            UITheme.showInfo(this, "Claim #" + claim.getClaimId() + " submitted for administrator review.");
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
                    currentUser,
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

    private void handleDeleteMyItem() {
        int row = myItemsTable.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select one of your reported items first.");
            return;
        }
        int itemId = (Integer) myItemsTableModel.getValueAt(row, 0);
        String itemName = String.valueOf(myItemsTableModel.getValueAt(row, 1));

        if (!UITheme.confirm(
                this,
                "Delete Item",
                "Delete \"" + itemName + "\" (Item #" + itemId + ")?")) {
            return;
        }

        try {
            itemService.deleteItem(currentUser, itemId);
            UITheme.showInfo(this, "Item #" + itemId + " deleted.");
            refreshAllData();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void openSelectedItemDetails(JTable sourceTable, DefaultTableModel model, boolean allowActions) {
        int row = sourceTable.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select an item from the table first.");
            return;
        }
        int itemId = (Integer) model.getValueAt(row, 0);
        openItemDetailsById(itemId, allowActions);
    }

    private void openItemDetailsById(int itemId, boolean allowActions) {
        try {
            ItemDetailsDialog dialog = new ItemDetailsDialog(
                    this,
                    currentUser,
                    itemId,
                    authService,
                    itemService,
                    claimService,
                    foundSubmissionService,
                    photoService,
                    allowActions);
            dialog.setVisible(true);
            if (dialog.isDataChanged()) {
                refreshAllData();
            }
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void openReturnedHistoryDialog() {
        JDialog dialog = new JDialog(this, "Returned Items History", JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new BorderLayout());
        dialog.add(
                new ReturnedHistoryPanel(
                        currentUser,
                        authService,
                        itemService,
                        claimService,
                        foundSubmissionService,
                        photoService),
                BorderLayout.CENTER);
        dialog.setSize(new Dimension(960, 540));
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void openNotificationsDialog() {
        NotificationsDialog dialog = new NotificationsDialog(
                this,
                currentUser,
                notificationService,
                authService,
                itemService,
                claimService,
                foundSubmissionService,
                photoService,
                true);
        dialog.setVisible(true);
        refreshAllData();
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
