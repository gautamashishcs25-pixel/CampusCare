package com.campuscare.dao;

import com.campuscare.model.Item;

import java.sql.SQLException;
import java.util.Optional;

/**
 * Temporary read-only smoke test for verifying {@link ItemDAO#findById(int)}
 * against the {@code campuscare_db} MySQL database for {@code item_id = 1}.
 */
public class ItemDAOFindByIdSmokeTest {

    private static final int TARGET_ITEM_ID = 1;

    /**
     * Queries {@code item_id = 1} via {@link ItemDAO#findById(int)} without
     * modifying
     * any database records.
     *
     * @param args command-line arguments (unused)
     */
    public static void main(String[] args) {
        System.out.println("Running CampusCare ItemDAO findById smoke test...");

        ItemDAO itemDAO = new ItemDAO();

        try {
            Optional<Item> result = itemDAO.findById(TARGET_ITEM_ID);
            if (result.isPresent()) {
                Item item = result.get();
                System.out.println("SUCCESS: Found item with itemId = " + TARGET_ITEM_ID + ".");
                System.out.println(item.toString());
            } else {
                System.out.println("NOT FOUND: No item exists with itemId = " + TARGET_ITEM_ID + ".");
            }
        } catch (IllegalStateException ex) {
            System.err.println("FAILURE: Database configuration error - " + ex.getMessage());
            System.exit(1);
        } catch (SQLException ex) {
            System.err.println(
                    "FAILURE: Failed to query item by ID (SQLState="
                            + ex.getSQLState()
                            + ", ErrorCode="
                            + ex.getErrorCode()
                            + ") - "
                            + ex.getMessage());
            System.exit(1);
        }
    }
}
