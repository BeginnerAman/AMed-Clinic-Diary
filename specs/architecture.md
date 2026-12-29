# AMed - Architecture & Technical Design

> **Build Rule:** 100% of compilation, testing, and signed APK generation runs in **GitHub Actions**. Never run local Android SDK, JDK, or Gradle commands. See `specs/ai-workflow-rules.md`.

## 1. Architectural Pattern
Clean **MVVM + Repository** inside a single lean Gradle module (`:app`) for fast cloud builds, simple navigation, and optimal R8 shrinking.

```text
app/src/main/java/com/amed/clinic/
  AMedApp.kt                  # Application class (crash logger, lazy DI container, backup check)
  MainActivity.kt             # Edge-to-Edge host, theme, lock/update/recovery gates
  core/
    format/                   # Rupee (en_IN), date, strip-to-unit formatters
    search/                   # Fuzzy normalization & typo-tolerant matcher
    security/                 # PIN hashing (PBKDF2), encrypted backup crypto (AES-256-GCM)
    crash/                    # Local UncaughtExceptionHandler + crash log reader/sharer
    media/                    # Bitmap downsample & ~150-300 KB JPEG compressor
    share/                    # WhatsApp/SMS/Share intent builders (zero visible dev number)
  data/
    local/
      db/                     # AMedDatabase, entities/, dao/, migrations/, seed/
      prefs/                  # DataStore Preferences wrapper (toggles, license, clinic info)
    backup/                   # 3-layer BackupManager, WorkManager worker, restore validator
    update/                   # GitHub version.json checker, APK downloader, FileProvider installer
    repository/               # PatientRepo, InventoryRepo, VisitRepo, AccountRepo, BackupRepo
  domain/
    licensing/                # DeviceIdProvider, HmacLicenseVerifier, AntiTamperGuard
    billing/                  # SplitPaymentValidator, FifoAllocator, StripUnitCalculator
    model/                    # Lean domain models & result wrappers
  ui/
    theme/                    # Color tokens, typography, shapes, spacing
    components/               # Reusable flat Bento cards, inputs, custom tooltip, banners
    navigation/               # NavHost, bottom bar (4 tabs), route definitions
    aaj/                      # Tab 1: Home dashboard + Naya Visit / Bill sheet
    patients/                 # Tab 2: Directory, Detail, Repeat, Jama Karein
    dawa/                     # Tab 3: Stock, Batches, Combo Kits, Quick Services
    hisab/                    # Tab 4: Reports, Wholesalers, Expenses, Settings, Backup, Recycle Bin
    gate/                     # Trial expired/read-only, License activation, Fix-Date, Crash recovery
```

**Dependency Injection:** Lightweight manual `AppContainer` attached to `AMedApp` (avoids Hilt/Dagger build time & APK overhead while keeping strict testability and constructor injection for ViewModels/Repositories).

## 2. Lean Tech Stack
- **Language / UI:** Kotlin, Jetpack Compose (Material 3), Navigation Compose, Lifecycle Compose.
- **Persistence:** Room (SQLite WAL mode, `exportSchema = true`) + Jetpack DataStore (Preferences).
- **Async / Background:** Kotlin Coroutines/Flow, WorkManager (periodic daily internal backup only).
- **Networking (Minimal):** Built-in `HttpURLConnection` (ONLY for GitHub `version.json` check & APK download - zero Retrofit/Ktor bloat).
- **Serialization:** `org.json` / `kotlinx-serialization-json` (for draft JSON, batch allocation snapshot, backup manifest).
- **Images:** Built-in `BitmapFactory` + `ExifInterface` (resize max 1280px, JPEG quality tuning to ~150-300 KB). Zero Glide/Coil bloat unless needed later.
- **Shrinking:** R8 full mode (`isMinifyEnabled = true`, `isShrinkResources = true`).

## 3. Room Database Schema (`amed_clinic.db`)
- **Mode:** `JournalMode.WRITE_AHEAD_LOGGING` (WAL), foreign keys enabled.
- **Money Standard:** ALL amounts stored as `Long` **paise** (`₹100 = 10000L`). Never `Float` or `Double`.
- **Dates Standard:** Business dates as `Long` epoch days (`LocalDate.toEpochDay()`); audit timestamps as `Long` UTC epoch millis.
- **Soft-Delete Convention:** User-deletable tables include `is_deleted: Boolean = false`, `deleted_at: Long? = null`, `created_at: Long`, `updated_at: Long`. Recycle Bin keeps records 30 days before permanent purge.
- **Sample Tag:** Starter demo rows carry `is_sample: Boolean = true` for 1-tap safe removal.

| Table | Primary Key & Key Columns | Foreign Keys & Indexes |
| --- | --- | --- |
| `patients` | `id` (Long auto), `name`, `name_normalized`, `phone` (nullable, **NOT unique**), `guardian_name`, `village_area`, `age` (Int?), `gender`, `notes`, `is_sample`, soft-delete & timestamps | IDX: `name_normalized`, `phone`, `is_deleted` |
| `medicines` | `id`, `name`, `name_normalized`, `generic_name`, `unit_type` (TABLET/CAPSULE/ML/INJECTION/BOTTLE/SACHET), `units_per_strip` (Int >= 1), `strip_sell_price_paise`, `unit_sell_price_paise`, `strip_buy_price_paise`, `low_stock_threshold_units`, `is_sample`, soft-delete & timestamps | IDX: `name_normalized`, `is_deleted` |
| `medicine_batches` | `id`, `medicine_id`, `batch_number`, `expiry_date` (epoch day, nullable), `qty_initial_units`, `qty_remaining_units`, `buy_price_per_strip_paise`, `wholesaler_id` (nullable), `supplier_bill_photo_path`, `received_at`, soft-delete & timestamps | FK: `medicine_id -> medicines.id`, `wholesaler_id -> wholesalers.id` (SET_NULL). IDX: `(medicine_id, is_deleted, expiry_date)` |
| `quick_services` | `id`, `name`, `default_amount_paise`, `sort_order`, `is_active`, `is_deleted`, timestamps | IDX: `is_active`, `sort_order` |
| `combo_kits` | `id`, `name`, `name_normalized`, `default_fee_paise`, `sort_order`, `is_active`, `is_deleted`, timestamps | IDX: `is_active` |
| `combo_kit_items` | `id`, `kit_id`, `medicine_id` (nullable), `service_id` (nullable), `default_qty_units`, `dosage_note` | FK: `kit_id -> combo_kits.id` (CASCADE) |
| `visits` | `id`, `patient_id`, `visit_date` (epoch day), `visit_timestamp`, `complaint_note`, `total_amount_paise`, `discount_paise`, `net_amount_paise`, `paid_cash_paise`, `paid_upi_paise`, `udhaar_paise`, `is_free`, `payment_summary_mode` (CASH/UPI/UDHAAR/MUFT/SPLIT), `entry_type` (VISIT/RETURN), `parent_visit_id` (nullable), `bill_photo_path`, `edit_note`, `is_sample`, soft-delete & timestamps | FK: `patient_id -> patients.id`. IDX: `patient_id`, `visit_date`, `(is_deleted, visit_date)` |
| `visit_items` | `id`, `visit_id`, `item_type` (MEDICINE/SERVICE), `medicine_id` (nullable), `service_id` (nullable), `item_name_snapshot`, `qty_units`, `unit_label_snapshot`, `unit_price_paise`, `line_total_paise`, `dosage_note`, `batch_allocations_json`, `returned_qty_units` | FK: `visit_id -> visits.id` (CASCADE). IDX: `visit_id`, `medicine_id` |
| `stock_ledger` | **IMMUTABLE** `id`, `medicine_id`, `batch_id` (nullable), `delta_units` (+/-), `balance_after_units`, `reason` (OPENING/SALE/RETURN/PURCHASE/ADJUST/UNDO_REVERT/SAMPLE_PURGE), `ref_visit_id` (nullable), `note`, `entry_timestamp`, `actor_role` (OWNER/HELPER) | FK: `medicine_id -> medicines.id`. IDX: `(medicine_id, entry_timestamp)` |
| `udhaar_ledger` | **IMMUTABLE** `id`, `patient_id`, `visit_id` (nullable), `delta_paise` (+due / -paid / -return), `balance_after_paise`, `entry_type` (BILL_DUE/REPAYMENT/RETURN_CREDIT/ADJUSTMENT/OPENING), `payment_mode` (CASH/UPI/ADJUST), `entry_date`, `note`, `is_sample`, `entry_timestamp`, `actor_role` | FK: `patient_id -> patients.id`. IDX: `(patient_id, entry_timestamp)`, `entry_date` |
| `wholesalers` | `id`, `name`, `phone`, `address_note`, soft-delete & timestamps | IDX: `is_deleted` |
| `wholesaler_ledger` | **IMMUTABLE** `id`, `wholesaler_id`, `delta_paise`, `balance_after_paise`, `entry_type` (PURCHASE_DUE/PAYMENT/RETURN_CREDIT/ADJUSTMENT), `payment_mode`, `bill_ref`, `bill_photo_path`, `entry_date`, `note`, `entry_timestamp` | FK: `wholesaler_id -> wholesalers.id`. IDX: `(wholesaler_id, entry_timestamp)` |
| `clinic_expenses` | `id`, `category`, `description`, `amount_paise`, `payment_mode`, `expense_date`, soft-delete & timestamps | IDX: `expense_date`, `is_deleted` |
| `audit_log` | `id`, `entity_type`, `entity_id`, `action` (CREATE/UPDATE/SOFT_DELETE/RESTORE/PURGE/RETURN/SETTINGS), `summary_note`, `actor_role`, `timestamp` | IDX: `(entity_type, entity_id)`, `timestamp` |
| `draft_entries` | `id` (String PK, e.g. `active_visit_draft`), `payload_json`, `updated_at` | None |

### DataStore Preferences Keys
- Clinic profile: `clinic_name`, `doctor_name`, `clinic_phone`, `clinic_address`.
- Layer 3 toggles (all `false` by default): `helper_mode_enabled`, `wholesaler_enabled`, `expense_log_enabled`, `batch_expiry_visible`.
- Auth: `owner_pin_hash`, `owner_pin_salt`.
- Licensing: `trial_start_epoch_day`, `last_seen_timestamp_ms`, `license_key`, `license_plan`, `license_expiry_epoch_day`, `clock_reset_nonce`.
- Backup & Update: `saf_backup_tree_uri`, `last_internal_backup_ms`, `last_external_backup_ms`, `last_update_check_epoch_day`, `skipped_update_version_code`.

## 4. Critical ACID Transactions & FIFO Logic
All multi-table writes run inside `database.withTransaction { ... }`:
1. **Save Visit / Bill:** Validate split sum (`cash + upi + udhaar == total - discount`), insert `visits` + `visit_items`, allocate medicine stock via **Silent FIFO** (earliest non-deleted non-expired batch with `qty_remaining_units > 0`; if insufficient, draw expired batch with warning flag; if still short, record unbatched negative delta so billing never blocks), write `batch_allocations_json`, append `stock_ledger` entries, append `udhaar_ledger` if `udhaar_paise > 0`, append `audit_log`, delete `active_visit_draft`.
2. **Undo / Soft-Delete Visit:** Set `is_deleted = true`, restore exact batch quantities from `batch_allocations_json`, append reversing `stock_ledger` & `udhaar_ledger` rows (never delete ledger history), write `audit_log`.
3. **Partial Udhaar Repayment (`+ Jama Karein`):** Append negative `udhaar_ledger` row (`entry_type = REPAYMENT`). Never modify past `visits`.
4. **Medicine Return / Exchange:** Validate `returnQty <= (qty_units - returned_qty_units)`, increment `returned_qty_units`, add qty back to batch (or new adjustment), append `stock_ledger` (`RETURN`), create child `visits` (`entry_type = RETURN`) and `udhaar_ledger` credit if adjusted against due.

## 5. 3-Layer Backup & Safe Restore Flow
Before copying the live SQLite DB, execute `PRAGMA wal_checkpoint(TRUNCATE)` so all WAL pages are flushed safely.
- **Layer 1 (Internal 7-Day Rolling):** Stores `amed_auto_yyyyMMdd.zip` in `filesDir/backups/internal/`, prunes beyond 7 latest. Triggered via **both** WorkManager (periodic 24h) AND a lightweight foreground check on app open/close (runs only if >20h since last backup) to bypass Xiaomi/Vivo/Samsung/OnePlus battery killers.
- **Layer 2 (External SAF Folder):** User chooses a persistent folder via `ACTION_OPEN_DOCUMENT_TREE` with `takePersistableUriPermission`. App writes latest rolling backup there so data survives uninstall. Missing/revoked permission shows a non-blocking banner prompting re-selection.
- **Layer 3 (Manual Encrypted Export):** User chooses `Data only` or `Data + Photos` + backup PIN. Payload JSON/SQLite/photos are zipped and encrypted with **PBKDF2WithHmacSHA256 + AES-256-GCM** (`.amedbak`), then shared to WhatsApp/Drive. Show 3-day reminder banner when `now - last_external_backup_ms > 3 days`.
- **Safe Restore Flow:**
  1. Copy selected file to temp cache -> decrypt (if `.amedbak`).
  2. Verify manifest version + run `PRAGMA integrity_check` on temp DB copy.
  3. Show preview dialog (backup date, patients count, visits count, medicines count, photo count).
  4. On confirm: save pre-restore safety snapshot to `filesDir/backups/pre_restore/`, close Room instance, atomically replace DB (+ optional photos), reopen cleanly, restart Activity task.
- **Pre-Migration Safety Guard:** Before executing a Room schema migration on app upgrade, copy existing DB file to `filesDir/backups/pre_migration/`.

## 6. Offline Hardware Licensing & Anti-Date-Tampering
- **Device ID:** `SHA-256(Settings.Secure.ANDROID_ID + APP_SALT)` -> formatted as readable `AMD-XXXX-XX` using unambiguous alphabet (`ABCDEFGHJKLMNPQRSTUVWXYZ23456789`).
- **Trial:** `TRIAL_DAYS = 15` (single constant, easily set to `7`). Starts on first launch. On expiry -> **Read-Only Fallback Mode** (browse, search, print/share old bills, export backups work; all write/save actions show activation sheet).
- **Offline Activation Key:**
  - Format: `PLAN-EXPIRY_CODE-SIGNATURE` (or compact base32 token).
  - Plan codes: `1M` (1 month), `6M` (6 months), `1Y` (1 year), `LT` (lifetime).
  - Signed with **HMAC-SHA256** over `DEVICE_ID|PLAN_CODE|EXPIRY_EPOCH_DAY` using secret injected via `BuildConfig` from GitHub Secrets (obfuscated/split in compiled APK, never committed in plaintext).
  - Key is strictly tied to that exact Device ID.
- **Anti-Date-Tampering:**
  - Persist `last_seen_timestamp_ms` whenever time advances.
  - Tolerance window: 2 hours (handles timezone/DST tweaks).
  - If `now < last_seen_timestamp_ms - 2h`: **DO NOT corrupt or hard-brick data**. Show a calm `Fix Date` screen (user can fix system date OR enter a daily HMAC-verified offline reset code tied to `DEVICE_ID`).
- **WhatsApp Activation Intent:**
  - Pre-filled message containing `Device ID` and clinic name.
  - Manifest declares `<queries>` for `com.whatsapp` and `com.whatsapp.w4b` (Android 11+ package visibility).
  - Developer phone number comes from `BuildConfig.SUPPORT_WA_NUMBER` (injected via GitHub Secret) and is **NEVER rendered visibly anywhere in the UI**.
- **Standalone Dev KeyGen Tool:** Single-file `tools/keygen/amed-keygen.html` (pure HTML + Web Crypto API JS), used only by developer locally in browser. **Never bundled inside APK or `app/src`.**

## 7. Zero-Uninstall GitHub In-App Updater
- Fixed `applicationId = "com.amed.clinic"` + consistent release Keystore + monotonically incrementing `versionCode`.
- Hosted `version.json` schema (GitHub Releases / raw repo file):
  ```json
  {
    "versionCode": 2,
    "versionName": "1.1.0",
    "apkUrl": "https://github.com/<owner>/<repo>/releases/download/v1.1.0/AMed-v1.1.0.apk",
    "sha256": "<hex>",
    "minSupportedCode": 1,
    "changelog": "- Bug fixes and speed improvements"
  }
  ```
- Checks at most **once per calendar day** on app launch when network is available.
- On update available: non-intrusive dialog with changelog, downloads APK to `cacheDir/updates/`, verifies SHA-256 checksum, checks `canRequestPackageInstalls()` (opens Settings with clear Hinglish instructions if needed), launches installer via `FileProvider` (`application/vnd.android.package-archive`).

## 8. GitHub Actions CI/CD Release Pipeline
Planned workflow `.github/workflows/android-build.yml` (created in Phase 1):
- **Triggers:** Push to `main` (debug/verification build + unit tests), version tag `v*` (signed release APK + GitHub Release), manual `workflow_dispatch`.
- **Steps:** Checkout -> Setup Temurin JDK 17 -> Setup Android SDK (`cmdline-tools`) -> Cache Gradle/SDK -> Inject `BuildConfig` secrets (`LICENSE_SECRET`, `SUPPORT_WA_NUMBER`) -> Run JVM unit tests (`./gradlew testDebugUnitTest`) -> Decode `KEYSTORE_BASE64` from GitHub Secrets -> Build signed release APK (`./gradlew assembleRelease`) -> Verify APK size & SHA-256 -> Upload downloadable artifact (+ publish Release on tag).
- **Required GitHub Secrets:** `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, `LICENSE_SECRET`, `SUPPORT_WA_NUMBER`.

## 9. Manifest Permissions & Android Compatibility
- `INTERNET` (ONLY for daily `version.json` check & APK download; zero tracking/ads).
- `ACCESS_NETWORK_STATE` (skip update check cleanly when offline).
- `REQUEST_INSTALL_PACKAGES` (in-app GitHub APK updates).
- `<queries>`: `com.whatsapp`, `com.whatsapp.w4b`, `ACTION_SENDTO` (`smsto:`), `ACTION_SEND`.
- `android:allowBackup="false"` (prevents stale OS cloud backups from fighting AMed's 3-layer backup).
- `FileProvider` for safe APK install & encrypted backup/bill sharing.
- NO `CAMERA` permission required if using `ACTION_IMAGE_CAPTURE` / Photo Picker (`ActivityResultContracts.PickVisualMedia` / `TakePicture`).
- NO `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` legacy bloat (uses Scoped Storage + SAF).
- NO GPS, NO Contacts, NO Call/SMS auto-read permissions.
