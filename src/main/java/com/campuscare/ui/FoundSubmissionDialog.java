package com.campuscare.ui;

import com.campuscare.model.Item;
import com.campuscare.model.ItemType;
import com.campuscare.model.User;
import com.campuscare.service.FoundSubmissionService;
import com.campuscare.service.PhotoService;
import com.campuscare.service.ServiceException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Objects;

/**
 * Modal form allowing a student to submit a finder report ("I Found This Item")
 * linked to an existing {@link ItemType#LOST} item without creating a duplicate item row.
 */
public final class FoundSubmissionDialog extends JDialog {

    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final transient User finder;
    private final transient Item targetItem;
    private final transient FoundSubmissionService foundSubmissionService;
    private final PhotoPickerPanel photoPickerPanel;

    private final JTextField foundLocationField = new JTextField(24);
    private final JTextField foundDateField = new JTextField(LocalDate.now().toString(), 12);
    private final JTextField foundTimeField =
            new JTextField(LocalTime.now().format(TIME_FORMATTER), 8);
    private final JTextField contactInfoField = new JTextField(24);
    private final JTextArea notesArea = new JTextArea(4, 24);
    private final JTextArea adminMessageArea = new JTextArea(2, 24);

    private boolean submitted = false;

    /**
     * Constructs the finder submission modal dialog.
     */
    public FoundSubmissionDialog(
            Window owner,
            User finder,
            Item targetItem,
            FoundSubmissionService foundSubmissionService,
            PhotoService photoService) {
        super(owner, "I Found This Item — Submit Found Report", ModalityType.APPLICATION_MODAL);
        this.finder = Objects.requireNonNull(finder, "Finder must not be null");
        this.targetItem = Objects.requireNonNull(targetItem, "Target item must not be null");
        this.foundSubmissionService =
                Objects.requireNonNull(foundSubmissionService, "FoundSubmissionService must not be null");
        this.photoPickerPanel = new PhotoPickerPanel(
                Objects.requireNonNull(photoService, "PhotoService must not be null"));

        contactInfoField.setText(finder.getEmail());
        setMinimumSize(new Dimension(620, 620));
        setLocationRelativeTo(owner);
        initLayout();
    }

    /**
     * Returns {@code true} if the finder submission was persisted successfully.
     */
    public boolean isSubmitted() {
        return submitted;
    }

    private void initLayout() {
        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(UITheme.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel itemHeader = new JPanel(new BorderLayout(0, 4));
        itemHeader.setBackground(UITheme.SURFACE);
        itemHeader.setBorder(UITheme.createCardBorder());
        JLabel title = new JLabel(
                "Reporting Found Match for Item #" + targetItem.getItemId() + ": " + targetItem.getItemName());
        title.setFont(UITheme.SECTION_FONT);
        title.setForeground(UITheme.PRIMARY);
        JLabel subtitle = new JLabel(
                "Original Lost Location: " + targetItem.getLocation()
                        + " | Category: " + targetItem.getCategory());
        subtitle.setFont(UITheme.SMALL_FONT);
        subtitle.setForeground(UITheme.TEXT_MUTED);
        itemHeader.add(title, BorderLayout.NORTH);
        itemHeader.add(subtitle, BorderLayout.SOUTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(UITheme.SURFACE);
        form.setBorder(UITheme.createCardBorder());

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        UITheme.addFormRow(form, gbc, 0, "Where Found *:", foundLocationField);

        JPanel dateTimeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        dateTimeRow.setOpaque(false);
        foundDateField.setFont(UITheme.BODY_FONT);
        foundTimeField.setFont(UITheme.BODY_FONT);
        dateTimeRow.add(foundDateField);
        dateTimeRow.add(new JLabel("Time (HH:mm):"));
        dateTimeRow.add(foundTimeField);
        UITheme.addFormRow(form, gbc, 1, "Date Found (YYYY-MM-DD) *:", dateTimeRow);

        UITheme.addFormRow(form, gbc, 2, "Contact Information:", contactInfoField);

        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);
        notesArea.setFont(UITheme.BODY_FONT);
        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        form.add(new JLabel("Details / Observations *:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.weighty = 0.6;
        gbc.fill = GridBagConstraints.BOTH;
        form.add(new JScrollPane(notesArea), gbc);

        adminMessageArea.setLineWrap(true);
        adminMessageArea.setWrapStyleWord(true);
        adminMessageArea.setFont(UITheme.BODY_FONT);
        gbc.gridx = 0;
        gbc.gridy = 4;
        gbc.weightx = 0;
        gbc.weighty = 0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        form.add(new JLabel("Message for Admin (optional):"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.weighty = 0.4;
        gbc.fill = GridBagConstraints.BOTH;
        form.add(new JScrollPane(adminMessageArea), gbc);

        gbc.gridx = 0;
        gbc.gridy = 5;
        gbc.weightx = 0;
        gbc.weighty = 0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        form.add(new JLabel("Evidence Photos (optional):"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        form.add(photoPickerPanel, gbc);

        JButton cancelButton = new JButton("Cancel");
        UITheme.styleSecondaryButton(cancelButton);
        cancelButton.addActionListener(e -> dispose());

        JButton submitButton = new JButton("Submit Found Report");
        UITheme.styleSuccessButton(submitButton);
        submitButton.addActionListener(e -> handleSubmit());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(cancelButton);
        actions.add(submitButton);

        root.add(itemHeader, BorderLayout.NORTH);
        root.add(new JScrollPane(form), BorderLayout.CENTER);
        root.add(actions, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void handleSubmit() {
        LocalDateTime foundAt;
        try {
            LocalDate date = LocalDate.parse(foundDateField.getText().trim());
            LocalTime time = LocalTime.parse(foundTimeField.getText().trim(), TIME_FORMATTER);
            foundAt = LocalDateTime.of(date, time);
        } catch (DateTimeParseException ex) {
            UITheme.showError(this, "Enter date as YYYY-MM-DD and time as HH:mm (24-hour format).");
            return;
        }

        try {
            var submission = foundSubmissionService.submitFoundReport(
                    finder,
                    targetItem.getItemId(),
                    foundLocationField.getText(),
                    foundAt,
                    notesArea.getText(),
                    adminMessageArea.getText(),
                    contactInfoField.getText(),
                    photoPickerPanel.getSelectedFiles());

            submitted = true;
            UITheme.showInfo(
                    this,
                    "Finder submission #" + submission.getSubmissionId()
                            + " submitted for administrator review.\nNo duplicate item record was created.");
            dispose();
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }
}
