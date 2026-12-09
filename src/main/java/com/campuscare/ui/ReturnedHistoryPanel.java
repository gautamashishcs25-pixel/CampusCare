package com.campuscare.ui;

import com.campuscare.model.Claim;
import com.campuscare.model.Item;
import com.campuscare.model.User;
import com.campuscare.service.AuthService;
import com.campuscare.service.ClaimService;
import com.campuscare.service.FoundSubmissionService;
import com.campuscare.service.ItemService;
import com.campuscare.service.PhotoService;
import com.campuscare.service.ServiceException;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Reusable panel displaying Returned Items History scoped by the user's role
 * (all returned items for administrators; relevant reported/found/claimed items for students).
 */
public final class ReturnedHistoryPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient User currentUser;
    private final transient AuthService authService;
    private final transient ItemService itemService;
    private final transient ClaimService claimService;
    private final transient FoundSubmissionService foundSubmissionService;
    private final transient PhotoService photoService;

    private final JTextField searchField = new JTextField(20);
    private final DefaultTableModel tableModel = UITheme.createReadOnlyTableModel(
            "Item ID", "Name", "Orig. Type", "Reporter", "Finder", "Claimant", "Returned At", "Return Notes");
    private final JTable table = new JTable(tableModel);

    /**
     * Constructs a Returned Items History panel.
     */
    public ReturnedHistoryPanel(
            User currentUser,
            AuthService authService,
            ItemService itemService,
            ClaimService claimService,
            FoundSubmissionService foundSubmissionService,
            PhotoService photoService) {
        this.currentUser = Objects.requireNonNull(currentUser, "Current user must not be null");
        this.authService = Objects.requireNonNull(authService, "AuthService must not be null");
        this.itemService = Objects.requireNonNull(itemService, "ItemService must not be null");
        this.claimService = Objects.requireNonNull(claimService, "ClaimService must not be null");
        this.foundSubmissionService =
                Objects.requireNonNull(foundSubmissionService, "FoundSubmissionService must not be null");
        this.photoService = Objects.requireNonNull(photoService, "PhotoService must not be null");

        setLayout(new BorderLayout(0, 10));
        setBackground(UITheme.SURFACE);
        setBorder(UITheme.createCardBorder());
        initLayout();
        refreshData();
    }

    private void initLayout() {
        JPanel searchBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        searchBar.setOpaque(false);
        searchBar.add(new JLabel("Search Returned Items:"));
        searchBar.add(searchField);

        JButton searchBtn = new JButton("Search");
        UITheme.stylePrimaryButton(searchBtn);
        searchBtn.addActionListener(e -> refreshData());

        JButton resetBtn = new JButton("Reset");
        UITheme.styleSecondaryButton(resetBtn);
        resetBtn.addActionListener(e -> {
            searchField.setText("");
            refreshData();
        });

        searchBar.add(searchBtn);
        searchBar.add(resetBtn);

        UITheme.configureTable(table);

        JButton viewDetailsBtn = new JButton("View Full Record & Photos");
        UITheme.stylePrimaryButton(viewDetailsBtn);
        viewDetailsBtn.addActionListener(e -> openSelectedRecord());

        JButton refreshBtn = new JButton("Refresh");
        UITheme.styleSecondaryButton(refreshBtn);
        refreshBtn.addActionListener(e -> refreshData());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshBtn);
        actions.add(viewDetailsBtn);

        add(searchBar, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(actions, BorderLayout.SOUTH);
    }

    /**
     * Reloads returned items history from the database.
     */
    public void refreshData() {
        try {
            List<Item> items = itemService.getReturnedItemsHistory(currentUser, searchField.getText());
            tableModel.setRowCount(0);
            for (Item item : items) {
                String reporter = authService.getUserDisplayLabel(item.getUserId());
                String finder = item.getFoundByUserId() != null
                        ? authService.getUserDisplayLabel(item.getFoundByUserId())
                        : "-";
                Optional<Claim> approvedClaim = claimService.getApprovedClaimForItem(item.getItemId());
                String claimant = approvedClaim.isPresent()
                        ? authService.getUserDisplayLabel(approvedClaim.get().getClaimantId())
                        : "-";

                tableModel.addRow(new Object[]{
                        item.getItemId(),
                        item.getItemName(),
                        item.getItemType(),
                        reporter,
                        finder,
                        claimant,
                        item.getReturnedAt(),
                        item.getReturnNotes() != null ? item.getReturnNotes() : ""
                });
            }
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void openSelectedRecord() {
        int row = table.getSelectedRow();
        if (row < 0) {
            UITheme.showError(this, "Please select a returned item record first.");
            return;
        }
        int itemId = (Integer) tableModel.getValueAt(row, 0);
        try {
            ItemDetailsDialog dialog = new ItemDetailsDialog(
                    SwingUtilities.getWindowAncestor(this),
                    currentUser,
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
}
