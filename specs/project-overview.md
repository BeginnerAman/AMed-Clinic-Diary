# AMed - Project Overview

## 1. Product Identity
- **App Name / Icon Label:** `AMed`
- **Header & WhatsApp Branding:** `AMed - Clinic Diary`
- **Package ID:** `com.amed.clinic`
- **Platform:** Native Android APK (offline-first, lightweight, zero cloud dependency)
- **Target Market:** Small local Indian clinics, solo doctors, and clinic compounders/helpers currently using paper registers.

## 2. Core Vision & UX Principle
Replace messy paper diaries with an instant, clutter-free digital register where common daily entries take **under 10 seconds** with minimal typing. All UI labels use simple, natural **Hinglish** (e.g., `Aaj ki Kamai`, `Dawa Stock`, `Udhaar`, `Naya Patient`, `Dawa`, `Hisab`).

## 3. Four-Layer Feature Matrix (Single Release, Zero Clutter)

### Layer 1 - Always Visible (Daily 3-Tap Flow)
- 4 bottom navigation tabs: `Aaj` (Home Dashboard), `Patients`, `Dawa` (Stock), `Hisab` (Accounts & Settings).
- **Fast Patient Entry:** Name, optional phone (never unique-locked since families share phones), plus Father/Husband name, Village/Area, and Age to differentiate duplicate names.
- **Quick Disease / Combo Kits:** Customizable 1-tap presets (e.g., `Bukhar Kit`, `Khansi Kit`) that add multiple medicines/services at once.
- **Repeat Visit:** `"Pichli Baar Wali Dawa"` 1-tap copy from patient history.
- **Non-Medicine Quick Services:** `Fees`, `Injection`, `Dressing`, `Drip` (never touch medicine stock).
- **Quick Payment Controls:** Amount presets (`₹50`, `₹100`, `₹150`, `₹200`) + payment modes (`Cash`, `UPI`, `Udhaar`, `Muft`).
- **Separate Udhaar Settlement:** Dedicated `+ Jama Karein` flow for partial repayments (never edit old bills to settle dues).
- **1-Tap Sharing:** WhatsApp Parchi & Bill sharing (with Clinic Name/Doctor header) + SMS/System Share fallback if WhatsApp is unavailable.
- **Pre-Seeded Starter Data:** 50-60 common Indian clinic medicines + 2-3 sample patient/visit entries with a 1-tap `"Sample hatayein aur apna clinic shuru karein"` button.

### Layer 2 - Expandable `"Aur Options"` Drawer (Hidden Until Tapped)
- Split payments (`Cash` + `UPI` + `Udhaar` + `Discount/Chhoot` in one bill).
- Back-dated entry support (change visit date).
- Medicine return/exchange (adds returned quantity back to stock and adjusts cash/udhaar).
- Wholesaler/supplier bill photo attachment (auto-resized & compressed to ~150-300 KB).

### Layer 3 - Settings On/Off Toggles (Default OFF)
- **Compounder / Helper Mode** with Owner PIN lock (helper can add patients/medicines/visits; totals, rate edits, settings, and deletes require Owner PIN).
- **Wholesaler / Agency Udhaar** tracker.
- **Daily Clinic Expense Log** (`- Kharcha Likhein` for tea, spirit, electricity, advance).
- **Manual Batch / Expiry Visibility** toggle.

### Layer 4 - Automatic Background Safeguards (Zero Effort)
- **Strip-to-Unit Math:** e.g., `1 patta = 10 goli`; stock is always tracked and deducted in the smallest unit (tablet, capsule, ml, injection, sachet).
- **Silent FIFO Stock Deduction:** Earliest non-expired expiry deducted first; non-blocking red warning on expired or zero-stock items so billing never stops.
- **Save Safety:** 5-10 second `Undo` snackbar after save, 1-second double-tap save lock, auto-draft recovery after phone call or emergency interruption.
- **Typo & Voice Friendly:** Fuzzy search (tolerates spelling typos) + native Android keyboard voice/mic typing compatibility.

## 4. Technical & Performance Targets
- **Stack:** Kotlin, Jetpack Compose (Material 3), Room (SQLite WAL), Coroutines/Flow, WorkManager, R8 shrinking.
- **APK Size Target:** ~5-15 MB (lean dependencies, vector icons only).
- **Device Support:** `minSdk 26` (smooth on 2-3 GB RAM Android 8+ phones) up to latest stable `targetSdk` (Android 15/16, 64-bit, 90/120Hz, Edge-to-Edge safe insets, large system font scaling, forced dark mode disabled).
- **Runtime Hygiene:** Instant cold start, zero persistent background services, zero GPS, zero ads, zero analytics/tracking SDKs, zero cloud dependencies.
- **Build Policy:** 100% cloud builds via GitHub Actions (strict zero-local-build rule; see `specs/ai-workflow-rules.md`).

## 5. Data Safety & 3-Layer Backup
- Room SQLite in **WAL mode** with strict `@Transaction` wrappers for every bill/stock/udhaar mutation.
- **30-Day Soft-Delete Recycle Bin** + immutable passbook-style ledgers for stock, patient udhaar, and wholesaler udhaar + edit audit notes.
- **Layer 1 Backup:** Rolling 7-day automatic internal backups (WorkManager + safe foreground open/close check to survive OEM battery killers).
- **Layer 2 Backup:** External user-selected folder backup via Android SAF (survives app uninstall).
- **Layer 3 Backup:** 1-tap PIN-encrypted export shareable to WhatsApp/Drive (`Data only` and `Data + Photos`) + 3-day reminder banner when no external backup exists.
- **Safe Restore Guard:** Integrity check + preview (record count/date) before restore; automatic safety snapshot before any restore or DB migration.
- **Offline Crash Logger:** Catches uncaught exceptions locally with a 1-tap WhatsApp share option on recovery.

## 6. Licensing & Seamless Updates
- **Hardware-Locked Offline Licensing:**
  - Readable Device ID derived from `Settings.Secure.ANDROID_ID` (e.g., `AMD-8492-X7`).
  - Full-feature trial (default `15 days`, configurable to `7 days` via single constant) -> **Read-Only Fallback** on expiry (all data remains viewable & exportable; new entries blocked).
  - Offline HMAC-SHA256 activation keys supporting `1 Month`, `6 Months`, `1 Year`, and `Lifetime` locked strictly to the Device ID.
  - **Anti-Date-Tampering:** Tracks `last_seen_timestamp`. Backward clock jumps (e.g., dead battery) never corrupt or brick data - shows a clear fix-date warning screen + offline reset code option.
  - **Standalone Dev KeyGen Tool:** Single-file HTML/JS tool kept strictly outside the APK.
  - **WhatsApp Activation Button:** Pre-filled message with Device ID. Developer phone number is NEVER shown visibly anywhere in the app UI.
- **Zero-Uninstall GitHub In-App Updater:**
  - Fixed `com.amed.clinic`, consistent release keystore via GitHub Secrets, incrementing `versionCode`.
  - Checks GitHub `version.json` at most once per day on launch (only when online), downloads APK, and invokes system installer with graceful `REQUEST_INSTALL_PACKAGES` guidance.

## 7. Complete Edge-Case Checklist
- [ ] Two patients with identical names in same clinic -> disambiguated by Father/Husband name, Village/Area, and Age.
- [ ] Multiple family members sharing one phone number -> phone column has NO unique constraint.
- [ ] Doctor receives phone call or kills app mid-bill -> draft restored on return.
- [ ] Rapid double-tap on Save -> 1-second lock prevents duplicate bills/stock deductions.
- [ ] Billing zero-stock or expired medicine -> allowed with non-blocking red warning; ledger tracks exact delta.
- [ ] Partial udhaar repayment -> recorded as separate `+ Jama Karein` transaction; original bill unchanged.
- [ ] Medicine return exceeds remaining bill qty -> clamped/validated with clear Hinglish message.
- [ ] Back-dated visit entry -> `visit_date` reflects historical date for reports while ledger keeps audit timestamp.
- [ ] Dead battery resets phone clock backward -> non-bricking fix-date screen + offline reset code.
- [ ] Storage nearly full during save/backup/photo -> catches `IOException`/`SQLiteFullException` with clear warning; no partial commit.
- [ ] Patient phone lacks WhatsApp -> falls back cleanly to SMS / generic share sheet.
- [ ] SAF external backup folder permission revoked or folder deleted -> prompts user to re-pick folder without crashing.
- [ ] Corrupted, truncated, or wrong-PIN backup file -> rejected cleanly before touching live DB.
- [ ] Helper Mode active -> helper cannot view total earnings, change medicine rates, edit clinic settings, or delete records without Owner PIN.
- [ ] Large system font scaling (1.3x-1.5x) & gesture nav/notch insets -> zero clipped buttons or overlapping text.
- [ ] Pre-seeded sample data removal -> deletes ONLY `is_sample = true` rows; never touches real clinic data.

## 8. Non-Goals (Do NOT Build)
- User accounts, login servers, cloud databases, or real-time multi-device sync.
- Ads, analytics SDKs, crash-reporting clouds (e.g., Firebase Crashlytics), or remote telemetry.
- Online payment gateways, UPI intent SDK bloat, or GST/multi-branch ERP accounting.
- Background GPS, permanent foreground services, or notification spam.
- Heavy visual effects (Glassmorphism, Claymorphism, Neumorphism, blurs, animated backgrounds).
- Local Android Studio / Gradle builds on the developer laptop.
