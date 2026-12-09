-- CampusCare V2 Migration Script (Idempotent for MySQL 8.4)
-- Adds support for:
--   1. Existing LOST report -> Finder submission -> Admin approval lifecycle (FOUND state)
--   2. Persistent item & evidence photographs (item_photos)
--   3. Returned items history metadata on items
--   4. In-app notifications (notifications)
-- Preserves all existing users, items, and claims records.

USE campuscare_db;

-- 1. Expand items.item_status ENUM non-destructively to include FOUND
ALTER TABLE items
    MODIFY COLUMN item_status ENUM('OPEN', 'FOUND', 'CLAIMED', 'RETURNED')
        NOT NULL DEFAULT 'OPEN';

-- 2. Helper procedures for idempotent column, index, and FK additions on MySQL 8.4
DROP PROCEDURE IF EXISTS campuscare_add_col_if_missing;
DROP PROCEDURE IF EXISTS campuscare_add_fk_if_missing;
DROP PROCEDURE IF EXISTS campuscare_add_idx_if_missing;

DELIMITER $$

CREATE PROCEDURE campuscare_add_col_if_missing(
    IN p_table VARCHAR(64),
    IN p_column VARCHAR(64),
    IN p_definition VARCHAR(512)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND COLUMN_NAME = p_column
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE ', p_table, ' ADD COLUMN ', p_column, ' ', p_definition);
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$

CREATE PROCEDURE campuscare_add_fk_if_missing(
    IN p_table VARCHAR(64),
    IN p_constraint VARCHAR(64),
    IN p_definition VARCHAR(512)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND CONSTRAINT_NAME = p_constraint
          AND CONSTRAINT_TYPE = 'FOREIGN KEY'
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE ', p_table, ' ADD CONSTRAINT ', p_constraint, ' ', p_definition);
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$

CREATE PROCEDURE campuscare_add_idx_if_missing(
    IN p_table VARCHAR(64),
    IN p_index VARCHAR(64),
    IN p_columns VARCHAR(256)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND INDEX_NAME = p_index
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE ', p_table, ' ADD INDEX ', p_index, ' (', p_columns, ')');
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$

DELIMITER ;

-- 3. Add found & return lifecycle columns to items
CALL campuscare_add_col_if_missing('items', 'found_by_user_id', 'INT NULL');
CALL campuscare_add_col_if_missing('items', 'found_location', 'VARCHAR(150) NULL');
CALL campuscare_add_col_if_missing('items', 'found_at', 'DATETIME NULL');
CALL campuscare_add_col_if_missing('items', 'found_approved_by_admin_id', 'INT NULL');
CALL campuscare_add_col_if_missing('items', 'found_approved_at', 'DATETIME NULL');
CALL campuscare_add_col_if_missing('items', 'returned_at', 'DATETIME NULL');
CALL campuscare_add_col_if_missing('items', 'returned_by_user_id', 'INT NULL');
CALL campuscare_add_col_if_missing('items', 'return_notes', 'TEXT NULL');

CALL campuscare_add_fk_if_missing(
    'items',
    'fk_items_found_by',
    'FOREIGN KEY (found_by_user_id) REFERENCES users(user_id) ON UPDATE CASCADE ON DELETE RESTRICT'
);
CALL campuscare_add_fk_if_missing(
    'items',
    'fk_items_found_approved_by',
    'FOREIGN KEY (found_approved_by_admin_id) REFERENCES users(user_id) ON UPDATE CASCADE ON DELETE RESTRICT'
);
CALL campuscare_add_fk_if_missing(
    'items',
    'fk_items_returned_by',
    'FOREIGN KEY (returned_by_user_id) REFERENCES users(user_id) ON UPDATE CASCADE ON DELETE RESTRICT'
);
CALL campuscare_add_idx_if_missing('items', 'idx_items_status', 'item_status');

DROP PROCEDURE IF EXISTS campuscare_add_col_if_missing;
DROP PROCEDURE IF EXISTS campuscare_add_fk_if_missing;
DROP PROCEDURE IF EXISTS campuscare_add_idx_if_missing;

-- 4. Create found_item_submissions table
CREATE TABLE IF NOT EXISTS found_item_submissions (
    submission_id INT AUTO_INCREMENT PRIMARY KEY,
    item_id INT NOT NULL,
    finder_user_id INT NOT NULL,
    found_location VARCHAR(150) NOT NULL,
    found_at DATETIME NOT NULL,
    notes TEXT NOT NULL,
    admin_message TEXT NULL,
    contact_info VARCHAR(150) NULL,
    submission_status ENUM('PENDING', 'APPROVED', 'REJECTED') NOT NULL DEFAULT 'PENDING',
    reviewed_by_admin_id INT NULL,
    reviewed_at DATETIME NULL,
    rejection_reason TEXT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_found_sub_item (item_id),
    INDEX idx_found_sub_finder (finder_user_id),
    INDEX idx_found_sub_status (submission_status),

    CONSTRAINT fk_found_sub_item
        FOREIGN KEY (item_id)
        REFERENCES items(item_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,

    CONSTRAINT fk_found_sub_finder
        FOREIGN KEY (finder_user_id)
        REFERENCES users(user_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,

    CONSTRAINT fk_found_sub_admin
        FOREIGN KEY (reviewed_by_admin_id)
        REFERENCES users(user_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT
) ENGINE=InnoDB;

-- 5. Create item_photos table for persistent BLOB storage
CREATE TABLE IF NOT EXISTS item_photos (
    photo_id INT AUTO_INCREMENT PRIMARY KEY,
    item_id INT NOT NULL,
    submission_id INT NULL,
    uploaded_by_user_id INT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(50) NOT NULL,
    photo_data MEDIUMBLOB NOT NULL,
    uploaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_item_photos_item (item_id),
    INDEX idx_item_photos_submission (submission_id),

    CONSTRAINT fk_item_photos_item
        FOREIGN KEY (item_id)
        REFERENCES items(item_id)
        ON UPDATE CASCADE
        ON DELETE CASCADE,

    CONSTRAINT fk_item_photos_submission
        FOREIGN KEY (submission_id)
        REFERENCES found_item_submissions(submission_id)
        ON UPDATE CASCADE
        ON DELETE CASCADE,

    CONSTRAINT fk_item_photos_uploader
        FOREIGN KEY (uploaded_by_user_id)
        REFERENCES users(user_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT
) ENGINE=InnoDB;

-- 6. Create notifications table
CREATE TABLE IF NOT EXISTS notifications (
    notification_id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    item_id INT NULL,
    claim_id INT NULL,
    submission_id INT NULL,
    notification_type VARCHAR(60) NOT NULL,
    message TEXT NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_notifications_user_read (user_id, is_read, created_at),

    CONSTRAINT fk_notifications_user
        FOREIGN KEY (user_id)
        REFERENCES users(user_id)
        ON UPDATE CASCADE
        ON DELETE CASCADE,

    CONSTRAINT fk_notifications_item
        FOREIGN KEY (item_id)
        REFERENCES items(item_id)
        ON UPDATE CASCADE
        ON DELETE CASCADE,

    CONSTRAINT fk_notifications_claim
        FOREIGN KEY (claim_id)
        REFERENCES claims(claim_id)
        ON UPDATE CASCADE
        ON DELETE CASCADE,

    CONSTRAINT fk_notifications_submission
        FOREIGN KEY (submission_id)
        REFERENCES found_item_submissions(submission_id)
        ON UPDATE CASCADE
        ON DELETE CASCADE
) ENGINE=InnoDB;
