package com.campuscare.ui;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;

/**
 * Shared visual theme, typography, table configuration, and dialog helpers
 * for CampusCare Swing screens.
 */
public final class UITheme {

    public static final Color PRIMARY = new Color(33, 94, 168);
    public static final Color PRIMARY_TEXT = Color.WHITE;
    public static final Color SECONDARY_BG = new Color(236, 240, 245);
    public static final Color DANGER = new Color(185, 45, 45);
    public static final Color SUCCESS = new Color(29, 122, 70);
    public static final Color BACKGROUND = new Color(246, 248, 251);
    public static final Color SURFACE = Color.WHITE;
    public static final Color BORDER_COLOR = new Color(214, 220, 229);
    public static final Color TEXT_PRIMARY = new Color(30, 38, 50);
    public static final Color TEXT_MUTED = new Color(96, 108, 124);

    public static final String[] DEFAULT_ITEM_CATEGORIES = {
            "Electronics",
            "Bags & Accessories",
            "ID Cards & Documents",
            "Keys",
            "Books & Stationery",
            "Clothing",
            "Other"
    };

    public static final Font TITLE_FONT = new Font("SansSerif", Font.BOLD, 20);
    public static final Font SECTION_FONT = new Font("SansSerif", Font.BOLD, 14);
    public static final Font BODY_FONT = new Font("SansSerif", Font.PLAIN, 13);
    public static final Font SMALL_FONT = new Font("SansSerif", Font.PLAIN, 12);

    private UITheme() {
        throw new UnsupportedOperationException("UITheme is a utility class.");
    }

    /**
     * Creates a padded card border for Swing form and table containers.
     *
     * @return a compound line + padding border
     */
    public static Border createCardBorder() {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR, 1),
                BorderFactory.createEmptyBorder(14, 16, 14, 16));
    }

    /**
     * Styles a primary action button.
     *
     * @param button the button to style
     */
    public static void stylePrimaryButton(JButton button) {
        button.setBackground(PRIMARY);
        button.setForeground(PRIMARY_TEXT);
        button.setFont(SECTION_FONT);
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
    }

    /**
     * Styles a secondary action button.
     *
     * @param button the button to style
     */
    public static void styleSecondaryButton(JButton button) {
        button.setBackground(SECONDARY_BG);
        button.setForeground(TEXT_PRIMARY);
        button.setFont(BODY_FONT);
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR, 1),
                BorderFactory.createEmptyBorder(7, 14, 7, 14)));
    }

    /**
     * Styles a destructive or rejection action button.
     *
     * @param button the button to style
     */
    public static void styleDangerButton(JButton button) {
        button.setBackground(DANGER);
        button.setForeground(PRIMARY_TEXT);
        button.setFont(SECTION_FONT);
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
    }

    /**
     * Styles a positive confirmation button.
     *
     * @param button the button to style
     */
    public static void styleSuccessButton(JButton button) {
        button.setBackground(SUCCESS);
        button.setForeground(PRIMARY_TEXT);
        button.setFont(SECTION_FONT);
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
    }

    /**
     * Builds a consistent top header bar with title, signed-in user info, and logout button.
     *
     * @param title        dashboard title
     * @param userSubtitle signed-in user details
     * @param logoutButton logout button instance
     * @return configured header panel
     */
    public static JPanel createHeaderPanel(String title, String userSubtitle, JButton logoutButton) {
        return createHeaderPanel(title, userSubtitle, null, logoutButton);
    }

    /**
     * Builds a consistent top header bar with title, signed-in user info, optional
     * notifications button, and logout button.
     *
     * @param title               dashboard title
     * @param userSubtitle        signed-in user details
     * @param notificationsButton optional notifications button (nullable)
     * @param logoutButton        logout button instance
     * @return configured header panel
     */
    public static JPanel createHeaderPanel(
            String title,
            String userSubtitle,
            JButton notificationsButton,
            JButton logoutButton) {
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(PRIMARY);
        header.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));

        JPanel titleBox = new JPanel();
        titleBox.setOpaque(false);
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));

        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(TITLE_FONT);
        titleLabel.setForeground(Color.WHITE);

        JLabel subtitleLabel = new JLabel(userSubtitle);
        subtitleLabel.setFont(SMALL_FONT);
        subtitleLabel.setForeground(new Color(220, 232, 248));

        titleBox.add(titleLabel);
        titleBox.add(Box.createVerticalStrut(2));
        titleBox.add(subtitleLabel);

        styleSecondaryButton(logoutButton);
        JPanel rightBox = new JPanel();
        rightBox.setOpaque(false);
        if (notificationsButton != null) {
            styleSecondaryButton(notificationsButton);
            rightBox.add(notificationsButton);
            rightBox.add(Box.createHorizontalStrut(8));
        }
        rightBox.add(logoutButton);

        header.add(titleBox, BorderLayout.WEST);
        header.add(rightBox, BorderLayout.EAST);
        return header;
    }

    /**
     * Creates a read-only {@link DefaultTableModel} for Swing tables.
     *
     * @param columnNames table column headers
     * @return non-editable table model
     */
    public static DefaultTableModel createReadOnlyTableModel(String... columnNames) {
        return new DefaultTableModel(columnNames, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    /**
     * Applies consistent sizing, row height, and single-row selection to a {@link JTable}.
     *
     * @param table the table to configure
     */
    public static void configureTable(JTable table) {
        table.setFont(BODY_FONT);
        table.setRowHeight(26);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setFont(SECTION_FONT);
        table.getTableHeader().setReorderingAllowed(false);
    }

    /**
     * Shows an error message dialog.
     *
     * @param parent  parent component
     * @param message message text
     */
    public static void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "CampusCare — Error", JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Shows an informational message dialog.
     *
     * @param parent  parent component
     * @param message message text
     */
    public static void showInfo(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "CampusCare", JOptionPane.INFORMATION_MESSAGE);
    }

    /**
     * Prompts the user for confirmation before executing an action.
     *
     * @param parent  parent component
     * @param title   dialog title
     * @param message confirmation prompt
     * @return {@code true} if the user selected Yes
     */
    public static boolean confirm(Component parent, String title, String message) {
        int result = JOptionPane.showConfirmDialog(
                parent,
                message,
                title,
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE);
        return result == JOptionPane.YES_OPTION;
    }

    /**
     * Adds a labeled form component row to a {@link java.awt.GridBagLayout} panel.
     *
     * @param panel     target form panel
     * @param gbc       reused constraints
     * @param row       grid row index
     * @param labelText field label text
     * @param component input component
     */
    public static void addFormRow(
            JPanel panel,
            java.awt.GridBagConstraints gbc,
            int row,
            String labelText,
            Component component) {
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0;
        gbc.weighty = 0;
        gbc.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gbc.anchor = java.awt.GridBagConstraints.WEST;
        JLabel label = new JLabel(labelText);
        label.setFont(BODY_FONT);
        panel.add(label, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        component.setFont(BODY_FONT);
        panel.add(component, gbc);
    }
}
