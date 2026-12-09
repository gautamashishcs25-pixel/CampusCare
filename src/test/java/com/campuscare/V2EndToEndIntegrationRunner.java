package com.campuscare;

import com.campuscare.dao.ClaimDAO;
import com.campuscare.dao.FoundItemSubmissionDAO;
import com.campuscare.dao.ItemDAO;
import com.campuscare.dao.ItemPhotoDAO;
import com.campuscare.dao.NotificationDAO;
import com.campuscare.dao.UserDAO;
import com.campuscare.model.Admin;
import com.campuscare.model.Claim;
import com.campuscare.model.ClaimStatus;
import com.campuscare.model.FoundItemSubmission;
import com.campuscare.model.Item;
import com.campuscare.model.ItemPhoto;
import com.campuscare.model.ItemStatus;
import com.campuscare.model.ItemType;
import com.campuscare.model.Notification;
import com.campuscare.model.NotificationType;
import com.campuscare.model.Student;
import com.campuscare.model.SubmissionStatus;
import com.campuscare.service.AuthService;
import com.campuscare.service.ClaimService;
import com.campuscare.service.FoundSubmissionService;
import com.campuscare.service.ItemService;
import com.campuscare.service.NotificationService;
import com.campuscare.service.PhotoService;
import com.campuscare.service.ServiceException;
import com.campuscare.util.DBConnection;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Comprehensive live-MySQL integration runner covering all 5 V2 critical workflows:
 * <ol>
 *   <li>Finder workflow (LOST -> "I Found This Item" -> Admin approval -> FOUND + notifications)</li>
 *   <li>Existing approved ownership claim + later finder approval + claimant notification</li>
 *   <li>Ownership claim submitted and approved AFTER item is already FOUND</li>
 *   <li>Return workflow (FOUND -> RETURNED + return history + notifications)</li>
 *   <li>Persistent image upload, validation, and reload across fresh service instances</li>
 * </ol>
 */
public class V2EndToEndIntegrationRunner {

    private static int total = 0;
    private static int passed = 0;
    private static int failed = 0;

    private static final List<Integer> tempSubmissionIds = new ArrayList<>();
    private static final List<Integer> tempClaimIds = new ArrayList<>();
    private static final List<Integer> tempItemIds = new ArrayList<>();
    private static final List<Integer> tempUserIds = new ArrayList<>();
    private static final List<File> tempFiles = new ArrayList<>();

    public static void main(String[] args) {
        String runTag = "v2_" + System.currentTimeMillis();

        UserDAO userDAO = new UserDAO();
        ItemDAO itemDAO = new ItemDAO();
        ClaimDAO claimDAO = new ClaimDAO();
        FoundItemSubmissionDAO submissionDAO = new FoundItemSubmissionDAO();
        ItemPhotoDAO photoDAO = new ItemPhotoDAO();
        NotificationDAO notificationDAO = new NotificationDAO();

        AuthService authService = new AuthService(userDAO);
        PhotoService photoService = new PhotoService(photoDAO);
        NotificationService notificationService = new NotificationService(notificationDAO);
        ItemService itemService = new ItemService(itemDAO, claimDAO, notificationDAO, photoService);
        ClaimService claimService = new ClaimService(claimDAO, itemDAO, notificationDAO);
        FoundSubmissionService foundService = new FoundSubmissionService(
                submissionDAO, itemDAO, claimDAO, userDAO, notificationDAO, photoService);

        Map<String, Integer> baseline = Map.of();

        try {
            baseline = captureRowCounts();
            System.out.println("Baseline counts: " + baseline);

            runAllCriticalWorkflows(
                    runTag,
                    authService,
                    itemService,
                    claimService,
                    foundService,
                    photoService,
                    notificationService);
        } catch (Exception ex) {
            failed++;
            System.err.println("UNEXPECTED FAILURE: " + ex.getClass().getSimpleName() + " - " + ex.getMessage());
            ex.printStackTrace(System.err);
        } finally {
            cleanupTempFiles();
            cleanupTempRecords(claimDAO, submissionDAO, itemDAO, userDAO);
            verifyBaselineCounts(baseline);
        }

        System.out.println("\n=== V2 END-TO-END SUMMARY ===");
        System.out.println("Total checks: " + total);
        System.out.println("Passed:       " + passed);
        System.out.println("Failed:       " + failed);

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void runAllCriticalWorkflows(
            String runTag,
            AuthService authService,
            ItemService itemService,
            ClaimService claimService,
            FoundSubmissionService foundService,
            PhotoService photoService,
            NotificationService notificationService) throws ServiceException, IOException {

        String secret = "Pass!" + runTag;
        Student studentA = authService.registerStudent("Student A " + runTag, runTag + ".a@campus.edu", secret);
        tempUserIds.add(studentA.getUserId());
        Student studentB = authService.registerStudent("Student B " + runTag, runTag + ".b@campus.edu", secret);
        tempUserIds.add(studentB.getUserId());
        Student studentC = authService.registerStudent("Student C " + runTag, runTag + ".c@campus.edu", secret);
        tempUserIds.add(studentC.getUserId());
        Admin admin = authService.registerAdmin("Admin V2 " + runTag, runTag + ".admin@campus.edu", secret);
        tempUserIds.add(admin.getUserId());

        File validPng = createTempImageFile("sample_" + runTag, "png");
        File validJpg = createTempImageFile("evidence_" + runTag, "jpg");
        File invalidText = Files.createTempFile("bad_" + runTag, ".png").toFile();
        Files.writeString(invalidText.toPath(), "NOT A REAL PNG");
        tempFiles.add(invalidText);

        // Image validation edge case check
        checkThrowsService("PhotoService rejects fake PNG bytes",
                () -> photoService.validateFile(invalidText));

        // ------------------------------------------------------------------
        // TEST 1: Finder workflow + TEST 5: Image persistence (report + evidence)
        // ------------------------------------------------------------------
        int itemCountBefore = itemService.getAllItems().size();
        Item lostBackpack = itemService.reportItemWithPhotos(
                studentA,
                "Black Dell Laptop Backpack " + runTag,
                "Dell backpack with blue tag " + runTag,
                "Bags & Accessories",
                "Library 2nd Floor",
                ItemType.LOST,
                List.of(validPng));
        tempItemIds.add(lostBackpack.getItemId());
        check("Test 1/5: LOST item created with 1 persistent report photo",
                lostBackpack.getItemId() > 0 && photoService.getReportPhotos(lostBackpack.getItemId()).size() == 1);

        FoundItemSubmission sub1 = foundService.submitFoundReport(
                studentB,
                lostBackpack.getItemId(),
                "Cafeteria Counter",
                LocalDateTime.now().minusHours(1),
                "Found near coffee stand",
                "Held safely at desk",
                studentB.getEmail(),
                List.of(validJpg));
        tempSubmissionIds.add(sub1.getSubmissionId());

        check("Test 1: No duplicate item created in items table",
                itemService.getAllItems().size() == itemCountBefore + 1);
        check("Test 1: Admin received FINDER_SUBMISSION_RECEIVED notification",
                notificationService.getNotificationsForUser(admin).stream()
                        .anyMatch(n -> n.getNotificationType() == NotificationType.FINDER_SUBMISSION_RECEIVED
                                && Integer.valueOf(sub1.getSubmissionId()).equals(n.getSubmissionId())));

        // Non-admin blocked from approving finder submission
        checkThrowsService("Security: non-admin blocked from approving finder submission",
                () -> foundService.approveSubmission(studentA, sub1.getSubmissionId()));

        foundService.approveSubmission(admin, sub1.getSubmissionId());

        Item afterFound = itemService.getItemById(lostBackpack.getItemId());
        check("Test 1: Original item transitioned to FOUND preserving reporter & reportType",
                afterFound.getItemStatus() == ItemStatus.FOUND
                        && "FOUND — Awaiting Return".equals(afterFound.getDisplayStatus())
                        && afterFound.getUserId() == studentA.getUserId()
                        && afterFound.getItemType() == ItemType.LOST
                        && Integer.valueOf(studentB.getUserId()).equals(afterFound.getFoundByUserId()));

        check("Test 1: Reporter received ITEM_FOUND_FOR_REPORTER notification",
                notificationService.getNotificationsForUser(studentA).stream()
                        .anyMatch(n -> n.getNotificationType() == NotificationType.ITEM_FOUND_FOR_REPORTER
                                && Integer.valueOf(lostBackpack.getItemId()).equals(n.getItemId())));
        check("Test 1: Finder received FINDER_SUBMISSION_APPROVED notification",
                notificationService.getNotificationsForUser(studentB).stream()
                        .anyMatch(n -> n.getNotificationType() == NotificationType.FINDER_SUBMISSION_APPROVED
                                && Integer.valueOf(sub1.getSubmissionId()).equals(n.getSubmissionId())));

        // ------------------------------------------------------------------
        // TEST 3: Ownership claim submitted & approved AFTER item is FOUND
        // ------------------------------------------------------------------
        Claim postFoundClaim = claimService.submitClaim(studentC, lostBackpack.getItemId());
        tempClaimIds.add(postFoundClaim.getClaimId());
        claimService.approveClaim(admin, postFoundClaim.getClaimId());
        Item afterPostFoundClaim = itemService.getItemById(lostBackpack.getItemId());
        check("Test 3: Post-FOUND ownership claim approved and item remains FOUND awaiting return",
                afterPostFoundClaim.getItemStatus() == ItemStatus.FOUND
                        && claimService.getApprovedClaimForItem(lostBackpack.getItemId())
                                .map(c -> c.getClaimStatus() == ClaimStatus.APPROVED
                                        && c.getClaimantId() == studentC.getUserId())
                                .orElse(false));
        check("Test 3: Approved claimant received CLAIM_APPROVED_ITEM_FOUND notification",
                notificationService.getNotificationsForUser(studentC).stream()
                        .anyMatch(n -> n.getNotificationType() == NotificationType.CLAIM_APPROVED_ITEM_FOUND
                                && Integer.valueOf(postFoundClaim.getClaimId()).equals(n.getClaimId())));

        // ------------------------------------------------------------------
        // TEST 4: Return workflow & Returned Items History + TEST 5: Restart reload
        // ------------------------------------------------------------------
        itemService.markItemReturned(admin, lostBackpack.getItemId(), "Verified ID card at desk");
        Item afterReturn = itemService.getItemById(lostBackpack.getItemId());
        check("Test 4: Item transitioned to RETURNED with metadata",
                afterReturn.getItemStatus() == ItemStatus.RETURNED
                        && afterReturn.getReturnedAt() != null
                        && Integer.valueOf(admin.getUserId()).equals(afterReturn.getReturnedByUserId())
                        && "Verified ID card at desk".equals(afterReturn.getReturnNotes()));

        List<Item> adminHistory = itemService.getReturnedItemsHistory(admin, runTag);
        List<Item> reporterHistory = itemService.getReturnedItemsHistory(studentA, runTag);
        List<Item> finderHistory = itemService.getReturnedItemsHistory(studentB, runTag);
        List<Item> claimantHistory = itemService.getReturnedItemsHistory(studentC, runTag);
        check("Test 4: Returned item visible in Admin, Reporter, Finder, and Claimant histories",
                adminHistory.size() == 1 && reporterHistory.size() == 1
                        && finderHistory.size() == 1 && claimantHistory.size() == 1);

        // Simulate fresh application restart with brand-new PhotoService/ItemService instances
        PhotoService freshPhotoService = new PhotoService();
        List<ItemPhoto> persistedPhotos = freshPhotoService.getAllPhotosForItem(lostBackpack.getItemId());
        check("Test 5: Both original report photo & finder evidence photo persist after restart",
                persistedPhotos.size() == 2
                        && persistedPhotos.stream().anyMatch(p -> p.getSubmissionId() == null)
                        && persistedPhotos.stream().anyMatch(p -> Integer.valueOf(sub1.getSubmissionId()).equals(p.getSubmissionId())));

        // ------------------------------------------------------------------
        // TEST 2: Existing approved ownership claim BEFORE finder submission
        // ------------------------------------------------------------------
        Item item2 = itemService.reportItem(
                studentA,
                "Silver Watch " + runTag,
                "Analog wristwatch " + runTag,
                "Accessories",
                "Sports Complex",
                ItemType.LOST);
        tempItemIds.add(item2.getItemId());

        Claim preFoundClaim = claimService.submitClaim(studentB, item2.getItemId());
        tempClaimIds.add(preFoundClaim.getClaimId());
        claimService.approveClaim(admin, preFoundClaim.getClaimId());

        FoundItemSubmission sub2 = foundService.submitFoundReport(
                studentC,
                item2.getItemId(),
                "Track Bleachers",
                LocalDateTime.now().minusMinutes(30),
                "Picked up after practice",
                null,
                studentC.getEmail(),
                List.of());
        tempSubmissionIds.add(sub2.getSubmissionId());

        // Also test rejection path on a separate submission before approving sub2
        FoundItemSubmission rejectedSub = foundService.submitFoundReport(
                studentB,
                item2.getItemId(),
                "Locker Room",
                LocalDateTime.now().minusMinutes(20),
                "Thought I saw it",
                null,
                null,
                List.of());
        tempSubmissionIds.add(rejectedSub.getSubmissionId());
        foundService.rejectSubmission(admin, rejectedSub.getSubmissionId(), "Wrong location verified");
        check("Rejection: rejected submission leaves item status unchanged",
                foundService.getSubmissionsForItem(item2.getItemId()).stream()
                        .anyMatch(s -> s.getSubmissionId() == rejectedSub.getSubmissionId()
                                && s.getSubmissionStatus() == SubmissionStatus.REJECTED)
                        && itemService.getItemById(item2.getItemId()).getItemStatus() == ItemStatus.CLAIMED);

        foundService.approveSubmission(admin, sub2.getSubmissionId());
        check("Test 2: Existing approved claim remains intact & reporter + claimant + finder notified",
                itemService.getItemById(item2.getItemId()).getItemStatus() == ItemStatus.FOUND
                        && claimService.getApprovedClaimForItem(item2.getItemId())
                                .map(c -> c.getClaimId() == preFoundClaim.getClaimId()
                                        && c.getClaimStatus() == ClaimStatus.APPROVED)
                                .orElse(false)
                        && notificationService.getNotificationsForUser(studentA).stream()
                                .anyMatch(n -> n.getNotificationType() == NotificationType.ITEM_FOUND_FOR_REPORTER
                                        && Integer.valueOf(item2.getItemId()).equals(n.getItemId()))
                        && notificationService.getNotificationsForUser(studentB).stream()
                                .anyMatch(n -> n.getNotificationType() == NotificationType.ITEM_FOUND_FOR_CLAIMANT
                                        && Integer.valueOf(item2.getItemId()).equals(n.getItemId()))
                        && notificationService.getNotificationsForUser(studentC).stream()
                                .anyMatch(n -> n.getNotificationType() == NotificationType.FINDER_SUBMISSION_APPROVED
                                        && Integer.valueOf(sub2.getSubmissionId()).equals(n.getSubmissionId())));

        // Verify notifications mark-as-read & unread counter
        int unreadBefore = notificationService.getUnreadCount(studentB);
        notificationService.markAllAsRead(studentB);
        int unreadAfter = notificationService.getUnreadCount(studentB);
        check("Notifications: markAllAsRead reduces unread count to 0",
                unreadBefore > 0 && unreadAfter == 0);

        // Duplicate prevention check
        check("Security: cannot approve second finder submission for already-found item",
                !foundService.getSubmissions(admin, SubmissionStatus.PENDING).stream()
                        .anyMatch(s -> s.getItemId() == item2.getItemId()));
    }

    private static File createTempImageFile(String prefix, String format) throws IOException {
        BufferedImage img = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, 40, 40);
        g.dispose();

        File file = Files.createTempFile(prefix, "." + format).toFile();
        ImageIO.write(img, format, file);
        tempFiles.add(file);
        return file;
    }

    private static void cleanupTempFiles() {
        for (File f : tempFiles) {
            try {
                Files.deleteIfExists(f.toPath());
            } catch (IOException ignored) {
                // Best-effort cleanup of temp image files.
            }
        }
    }

    private static void cleanupTempRecords(
            ClaimDAO claimDAO,
            FoundItemSubmissionDAO submissionDAO,
            ItemDAO itemDAO,
            UserDAO userDAO) {
        System.out.println("\n--- CLEANUP ---");
        for (int id : tempClaimIds) {
            try {
                claimDAO.deleteById(id);
            } catch (SQLException ex) {
                failed++;
                System.err.println("Failed to delete temp claimId=" + id + ": " + ex.getMessage());
            }
        }
        for (int id : tempSubmissionIds) {
            try {
                submissionDAO.deleteById(id);
            } catch (SQLException ex) {
                failed++;
                System.err.println("Failed to delete temp submissionId=" + id + ": " + ex.getMessage());
            }
        }
        for (int id : tempItemIds) {
            try {
                itemDAO.deleteById(id);
            } catch (SQLException ex) {
                failed++;
                System.err.println("Failed to delete temp itemId=" + id + ": " + ex.getMessage());
            }
        }
        for (int id : tempUserIds) {
            try {
                userDAO.deleteById(id);
            } catch (SQLException ex) {
                failed++;
                System.err.println("Failed to delete temp userId=" + id + ": " + ex.getMessage());
            }
        }
        System.out.println("Temporary V2 test records cleaned up.");
    }

    private static Map<String, Integer> captureRowCounts() throws SQLException {
        Map<String, Integer> counts = new LinkedHashMap<>();
        try (Connection conn = DBConnection.getConnection()) {
            for (String table : List.of("users", "items", "claims", "found_item_submissions", "item_photos", "notifications")) {
                try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM " + table);
                     ResultSet rs = ps.executeQuery()) {
                    counts.put(table, rs.next() ? rs.getInt(1) : 0);
                }
            }
        }
        return counts;
    }

    private static void verifyBaselineCounts(Map<String, Integer> baseline) {
        if (baseline.isEmpty()) {
            return;
        }
        try {
            Map<String, Integer> after = captureRowCounts();
            System.out.println("Post-cleanup counts: " + after);
            check("Existing DB row counts unchanged", baseline.equals(after));
        } catch (SQLException ex) {
            failed++;
            System.err.println("FAIL: Could not verify post-cleanup counts - " + ex.getMessage());
        }
    }

    private static void check(String description, boolean condition) {
        total++;
        if (condition) {
            passed++;
            System.out.println("PASS: " + description);
        } else {
            failed++;
            System.err.println("FAIL: " + description);
        }
    }

    @FunctionalInterface
    private interface ServiceAction {
        void run() throws ServiceException;
    }

    private static void checkThrowsService(String description, ServiceAction action) {
        total++;
        try {
            action.run();
            failed++;
            System.err.println("FAIL: " + description + " (no ServiceException thrown)");
        } catch (ServiceException ex) {
            passed++;
            System.out.println("PASS: " + description + " -> ServiceException: " + ex.getMessage());
        }
    }
}
