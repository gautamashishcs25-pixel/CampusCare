package com.campuscare.dao;

import com.campuscare.model.Item;
import com.campuscare.model.ItemType;

import java.sql.SQLException;

/**
 * Temporary runnable smoke test for verifying {@link ItemDAO#create(Item)}
 * against the {@code campuscare_db} MySQL database using an existing test student
 * with {@code user_id = 1}.
 */
public class ItemDAOSmokeTest {

    private static final int TEST_STUDENT_USER_ID = 1;

    /**
     * Creates a sample {@link ItemType#LOST} item for {@code user_id = 1} and
     * persists it via {@link ItemDAO#create(Item)}.
     *
     * @param args command-line arguments (unused)
     */
    public static void main(String[] args) {
        System.out.println("Running CampusCare ItemDAO smoke test...");

        Item sampleItem = new Item(
                TEST_STUDENT_USER_ID,
                "Black Laptop Backpack",
                "Black Dell backpack with a blue zipper tag and USB-C charger inside.",
                "Bags & Accessories",
                "Main Library, 2nd Floor",
                ItemType.LOST);

        ItemDAO itemDAO = new ItemDAO();

        try {
            Item savedItem = itemDAO.create(sampleItem);
            System.out.println("SUCCESS: Sample LOST item inserted into MySQL.");
            System.out.println("Generated item_id: " + savedItem.getItemId());
            System.out.println("Persisted Item: " + savedItem);
        } catch (IllegalStateException ex) {
            System.err.println("FAILURE: Database configuration error - " + ex.getMessage());
            System.exit(1);
        } catch (SQLException ex) {
            System.err.println(
                    "FAILURE: Failed to insert sample item (SQLState="
                            + ex.getSQLState()
                            + ", ErrorCode="
                            + ex.getErrorCode()
                            + ") - "
                            + ex.getMessage());
            System.exit(1);
        }
    }
}
