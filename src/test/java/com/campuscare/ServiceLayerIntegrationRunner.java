package com.campuscare;

import com.campuscare.dao.ClaimDAO;
import com.campuscare.dao.ItemDAO;
import com.campuscare.dao.UserDAO;
import com.campuscare.model.Admin;
import com.campuscare.model.Claim;
import com.campuscare.model.ClaimStatus;
import com.campuscare.model.Item;
import com.campuscare.model.ItemStatus;
import com.campuscare.model.ItemType;
import com.campuscare.model.Student;
import com.campuscare.model.User;
import com.campuscare.model.UserRole;
import com.campuscare.service.AuthService;
import com.campuscare.service.ClaimService;
import com.campuscare.service.ItemService;
import com.campuscare.service.ServiceException;
import com.campuscare.util.DBConnection;
import com.campuscare.util.PasswordHasher;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * End-to-end integration test runner for the CampusCare Service Layer
 * ({@link AuthService}, {@link ItemService}, {@link ClaimService}) against live MySQL.
 * Preserves all existing records and cleans up every temporary record created during the run.
 */
public class ServiceLayerIntegrationRunner {

    private static int total = 0;
    private static int passed = 0;
    private static int failed = 0;

    private static final List<Integer> tempClaimIds = new ArrayList<>();
    private static final List<Integer> tempItemIds = new ArrayList<>();
    private static final List<Integer> tempUserIds = new ArrayList<>();

    public static void main(String[] args) {
        String runTag = "svc_" + System.currentTimeMillis();

        UserDAO userDAO = new UserDAO();
        ItemDAO itemDAO = new ItemDAO();
        ClaimDAO claimDAO = new ClaimDAO();

        AuthService authService = new AuthService(userDAO);
        ItemService itemService = new ItemService(itemDAO);
        ClaimService claimService = new ClaimService(claimDAO, itemDAO);

        Map<String, Integer> baseline = Map.of();

        try {
            baseline = captureRowCounts();
            System.out.println("Baseline counts: " + baseline);

            testPasswordHasher();
            testServiceWorkflows(runTag, authService, itemService, claimService);
        } catch (Exception ex) {
            failed++;
            System.err.println("UNEXPECTED FAILURE: " + ex.getClass().getSimpleName() + " - " + ex.getMessage());
            ex.printStackTrace(System.err);
        } finally {
            cleanupTempRecords(claimDAO, itemDAO, userDAO);
            verifyBaselineCounts(baseline);
        }

        System.out.println("\n=== SERVICE INTEGRATION SUMMARY ===");
        System.out.println("Total checks: " + total);
        System.out.println("Passed:       " + passed);
        System.out.println("Failed:       " + failed);

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testPasswordHasher() {
        String samplePass = "CampusCare#2026";
        String hash1 = PasswordHasher.hash(samplePass);
        String hash2 = PasswordHasher.hash(samplePass);
        check("PasswordHasher produces unique salted PBKDF2 hashes",
                hash1.startsWith("pbkdf2_sha256$") && !hash1.equals(hash2));
        check("PasswordHasher.verify succeeds for matching password",
                PasswordHasher.verify(samplePass, hash1) && PasswordHasher.verify(samplePass, hash2));
        check("PasswordHasher.verify rejects wrong or malformed inputs",
                !PasswordHasher.verify("wrongPassword", hash1)
                        && !PasswordHasher.verify(samplePass, "not-a-valid-hash")
                        && !PasswordHasher.verify(null, hash1));
    }

    private static void testServiceWorkflows(
            String runTag,
            AuthService authService,
            ItemService itemService,
            ClaimService claimService) throws ServiceException {

        String reporterEmail = runTag + ".reporter@campuscare.edu";
        String claimant1Email = runTag + ".claimant1@campuscare.edu";
        String claimant2Email = runTag + ".claimant2@campuscare.edu";
        String adminEmail = runTag + ".admin@campuscare.edu";
        String secret = "Pass!" + runTag;

        // 1. AuthService registration & validation
        Student reporter = authService.registerStudent("Reporter " + runTag, reporterEmail, secret);
        tempUserIds.add(reporter.getUserId());
        Student claimant1 = authService.registerStudent("Claimant One " + runTag, claimant1Email, secret);
        tempUserIds.add(claimant1.getUserId());
        Student claimant2 = authService.registerStudent("Claimant Two " + runTag, claimant2Email, secret);
        tempUserIds.add(claimant2.getUserId());
        Admin admin = authService.registerAdmin("Admin " + runTag, adminEmail, secret);
        tempUserIds.add(admin.getUserId());

        check("AuthService.registerStudent & registerAdmin persist users with non-plain hashes",
                reporter.getUserId() > 0
                        && admin.getUserId() > 0
                        && !secret.equals(reporter.getPasswordHash())
                        && reporter.getRole() == UserRole.STUDENT
                        && admin.getRole() == UserRole.ADMIN);

        checkThrowsService("AuthService rejects duplicate email",
                () -> authService.registerStudent("Dup", reporterEmail.toUpperCase(), secret));
        checkThrowsService("AuthService rejects invalid email format",
                () -> authService.registerStudent("Bad Email", "invalid-email", secret));
        checkThrowsService("AuthService rejects short password (<6 chars)",
                () -> authService.registerStudent("Short Pass", runTag + ".short@campuscare.edu", "12345"));

        // 2. AuthService login
        User loggedStudent = authService.login(reporterEmail, secret);
        User loggedAdmin = authService.login(adminEmail, secret);
        check("AuthService.login returns polymorphic Student and Admin",
                loggedStudent instanceof Student
                        && "STUDENT_DASHBOARD".equals(loggedStudent.getDashboardType())
                        && loggedAdmin instanceof Admin
                        && "ADMIN_DASHBOARD".equals(loggedAdmin.getDashboardType()));
        checkThrowsService("AuthService.login rejects wrong password",
                () -> authService.login(reporterEmail, "WrongPassword123"));
        checkThrowsService("AuthService.login rejects unknown email",
                () -> authService.login(runTag + ".missing@campuscare.edu", secret));
        checkThrowsService("AuthService.getAllUsers rejects non-admin",
                () -> authService.getAllUsers(reporter));
        check("AuthService.getAllUsers succeeds for admin",
                authService.getAllUsers(admin).size() >= 4);

        // 3. ItemService report, search, filters
        checkThrowsService("ItemService rejects blank item name",
                () -> itemService.reportItem(reporter, "   ", "Desc", "Electronics", "Lab", ItemType.LOST));

        Item lostItem = itemService.reportItem(
                reporter,
                "Silver Calculator " + runTag,
                "Casio fx-991EX scientific calculator " + runTag,
                "Electronics",
                "Math Building Room 104",
                ItemType.FOUND);
        tempItemIds.add(lostItem.getItemId());

        Item openUnclaimedItem = itemService.reportItem(
                reporter,
                "Blue Notebook " + runTag,
                "Spiral notebook " + runTag,
                "Books & Stationery",
                "Library",
                ItemType.LOST);
        tempItemIds.add(openUnclaimedItem.getItemId());

        check("ItemService.reportItem creates OPEN items",
                lostItem.getItemId() > 0 && lostItem.getItemStatus() == ItemStatus.OPEN);

        List<Item> searchResults = itemService.searchItems(runTag, ItemType.FOUND, ItemStatus.OPEN);
        check("ItemService.searchItems filters by keyword + type + status",
                searchResults.size() == 1 && searchResults.get(0).getItemId() == lostItem.getItemId());

        // 4. ClaimService submission & business rules
        checkThrowsService("ClaimService blocks self-claim on own reported item",
                () -> claimService.submitClaim(reporter, lostItem.getItemId()));

        Claim claim1 = claimService.submitClaim(claimant1, lostItem.getItemId());
        tempClaimIds.add(claim1.getClaimId());
        Claim claim2 = claimService.submitClaim(claimant2, lostItem.getItemId());
        tempClaimIds.add(claim2.getClaimId());

        check("ClaimService.submitClaim creates PENDING claims",
                claim1.getClaimId() > 0 && claim1.getClaimStatus() == ClaimStatus.PENDING);

        checkThrowsService("ClaimService blocks duplicate pending claim by same claimant",
                () -> claimService.submitClaim(claimant1, lostItem.getItemId()));

        // 5. Authorization & transactional approval
        checkThrowsService("ClaimService blocks non-admin from approving claim",
                () -> claimService.approveClaim(reporter, claim1.getClaimId()));
        checkThrowsService("ClaimService blocks non-admin from rejecting claim",
                () -> claimService.rejectClaim(reporter, claim1.getClaimId()));

        claimService.approveClaim(admin, claim1.getClaimId());

        Claim reloadedClaim1 = claimService.getClaimsByClaimant(claimant1.getUserId()).stream()
                .filter(c -> c.getClaimId() == claim1.getClaimId())
                .findFirst()
                .orElseThrow();
        Claim reloadedClaim2 = claimService.getClaimsByClaimant(claimant2.getUserId()).stream()
                .filter(c -> c.getClaimId() == claim2.getClaimId())
                .findFirst()
                .orElseThrow();
        Item reloadedItem = itemService.getItemById(lostItem.getItemId());

        check("ClaimService.approveClaim atomically approves winner, rejects competing pending, marks item CLAIMED",
                reloadedClaim1.getClaimStatus() == ClaimStatus.APPROVED
                        && reloadedClaim2.getClaimStatus() == ClaimStatus.REJECTED
                        && reloadedItem.getItemStatus() == ItemStatus.CLAIMED);

        checkThrowsService("ClaimService blocks claiming an already CLAIMED item",
                () -> claimService.submitClaim(admin, lostItem.getItemId()));

        checkThrowsService("ClaimService blocks approving an already APPROVED claim",
                () -> claimService.approveClaim(admin, claim1.getClaimId()));

        // 6. ItemService mark returned & delete protections
        checkThrowsService("ItemService blocks non-admin from marking item returned",
                () -> itemService.markItemReturned(reporter, lostItem.getItemId()));

        itemService.markItemReturned(admin, lostItem.getItemId());
        check("ItemService.markItemReturned transitions item to RETURNED",
                itemService.getItemById(lostItem.getItemId()).getItemStatus() == ItemStatus.RETURNED);

        checkThrowsService("ItemService prevents deleting item with existing claims",
                () -> itemService.deleteItem(admin, lostItem.getItemId()));

        checkThrowsService("ItemService prevents other student from deleting reporter's open item",
                () -> itemService.deleteItem(claimant1, openUnclaimedItem.getItemId()));

        itemService.deleteItem(reporter, openUnclaimedItem.getItemId());
        tempItemIds.remove(Integer.valueOf(openUnclaimedItem.getItemId()));
        checkThrowsService("ItemService confirms reporter deleted un-claimed OPEN item",
                () -> itemService.getItemById(openUnclaimedItem.getItemId()));

        // 7. ClaimService explicit rejectClaim test on a fresh item
        Item rejectableItem = itemService.reportItem(
                reporter,
                "Umbrella " + runTag,
                "Red folding umbrella",
                "Other",
                "Main Gate",
                ItemType.FOUND);
        tempItemIds.add(rejectableItem.getItemId());
        Claim rejectableClaim = claimService.submitClaim(claimant1, rejectableItem.getItemId());
        tempClaimIds.add(rejectableClaim.getClaimId());
        claimService.rejectClaim(admin, rejectableClaim.getClaimId());
        Claim afterReject = claimService.getClaimsByItem(rejectableItem.getItemId()).get(0);
        check("ClaimService.rejectClaim marks claim REJECTED and leaves item OPEN",
                afterReject.getClaimStatus() == ClaimStatus.REJECTED
                        && itemService.getItemById(rejectableItem.getItemId()).getItemStatus() == ItemStatus.OPEN);
    }

    private static void cleanupTempRecords(ClaimDAO claimDAO, ItemDAO itemDAO, UserDAO userDAO) {
        System.out.println("\n--- CLEANUP ---");
        List<Integer> remainingClaims = new ArrayList<>();
        for (int id : tempClaimIds) {
            try {
                claimDAO.deleteById(id);
            } catch (SQLException ex) {
                remainingClaims.add(id);
            }
        }
        List<Integer> remainingItems = new ArrayList<>();
        for (int id : tempItemIds) {
            try {
                itemDAO.deleteById(id);
            } catch (SQLException ex) {
                remainingItems.add(id);
            }
        }
        List<Integer> remainingUsers = new ArrayList<>();
        for (int id : tempUserIds) {
            try {
                userDAO.deleteById(id);
            } catch (SQLException ex) {
                remainingUsers.add(id);
            }
        }

        if (remainingClaims.isEmpty() && remainingItems.isEmpty() && remainingUsers.isEmpty()) {
            System.out.println("All temporary service-test records cleaned up successfully.");
        } else {
            failed++;
            System.err.println("REMAINING IDS -> claims=" + remainingClaims
                    + ", items=" + remainingItems + ", users=" + remainingUsers);
        }
    }

    private static Map<String, Integer> captureRowCounts() throws SQLException {
        Map<String, Integer> counts = new LinkedHashMap<>();
        try (Connection conn = DBConnection.getConnection()) {
            counts.put("users", countTable(conn, "SELECT COUNT(*) FROM users"));
            counts.put("items", countTable(conn, "SELECT COUNT(*) FROM items"));
            counts.put("claims", countTable(conn, "SELECT COUNT(*) FROM claims"));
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

    private static int countTable(Connection conn, String sql) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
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
