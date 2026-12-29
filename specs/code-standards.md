# AMed - Code Standards & Quality Rules

## 1. Kotlin & Jetpack Compose Conventions
- Use Kotlin idioms: `data class`, `sealed interface`, `val` by default, explicit return types on public functions.
- UI state classes must be immutable and annotated `@Immutable` where appropriate.
- Follow unidirectional data flow (UDF): Composables emit events to ViewModel; ViewModel exposes `StateFlow<UiState>`; Composables collect via `collectAsStateWithLifecycle()`.
- Zero business logic, DB queries, or crypto inside Composables. Keep Composables small, readable, and reusable.
- Always provide stable `key = { it.id }` in `LazyColumn` / `LazyRow`.
- Use `derivedStateOf` for scroll/filter computations inside Compose to maintain smooth 90/120Hz scrolling.
- Avoid heavy object allocation or `SimpleDateFormat` creation inside Composable bodies or `items {}` blocks.

## 2. Database, Money & Ledger Safety
- **Money Type:** ALWAYS use `Long` **paise** (`₹50.50 = 5050L`, `₹100 = 10000L`). NEVER use `Float` or `Double` for prices, totals, discounts, or ledger balances.
- **Transactions:** Every multi-table write (save visit, undo, return, repayment, wholesaler purchase, sample cleanup) MUST run inside `database.withTransaction { ... }`.
- **Immutable Ledgers:** NEVER `UPDATE` or `DELETE` rows in `stock_ledger`, `udhaar_ledger`, or `wholesaler_ledger`. Always append a new reversing/adjusting entry so the passbook history stays 100% auditable.
- **Schema Safety:** Keep `exportSchema = true`. NEVER call `fallbackToDestructiveMigration()` in release builds. Always add an explicit `Migration(old, new)` + trigger a pre-migration DB snapshot.
- **Indexes:** Every column used in `WHERE`, `ORDER BY`, or `JOIN` across growing tables (`patients`, `visits`, `medicines`, `medicine_batches`, ledgers) must have an index.
- **Phone Number:** Never place a `UNIQUE` index on `patients.phone`.

## 3. Zero-Crash Defensive Coding
- Wrap all external I/O, SAF document access, JSON parsing, intent launches, and bitmap decoding in `runCatching` (or explicit `try/catch`) with clear Hinglish user messages.
- Handle **storage full** (`IOException`, `SQLiteFullException`) explicitly during saves, photo compression, and backups - show `"Phone me jagah kam hai, thodi files hata kar dubara try karein"`.
- **WhatsApp missing fallback:** Check intent resolution cleanly (`resolveActivity` or catch `ActivityNotFoundException`); if WhatsApp is absent, fall back to SMS (`ACTION_SENDTO` `smsto:`) or generic `ACTION_SEND`.
- **Revoked SAF URI:** Check persisted URI permissions before Layer 2 backup; never crash on `SecurityException` - flag status and prompt user to re-select folder.
- **Double-Tap Save Lock:** Enforce a `1000ms` debounce/in-flight guard on every Save, Repayment, Return, and Export button (`isSaving` flag disabled immediately on tap).
- **Interrupted Entry Auto-Draft:** Persist unsaved visit form state to `draft_entries` on debounced field changes and `Lifecycle.Event.ON_PAUSE` / `ON_STOP`. Clear draft only inside the successful save transaction.
- **No `!!` Operator:** Avoid non-null assertions (`!!`) across app code; handle nulls explicitly.
- **Coroutines:** Perform all Room, file, crypto, bitmap, and network operations on `Dispatchers.IO` or `Dispatchers.Default`. Never block the Main thread.

## 4. Security, Privacy & Secrets
- Never commit release keystores, passwords, `LICENSE_SECRET`, or `SUPPORT_WA_NUMBER` to Git source files. Inject via GitHub Secrets -> `BuildConfig` or local-ignored env in CI.
- **Developer Phone Rule:** `SUPPORT_WA_NUMBER` must NEVER appear as visible text in any screen, dialog, footer, or error message. It may only be used internally to launch the WhatsApp activation intent.
- Hash Owner PIN with salted **PBKDF2WithHmacSHA256** (never store plain PIN).
- Encrypt Layer 3 backup exports (`.amedbak`) with **PBKDF2WithHmacSHA256 + AES-256-GCM** using a random salt and IV stored in the file header.
- Keep `tools/keygen/amed-keygen.html` strictly outside `app/` so it is never bundled into the APK.
- Set `android:allowBackup="false"` in `AndroidManifest.xml`.
- Maintain clean ProGuard/R8 rules (`proguard-rules.pro`) for Room entities, serialized models, and `BuildConfig` fields used by reflection (if any).

## 5. Performance & APK Size Discipline
- Keep dependencies minimal; justify any new library before adding it.
- Use vector icons only (Lucide vectors) - zero PNG icon sets or Lottie bloat.
- Compress every attached bill/wholesaler photo via `BitmapFactory.Options` sampling + resize max edge `1280px` + JPEG compression loop targeting **150-300 KB** per image. Store in `filesDir/photos/` (never bloat SQLite BLOBs).
- Use paginated/windowed queries (`LIMIT/OFFSET` or Paging 3) for visits, patients, and ledger history so the app stays snappy even after 50,000+ visits.
- Zero polling loops, zero persistent foreground services, zero wake locks.

## 6. Text, UI & Formatting Standards
- **Hyphen Rule:** ALWAYS use standard ASCII hyphen `-` (never em dash `—` or en dash `–`) in all user-facing strings, WhatsApp messages, and UI text.
- **Zero Emojis:** NEVER put emojis in UI buttons, headings, tabs, cards, or alerts. Use Lucide vector icons only.
- **UI Copy Tone (Professional Medical English):** Use crisp, short, respectful **simple English** across all buttons, labels, settings, error messages, and WhatsApp receipts/reminders (e.g., `Today`, `Patients`, `Medicines`, `Accounts`, `Save`, `Cancel`, `Delete`, `Due`, `Collect Payment`, `Add Expense`, `Free`, `Paid`). Avoid raw/heavy Hinglish verbs or developer jargon (`Layer 1/2/3`, `Default OFF`, `FIFO`, `Phase N`). Centralize reusable strings cleanly.
- **Currency & Numbers:** Format INR with Indian digit grouping (`₹1,250`, `₹1,25,000`). Omit `.00` when paise is zero. Apply `fontFeatureSettings = "tnum"` on every numeric/amount `Text`.
- **Alignment:** Left-align text/names; right-align all `₹` amounts and stock counts.
- **Tooltips:** Use custom flat in-app info popups/dialogs rather than default Android tooltips.

## 7. Unit Testing Standard (Run in GitHub Actions)
Keep core math/logic pure Kotlin (no Android framework dependency) and cover with JVM unit tests executed by CI:
- `StripUnitCalculator` (strip/loose conversion, rounding, price per unit).
- `FifoAllocator` (normal multi-batch, expired skip/fallback, zero-stock warning, return restoration).
- `SplitPaymentValidator` (`cash + upi + udhaar == total - discount`, `Muft` zeroing, negative rejection).
- `FuzzySearchMatcher` (case, extra spaces, minor spelling typos, partial phone).
- `HmacLicenseVerifier` & `AntiTamperGuard` (valid/expired/wrong-device keys, clock rollback detection, offline reset code).
- `CurrencyFormatter` (whole rupees, decimals, Indian grouping, negative amounts).
