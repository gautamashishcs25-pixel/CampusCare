package com.campuscare;

import com.campuscare.service.AuthService;
import com.campuscare.service.ClaimService;
import com.campuscare.service.FoundSubmissionService;
import com.campuscare.service.ItemService;
import com.campuscare.service.NotificationService;
import com.campuscare.service.PhotoService;
import com.campuscare.ui.LoginFrame;
import com.campuscare.ui.UITheme;
import com.campuscare.util.DBConnection;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Entry point for the CampusCare Centralized Lost and Found Management System.
 */
public class CampusCareApplication {

    /**
     * Launches the CampusCare Swing desktop application on the Event Dispatch Thread
     * after verifying MySQL database connectivity.
     *
     * @param args command-line arguments passed to the application
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            configureLookAndFeel();

            try (Connection connection = DBConnection.getConnection()) {
                if (!connection.isValid(5)) {
                    throw new SQLException("MySQL connection validation timed out.");
                }
                AuthService authService = new AuthService();
                ItemService itemService = new ItemService();
                ClaimService claimService = new ClaimService();
                FoundSubmissionService foundSubmissionService = new FoundSubmissionService();
                PhotoService photoService = new PhotoService();
                NotificationService notificationService = new NotificationService();

                new LoginFrame(
                        authService,
                        itemService,
                        claimService,
                        foundSubmissionService,
                        photoService,
                        notificationService).setVisible(true);
            } catch (IllegalStateException | SQLException ex) {
                UITheme.showError(
                        null,
                        "Unable to connect to CampusCare MySQL database:\n"
                                + ex.getMessage()
                                + "\n\nVerify MySQL is running and src/main/resources/db.properties is configured.");
            }
        });
    }

    private static void configureLookAndFeel() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    return;
                }
            }
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Fall back to default Swing Look and Feel.
        }
    }
}
