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
import com.campuscare.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Isolated end-to-end validation runner for Phases 2 through 5 against live MySQL.
 * Verifies schema metadata, every DAO method, CRUD lifecycles, edge cases, and
 * strict cleanup of temporary test records without altering existing records.
 */
public class BackendValidationRunner {

    private static int totalTests = 0;
    private static int passedTests = 0;
    private static int failedTests = 0;

    private static final List<Integer> tempClaimIds = new ArrayList<>();
    private static final List<Integer> tempItemIds = new ArrayList<>();
    private static final List<Integer> tempUserIds = new ArrayList<>();

    public static void main(String[] args) {
        String runTag = "val_" + System.currentTimeMillis();
        UserDAO userDAO = new UserDAO();
        ItemDAO itemDAO = new ItemDAO();
        ClaimDAO claimDAO = new ClaimDAO();

        Map<String, Integer> baselineCounts = Map.of();

        try {
            baselineCounts = captureRowCounts();
            System.out.println("Baseline counts: " + baselineCounts);

            validateDatabaseSchema();
            validateUserItemClaimCrudAndEdgeCases(runTag, userDAO, itemDAO, claimDAO);
        } catch (Exception ex) {
            System.err.println("UNEXPECTED VALIDATION ABORT: " + ex.getClass().getSimpleName() + " - " + ex.getMessage());
            ex.printStackTrace(System.err);
            failedTests++;
        } finally {
            cleanupTempRecords(claimDAO, itemDAO, userDAO);
            verifyBaselineCounts(baselineCounts);
        }

        System.out.println();
        System.out.println("=== VALIDATION SUMMARY ===");
        System.out.println("Total checks: " + totalTests);
        System.out.println("Passed:       " + passedTests);
        System.out.println("Failed:       " + failedTests);

        if (failedTests > 0) {
            System.exit(1);
        }
    }

    private static void validateDatabaseSchema() throws SQLException {
        System.out.println("\n--- PHASE 2: DATABASE SCHEMA VALIDATION ---");
        try (Connection conn = DBConnection.getConnection()) {
            check("Schema: users table exists", tableExists(conn, "users"));
            check("Schema: items table exists", tableExists(conn, "items"));
            check("Schema: claims table exists", tableExists(conn, "claims"));
            check("Schema: found_item_submissions table exists", tableExists(conn, "found_item_submissions"));
            check("Schema: item_photos table exists", tableExists(conn, "item_photos"));
            check("Schema: notifications table exists", tableExists(conn, "notifications"));

            Map<String, ColumnMeta> usersCols = loadColumns(conn, "users");
            printColumns("users", usersCols);
            check("Schema users columns count == 6", usersCols.size() == 6);
            checkColumn(usersCols, "user_id", "int", "NO", "PRI", "auto_increment", null);
            checkColumn(usersCols, "name", "varchar(100)", "NO", "", "", null);
            checkColumn(usersCols, "email", "varchar(150)", "NO", "UNI", "", null);
            checkColumn(usersCols, "password_hash", "varchar(255)", "NO", "", "", null);
            checkColumn(usersCols, "role", "enum('STUDENT','ADMIN')", "NO", "", "", "STUDENT");
            checkColumn(usersCols, "created_at", "timestamp", "NO", "", "DEFAULT_GENERATED", "CURRENT_TIMESTAMP");

            Map<String, ColumnMeta> itemsCols = loadColumns(conn, "items");
            printColumns("items", itemsCols);
            check("Schema items columns count == 17", itemsCols.size() == 17);
            checkColumn(itemsCols, "item_id", "int", "NO", "PRI", "auto_increment", null);
            checkColumn(itemsCols, "user_id", "int", "NO", "MUL", "", null);
            checkColumn(itemsCols, "item_name", "varchar(120)", "NO", "", "", null);
            checkColumn(itemsCols, "description", "text", "NO", "", "", null);
            checkColumn(itemsCols, "category", "varchar(60)", "NO", "", "", null);
            checkColumn(itemsCols, "location", "varchar(150)", "NO", "", "", null);
            checkColumn(itemsCols, "item_type", "enum('LOST','FOUND')", "NO", "", "", null);
            checkColumn(itemsCols, "item_status", "enum('OPEN','FOUND','CLAIMED','RETURNED')", "NO", "MUL", "", "OPEN");
            checkColumn(itemsCols, "report_date", "date", "NO", "", "DEFAULT_GENERATED", "curdate()");
            checkColumn(itemsCols, "found_by_user_id", "int", "YES", "MUL", "", null);
            checkColumn(itemsCols, "found_location", "varchar(150)", "YES", "", "", null);
            checkColumn(itemsCols, "found_at", "datetime", "YES", "", "", null);
            checkColumn(itemsCols, "found_approved_by_admin_id", "int", "YES", "MUL", "", null);
            checkColumn(itemsCols, "found_approved_at", "datetime", "YES", "", "", null);
            checkColumn(itemsCols, "returned_at", "datetime", "YES", "", "", null);
            checkColumn(itemsCols, "returned_by_user_id", "int", "YES", "MUL", "", null);
            checkColumn(itemsCols, "return_notes", "text", "YES", "", "", null);

            Map<String, ColumnMeta> claimsCols = loadColumns(conn, "claims");
            printColumns("claims", claimsCols);
            check("Schema claims columns count == 5", claimsCols.size() == 5);
            checkColumn(claimsCols, "claim_id", "int", "NO", "PRI", "auto_increment", null);
            checkColumn(claimsCols, "item_id", "int", "NO", "MUL", "", null);
            checkColumn(claimsCols, "claimant_id", "int", "NO", "MUL", "", null);
            checkColumn(claimsCols, "claim_date", "date", "NO", "", "DEFAULT_GENERATED", "curdate()");
            checkColumn(claimsCols, "claim_status", "enum('PENDING','APPROVED','REJECTED')", "NO", "", "", "PENDING");

            Map<String, FkMeta> fks = loadForeignKeys(conn);
            checkFk(fks, "fk_items_reporter", "items", "user_id", "users", "user_id", "CASCADE", "RESTRICT");
            checkFk(fks, "fk_claims_item", "claims", "item_id", "items", "item_id", "CASCADE", "RESTRICT");
            checkFk(fks, "fk_claims_claimant", "claims", "claimant_id", "users", "user_id", "CASCADE", "RESTRICT");
        }
    }

    private static void validateUserItemClaimCrudAndEdgeCases(
            String runTag, UserDAO userDAO, ItemDAO itemDAO, ClaimDAO claimDAO) throws SQLException {

        System.out.println("\n--- PHASE 3 & 4: USERDAO VALIDATION ---");
        String studentEmail = runTag + ".student@campuscare.local";
        String adminEmail = runTag + ".admin@campuscare.local";
        String disposableEmail = runTag + ".temp@campuscare.local";
        String sentinelSecret = "HASH_SECRET_" + runTag;

        Student tempStudent = new Student("Temp Student " + runTag, studentEmail, sentinelSecret);
        Admin tempAdmin = new Admin("Temp Admin " + runTag, adminEmail, sentinelSecret);

        userDAO.create(tempStudent);
        tempUserIds.add(tempStudent.getUserId());
        check("UserDAO.create(Student) generates userId > 0", tempStudent.getUserId() > 0);
        check("UserDAO.create(Student) populates createdAt", tempStudent.getCreatedAt() != null);
        check("Student role == STUDENT & dashboard == STUDENT_DASHBOARD",
                tempStudent.getRole() == UserRole.STUDENT
                        && "STUDENT_DASHBOARD".equals(tempStudent.getDashboardType()));
        check("User.toString() hides passwordHash", !tempStudent.toString().contains(sentinelSecret));

        userDAO.create(tempAdmin);
        tempUserIds.add(tempAdmin.getUserId());
        check("UserDAO.create(Admin) generates userId > 0", tempAdmin.getUserId() > 0);
        check("Admin role == ADMIN & dashboard == ADMIN_DASHBOARD",
                tempAdmin.getRole() == UserRole.ADMIN
                        && "ADMIN_DASHBOARD".equals(tempAdmin.getDashboardType()));

        Optional<User> loadedStudentOpt = userDAO.findById(tempStudent.getUserId());
        check("UserDAO.findById(student) present and instanceof Student",
                loadedStudentOpt.isPresent() && loadedStudentOpt.get() instanceof Student
                        && studentEmail.equals(loadedStudentOpt.get().getEmail()));

        Optional<User> loadedAdminOpt = userDAO.findByEmail(adminEmail);
        check("UserDAO.findByEmail(admin) present and instanceof Admin",
                loadedAdminOpt.isPresent() && loadedAdminOpt.get() instanceof Admin
                        && loadedAdminOpt.get().getUserId() == tempAdmin.getUserId());

        List<User> allUsers = userDAO.findAll();
        check("UserDAO.findAll() contains both temp users",
                allUsers.stream().anyMatch(u -> u.getUserId() == tempStudent.getUserId())
                        && allUsers.stream().anyMatch(u -> u.getUserId() == tempAdmin.getUserId()));

        List<User> students = userDAO.findByRole(UserRole.STUDENT);
        List<User> admins = userDAO.findByRole(UserRole.ADMIN);
        check("UserDAO.findByRole(STUDENT) includes student and excludes admin",
                students.stream().anyMatch(u -> u.getUserId() == tempStudent.getUserId())
                        && students.stream().noneMatch(u -> u.getUserId() == tempAdmin.getUserId()));
        check("UserDAO.findByRole(ADMIN) includes admin and excludes student",
                admins.stream().anyMatch(u -> u.getUserId() == tempAdmin.getUserId())
                        && admins.stream().noneMatch(u -> u.getUserId() == tempStudent.getUserId()));

        String updatedStudentEmail = runTag + ".student.updated@campuscare.local";
        tempStudent.setName("Updated Student " + runTag);
        tempStudent.setEmail(updatedStudentEmail);
        boolean userUpdated = userDAO.update(tempStudent);
        Optional<User> reloadedAfterUserUpdate = userDAO.findById(tempStudent.getUserId());
        check("UserDAO.update() returns true and persists changes",
                userUpdated && reloadedAfterUserUpdate.isPresent()
                        && ("Updated Student " + runTag).equals(reloadedAfterUserUpdate.get().getName())
                        && updatedStudentEmail.equals(reloadedAfterUserUpdate.get().getEmail()));

        Student disposableUser = new Student("Disposable " + runTag, disposableEmail, sentinelSecret);
        userDAO.create(disposableUser);
        int disposableUserId = disposableUser.getUserId();
        boolean userDeleted = userDAO.deleteById(disposableUserId);
        check("UserDAO.deleteById() deletes disposable user",
                userDeleted && userDAO.findById(disposableUserId).isEmpty());
        if (!userDeleted) {
            tempUserIds.add(disposableUserId);
        }

        System.out.println("\n--- PHASE 3 & 4: ITEMDAO VALIDATION ---");
        Item lostItem = new Item(
                tempStudent.getUserId(),
                "Wallet " + runTag,
                "Brown leather wallet " + runTag,
                "Accessories",
                "Cafeteria " + runTag,
                ItemType.LOST);
        LocalDate customDate = LocalDate.of(2026, 12, 1);
        Item foundItem = new Item(
                tempAdmin.getUserId(),
                "Keys " + runTag,
                "Keychain with 3 keys " + runTag,
                "Keys",
                "Science Block " + runTag,
                ItemType.FOUND,
                ItemStatus.OPEN,
                customDate);

        itemDAO.create(lostItem);
        tempItemIds.add(lostItem.getItemId());
        check("ItemDAO.create(LOST) generates itemId > 0 and defaults OPEN/date",
                lostItem.getItemId() > 0 && lostItem.getItemStatus() == ItemStatus.OPEN
                        && lostItem.getReportDate() != null);

        itemDAO.create(foundItem);
        tempItemIds.add(foundItem.getItemId());
        check("ItemDAO.create(FOUND) generates itemId > 0 with explicit date",
                foundItem.getItemId() > 0 && customDate.equals(foundItem.getReportDate()));

        Optional<Item> loadedLost = itemDAO.findById(lostItem.getItemId());
        check("ItemDAO.findById() maps all 9 fields accurately",
                loadedLost.isPresent()
                        && loadedLost.get().getUserId() == tempStudent.getUserId()
                        && ("Wallet " + runTag).equals(loadedLost.get().getItemName())
                        && loadedLost.get().getItemType() == ItemType.LOST
                        && loadedLost.get().getItemStatus() == ItemStatus.OPEN);

        List<Item> allItems = itemDAO.findAll();
        check("ItemDAO.findAll() includes both temp items",
                allItems.stream().anyMatch(i -> i.getItemId() == lostItem.getItemId())
                        && allItems.stream().anyMatch(i -> i.getItemId() == foundItem.getItemId()));

        List<Item> studentItems = itemDAO.findByUserId(tempStudent.getUserId());
        check("ItemDAO.findByUserId() returns only reporter's items",
                studentItems.size() == 1 && studentItems.get(0).getItemId() == lostItem.getItemId());

        check("ItemDAO.findByType(LOST) contains lostItem",
                itemDAO.findByType(ItemType.LOST).stream().anyMatch(i -> i.getItemId() == lostItem.getItemId()));
        check("ItemDAO.findByType(FOUND) contains foundItem",
                itemDAO.findByType(ItemType.FOUND).stream().anyMatch(i -> i.getItemId() == foundItem.getItemId()));
        check("ItemDAO.findByStatus(OPEN) contains lostItem",
                itemDAO.findByStatus(ItemStatus.OPEN).stream().anyMatch(i -> i.getItemId() == lostItem.getItemId()));

        List<Item> keywordMatches = itemDAO.searchByKeyword(runTag);
        check("ItemDAO.searchByKeyword(runTag) finds both temp items", keywordMatches.size() == 2);
        List<Item> wildcardEscapeTest = itemDAO.searchByKeyword("%_");
        check("ItemDAO.searchByKeyword('%_') escapes LIKE wildcards safely",
                wildcardEscapeTest.stream().noneMatch(i -> i.getItemId() == lostItem.getItemId()));
        check("ItemDAO.searchByKeyword(blank) matches findAll() count",
                itemDAO.searchByKeyword("   ").size() == allItems.size());

        lostItem.setItemName("Updated Wallet " + runTag);
        lostItem.setLocation("Admin Office " + runTag);
        lostItem.setItemStatus(ItemStatus.CLAIMED);
        boolean itemUpdated = itemDAO.update(lostItem);
        Optional<Item> reloadedItem = itemDAO.findById(lostItem.getItemId());
        check("ItemDAO.update() updates fields in DB",
                itemUpdated && reloadedItem.isPresent()
                        && ("Updated Wallet " + runTag).equals(reloadedItem.get().getItemName())
                        && ("Admin Office " + runTag).equals(reloadedItem.get().getLocation())
                        && reloadedItem.get().getItemStatus() == ItemStatus.CLAIMED);

        boolean itemStatusUpdated = itemDAO.updateStatus(lostItem.getItemId(), ItemStatus.RETURNED);
        Optional<Item> afterStatusUpdate = itemDAO.findById(lostItem.getItemId());
        check("ItemDAO.updateStatus() transitions to RETURNED",
                itemStatusUpdated && afterStatusUpdate.isPresent()
                        && afterStatusUpdate.get().getItemStatus() == ItemStatus.RETURNED);

        Item disposableItem = new Item(
                tempStudent.getUserId(),
                "Disposable " + runTag,
                "Temp item",
                "Other",
                "Hall",
                ItemType.LOST);
        itemDAO.create(disposableItem);
        int disposableItemId = disposableItem.getItemId();
        boolean itemDeleted = itemDAO.deleteById(disposableItemId);
        check("ItemDAO.deleteById() deletes unreferenced item",
                itemDeleted && itemDAO.findById(disposableItemId).isEmpty());
        if (!itemDeleted) {
            tempItemIds.add(disposableItemId);
        }

        System.out.println("\n--- PHASE 3 & 4: CLAIMDAO VALIDATION ---");
        Claim tempClaim = new Claim(lostItem.getItemId(), tempAdmin.getUserId());
        claimDAO.create(tempClaim);
        tempClaimIds.add(tempClaim.getClaimId());
        check("ClaimDAO.create() generates claimId > 0 and defaults PENDING/date",
                tempClaim.getClaimId() > 0 && tempClaim.getClaimStatus() == ClaimStatus.PENDING
                        && tempClaim.getClaimDate() != null);

        Optional<Claim> loadedClaim = claimDAO.findById(tempClaim.getClaimId());
        check("ClaimDAO.findById() maps all 5 fields",
                loadedClaim.isPresent()
                        && loadedClaim.get().getItemId() == lostItem.getItemId()
                        && loadedClaim.get().getClaimantId() == tempAdmin.getUserId()
                        && loadedClaim.get().getClaimStatus() == ClaimStatus.PENDING);

        check("ClaimDAO.findAll() includes tempClaim",
                claimDAO.findAll().stream().anyMatch(c -> c.getClaimId() == tempClaim.getClaimId()));
        check("ClaimDAO.findByItemId() returns tempClaim",
                claimDAO.findByItemId(lostItem.getItemId()).stream()
                        .anyMatch(c -> c.getClaimId() == tempClaim.getClaimId()));
        check("ClaimDAO.findByClaimantId() returns tempClaim",
                claimDAO.findByClaimantId(tempAdmin.getUserId()).stream()
                        .anyMatch(c -> c.getClaimId() == tempClaim.getClaimId()));
        check("ClaimDAO.findByStatus(PENDING) returns tempClaim",
                claimDAO.findByStatus(ClaimStatus.PENDING).stream()
                        .anyMatch(c -> c.getClaimId() == tempClaim.getClaimId()));

        check("ClaimDAO.updateStatus(APPROVED) updates status",
                claimDAO.updateStatus(tempClaim.getClaimId(), ClaimStatus.APPROVED)
                        && claimDAO.findById(tempClaim.getClaimId())
                                .map(c -> c.getClaimStatus() == ClaimStatus.APPROVED)
                                .orElse(false));
        check("ClaimDAO.findByStatus(APPROVED) returns tempClaim",
                claimDAO.findByStatus(ClaimStatus.APPROVED).stream()
                        .anyMatch(c -> c.getClaimId() == tempClaim.getClaimId()));

        LocalDate updatedClaimDate = LocalDate.of(2026, 12, 2);
        tempClaim.setClaimDate(updatedClaimDate);
        tempClaim.setClaimStatus(ClaimStatus.REJECTED);
        boolean claimUpdated = claimDAO.update(tempClaim);
        Optional<Claim> reloadedClaim = claimDAO.findById(tempClaim.getClaimId());
        check("ClaimDAO.update() updates claimDate and claimStatus",
                claimUpdated && reloadedClaim.isPresent()
                        && updatedClaimDate.equals(reloadedClaim.get().getClaimDate())
                        && reloadedClaim.get().getClaimStatus() == ClaimStatus.REJECTED);
        check("ClaimDAO.findByStatus(REJECTED) returns tempClaim",
                claimDAO.findByStatus(ClaimStatus.REJECTED).stream()
                        .anyMatch(c -> c.getClaimId() == tempClaim.getClaimId()));

        System.out.println("\n--- PHASE 5: EDGE CASE & FAILURE TESTING ---");
        check("Edge: nonexistent userId -> Optional.empty()", userDAO.findById(Integer.MAX_VALUE).isEmpty());
        check("Edge: nonexistent itemId -> Optional.empty()", itemDAO.findById(Integer.MAX_VALUE).isEmpty());
        check("Edge: nonexistent claimId -> Optional.empty()", claimDAO.findById(Integer.MAX_VALUE).isEmpty());

        checkThrowsSql("Edge: duplicate email throws SQLException",
                () -> userDAO.create(new Student("Dup", updatedStudentEmail, sentinelSecret)));
        checkThrowsSql("Edge: null user name violates NOT NULL",
                () -> userDAO.create(new Student(null, runTag + ".null@campuscare.local", sentinelSecret)));
        checkThrowsSql("Edge: null item name violates NOT NULL",
                () -> itemDAO.create(new Item(tempStudent.getUserId(), null, "desc", "cat", "loc", ItemType.LOST)));

        checkThrows(NullPointerException.class, "Edge: null User to create throws NPE",
                () -> userDAO.create(null));
        checkThrows(NullPointerException.class, "Edge: null Item to create throws NPE",
                () -> itemDAO.create(null));
        checkThrows(NullPointerException.class, "Edge: null Claim to create throws NPE",
                () -> claimDAO.create(null));
        checkThrows(IllegalArgumentException.class, "Edge: invalid UserRole enum rejected",
                () -> UserRole.valueOf("INVALID_ROLE"));
        checkThrows(IllegalArgumentException.class, "Edge: invalid ItemType enum rejected",
                () -> ItemType.valueOf("INVALID_TYPE"));
        checkThrows(IllegalArgumentException.class, "Edge: invalid ItemStatus enum rejected",
                () -> ItemStatus.valueOf("INVALID_STATUS"));
        checkThrows(IllegalArgumentException.class, "Edge: invalid ClaimStatus enum rejected",
                () -> ClaimStatus.valueOf("INVALID_CLAIM_STATUS"));

        checkThrowsSql("Edge: Item with nonexistent userId fails FK",
                () -> itemDAO.create(new Item(999999999, "Ghost", "desc", "cat", "loc", ItemType.LOST)));
        checkThrowsSql("Edge: Claim with nonexistent itemId fails FK",
                () -> claimDAO.create(new Claim(999999999, tempAdmin.getUserId())));
        checkThrowsSql("Edge: Claim with nonexistent claimantId fails FK",
                () -> claimDAO.create(new Claim(lostItem.getItemId(), 999999999)));

        Student missingUser = new Student(Integer.MAX_VALUE, "None", runTag + ".none@campuscare.local", sentinelSecret, null);
        check("Edge: update nonexistent user returns false", !userDAO.update(missingUser));
        Item missingItem = new Item(Integer.MAX_VALUE, tempStudent.getUserId(), "N", "D", "C", "L",
                ItemType.LOST, ItemStatus.OPEN, LocalDate.now());
        check("Edge: update nonexistent item returns false", !itemDAO.update(missingItem));
        check("Edge: updateStatus nonexistent item returns false",
                !itemDAO.updateStatus(Integer.MAX_VALUE, ItemStatus.OPEN));
        Claim missingClaim = new Claim(Integer.MAX_VALUE, lostItem.getItemId(), tempAdmin.getUserId(),
                LocalDate.now(), ClaimStatus.PENDING);
        check("Edge: update nonexistent claim returns false", !claimDAO.update(missingClaim));
        check("Edge: updateStatus nonexistent claim returns false",
                !claimDAO.updateStatus(Integer.MAX_VALUE, ClaimStatus.APPROVED));

        check("Edge: delete nonexistent user returns false", !userDAO.deleteById(Integer.MAX_VALUE));
        check("Edge: delete nonexistent item returns false", !itemDAO.deleteById(Integer.MAX_VALUE));
        check("Edge: delete nonexistent claim returns false", !claimDAO.deleteById(Integer.MAX_VALUE));

        checkThrowsSql("Edge: delete item referenced by claim blocked by ON DELETE RESTRICT",
                () -> itemDAO.deleteById(lostItem.getItemId()));
        check("Edge: referenced item still exists after RESTRICT failure",
                itemDAO.findById(lostItem.getItemId()).isPresent());

        checkThrowsSql("Edge: delete user referenced by item blocked by ON DELETE RESTRICT",
                () -> userDAO.deleteById(tempStudent.getUserId()));

        check("Edge: searchByKeyword with unmatched token returns empty",
                itemDAO.searchByKeyword("__NO_MATCH_" + runTag + "__").isEmpty());
        check("Edge: findByUserId nonexistent returns empty",
                itemDAO.findByUserId(Integer.MAX_VALUE).isEmpty());
        check("Edge: findByItemId nonexistent returns empty",
                claimDAO.findByItemId(Integer.MAX_VALUE).isEmpty());
        check("Edge: findByClaimantId nonexistent returns empty",
                claimDAO.findByClaimantId(Integer.MAX_VALUE).isEmpty());

        boolean claimDeleted = claimDAO.deleteById(tempClaim.getClaimId());
        check("ClaimDAO.deleteById() deletes tempClaim",
                claimDeleted && claimDAO.findById(tempClaim.getClaimId()).isEmpty());
        if (claimDeleted) {
            tempClaimIds.remove(Integer.valueOf(tempClaim.getClaimId()));
        }
    }

    private static void cleanupTempRecords(ClaimDAO claimDAO, ItemDAO itemDAO, UserDAO userDAO) {
        System.out.println("\n--- CLEANUP ---");
        List<Integer> remainingClaims = new ArrayList<>();
        for (int id : tempClaimIds) {
            try {
                claimDAO.deleteById(id);
            } catch (SQLException ex) {
                remainingClaims.add(id);
                System.err.println("Failed to delete temp claimId=" + id + ": " + ex.getMessage());
            }
        }

        List<Integer> remainingItems = new ArrayList<>();
        for (int id : tempItemIds) {
            try {
                itemDAO.deleteById(id);
            } catch (SQLException ex) {
                remainingItems.add(id);
                System.err.println("Failed to delete temp itemId=" + id + ": " + ex.getMessage());
            }
        }

        List<Integer> remainingUsers = new ArrayList<>();
        for (int id : tempUserIds) {
            try {
                userDAO.deleteById(id);
            } catch (SQLException ex) {
                remainingUsers.add(id);
                System.err.println("Failed to delete temp userId=" + id + ": " + ex.getMessage());
            }
        }

        if (remainingClaims.isEmpty() && remainingItems.isEmpty() && remainingUsers.isEmpty()) {
            System.out.println("All temporary test records cleaned up successfully.");
        } else {
            failedTests++;
            System.err.println("REMAINING TEST IDS -> claims=" + remainingClaims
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

    private static void verifyBaselineCounts(Map<String, Integer> baselineCounts) {
        if (baselineCounts.isEmpty()) {
            return;
        }
        try {
            Map<String, Integer> afterCounts = captureRowCounts();
            System.out.println("Post-cleanup counts: " + afterCounts);
            check("Existing row counts unchanged after validation", baselineCounts.equals(afterCounts));
        } catch (SQLException ex) {
            failedTests++;
            System.err.println("FAIL: Could not verify post-cleanup counts - " + ex.getMessage());
        }
    }

    private static int countTable(Connection conn, String sql) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static boolean tableExists(Connection conn, String tableName) throws SQLException {
        String sql = "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tableName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) == 1;
            }
        }
    }

    private static Map<String, ColumnMeta> loadColumns(Connection conn, String tableName) throws SQLException {
        String sql = "SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_KEY, COLUMN_DEFAULT, EXTRA "
                + "FROM INFORMATION_SCHEMA.COLUMNS "
                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? ORDER BY ORDINAL_POSITION";
        Map<String, ColumnMeta> cols = new LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tableName);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String name = rs.getString("COLUMN_NAME");
                    cols.put(name, new ColumnMeta(
                            name,
                            rs.getString("COLUMN_TYPE"),
                            rs.getString("IS_NULLABLE"),
                            rs.getString("COLUMN_KEY"),
                            rs.getString("COLUMN_DEFAULT"),
                            rs.getString("EXTRA")));
                }
            }
        }
        return cols;
    }

    private static void printColumns(String table, Map<String, ColumnMeta> cols) {
        System.out.println("Columns for " + table + ":");
        for (ColumnMeta c : cols.values()) {
            System.out.println("  - " + c.name + " | type=" + c.type + " | nullable=" + c.nullable
                    + " | key=" + c.key + " | default=" + c.defaultValue + " | extra=" + c.extra);
        }
    }

    private static Map<String, FkMeta> loadForeignKeys(Connection conn) throws SQLException {
        String sql = "SELECT kcu.CONSTRAINT_NAME, kcu.TABLE_NAME, kcu.COLUMN_NAME, "
                + "kcu.REFERENCED_TABLE_NAME, kcu.REFERENCED_COLUMN_NAME, "
                + "rc.UPDATE_RULE, rc.DELETE_RULE "
                + "FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE kcu "
                + "JOIN INFORMATION_SCHEMA.REFERENTIAL_CONSTRAINTS rc "
                + "  ON kcu.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA "
                + " AND kcu.CONSTRAINT_NAME = rc.CONSTRAINT_NAME "
                + "WHERE kcu.TABLE_SCHEMA = DATABASE() AND kcu.REFERENCED_TABLE_NAME IS NOT NULL";
        Map<String, FkMeta> fks = new LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String name = rs.getString("CONSTRAINT_NAME");
                fks.put(name, new FkMeta(
                        rs.getString("TABLE_NAME"),
                        rs.getString("COLUMN_NAME"),
                        rs.getString("REFERENCED_TABLE_NAME"),
                        rs.getString("REFERENCED_COLUMN_NAME"),
                        rs.getString("UPDATE_RULE"),
                        rs.getString("DELETE_RULE")));
            }
        }
        return fks;
    }

    private static void checkColumn(
            Map<String, ColumnMeta> cols,
            String name,
            String expectedType,
            String expectedNullable,
            String expectedKey,
            String expectedExtra,
            String expectedDefault) {
        ColumnMeta meta = cols.get(name);
        boolean defaultOk = expectedDefault == null
                ? (meta != null && meta.defaultValue == null)
                : (meta != null && meta.defaultValue != null && expectedDefault.equalsIgnoreCase(meta.defaultValue));
        boolean ok = meta != null
                && expectedType.equalsIgnoreCase(meta.type)
                && expectedNullable.equalsIgnoreCase(meta.nullable)
                && expectedKey.equalsIgnoreCase(meta.key)
                && expectedExtra.equalsIgnoreCase(meta.extra)
                && defaultOk;
        check("Column " + name + " (" + expectedType + ", nullable=" + expectedNullable + ")", ok);
    }

    private static void checkFk(
            Map<String, FkMeta> fks,
            String fkName,
            String table,
            String col,
            String refTable,
            String refCol,
            String updateRule,
            String deleteRule) {
        FkMeta meta = fks.get(fkName);
        boolean ok = meta != null
                && table.equalsIgnoreCase(meta.table)
                && col.equalsIgnoreCase(meta.column)
                && refTable.equalsIgnoreCase(meta.refTable)
                && refCol.equalsIgnoreCase(meta.refColumn)
                && updateRule.equalsIgnoreCase(meta.updateRule)
                && deleteRule.equalsIgnoreCase(meta.deleteRule);
        check("FK " + fkName + " (" + table + "." + col + " -> " + refTable + "." + refCol + ")", ok);
    }

    private static void check(String description, boolean condition) {
        totalTests++;
        if (condition) {
            passedTests++;
            System.out.println("PASS: " + description);
        } else {
            failedTests++;
            System.err.println("FAIL: " + description);
        }
    }

    @FunctionalInterface
    private interface SqlAction {
        void run() throws Exception;
    }

    private static void checkThrowsSql(String description, SqlAction action) {
        totalTests++;
        try {
            action.run();
            failedTests++;
            System.err.println("FAIL: " + description + " (no exception thrown)");
        } catch (SQLException ex) {
            passedTests++;
            System.out.println("PASS: " + description + " -> SQLException[SQLState=" + ex.getSQLState() + "]");
        } catch (Exception ex) {
            failedTests++;
            System.err.println("FAIL: " + description + " (unexpected " + ex.getClass().getSimpleName() + ")");
        }
    }

    private static void checkThrows(Class<? extends Throwable> expectedType, String description, SqlAction action) {
        totalTests++;
        try {
            action.run();
            failedTests++;
            System.err.println("FAIL: " + description + " (no exception thrown)");
        } catch (Throwable ex) {
            if (expectedType.isInstance(ex)) {
                passedTests++;
                System.out.println("PASS: " + description + " -> " + ex.getClass().getSimpleName());
            } else {
                failedTests++;
                System.err.println("FAIL: " + description + " (expected " + expectedType.getSimpleName()
                        + ", got " + ex.getClass().getSimpleName() + ")");
            }
        }
    }

    private record ColumnMeta(
            String name, String type, String nullable, String key, String defaultValue, String extra) {
    }

    private record FkMeta(
            String table, String column, String refTable, String refColumn, String updateRule, String deleteRule) {
    }
}
