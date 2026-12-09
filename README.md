# CampusCare — Centralized Lost and Found Management System

**CampusCare** is a Java Swing desktop application backed by MySQL and JDBC for educational institutions to centralize the reporting, discovery, finder verification, ownership claiming, photo documentation, notification, and return history of lost and found belongings.

> **Status:** Complete V2 Application — Domain Models (`model`), JDBC/Security Utilities (`util`), JDBC DAOs (`dao`), Transactional Business Services (`service`), Java Swing Desktop UI (`ui`), Idempotent V2 SQL Migration (`database/migrations/`), and Live MySQL Validation Runners (`src/test/java`) are implemented and compiled cleanly (`mvn clean package`).

---

## Key Features

### Student Portal (`StudentDashboardFrame`)
- **Student Registration & Authentication:** Self-registration (`STUDENT` role) and login with PBKDF2-HMAC-SHA256 password hashing.
- **Lost & Found Listings:** Keyword search and filtering by `LOST`/`FOUND` type and lifecycle status (`OPEN`, `FOUND — Awaiting Return`, `CLAIMED`, `RETURNED`).
- **"I FOUND THIS ITEM" Workflow (No Duplicate Items):** Respond directly to an existing `LOST` report with found location, date/time, observations, optional admin message, contact info, and up to 3 evidence photos without creating a duplicate row in `items`.
- **Ownership Claims:** Submit ownership claims on `OPEN` or `FOUND` items independently from finder submissions.
- **Photo Uploads & Previews:** Attach up to 3 JPG/JPEG/PNG photographs (max 5 MB each) via `JFileChooser` with live thumbnail previews, removal controls, and persistent MySQL `MEDIUMBLOB` storage.
- **In-App Notifications:** Unread counter badge, notification viewer, mark-as-read controls, and quick item navigation.
- **Returned Items History:** Accessible via the **RETURNED ITEMS HISTORY** button on the Lost & Found page, scoped to items the student reported, found, or claimed.

### Administrator Portal (`AdminDashboardFrame`)
- **Pending Found Reports Review:** Inspect finder submissions alongside the original `LOST` item, reporter details, finder details, notes, and attached evidence photos; approve (atomically transitions existing item to `FOUND — Awaiting Return` and notifies reporter, finder, and any approved claimant) or reject with an optional reason.
- **FOUND — Awaiting Return Queue:** View verified found items and complete returns (`RETURNED`) with handover notes (`returned_at`, `returned_by_user_id`, `return_notes`).
- **Ownership Claim Review:** Approve or reject ownership claims independently; approving a claim on an already-`FOUND` item notifies the claimant of its `FOUND` status.
- **Returned Items History & Users Directory:** Full campus-wide search across returned items (with original details, photos, finder details, and claim info) and read-only user directory.

---

## Technology Stack

| Component | Technology |
| :--- | :--- |
| Language | Java 21 (`--release 21`) |
| Desktop UI | Java Swing (`LoginFrame`, `StudentDashboardFrame`, `AdminDashboardFrame`) |
| Password Security | PBKDF2-HMAC-SHA256 (`javax.crypto.SecretKeyFactory`, 65,536 iterations) |
| Database Connectivity | JDBC (`PreparedStatement`, explicit transactions) |
| Relational Database | MySQL Community Server 8.4 (`campuscare_db`) |
| JDBC Driver | `com.mysql:mysql-connector-j:26.10.0` |
| Build Tool | Apache Maven (`maven-compiler-plugin:3.16.0`) |

---

## Database Overview & Migrations

The authoritative schema is in [`database/schema.sql`](database/schema.sql), with six InnoDB tables:
1. `users` — Registered students and administrators (`STUDENT`, `ADMIN`).
2. `items` — Lost/found reports plus found-verification and return-history metadata (`OPEN`, `FOUND`, `CLAIMED`, `RETURNED`).
3. `claims` — Independent ownership claims (`PENDING`, `APPROVED`, `REJECTED`).
4. `found_item_submissions` — Finder reports linked to existing `LOST` items (`PENDING`, `APPROVED`, `REJECTED`).
5. `item_photos` — Persistent `MEDIUMBLOB` images for item reports (`submission_id IS NULL`) and finder submissions (`submission_id IS NOT NULL`).
6. `notifications` — Persistent deduplicated in-app notifications (`is_read`, `notification_type`, item/claim/submission links).

### Upgrading an Existing V1 Database to V2

If `campuscare_db` was created from V1, run the idempotent migration script as a MySQL admin/root user (since the restricted `campuscare_app` user intentionally only holds `SELECT, INSERT, UPDATE, DELETE` privileges):

```bash
/usr/local/mysql/bin/mysql -u root -p campuscare_db < database/migrations/V2__finder_photos_notifications_history.sql
```

Or open `database/migrations/V2__finder_photos_notifications_history.sql` in **MySQL Workbench** and execute it against `campuscare_db`.

---

## Database Configuration & Setup

1. Ensure MySQL Server `8.4` is running on `127.0.0.1:3306`.
2. For a fresh install, execute [`database/schema.sql`](database/schema.sql). For an existing V1 install, execute [`database/migrations/V2__finder_photos_notifications_history.sql`](database/migrations/V2__finder_photos_notifications_history.sql).
3. Ensure restricted application user `campuscare_app`@`127.0.0.1` has `SELECT, INSERT, UPDATE, DELETE` on `campuscare_db.*`.
4. Copy the configuration template and set local credentials (never commit `db.properties`):
   ```bash
   cp src/main/resources/db.properties.example src/main/resources/db.properties
   ```

---

## Build & Launch Instructions

### Build with Maven
```bash
mvn clean package
```
*(If `mvn` is not on your shell `PATH`, use IntelliJ IDEA's bundled Maven or `"/Applications/IntelliJ IDEA.app/Contents/plugins/maven-plugin/lib/maven3/bin/mvn"`.)*

### Launch the Desktop Application
```bash
java -cp "target/campuscare-1.0.0.jar:$(find ~/.m2/repository/com/mysql/mysql-connector-j -name '*.jar' | head -n 1)" com.campuscare.CampusCareApplication
```
Or run `com.campuscare.CampusCareApplication.main()` directly from IntelliJ IDEA.

### Signing In
- **Student:** Register directly from the **Register (Student)** tab in `LoginFrame`, then sign in on the **Sign In** tab.
- **Administrator:** Sign in using your provisioned `ADMIN` account (admin accounts cannot be self-registered from the UI; use `AuthService.registerAdmin(...)` when provisioning).

### Running Live Database Validation Runners
After `mvn clean test-compile`:
- **V2 End-to-End Workflows (Finder, Claims, Returns, Photos, Notifications):** `com.campuscare.V2EndToEndIntegrationRunner`
- **Schema & DAO CRUD Validation:** `com.campuscare.BackendValidationRunner`
- **Service & Transaction Validation:** `com.campuscare.ServiceLayerIntegrationRunner`
- **JDBC Smoke Test:** `com.campuscare.util.DatabaseConnectionSmokeTest`
