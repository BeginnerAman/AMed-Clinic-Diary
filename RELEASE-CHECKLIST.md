# AMed - Release Checklist

All builds and signed APKs are produced strictly in **GitHub Actions** (zero local Android Studio / Gradle builds required).

## 1. Required GitHub Repository Secrets
Go to **GitHub Repo -> Settings -> Secrets and variables -> Actions -> New repository secret** and configure:

| Secret Name | Purpose |
| --- | --- |
| `KEYSTORE_BASE64` | Base64 string of your permanent release `.jks` keystore (keep the SAME keystore forever for zero-uninstall updates!) |
| `KEYSTORE_PASSWORD` | Password for the release keystore |
| `KEY_ALIAS` | Key alias inside the keystore |
| `KEY_PASSWORD` | Password for the key alias |
| `LICENSE_SECRET` | Private random string used for HMAC-SHA256 offline keys (must match what you type into `tools/keygen/amed-keygen.html`) |
| `SUPPORT_WA_NUMBER` | Your WhatsApp number in digits (e.g. `9198XXXXXXXX`). Never displayed visibly in the app UI |
| `UPDATE_VERSION_JSON_URL` | Raw URL to your `version.json`, e.g. `https://raw.githubusercontent.com/BeginnerAman/AMed-Clinic-Diary/main/version.json` |

## 2. Cutting a Signed Release (Zero-Uninstall Updates)
1. Increment `versionCode` (e.g. `1 -> 2`) and update `versionName` (e.g. `"1.0.0" -> "1.1.0"`) inside `app/build.gradle.kts`.
2. Commit and push to `main`.
3. Tag and push the release:
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
4. GitHub Actions automatically builds, tests, R8-shrinks, signs `AMed-v1.0.0.apk`, prints its SHA-256 checksum, and publishes a GitHub Release!
5. Update `version.json` with the new `versionCode`, `versionName`, `apkUrl`, `sha256`, and `changelog` and push to `main`. Installed apps will detect the update automatically (at most once/day when online) and install directly over the old APK without losing clinic data.

## 3. Issuing Offline License Keys & Clock Reset Codes
- Open `tools/keygen/amed-keygen.html` locally in your browser (never bundled inside the APK).
- Enter your `LICENSE_SECRET` and the clinic's readable **Device ID** (`AMD-XXXX-XX`).
- Pick plan (`1M`, `6M`, `1Y`, `LT`) -> generate key -> send via WhatsApp reply.
- If a doctor's phone clock resets backward (dead battery), generate today's `RST-...` offline reset code from the same page.

## 4. Verified Pre-Release Audit (Phase 11)
- [x] Zero emojis in UI (Lucide vector icons only)
- [x] Zero em dashes (`—`) or en dashes (`–`) in source strings (ASCII hyphen `-` only)
- [x] Zero `!!` force-unwraps
- [x] Zero `Float`/`Double` money fields (all amounts are exact `Long` paise)
- [x] Zero `fallbackToDestructiveMigration()` in production DB
- [x] Zero hardcoded developer phone numbers or secrets in source
- [x] `android:allowBackup="false"` and `android:forceDarkAllowed="false"` locked
- [x] `tools/keygen/` excluded from `app/` and APK bundle
- [x] Helper Mode Owner PIN wired across `Aaj`, `Patients`, `Dawa`, and `Hisab`
- [x] Edge-to-Edge safe insets (`statusBarsPadding`, `navigationBarsPadding`, `imePadding`) across all tabs and modals
