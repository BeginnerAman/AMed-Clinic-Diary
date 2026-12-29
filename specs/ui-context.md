# AMed - UI Context & Design System

## 1. Visual Style & Hard Prohibitions
- **Style:** Modern Flat / Clean Minimal + **Bento Grid** dashboard.
- **Strictly Forbidden:**
  - NO Glassmorphism, NO Claymorphism, NO Neumorphism.
  - NO heavy blurs, gradients, drop shadows, or distracting animations.
  - NO emojis anywhere in UI (buttons, titles, tabs, cards, alerts, empty states).
  - NO em dashes (`—`) or en dashes (`–`) in UI strings; use standard hyphen (`-`).
  - NO default Android tooltips; use custom flat in-app info popups/dialogs.
- **Theme Lock:** Light mode ONLY. Explicitly disable system forced dark mode (`android:forceDarkAllowed="false"` + light `MaterialTheme` color scheme) so OEM dark modes never degrade clinic daylight readability.

## 2. Color Tokens (Exact Hex)
| Token | Hex | Usage |
| --- | --- | --- |
| `Background` | `#F8FAFC` | Screen scaffold background |
| `SurfaceCard` | `#FFFFFF` | Cards, sheets, bottom nav bar, inputs |
| `Border` | `#E2E8F0` | `1dp` flat card/input/divider border |
| `PrimaryTeal` | `#0D9488` | Brand accent, primary buttons, active tab |
| `PrimaryTealDark` | `#0F766E` | Pressed states, high-contrast teal text |
| `PrimaryTealSoft` | `#F0FDFA` | Selected chip/active pill background |
| `PaidGreen` | `#16A34A` | Cash/UPI received, paid badges, healthy stock |
| `PaidGreenSoft` | `#F0FDF4` | Soft success badge/banner background |
| `AlertRed` | `#DC2626` | Udhaar due, expired/zero stock warning, delete |
| `AlertRedSoft` | `#FEF2F2` | Soft red warning/udhaar badge background |
| `WarningAmber` | `#D97706` | Low stock, backup reminder, trial warning |
| `WarningAmberSoft` | `#FFFBEB` | Soft amber banner background |
| `TextPrimary` | `#0F172A` | Headings, patient names, primary amounts |
| `TextMuted` | `#64748B` | Subtitles, timestamps, hints, inactive icons |
| `DividerStrong` | `#CBD5E1` | Disabled buttons, subtle handle bars |

## 3. Typography & Numeric Rules
- **Font Family:** **Inter** (or **Plus Jakarta Sans**) bundled as lean static TTF weights (`400`, `500`, `600`, `700`).
- **Tabular Numbers:** Apply `fontFeatureSettings = "tnum"` on ALL `₹` amounts, counts, quantities, and totals so digits align vertically.
- **Scale:**
  - `HeroKPI`: `24sp` Bold (`lineHeight 30sp`) - Bento main metric
  - `ScreenTitle`: `20sp` SemiBold (`lineHeight 26sp`) - Top bar title (`AMed - Clinic Diary`)
  - `SectionTitle`: `15sp` SemiBold (`lineHeight 20sp`) - Section headings
  - `CardTitle`: `15sp` Medium/SemiBold (`lineHeight 20sp`) - Patient/medicine name
  - `Body`: `14sp` Regular (`lineHeight 20sp`) - Primary content & inputs
  - `Label`: `12sp` Medium (`lineHeight 16sp`) - Badges, chips, bottom nav labels
  - `Caption`: `11sp` Regular (`lineHeight 14sp`) - Subtle metadata (village, age, date)
- **Alignment:** Left-align names/labels; right-align all `₹` amounts and stock numbers.

## 4. Spacing, Shape & Ergonomics
- Screen horizontal padding: `16dp`
- Gap between cards / Bento tiles: `12dp`
- Card internal padding: `12dp` to `16dp`
- Corner radius: `12dp` (cards/sheets/banners), `10dp` (buttons/inputs), `20dp` (chips/pills)
- Border: `1dp solid #E2E8F0` on cards; `0dp` elevation (flat design)
- Minimum touch target: `48dp x 48dp`
- Primary action buttons (`+ Naya Patient`, `Save & Share`): placed in thumb-friendly lower zone with full-width `52dp` height.

## 5. Edge-to-Edge, Insets & Accessibility Checklist
- Enable `enableEdgeToEdge()` with light status bar and light navigation bar icons (`isAppearanceLightStatusBars = true`, `isAppearanceLightNavigationBars = true`).
- Apply `statusBarsPadding()` on top headers, `navigationBarsPadding()` on bottom nav/action bars, and `imePadding()` on forms/sheets so keyboard never covers Save button.
- Test/design layouts for `fontScale` `1.0x`, `1.3x`, and `1.5x` using `Modifier.weight(1f)`, `maxLines`, `TextOverflow.Ellipsis`, and `heightIn(min = ...)` instead of fixed cramped heights.
- Smooth `LazyColumn` performance for 90/120Hz displays.

## 6. Screen-by-Screen Wireframes (4 Bottom Tabs)

### Bottom Navigation Bar
Flat `#FFFFFF` bar with `1dp #E2E8F0` top border, 4 tabs:
1. `Aaj` (`Home`)
2. `Patients` (`Users`)
3. `Dawa` (`Pill`)
4. `Hisab` (`Wallet`)

### Persistent Conditional Banners (Top of `Aaj` / `Hisab`)
- **Sample Data Banner** (while `is_sample` rows exist): `"Sample data dikh raha hai"` + button `"Sample hatayein aur apna clinic shuru karein"`.
- **3-Day Backup Reminder** (when no external backup in >3 days): Amber banner + `"Backup Lein"`.
- **Trial / Read-Only Banner** (last 3 days of trial or expired): Shows remaining days or read-only notice + `"Activate Karein"`.
- **Undo Snackbar** (5-10 seconds after Save/Delete/Repayment): `"Save ho gaya"` + `"Undo"`.

### Tab 1: `Aaj` (Home Dashboard)
- **Top Bar:** Left `AMed - Clinic Diary`, Right icons: `Search` (quick jump), `FileEdit` (only if draft exists), `Lock` (if Helper Mode active: shows Helper/Owner toggle).
- **Bento Grid (2x2):**
  - Tile 1 (Teal highlight): `Aaj ki Kamai` (`₹X,XXX`, Hidden behind PIN if Helper Mode ON)
  - Tile 2: `Cash / UPI` split (`₹X / ₹Y`)
  - Tile 3 (Red accent when >0): `Aaj ka Udhaar` (`₹X,XXX`)
  - Tile 4: `Aaj ke Patient` (`N`)
- **Optional Toggle Row (only if Layer 3 ON):** Compact tiles for `Aaj ka Kharcha` / `Agency Baaki`.
- **Quick Action Row (Horizontal Chips):** `Bukhar Kit`, `Khansi Kit` (top kits), `+ Jama Karein`, `- Kharcha Likhein` (only if Expense toggle ON).
- **Today's List (`Aaj ke Visits`):** Flat rows (left: Name + complaint/kit + time; right: `₹Amount` + mode pill `Cash`/`UPI`/`Udhaar`/`Muft` + quick `Share` icon).
- **Thumb-Friendly Bottom CTA (above BottomNav):** Full-width teal button `+ Naya Patient / Bill`.

### Modal Sheet / Screen: `Naya Patient / Bill` (Daily 3-Tap Flow)
1. **Patient Block:** Search/select existing OR inline quick add (`Naam`, `Phone (optional)`, `Pita/Pati ka Naam`, `Gaon/Mohalla`, `Umar`). Draft auto-saves continuously.
2. **Quick Add Row:** 1-tap `Combo Kits` + `Quick Services` (`Fees`, `Injection`, `Dressing`, `Drip`) + `"Pichli Baar Wali Dawa"` (visible when returning patient selected).
3. **Dawa Row:** Fuzzy search input (mic keyboard ready) + qty stepper in goli/ml/unit with strip hint (e.g., `1 patta = 10 goli`). Red non-blocking warning tag if stock is zero or expired.
4. **Amount & Payment:** Total (`tabular-nums`), quick amount presets (`₹50`, `₹100`, `₹150`, `₹200`), payment mode chips (`Cash`, `UPI`, `Udhaar`, `Muft`).
5. **Expandable `"Aur Options"` Drawer (Collapsed by default):**
   - Split payment inputs (`Cash`, `UPI`, `Udhaar`, `Chhoot/Discount`)
   - Visit Date picker (back-dated entry)
   - Return / Exchange toggle (when editing/returning from existing visit)
   - Bill / Parchi photo attach (compressed to 150-300 KB)
6. **Sticky Bottom Bar:** `Save Karein` (primary, 1s double-tap lock) + `Save & Share` (WhatsApp Parchi).

### Tab 2: `Patients`
- **Top:** Sticky fuzzy search bar (name, phone, father/husband name, village) + Filter chips (`Sab`, `Udhaar Wale`, `Aaj Wale`).
- **List:** Paginated cards (left: Name + `"S/o Ramesh - Rampur, 32 saal"`; right: total due in red or `"Saaf"` in green).
- **Patient Detail Screen:**
  - Header summary card (info + total Udhaar due).
  - Quick buttons: `+ Nayi Parchi`, `Pichli Baar Wali Dawa`, `+ Jama Karein`, `WhatsApp Reminder`.
  - Timeline tabs: `Visits` | `Udhaar Passbook`.
  - Each visit row supports: `Share Parchi`, `Return / Badle`, `Edit / Delete` (PIN-gated if Helper Mode ON).

### Tab 3: `Dawa` (Stock)
- **Top:** Sticky fuzzy search bar + Segmented sub-tabs (`Stock`, `Combo Kits`, `Services`).
- **Stock Filters:** `Sab`, `Kam Stock`, `Expire / Jald`.
- **Medicine Card:** Left: Name + generic/unit info + red/amber status chip if zero/low/expired; Right: `4 patte + 6 goli` (exact loose units) + rate (`₹XX / patta`, hidden/locked for edit in Helper Mode).
- **Actions:** `+ Stock Jodna` (adds batch, optional expiry/wholesaler/bill photo), `+ Nayi Dawa`.
- **Batch/Expiry Rows:** Expanded only when Layer 3 `Batch/Expiry` toggle is ON (automatic non-blocking warning still fires if expired).

### Tab 4: `Hisab` (Accounts & Settings)
- **Period Switcher:** `Aaj`, `7 Din`, `Mahina`, `Custom`.
- **Bento Summary (PIN-protected in Helper Mode):** `Kul Kamai`, `Cash`, `UPI`, `Udhaar Diya`, `Udhaar Vasool`, plus conditional `Kharcha` and `Net Bachat`.
- **Grouped Flat Settings Lists:**
  - *Clinic & Dairy:* Clinic Details, Sample Data Remove (while active), Recycle Bin (30 din).
  - *Extra Features (Layer 3 Toggles - Default OFF):* Helper Mode + Owner PIN, Wholesaler / Agency Udhaar, Daily Kharcha Log, Batch / Expiry Dikhaayein.
  - *Data Safety:* Backup & Restore (Layer 1 auto status, Layer 2 SAF folder picker, Layer 3 PIN export `Data only` / `Data + Photos`, Restore with preview).
  - *App & License:* License Status (Device ID + WhatsApp Activate + Enter Key), Update Check, Offline Crash Log (if present).

### Gate Screens
- **Trial Expired / Read-Only Sheet:** Explains data is safe & viewable/exportable; shows readable Device ID (`AMD-XXXX-XX`), `"WhatsApp par Activate Karein"` button (no dev phone visible), and `"Key Dalein"` input.
- **Fix Date Warning Screen:** Non-destructive warning if clock moved backward + `"Date Theek Karein"` button + `"Offline Reset Code Dalein"`.
- **Crash Recovery Screen:** Shown once after an unexpected crash with `"WhatsApp par Error Bhejein"` and `"App Kholein"`.

## 7. Lucide Vector Icon Mapping
Use Lucide-style 24dp crisp outline vector drawables (`strokeWidth = 1.8dp` - `2dp`, rounded caps/joins).
| Area / Action | Lucide Icon Name |
| --- | --- |
| Tab `Aaj` | `home` |
| Tab `Patients` | `users` |
| Tab `Dawa` | `pill` |
| Tab `Hisab` | `wallet` |
| Search / Mic hint | `search`, `mic` |
| Add / Plus | `plus` |
| Expense / Minus | `minus-circle` |
| Repeat visit | `rotate-ccw` |
| Share / WhatsApp / SMS | `share-2`, `message-circle`, `mail` |
| Camera / Photo attach | `camera`, `image` |
| Expand `"Aur Options"` | `chevron-down`, `chevron-up`, `sliders-horizontal` |
| Stock warning / Expired | `alert-triangle`, `alert-circle` |
| Success / Paid | `check-circle-2` |
| Return / Exchange | `arrow-left-right` |
| Backup / Restore / Export | `hard-drive`, `download`, `upload`, `shield-check` |
| Recycle Bin / Delete | `trash-2`, `archive-restore` |
| Helper Mode / PIN Lock | `lock`, `unlock`, `key-round` |
| Wholesaler / Truck | `truck` |
| Info Popup | `info` |
| Calendar / Back-date | `calendar` |
| Draft indicator | `file-pen-line` |
| App Update | `refresh-cw` |
| Bug / Crash log | `bug` |

## 8. Hinglish Copy Glossary (Strict Hyphen `-` Rule)
| Context | Exact Hinglish Copy |
| --- | --- |
| Dashboard earnings | `Aaj ki Kamai` |
| Dashboard due | `Aaj ka Udhaar` |
| Primary CTA | `Naya Patient / Bill` |
| Repeat last prescription | `Pichli Baar Wali Dawa` |
| Udhaar repayment | `Jama Karein` |
| Expense button | `Kharcha Likhein` |
| More drawer | `Aur Options` |
| Discount | `Chhoot` |
| Free visit | `Muft` |
| Clear dues badge | `Saaf` |
| Sample cleanup CTA | `Sample hatayein aur apna clinic shuru karein` |
| Save success undo | `Save ho gaya` / `Undo` |
| Zero/low stock warning | `Stock khatam hai - fir bhi bill ban sakta hai` |
| Expired warning | `Expire dawa - check karke dein` |
| Storage full | `Phone me jagah kam hai - thodi files hata kar dubara try karein` |
| Backup reminder | `3 din se external backup nahi hua - abhi backup lein` |
| Trial expired | `Trial khatam ho gaya hai - aapka data safe hai (sirf dekhne aur backup ke liye)` |
| Fix date warning | `Phone ki date peeche chali gayi hai - date theek karein ya reset code dalein` |
| Missing WhatsApp | `WhatsApp nahi mila - SMS ya Share se bhejein` |
| Restore preview | `Restore se pehle check karein` |
| Helper PIN prompt | `Owner PIN dalein` |
| Strip hint | `1 patta = N goli` |
| WhatsApp Parchi Header | `AMed - Clinic Diary` (above Clinic Name & Doctor Name) |
