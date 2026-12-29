# AMed - AI Workflow Rules

## 1. STRICT ZERO-LOCAL-BUILD RULE (NON-NEGOTIABLE)
- **DO NOT** install, download, or run ANY Android build tools on the user's laptop.
- **NEVER** execute:
  - Android Studio, Android SDK, `sdkmanager`, `adb`, or emulators
  - JDK installation or heavy compiler downloads
  - `./gradlew`, `gradlew.bat`, `gradle`, `kotlinc`, or any local APK/compile command
- The user's laptop is strictly for **editing source files, specs, configs, and pushing to GitHub**.
- **100% of compilation, unit tests, R8 shrinking, signing, and APK generation MUST happen in the cloud via GitHub Actions** (`.github/workflows/`).
- Do not suggest running Gradle locally. When verification is needed, finish the phase cleanly and tell the user to push to GitHub / check the GitHub Actions run (or review CI logs the user shares).

## 2. Token-Saving & Anti-Forgetting Context Protocol
- **Start of every new session/chat:** Read ONLY:
  1. `specs/ai-workflow-rules.md` (this file)
  2. `specs/progress-tracker.md`
  3. The specific spec section(s) relevant to the active phase (`architecture.md`, `ui-context.md`, or `code-standards.md`).
- **NEVER scan or read the entire codebase** blindly. Inspect only the specific files you are creating, integrating with, or fixing.
- Treat the `specs/` files as the permanent source of truth over assumptions or memory.

## 3. Single-Phase Execution Rule
- Execute **STRICTLY ONE phase** from `specs/progress-tracker.md` per command/turn unless the user explicitly asks to batch phases.
- Do NOT jump ahead to future phases, scaffold unused screens, or refactor unrelated completed phases.
- Never silently change locked architectural decisions:
  - App identity: `AMed`, `AMed - Clinic Diary`, `com.amed.clinic`
  - Pure native Kotlin + Jetpack Compose + Room WAL + manual DI
  - Flat Minimal + Bento UI (no Glassmorphism/Claymorphism/Neumorphism, no dark mode override, no emojis, `-` not em dash)
  - `Long` paise money storage & immutable ledger tables
  - Offline HMAC-SHA256 licensing & hidden developer phone number
  - Zero-local-build (GitHub Actions only)
- If a requirement conflict or better alternative appears, **ask the user briefly before changing specs or locked design**.

## 4. Mandatory End-of-Phase Checklist
Before finishing ANY phase, complete every item:
1. **Static Self-Review** of all files written/edited in this phase:
   - Check package names, imports, Kotlin/Compose syntax, resource references, and `AndroidManifest.xml` entries.
   - Check R8 keep rules if new data/serialization classes were added.
   - Confirm zero em dashes (`—`), zero emojis in UI strings, zero hardcoded developer phone numbers in UI, zero `Float`/`Double` money fields, and no `!!` assertions.
   - Confirm no Gradle/Android commands were run locally.
2. **Update `specs/progress-tracker.md`:**
   - Check off completed `[x]` items for the phase.
   - Record exact files created/modified.
   - Note key edge cases handled and any follow-ups/GitHub Secrets needed.
   - Append a concise entry to **Session Handoff Log**.
3. **Stop & Summarize:** Give a short, clear summary of what was completed, any action required from the user (e.g., push to GitHub, add Secrets, check Actions result), and wait for the command to start the next phase.

## 5. Communication Style
- Keep responses concise, structured, and code-focused.
- Do not repeat full spec contents in chat.
- Be honest about any code that cannot be compiler-verified locally until GitHub Actions runs; flag risky areas clearly (e.g., version alignment in `libs.versions.toml`).
- When the user pastes a GitHub Actions build error log, fix ONLY the reported errors cleanly without touching unrelated phases.
