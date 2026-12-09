-- CampusCare Database Schema
-- Authoritative schema for reproducible setup and project documentation.
-- Safe for clean installations; uses IF NOT EXISTS and avoids destructive operations.

CREATE DATABASE IF NOT EXISTS campuscare_db;
USE campuscare_db;

-- TABLE 1: USERS
CREATE TABLE IF NOT EXISTS users (
    user_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role ENUM('STUDENT', 'ADMIN') NOT NULL DEFAULT 'STUDENT',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- TABLE 2: ITEMS
CREATE TABLE IF NOT EXISTS items (
    item_id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    item_name VARCHAR(120) NOT NULL,
    description TEXT NOT NULL,
    category VARCHAR(60) NOT NULL,
    location VARCHAR(150) NOT NULL,
    item_type ENUM('LOST', 'FOUND') NOT NULL,
    item_status ENUM('OPEN', 'FOUND', 'CLAIMED', 'RETURNED')
        NOT NULL DEFAULT 'OPEN',
    report_date DATE NOT NULL DEFAULT (CURRENT_DATE),
    found_by_user_id INT NULL,
    found_location VARCHAR(150) NULL,
    found_at DATETIME NULL,
    found_approved_by_admin_id INT NULL,
    found_approved_at DATETIME NULL,
    returned_at DATETIME NULL,
    returned_by_user_id INT NULL,
    return_notes TEXT NULL,

    INDEX idx_items_status (item_status),

    CONSTRAINT fk_items_reporter
        FOREIGN KEY (user_id)
        REFERENCES users(user_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,

    CONSTRAINT fk_items_found_by
        FOREIGN KEY (found_by_user_id)
        REFERENCES users(user_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,

    CONSTRAINT fk_items_found_approved_by
        FOREIGN KEY (found_approved_by_admin_id)
        REFERENCES users(user_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,

    CONSTRAINT fk_items_returned_by
        FOREIGN KEY (returned_by_user_id)
        REFERENCES users(user_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT
) ENGINE=InnoDB;

-- TABLE 3: CLAIMS
CREATE TABLE IF NOT EXISTS claims (
    claim_id INT AUTO_INCREMENT PRIMARY KEY,
    item_id INT NOT NULL,
    claimant_id INT NOT NULL,
    claim_date DATE NOT NULL DEFAULT (CURRENT_DATE),
    claim_status ENUM('PENDING', 'APPROVED', 'REJECTED')
        NOT NULL DEFAULT 'PENDING',

    CONSTRAINT fk_claims_item
        FOREIGN KEY (item_id)
        REFERENCES items(item_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,

    CONSTRAINT fk_claims_claimant
        FOREIGN KEY (claimant_id)
        REFERENCES users(user_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT
) ENGINE=InnoDB;

-- TABLE 4: FOUND ITEM SUBMISSIONS
CREATE TABLE IF NOT EXISTS found_item_submissions (
    submission_id INT AUTO_INCREMENT PRIMARY KEY,
    item_id INT NOT NULL,
    finder_user_id INT NOT NULL,
    found_location VARCHAR(150) NOT NULL,
    found_at DATETIME NOT NULL,
    notes TEXT NOT NULL,
    admin_message TEXT NULL,
    contact_info VARCHAR(150) NULL,
    submission_status ENUM('PENDING', 'APPROVED', 'REJECTED')
        NOT NULL DEFAULT 'PENDING',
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

-- TABLE 5: ITEM PHOTOS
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

-- TABLE 6: IN-APP NOTIFICATIONS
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
