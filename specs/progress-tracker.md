# AMed - Execution Plan & Progress Tracker

> **Workflow Rule:** Work strictly ONE phase at a time. Never run local Gradle/Android SDK builds (GitHub Actions only). Update this file at the end of every phase.

---

## Phase 1 - Project Skeleton, GitHub Actions CI/CD, Theme & Navigation Shell
**Goal:** Valid Android Gradle project (Kotlin, Compose Material 3, Room, DataStore, WorkManager, R8), theme system, 4-tab shell, and cloud build pipeline.
**Target Files:** `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle/wrapper/*`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/**` (Lucide vectors, static fonts, `file_paths.xml`, light theme with `forceDarkAllowed=false`), `.github/workflows/android-build.yml`, `AMedApp.kt`, `MainActivity.kt`, `ui/theme/*`, `ui/navigation/*`, `ui/components/*` (base Bento card, buttons, info popup, banners).
- [x] Gradle project & `libs.versions.toml` configured (`com.amed.clinic`, `minSdk 26`, `compileSdk`/`targetSdk 36`, AGP `8.10.1`, Kotlin `2.1.20`, KSP `2.1.20-1.0.32`, Compose BOM `2025.08.00`, Room `2.7.2`, R8 enabled, lean deps).
- [x] `AndroidManifest.xml` configured (`allowBackup=false`, `forceDarkAllowed=false`, `<queries>` for WhatsApp/SMS/Share/APK installer, `FileProvider`, `REQUEST_INSTALL_PACKAGES`, `adjustResize`).
- [x] GitHub Actions workflow `.github/workflows/android-build.yml` created (Temurin JDK 17, SDK API 36, Gradle `8.11.1` with `validate-wrappers: false` - no binary wrapper jar needed, unit tests, Secrets signing with unsigned fallback, artifact + tag release upload).
- [x] Exact color tokens, typography (`tnum` + `FontFamily.SansSerif` for lean APK), adaptive teal launcher icon, and 40 Lucide outline vector icons added.
- [x] 4-tab Bottom Navigation shell (`Aaj`, `Patients`, `Dawa`, `Hisab`) with light-mode lock, reusable flat Bento components, custom info popup dialog, and Edge-to-Edge safe insets.
- [x] **Verify:** Push to GitHub and confirm green CI build producing downloadable APK. (Run `52534666332` green on `BeginnerAman/AMed-Clinic-Diary` in 4m43s.)

## Phase 2 - Room Database, Immutable Ledgers, Pre-Seeded Data & Core Repositories
**Goal:** Complete WAL Room schema, soft-delete + 30-day Recycle Bin fields, immutable ledgers, pre-seeded 50-60 Indian medicines + 2-3 sample entries, DataStore prefs, and core domain calculators + unit tests.
**Target Files:** `data/local/db/AMedDatabase.kt`, `entities/*`, `dao/*`, `seed/SeedData.kt`, `data/local/prefs/AppPrefs.kt`, `domain/billing/StripUnitCalculator.kt`, `domain/billing/FifoAllocator.kt`, `domain/billing/SplitPaymentValidator.kt`, `core/search/FuzzySearchMatcher.kt`, `core/format/Formatters.kt`, `data/repository/*`, `app/src/test/**`.
- [x] All 15 Room entities + foreign keys + indexes created (`Long` paise money standard, phone NOT unique).
- [x] WAL mode enabled, `exportSchema = true`, `PRAGMA foreign_keys = ON`, no destructive migrations.
- [x] Immutable `stock_ledger`, `udhaar_ledger`, `wholesaler_ledger`, and `audit_log` DAOs (insert/query only, plus isolated `purgeSampleEntriesOnly()`).
- [x] Pre-seeded 62 common Indian clinic medicines + 4 default quick services (`Doctor Fees`, `Injection Lagana`, `Dressing`, `Drip / IV`) + 3 default combo kits (`Bukhar Kit`, `Khansi / Sardi Kit`, `Pet Dard / Acidity Kit`) + 3 `is_sample=true` entries (including duplicate-name & shared-phone examples).
- [x] DataStore prefs wrapper (`AppPrefs.kt`) for clinic profile, Layer 3 toggles (all default `false`), PIN hash/salt, license/backup/update meta.
- [x] Pure Kotlin domain calculators (`StripUnitCalculator`, `FifoAllocator`, `SplitPaymentValidator`), `CurrencyFormatter`, `FuzzySearchMatcher` + 5 JVM unit test suites.
- [x] **Verify:** Green GitHub Actions unit tests & APK compile. (Run `52536636264` green in 2m58s - caught & fixed 1 real bug in `FuzzySearchMatcher`.)

## Phase 3 - Offline Licensing, Anti-Date-Tampering & Crash Logger
**Goal:** Hardware-locked Device ID, 15-day trial (configurable) with read-only fallback, HMAC-SHA256 key verification, non-bricking clock rollback guard, WhatsApp activation intent (hidden dev phone), and local crash logger.
**Target Files:** `domain/licensing/*`, `core/crash/LocalCrashLogger.kt`, `core/share/ShareHelper.kt`, `ui/gate/LicenseGateScreens.kt`, `ui/gate/CrashRecoveryScreen.kt`, `app/src/test/**/LicensingTest.kt`.
- [x] Device ID generator (`AMD-XXXX-XX`) derived from `ANDROID_ID` with unambiguous charset.
- [x] Trial tracker (`TRIAL_DAYS = 15`) + Read-Only Fallback helper (`canWriteData()`).
- [x] HMAC-SHA256 key verifier (`1M`, `6M`, `1Y`, `LT`) bound strictly to Device ID using `BuildConfig.LICENSE_SECRET`.
- [x] Anti-date-tamper check (`last_seen_timestamp_ms`, 2h tolerance) + offline reset code verifier + non-bricking `ClockTamperedScreen`.
- [x] WhatsApp activation intent using hidden `BuildConfig.SUPPORT_WA_NUMBER` (zero visible display anywhere in UI) + SMS/Share fallback.
- [x] `LocalCrashLogger` saving compact crash file (<8 KB) + `CrashRecoveryScreen` with 1-tap WhatsApp share.
- [x] Unit tests for licensing, Device ID, clock rollback, and reset codes (`LicensingTest.kt`).
- [x] **Verify:** Green GitHub Actions build & tests. (Run `52537775552` green on first try in 2m54s.)

## Phase 4 - `Aaj` Dashboard, Fast 3-Tap Billing Flow, Auto-Draft & Undo
**Goal:** Complete primary daily loop: home Bento dashboard, sub-10s `Naya Patient / Bill` entry, quick services/kits/presets, 1-second double-tap save lock, auto-draft recovery, and 5-10s Undo snackbar.
**Target Files:** `ui/aaj/*`, `data/repository/VisitRepository.kt`.
- [x] `Aaj` Bento grid (`Aaj ki Kamai`, `Cash/UPI`, `Aaj ka Udhaar`, `Aaj ke Patient`), quick action kit chips, today's visit list, sample cleanup banner, trial/read-only banner, thumb-friendly `+ Naya Patient / Bill` CTA.
- [x] Inline fast patient selector/creator (name, optional non-unique phone, guardian, village, age).
- [x] Quick kits, non-medicine services, medicine fuzzy picker with mic keyboard compatibility & non-blocking red zero/expired warnings.
- [x] Quick amount presets (`₹50`, `₹100`, `₹150`, `₹200`) + payment modes (`Cash`, `UPI`, `Udhaar`, `Muft`).
- [x] `@Transaction` save (`VisitRepository.kt`) with silent FIFO deduction, ledger inserts, 1s double-tap lock, 8s Undo snackbar, and `draft_entries` auto-save/restore on interruption.
- [x] **Verify:** Green GitHub Actions build. (Run `52538848685` green on first try in 3m19s.)

## Phase 5 - `Patients` Directory, Fuzzy Search, History, Repeat & `+ Jama Karein`
**Goal:** Fast paginated patient directory, duplicate-name disambiguation, patient detail with `"Pichli Baar Wali Dawa"`, and separate partial udhaar repayment passbook flow.
**Target Files:** `ui/patients/*`, `data/repository/PatientRepository.kt`.
- [x] Paginated `Patients` list with sticky fuzzy search (mic keyboard ready) & filter chips (`Sab`, `Udhaar Wale`, `Aaj Wale`).
- [x] Patient Detail screen (profile summary, total due, visit history, immutable Udhaar passbook tab).
- [x] 1-tap `"Pichli Baar Wali Dawa"` pre-filling a fresh bill draft directly in `BillEntrySheet`.
- [x] Separate `+ Jama Karein` modal appending `REPAYMENT` entry to `udhaar_ledger` (never editing past bills) with Undo & WhatsApp/SMS receipt + Udhaar reminder share.
- [x] Edit & soft-delete patient (30-day Recycle Bin fields; ready for Phase 8 Owner PIN hook).
- [x] **Verify:** Green GitHub Actions build. (Run `52540298588` green on first try in 4m04s.)

## Phase 6 - `Dawa` Stock, Strip-to-Unit Math, Combo Kits & Quick Services
**Goal:** Complete inventory management with strip+loose display, stock inward batches, silent FIFO warnings, customizable Combo Kits & Quick Services.
**Target Files:** `ui/dawa/*`, `data/repository/InventoryRepository.kt`.
- [x] `Dawa` screen with sub-tabs (`Stock`, `Combo Kits`, `Services`) & filters (`Sab`, `Kam Stock`, `Expire / Jald`).
- [x] Medicine add/edit sheet (`1 patta = N goli`, sell/buy strip rates, low-stock threshold, unit type, optional opening stock).
- [x] `+ Stock Jodna` sheet adding batches with `stock_ledger` `PURCHASE` entry (live total preview, optional expiry `MM/YYYY`, ready for wholesaler/photo link in Phases 7-8).
- [x] Stock passbook view per medicine (+ FIFO batch rows when Layer 3 toggle ON or expired batch exists).
- [x] CRUD for customizable Combo Kits & Quick Services (non-stock items).
- [x] **Verify:** Green GitHub Actions build. (Run `52542259988` green in 4m15s after `AuditLogEntity` named-args fix.)

## Phase 7 - Layer 2 Expandable `"Aur Options"` Drawer
**Goal:** Keep default UI clean while giving power features inside a collapsible drawer.
**Target Files:** `ui/aaj/AurOptionsDrawer.kt`, `core/media/PhotoCompressor.kt`, `data/repository/VisitRepository.kt` (return/exchange), `ui/patients/ReturnExchangeSheet.kt`.
- [x] Split payment inputs (`Cash` + `UPI` + `Udhaar` + `Chhoot/Discount`) with live validation inside collapsible `"Aur Options"` drawer.
- [x] Back-dated entry date picker preserving historical `visit_date` (`Aaj`, `Kal`, `DatePickerDialog`).
- [x] Medicine return/exchange flow (restores qty to batch/stock ledger via reverse FIFO, adjusts cash/upi/udhaar ledger, validates max return qty).
- [x] Bill/wholesaler photo attachment (Photo Picker / Camera via `FileProvider` -> EXIF-rotated, resized & JPEG compressed ~150-300 KB -> saved in `filesDir/photos/`).
- [x] **Verify:** Green GitHub Actions build. (Run `52543766766` green on first try in 3m30s.)

## Phase 8 - Layer 3 Settings Toggles (Default OFF)
**Goal:** Optional clinic modes gated cleanly behind default-OFF Settings toggles.
**Target Files:** `core/security/PinSecurity.kt`, `ui/hisab/SettingsScreen.kt`, `ui/hisab/WholesalerScreen.kt`, `ui/hisab/ExpenseScreen.kt`, `ui/components/PinPromptDialog.kt`.
- [x] **Compounder / Helper Mode** with salted PBKDF2 Owner PIN (locks totals, wholesaler, settings & deletes; auto-locks on launch when enabled; `PinSecurityTest.kt` added).
- [x] **Wholesaler / Agency Udhaar** tracker (directory, bill due + optional compressed bill photo, payment passbook).
- [x] **Daily Clinic Expense Log** (`- Kharcha Likhein` for tea, spirit, electricity, advance + categories + period filter).
- [x] **Manual Batch / Expiry Visibility** toggle (reveals batch rows in `Dawa`; background FIFO & expired warnings always stay active).
- [x] **Verify:** Green GitHub Actions build. (Run `52545373119` green on first try in 3m51s.)

## Phase 9 - `Hisab` Reports, WhatsApp/SMS Sharing, Recycle Bin & Sample Cleanup
**Goal:** Period accounts summary, polished Parchi/Bill sharing with `AMed - Clinic Diary` branding, 30-day Recycle Bin, and safe sample data wipe.
**Target Files:** `ui/hisab/HisabDashboardScreen.kt`, `ui/hisab/RecycleBinScreen.kt`, `ui/hisab/ClinicProfileScreen.kt`, `core/share/ParchiFormatter.kt`.
- [x] `Hisab` period switcher (`Aaj`, `7 Din`, `30 Din`, `Custom`) + Bento totals (PIN-gated in Helper Mode) + WhatsApp summary share.
- [x] Clinic Profile editor (Clinic name, Doctor name, Phone, Address used in Parchi headers).
- [x] 1-tap WhatsApp Parchi, Bill, Udhaar Reminder & Repayment Receipt sharing with SMS / generic share fallback.
- [x] 30-day Recycle Bin (list soft-deleted patients/medicines/visits/expenses, restore or auto-purge >30 days).
- [x] 1-tap `"Sample hatayein aur apna clinic shuru karein"` button deleting ONLY `is_sample = true` rows inside `@Transaction`.
- [x] **Verify:** Green GitHub Actions build. (Run `52546489831` green on first try in 4m26s.)

## Phase 10 - 3-Layer Backup/Restore, GitHub In-App Updater & HTML KeyGen Tool
**Goal:** Bulletproof offline backup/restore, zero-uninstall APK self-updater, and standalone developer KeyGen HTML tool.
**Target Files:** `data/backup/*`, `core/security/BackupCrypto.kt`, `data/update/*`, `ui/hisab/BackupScreen.kt`, `ui/hisab/UpdateDialog.kt`, `tools/keygen/amed-keygen.html`.
- [x] Layer 1: Rolling 7-day internal backup (`PRAGMA wal_checkpoint(TRUNCATE)`) triggered via WorkManager AND foreground open/close check (>20h throttle).
- [x] Layer 2: External SAF folder backup (`takePersistableUriPermission` + `DocumentsContract`) with revoked-permission warning & re-pick flow.
- [x] Layer 3: PIN-encrypted `.amedbak` (PBKDF2 + AES-256-GCM) export (`Data only` & `Data + Photos`) shareable to WhatsApp/Drive + 3-day reminder banner on `Aaj` & `BackupSheet`.
- [x] Safe Restore: decrypt, zip-slip guard, `PRAGMA integrity_check`, preview counts/date, auto pre-restore safety snapshot, atomic replace + clean restart.
- [x] GitHub In-App Updater (`version.json` once/day check, SHA-256 verify, `REQUEST_INSTALL_PACKAGES` guidance, `FileProvider` install).
- [x] Standalone dev-only single-file HTML/JS Offline KeyGen Tool (`tools/keygen/amed-keygen.html`) supporting plan durations + offline date-reset codes.
- [x] **Verify:** Green GitHub Actions build & crypto unit tests. (Run `52548295125` green on first try in 3m10s.)

## Phase 11 - Polish, Accessibility/Insets Audit, R8 Verification & Release Checklist
**Goal:** Final hardening for 2-3 GB RAM Android 8+ and Android 15/16 devices, APK size verification, and release readiness.
**Target Files:** Review & targeted fixes only across existing files + `RELEASE-CHECKLIST.md` (optional).
- [x] Audit every screen for: zero emojis, zero em dashes (`—`), `tabular-nums`, left/right alignment, 48dp touch targets, `1.0x`/`1.3x`/`1.5x` font scaling, notch/gesture/IME insets, forced dark-mode lock.
- [x] Audit security: zero dev phone shown in UI, `allowBackup=false`, `fallbackToDestructiveMigration` absent, zero `!!`, zero `Float`/`Double` money, `tools/keygen/` excluded from APK, Helper PIN wired across all 4 tabs.
- [x] Confirm APK size within ~5-15 MB target via GitHub Actions artifact (`AMed-release-unsigned.apk` = **1.9 MB**, `AMed-debug.apk` = **13 MB**).
- [x] Verify end-to-end release checklist (`RELEASE-CHECKLIST.md`, `version.json` template).
- [x] **Verify:** Green GitHub Actions build & final artifact summary. (Run `52549752623` green in 4m29s.)

---

## Session Handoff Log
- **2026-12-30 (v1.1.1 Expiry Alignment, Safe Stock Limits & PIN Lifecycle - Verified green signed release):** Fixed `Batch No.` / `Expiry` uneven box heights in `Add Stock` (`maxLines = 1`, `placeholder = "MM/YYYY"`). Raised stock/quantity limits (`Add Stock`, `Adjust Stock`, `Opening Stock`, `Low Alert` to 6 digits / `999,999`, `Units / Pack` to 5 digits / `99,999` so `1000 ml` fits) with `Long`-safe `StripUnitCalculator.toTotalUnits()`. Added Lucide `Eye`/`EyeOff` show/hide toggle to all PIN fields (`EnterPinDialog`, `SetOwnerPinDialog`, Backup PIN dialogs) and cleared saved Owner PIN when disabling Staff Mode so re-enabling always sets a fresh PIN. Published `v1.1.1` (`AMed-v1.1.1.apk`, 2,013,470 bytes) via run `52714664604` and updated `version.json`.
- **2026-12-30 (v1.1.0 Smart Cached Update Reuse & SemVer Milestone - Verified green signed release):** Upgraded `GitHubUpdater` with `getCachedApkIfValid()`, atomic `.part` download -> rename, and automatic cleanup of old cached APKs so cancelling the Android installer never triggers a re-download. Updated `UpdateDialog` with friendly copy (`"Ready to install. Tap below to update."` + `"Install Now"` CTA when already downloaded). Published `v1.1.0` (`AMed-v1.1.0.apk`, 2,011,996 bytes) via run `52711742094` and updated `version.json`.
- **2026-12-30 (v1.0.10 Extended Unit Types, Custom Unit & Patients/Add Medicine Polish - Verified green signed release):** Expanded `UnitTypes` to 18 clinic forms (`Tablet`, `Capsule`, `Syrup`, `mL`, `Injection`, `Vial`, `Bottle`, `Sachet`, `Powder`, `Tube`, `Cream`, `Gel`, `Drop`, `Spray`, `Inhaler`, `Patch`, `Piece`, `Other`) with custom text support and zero DB migration; added `PaymentModes.displayLabel()`. Fixed uneven `Sell Price` / `Purchase Price` boxes in `Add Medicine` (`Sell (₹)` / `Buy (₹)` + dynamic hint), replaced clipped unit row with `FlowRow` (`More / Other` toggle), and made `Opening Stock` label dynamic. Polished `Patients` list (initials avatar, last-visit date, calm chevron for paid vs red Due pill, uniform filter chips) and `Patient Detail` (`Status: Paid` / `Balance Due: ₹X`, balanced 2-button action row, segmented `Visits | Payments` tab bar, clean payment mode labels, separated Return/Share circular icons). Added duplicate `name + phone` confirmation prompt in `BillEntrySheet`. Published `v1.0.10` (`AMed-v1.0.10.apk`, 2,012,004 bytes) via run `52709246824` and updated `version.json`.
- **2026-12-30 (v1.0.9 Wave 2 Unified Flat Dialogs - Verified green signed release):** Added reusable `AMedConfirmDialog` (circular icon badge + title + message + side-by-side `Cancel` & solid action button). Upgraded all remaining secondary dialogs across the entire app to match `AMedFormDialog` / `AMedConfirmDialog`: `QuickServiceDialog`, `ComboKitDialog` (with invalid charge validation), `ReturnExchangeDialog`, `EnterPinDialog`, `SetOwnerPinDialog`, `ExpenseScreen` Add Expense, `WholesalerScreen` Add Supplier & Bill Due/Payment, `BackupScreen` Set/Enter Backup PIN & Confirm Restore, and all Delete/Clear/Reset/Remove Sample/Draft Replace confirmation popups across `AajScreen`, `BillEntrySheet`, `DawaScreen`, `PatientsScreen`, and `SettingsTogglesScreen`. Published `v1.0.9` (`AMed-v1.0.9.apk`, 1,996,231 bytes) via run `52694061301` and updated `version.json`.
- **2026-12-30 (v1.0.8 Bill Toggle Logic & Modern Flat Form Dialogs - Verified green signed release):** Fixed all 5 New Bill logical issues in `BillEntrySheet.kt`: Quick Kits toggle ON/OFF cleanly (removes items on deselect), auto-synced `Complaint / Note` tracks selected kit names without overwriting manual text, Services chips toggle ON/OFF (no accidental qty bump), added 1-tap `X` remove icon on added items, and upgraded amount preset pills (`₹50/₹100/₹150/₹200/₹300/₹500`) to toggle off & exit Free mode. Added reusable `AMedFormDialog` and upgraded `Add Stock` (with `+1/+2/+5/+10` chips, auto-`/` expiry, live preview, collapsible batch section), `Adjust Stock`, `Add/Edit Medicine`, `Collect Payment`, `Edit Patient`, and `Clinic Profile`. Uniform button labels (`New Bill`, `Collect Payment`, `Bill Due`). Published `v1.0.8` (`AMed-v1.0.8.apk`, 1,996,232 bytes) via run `52691981668` and updated `version.json`.
- **2026-12-30 (v1.0.7 Polish, Actor Role & Midnight Refresh - Verified green signed release):** Fixed double `+` (`"+ Add Stock"` -> `"Add Stock"` with `ic_lucide_plus`, `"+ Add Supplier"` -> `"Add Supplier"` with truck icon). Cleaned 5 leftover Hinglish strings in `SeedData.kt` (`Injection`, `1-0-0 (Before food)`, `5ml (3 times/day)`, `SOS (For pain)`, `Mix in 1L water`). Added readable Stock History labels (`Opening Stock`, `Stock In`, `Sale`, `Return`, `Adjustment`, `Undo Revert`). Validated invalid sell/purchase price inputs in `DawaDialogs.kt` instead of silently saving `0L`. Wired true `OWNER`/`HELPER` `actorRole` in `DawaViewModel` & `PatientsViewModel`. Added `ON_RESUME` midnight date refresh in `DawaViewModel` & `HisabScreen`. Published `v1.0.7` (`AMed-v1.0.7.apk`, 1,996,240 bytes) via run `52689260862` and updated `version.json`.
- **2026-12-30 (v1.0.6 Photo Upload, Update Popup & Starter Stock Fixes - Verified green signed release):** Moved Camera/Gallery launchers out of `LazyColumn` to `BillEntrySheet` root with `rememberSaveable` camera URI + `GetContent("image/*")` fallback + `ACTION_IMAGE_CAPTURE` `<queries>` + `ImageDecoder` decode fallback + readable error messages (and `GetContent` fallback in `WholesalerScreen`). Changed updater launch check cooldown from 24h calendar lock to 15 minutes and tracked `"Later"` dismissal per `versionCode` so new releases always pop up immediately. Set starter catalog opening stock to `0` (zero fake inventory), added `Adjust / Set Stock` dialog + `setExactStock()` ACID ledger transaction, and added a 1-tap `Reset Starter Stock to 0` banner for existing installs. Fixed `StockLedgerReasons.ADJUST` constant (`19b2c64`), published `v1.0.6` (`AMed-v1.0.6.apk`, 1,996,225 bytes) via run `52685749004`, and updated `version.json`.
- **2026-12-30 (v1.0.5 Backup, License, Search Bar & Home Polish - Verified green signed release):** Decluttered `BackupScreen.kt` into 1 status hero card (`Data Protected` / `Backup Recommended` + `Back Up Now`) + 1 grouped actions card. Redesigned `LicenseActivationDialog` into a flat minimal `Dialog` matching `UpdateAvailableDialog` with status pill, compact Device ID strip, collapsible renew link when active, and clear 2-step flow when trial/expired. Added sleek pill-shaped `FlatSearchBar` (46dp, 24dp radius) to both `PatientsScreen.kt` and `DawaScreen.kt`. Made `AajScreen` backup nudge smart (real non-sample visits > 0 only, calmer tone, 2-day dismiss/snooze via `AppPrefs`) and removed the redundant top-right `i` info button. Published `v1.0.5` (`AMed-v1.0.5.apk`, 1,979,769 bytes) via run `52681158622` and updated `version.json`.
- **2026-12-30 (v1.0.4 Sticky Bill Validation & Professional Updater - Verified green signed release):** Moved New Bill validation feedback to a sticky strip directly above Save Bar with auto-scroll, Patient Name focus + inline error, non-Free ₹0 highlight, and auto-expanding `More Options` on Discount/Split error. Upgraded updater to persistent cached `StateFlow<RemoteVersionInfo?>` across restarts (popup once per day, `"Later"` never clears pending update), subtle Teal `Update vX.Y.Z` pill on `Hisab -> Check for Updates` + 7dp `Hisab` tab dot, distinct `UpToDate`/`Offline`/`Error` messages, and redesigned flat minimal `UpdateAvailableDialog` with version pill (`vOld -> vNew`), changelog bullet card, data-safety strip, real `LinearProgressIndicator` (`%` + MB), and `ON_RESUME` install-permission check. Published `v1.0.4` (`AMed-v1.0.4.apk`, 1,979,857 bytes) via run `52678624359` and updated `version.json`.
- **2026-12-30 (v1.0.3 Bottom Bar & New Bill Audit Fixes - Verified green signed release):** Removed bottom-bar `CLOCK_TICK` haptic and oversized ripple (`indication = null`). Fixed New Bill bugs: blocked ₹0 non-Free bills, fixed `Clear` disabling auto-draft, added `Clear` confirmation + photo cleanup, prevented Quick Kit overwriting saved drafts without confirmation, fixed decimal cursor-jump in amount/discount/split fields, guarded `parseRupeesToPaise` overflow + invalid input errors, added dynamic `Save ₹X` / `Save Free` CTA & Net Payable banner, Complaint/Note field, rich selected-patient banner (meta + due), expanded item `+5`/`+1 strip`/dose chips, Split `Fill Rest` helpers, manual-override reset banner + transparent receipt adjustment line, midnight date refresh, true `HELPER`/`OWNER` actorRole, orphan new-patient cleanup on Undo, and bill items preview in `Aaj` visit dialog. Published `v1.0.3` (`AMed-v1.0.3.apk`, 1,963,476 bytes) via run `52676351587` and updated `version.json`.
- **2026-12-30 (v1.0.2 Tab Switch & Haptic Polish - Verified green signed release):** Removed default 700ms `NavHost` crossfade (`EnterTransition.None` / `ExitTransition.None`), added opaque `#F8FAFC` root wrappers per tab, guarded duplicate re-taps on active tab, added subtle system `CLOCK_TICK` haptic tick on tab switch (zero extra permissions, respects system settings), restored crisp bottom-bar press ripple, and removed unused `SimpleTabPlaceholder`. Published `v1.0.2` (`AMed-v1.0.2.apk`, 1,947,088 bytes) via run `52673815025` and updated `version.json`.
- **2026-12-29 (v1.0.1 Copy Polish - Verified green signed release):** Rewrote all 43 files' user-facing copy into crisp professional medical English. Published `v1.0.1` (`AMed-v1.0.1.apk`, 1.9 MB) via run `52576217961` and updated `version.json`.
- **2026-12-29 (Phase 11 & v1.0.0 Signed Release):** Published signed production release `v1.0.0` (`AMed-v1.0.0.apk`, 1.9 MB) via GitHub Actions run `52556493878` with all 7 GitHub Secrets configured (`SUPPORT_WA_NUMBER=@amanvishwakarma7`).
- **2026-12-29 (Phase 10 - Verified green CI):** Added `BackupCrypto.kt`, `BackupManager.kt`, `InternalBackupWorker.kt`, `GitHubUpdater.kt`, `BackupScreen.kt`, `UpdateDialog.kt`, `BackupCryptoTest.kt`, `tools/keygen/amed-keygen.html`, and 3-day backup reminder banner. Run `52548295125` green on first try (3m10s).
- **2026-12-29 (Phase 9 - Verified green CI):** Upgraded `HisabScreen` with `Aaj`/`7 Din`/`30 Din`/`Custom` Bento reports + WhatsApp summary share, added `ClinicProfileDialog.kt`, `RecycleBinSheet.kt`, restore helpers in `MaintenanceRepository.kt`. Run `52546489831` green on first try (4m26s).
- **2026-12-29 (Phase 8 - Verified green CI):** Added `PinSecurity.kt`, `PinPromptDialog.kt`, `AccountRepository.kt`, `ExpenseScreen.kt`, `WholesalerScreen.kt`, `SettingsTogglesScreen.kt`, `PinSecurityTest.kt`, and Helper Mode locks. Run `52545373119` green on first try (3m51s).
- **2026-12-29 (Phase 7 - Verified green CI):** Added `core/media/PhotoCompressor.kt`, `ui/aaj/AurOptionsDrawer.kt`, `ReturnExchangeSheet.kt`, and `VisitRepository.recordMedicineReturn()`. Run `52543766766` green on first try (3m30s).
- **2026-12-29 (Phase 6 - Verified green CI):** Added `InventoryRepository.kt`, `ui/dawa/{DawaViewModel,DawaScreen,DawaDialogs}.kt`, wired into `AppContainer.kt` and `AMedNavHost.kt`. Run `52542259988` green (4m15s after `AuditLogEntity` named-args fix).
- **2026-12-29 (Phase 5 - Verified green CI):** Added `PatientRepository.kt`, `ui/patients/{PatientsViewModel,PatientsScreen,JamaKareinDialog,EditPatientDialog}.kt`, wired into `AppContainer.kt` and `AMedNavHost.kt`. Run `52540298588` green on first try (4m04s, `AMed-release-unsigned.apk` 1.7 MB, `AMed-debug.apk` 13 MB).
- **2026-12-29 (Phase 4 - Verified green CI):** Added `VisitRepository.kt`, `ui/aaj/{AajViewModel,AajScreen,BillEntrySheet}.kt`, wired into `AppContainer.kt`, `AMedNavHost.kt`, `MainActivity.kt`. Run `52538848685` green on first try (3m19s, `AMed-release-unsigned.apk` 1.7 MB, `AMed-debug.apk` 13 MB).
- **2026-12-29 (Phase 3 - Verified green CI):** Added `domain/licensing/*`, `core/crash/LocalCrashLogger.kt`, `core/share/ShareHelper.kt`, `ui/gate/*`, `LicensingTest.kt`. Run `52537775552` green on first try (2m54s, `AMed-release-unsigned.apk` 1.6 MB, `AMed-debug.apk` 13 MB).
- **2026-12-29 (Phase 2 - Verified green CI):** Added `AppEnums.kt`, `Formatters.kt`, `FuzzySearchMatcher.kt`, `StripUnitCalculator.kt`, `FifoAllocator.kt`, `SplitPaymentValidator.kt`, 15 Room entities, immutable ledger DAOs, `AMedDatabase.kt` (WAL), `SeedData.kt` (62 medicines, 4 services, 3 combo kits, 3 sample entries), `AppPrefs.kt`, `MaintenanceRepository.kt`, `AppContainer.kt`, and 5 JVM test suites. Run `52536636264` green (2m58s, `AMed-release-unsigned.apk` 1.4 MB, `AMed-debug.apk` 13 MB); CI caught & fixed `FuzzySearchMatcher` exceeded-distance branch.
- **2026-12-29 (Phase 1 - Verified green CI):** Scaffolded full Android Gradle project (`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `libs.versions.toml`, `app/build.gradle.kts`, `proguard-rules.pro`, `.gitignore`), cloud CI/CD pipeline (`.github/workflows/android-build.yml`), `AndroidManifest.xml`, light-locked themes, XML paths/backup rules, launcher icon, 40 Lucide vectors, `AMedApp.kt`, `MainActivity.kt`, `ui/theme/*`, `ui/components/AMedComponents.kt`, `ui/navigation/*`, `SmokeTest.kt`. Public repo `BeginnerAman/AMed-Clinic-Diary` run `52534666332` passed (`AMed-release-unsigned.apk` 1.3 MB, `AMed-debug.apk` 12 MB).
- **2026-12-29 (Specs Setup):** Created the 6 permanent specification files inside `specs/` (`project-overview.md`, `architecture.md`, `code-standards.md`, `ai-workflow-rules.md`, `ui-context.md`, `progress-tracker.md`). No application code, XML, or Gradle files created yet. Strict zero-local-build rule (GitHub Actions only) documented in `ai-workflow-rules.md` and `architecture.md`. Next step: await user command to start **Phase 1**.
