package com.campuscare.ui;

import com.campuscare.model.Student;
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
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Objects;

/**
 * Entry authentication window providing Sign In and Student Registration tabs.
 * Routes authenticated users polymorphically based on {@link User#getDashboardType()}.
 */
public final class LoginFrame extends JFrame {

    private static final long serialVersionUID = 1L;

    private final transient AuthService authService;
    private final transient ItemService itemService;
    private final transient ClaimService claimService;
    private final transient FoundSubmissionService foundSubmissionService;
    private final transient PhotoService photoService;
    private final transient NotificationService notificationService;

    private final JTabbedPane tabbedPane = new JTabbedPane();

    private final JTextField loginEmailField = new JTextField(24);
    private final JPasswordField loginPasswordField = new JPasswordField(24);

    private final JTextField registerNameField = new JTextField(24);
    private final JTextField registerEmailField = new JTextField(24);
    private final JPasswordField registerPasswordField = new JPasswordField(24);
    private final JPasswordField registerConfirmField = new JPasswordField(24);

    /**
     * Constructs the login and registration window with all service dependencies.
     */
    public LoginFrame(
            AuthService authService,
            ItemService itemService,
            ClaimService claimService,
            FoundSubmissionService foundSubmissionService,
            PhotoService photoService,
            NotificationService notificationService) {
        this.authService = Objects.requireNonNull(authService, "AuthService must not be null");
        this.itemService = Objects.requireNonNull(itemService, "ItemService must not be null");
        this.claimService = Objects.requireNonNull(claimService, "ClaimService must not be null");
        this.foundSubmissionService =
                Objects.requireNonNull(foundSubmissionService, "FoundSubmissionService must not be null");
        this.photoService = Objects.requireNonNull(photoService, "PhotoService must not be null");
        this.notificationService =
                Objects.requireNonNull(notificationService, "NotificationService must not be null");

        setTitle("CampusCare — Lost & Found Management System");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(520, 420));
        setLocationRelativeTo(null);

        initLayout();
    }

    private void initLayout() {
        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBackground(UITheme.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 0));

        JPanel banner = new JPanel(new BorderLayout());
        banner.setBackground(UITheme.PRIMARY);
        banner.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));

        JLabel appTitle = new JLabel("CampusCare");
        appTitle.setFont(UITheme.TITLE_FONT);
        appTitle.setForeground(UITheme.PRIMARY_TEXT);

        JLabel appSubtitle = new JLabel("Centralized Campus Lost & Found Management");
        appSubtitle.setFont(UITheme.SMALL_FONT);
        appSubtitle.setForeground(new java.awt.Color(220, 232, 248));

        JPanel bannerText = new JPanel(new BorderLayout(0, 4));
        bannerText.setOpaque(false);
        bannerText.add(appTitle, BorderLayout.NORTH);
        bannerText.add(appSubtitle, BorderLayout.SOUTH);
        banner.add(bannerText, BorderLayout.CENTER);

        tabbedPane.setFont(UITheme.SECTION_FONT);
        tabbedPane.addTab("Sign In", buildLoginPanel());
        tabbedPane.addTab("Register (Student)", buildRegisterPanel());

        JPanel centerWrapper = new JPanel(new BorderLayout());
        centerWrapper.setOpaque(false);
        centerWrapper.setBorder(BorderFactory.createEmptyBorder(0, 20, 0, 20));
        centerWrapper.add(tabbedPane, BorderLayout.CENTER);

        root.add(banner, BorderLayout.NORTH);
        root.add(centerWrapper, BorderLayout.CENTER);
        setContentPane(root);
    }

    private JPanel buildLoginPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        GridBagConstraints gbc = createFormConstraints();

        addFieldRow(panel, gbc, 0, "Email:", loginEmailField);
        addFieldRow(panel, gbc, 1, "Password:", loginPasswordField);

        JButton loginButton = new JButton("Sign In");
        UITheme.stylePrimaryButton(loginButton);
        loginButton.addActionListener(e -> handleLogin());

        gbc.gridx = 1;
        gbc.gridy = 2;
        gbc.anchor = GridBagConstraints.EAST;
        gbc.fill = GridBagConstraints.NONE;
        panel.add(loginButton, gbc);

        getRootPane().setDefaultButton(loginButton);
        return panel;
    }

    private JPanel buildRegisterPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(UITheme.SURFACE);
        panel.setBorder(UITheme.createCardBorder());

        GridBagConstraints gbc = createFormConstraints();

        addFieldRow(panel, gbc, 0, "Full Name:", registerNameField);
        addFieldRow(panel, gbc, 1, "Email:", registerEmailField);
        addFieldRow(panel, gbc, 2, "Password (min 6 chars):", registerPasswordField);
        addFieldRow(panel, gbc, 3, "Confirm Password:", registerConfirmField);

        JButton registerButton = new JButton("Create Student Account");
        UITheme.styleSuccessButton(registerButton);
        registerButton.addActionListener(e -> handleRegister());

        gbc.gridx = 1;
        gbc.gridy = 4;
        gbc.anchor = GridBagConstraints.EAST;
        gbc.fill = GridBagConstraints.NONE;
        panel.add(registerButton, gbc);

        return panel;
    }

    private void handleLogin() {
        String email = loginEmailField.getText();
        String password = new String(loginPasswordField.getPassword());

        try {
            User user = authService.login(email, password);
            loginPasswordField.setText("");
            openDashboardForUser(user);
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void handleRegister() {
        String name = registerNameField.getText();
        String email = registerEmailField.getText();
        String password = new String(registerPasswordField.getPassword());
        String confirm = new String(registerConfirmField.getPassword());

        if (!password.equals(confirm)) {
            UITheme.showError(this, "Passwords do not match.");
            return;
        }

        try {
            Student created = authService.registerStudent(name, email, password);
            registerNameField.setText("");
            registerEmailField.setText("");
            registerPasswordField.setText("");
            registerConfirmField.setText("");

            UITheme.showInfo(
                    this,
                    "Account created for " + created.getName() + ". You can now sign in.");
            loginEmailField.setText(created.getEmail());
            loginPasswordField.setText("");
            tabbedPane.setSelectedIndex(0);
        } catch (ServiceException ex) {
            UITheme.showError(this, ex.getMessage());
        }
    }

    private void openDashboardForUser(User user) {
        String dashboardType = user.getDashboardType();
        if ("ADMIN_DASHBOARD".equals(dashboardType)) {
            new AdminDashboardFrame(
                    user,
                    authService,
                    itemService,
                    claimService,
                    foundSubmissionService,
                    photoService,
                    notificationService).setVisible(true);
            dispose();
        } else if ("STUDENT_DASHBOARD".equals(dashboardType)) {
            new StudentDashboardFrame(
                    user,
                    authService,
                    itemService,
                    claimService,
                    foundSubmissionService,
                    photoService,
                    notificationService).setVisible(true);
            dispose();
        } else {
            UITheme.showError(this, "Unsupported dashboard type: " + dashboardType);
        }
    }

    private GridBagConstraints createFormConstraints() {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        return gbc;
    }

    private void addFieldRow(
            JPanel panel, GridBagConstraints gbc, int row, String labelText, JTextField field) {
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.WEST;
        JLabel label = new JLabel(labelText);
        label.setFont(UITheme.BODY_FONT);
        panel.add(label, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        field.setFont(UITheme.BODY_FONT);
        panel.add(field, gbc);
    }
}
