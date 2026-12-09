package com.campuscare.ui;

import com.campuscare.model.Claim;
import com.campuscare.model.Item;
import com.campuscare.model.ItemPhoto;
import com.campuscare.model.ItemStatus;
import com.campuscare.model.ItemType;
import com.campuscare.model.User;
import com.campuscare.service.AuthService;
import com.campuscare.service.ClaimService;
import com.campuscare.service.FoundSubmissionService;
import com.campuscare.service.ItemService;
import com.campuscare.service.PhotoService;
import com.campuscare.service.ServiceException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Modal details window displaying complete item metadata, original report details,
 * finder lifecycle info, ownership claim status, return history details, and persistent photos.
 * Optionally exposes student actions ("I FOUND THIS ITEM" and "Submit Ownership Claim").
 */
public final class ItemDetailsDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final transient User viewer;
    private final transient Item item;
    private final transient AuthService authService;
    private final transient ItemService itemService;
    private final transient ClaimService claimService;
    private final transient FoundSubmissionService foundSubmissionService;
    private final transient PhotoService photoService;
    private final boolean allowStudentActions;

    private boolean dataChanged = false;

    /**
     * Constructs an item details and photo inspection dialog.
     */
    public ItemDetailsDialog(
            Window owner,
            User viewer,
            int itemId,
            AuthService authService,
            ItemService itemService,
            ClaimService claimService,
            FoundSubmissionService foundSubmissionService,
            PhotoService photoService,
            boolean allowStudentActions) throws ServiceException {
        super(owner, "Item #" + itemId + " — Full Details & Photographs", ModalityType.APPLICATION_MODAL);
        this.viewer = Objects.requireNonNull(viewer, "Viewer must not be null");
        this.authService = Objects.requireNonNull(authService, "AuthService must not be null");
        this.itemService = Objects.requireNonNull(itemService, "ItemService must not be null");
        this.claimService = Objects.requireNonNull(claimService, "ClaimService must not be null");
        this.foundSubmissionService =
                Objects.requireNonNull(foundSubmissionService, "FoundSubmissionService must not be null");
        this.photoService = Objects.requireNonNull(photoService, "PhotoService must not be null");
        this.allowStudentActions = allowStudentActions;
        this.item = itemService.getItemById(itemId);

        setMinimumSize(new Dimension(740, 620));
        setLocationRelativeTo(owner);
        initLayout();
    }

    /**
     * Returns {@code true} if the user submitted a claim or finder report from this dialog.
     */
    public boolean isDataChanged() {
        return dataChanged;
    }

    private void initLayout() throws ServiceException {
        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(UITheme.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel headerCard = new JPanel(new BorderLayout(0, 4));
        headerCard.setBackground(UITheme.SURFACE);
        headerCard.setBorder(UITheme.createCardBorder());

        JLabel title = new JLabel("Item #" + item.getItemId() + " — " + item.getItemName());
        title.setFont(UITheme.TITLE_FONT);
        title.setForeground(UITheme.PRIMARY);

        JLabel badge = new JLabel(
                "Original Report Type: " + item.getItemType()
                        + "   |   Current State: " + item.getDisplayStatus());
        badge.setFont(UITheme.SECTION_FONT);
        badge.setForeground(UITheme.TEXT_PRIMARY);

        headerCard.add(title, BorderLayout.NORTH);
        headerCard.add(badge, BorderLayout.SOUTH);

        JTextArea detailsArea = new JTextArea(buildDetailsSummary());
        detailsArea.setEditable(false);
        detailsArea.setLineWrap(true);
        detailsArea.setWrapStyleWord(true);
        detailsArea.setFont(UITheme.BODY_FONT);
        detailsArea.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

        PhotoGalleryPanel galleryPanel = new PhotoGalleryPanel();
        List<ItemPhoto> photos = photoService.getAllPhotosForItem(item.getItemId());
        galleryPanel.setPhotos(photos);

        JPanel photoSection = new JPanel(new BorderLayout(0, 6));
        photoSection.setBackground(UITheme.SURFACE);
        photoSection.setBorder(UITheme.createCardBorder());
        JLabel photoHeading = new JLabel("Photographs (" + photos.size() + ")");
        photoHeading.setFont(UITheme.SECTION_FONT);
        photoSection.add(photoHeading, BorderLayout.NORTH);
        photoSection.add(new JScrollPane(galleryPanel), BorderLayout.CENTER);
        photoSection.setPreferredSize(new Dimension(680, 210));

        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setOpaque(false);
        center.add(new JScrollPane(detailsArea), BorderLayout.CENTER);
        center.add(photoSection, BorderLayout.SOUTH);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);

        if (allowStudentActions) {
            boolean canSubmitFound = item.getItemType() == ItemType.LOST
                    && item.getItemStatus() != ItemStatus.RETURNED
                    && item.getFoundByUserId() == null
                    && item.getUserId() != viewer.getUserId();
            if (canSubmitFound) {
                JButton foundButton = new JButton("I FOUND THIS ITEM");
                UITheme.styleSuccessButton(foundButton);
                foundButton.addActionListener(e -> handleIFoundThisItem());
                actions.add(foundButton);
            }

            boolean canClaim = (item.getItemStatus() == ItemStatus.OPEN
                    || item.getItemStatus() == ItemStatus.FOUND)
                    && item.getUserId() != viewer.getUserId();
            if (canClaim) {
                JButton claimButton = new JButton("Submit Ownership Claim");
                UITheme.stylePrimaryButton(claimButton);
                claimButton.addActionListener(e -> handleSubmitClaim());
                actions.add(claimButton);
            }
        }

        JButton closeButton = new JButton("Close");
        UITheme.styleSecondaryButton(closeButton);
        closeButton.addActionListener(e -> dispose());
        actions.add(closeButton);

        root.add(headerCard, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(actions, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private String buildDetailsSummary() throws ServiceException {
        StringBuilder sb = new StringBuilder();
        sb.append("=== ORIGINAL REPORT DETAILS ===\n");
        sb.append("Reporter: ").append(authService.getUserDisplayLabel(item.getUserId())).append('\n');
        sb.append("Original Report Type: ").append(item.getItemType()).append('\n');
        sb.append("Category: ").append(item.getCategory()).append('\n');
        sb.append("Location: ").append(item.getLocation()).append('\n');
        sb.append("Report Date: ").append(item.getReportDate()).append('\n');
        sb.append("Description:\n").append(item.getDescription()).append("\n\n");

        sb.append("=== FINDER LIFECYCLE ===\n");
        if (item.getFoundByUserId() != null) {
            sb.append("Found By: ").append(authService.getUserDisplayLabel(item.getFoundByUserId())).append('\n');
            sb.append("Found Location: ").append(item.getFoundLocation()).append('\n');
            sb.append("Found At: ").append(item.getFoundAt()).append('\n');
            if (item.getFoundApprovedByAdminId() != null) {
                sb.append("Verified By Admin: ")
                        .append(authService.getUserDisplayLabel(item.getFoundApprovedByAdminId()))
                        .append(" at ").append(item.getFoundApprovedAt()).append('\n');
            }
        } else {
            int pendingSubs = (int) foundSubmissionService.getSubmissionsForItem(item.getItemId()).stream()
                    .filter(s -> s.getSubmissionStatus() == com.campuscare.model.SubmissionStatus.PENDING)
                    .count();
            sb.append("No approved finder yet");
            if (pendingSubs > 0) {
                sb.append(" (").append(pendingSubs).append(" pending finder submission(s) awaiting admin review)");
            }
            sb.append(".\n");
        }
        sb.append('\n');

        sb.append("=== OWNERSHIP CLAIM STATUS ===\n");
        Optional<Claim> approvedClaim = claimService.getApprovedClaimForItem(item.getItemId());
        List<Claim> allClaims = claimService.getClaimsByItem(item.getItemId());
        if (approvedClaim.isPresent()) {
            Claim c = approvedClaim.get();
            sb.append("Approved Claim #").append(c.getClaimId())
                    .append(" — Claimant: ").append(authService.getUserDisplayLabel(c.getClaimantId()))
                    .append(" (Submitted: ").append(c.getClaimDate()).append(")\n");
        } else if (allClaims.isEmpty()) {
            sb.append("No ownership claims submitted yet.\n");
        } else {
            sb.append("Total Claims: ").append(allClaims.size()).append(" (no approved claim yet).\n");
        }
        sb.append('\n');

        sb.append("=== RETURN STATUS ===\n");
        if (item.getItemStatus() == ItemStatus.RETURNED) {
            sb.append("Status: RETURNED\n");
            sb.append("Returned At: ").append(item.getReturnedAt()).append('\n');
            if (item.getReturnedByUserId() != null) {
                sb.append("Completed By Admin: ")
                        .append(authService.getUserDisplayLabel(item.getReturnedByUserId())).append('\n');
            }
            sb.append("Return Notes: ")
                    .append(item.getReturnNotes() != null ? item.getReturnNotes() : "None recorded")
                    .append('\n');
        } else {
            sb.append("Current State: ").append(item.getDisplayStatus()).append('\n');
        }
        return sb.toString();
    }

    private void handleIFoundThisItem() {
        FoundSubmissionDialog dialog = new FoundSubmissionDialog(
                this, viewer, item, foundSubmissionService, photoService);
        dialog.setVisible(true);
        if (dialog.isSubmitted()) {
            dataChanged = true;
            dispose();
        }
    }

    private void handleSubmitClaim() {
        if (!UITheme.confirm(
                this,
                "Confirm Claim",
                "Submit an ownership claim for \"" + item.getItemName()
                        + "\" (Item #" + item.getItemId() + ")?")) {
            return;
        }
        try {
            Claim claim = claimService.submitClaim(viewer, item.getItemId());
            dataChanged = true;
            UITheme.showInfo(this, "Ownership claim #" + claim.getClaimId() + " submitted for admin review.");
            dispose();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }
}
