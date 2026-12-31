# Architecture Decisions (ADRs)

## ADR-001: Native Kotlin + Jetpack Compose instead of Tauri/WebView
- **Context**: OpenUltron Android wraps a JS frontend inside Tauri 2 + Rust; ITACHI is C#/.NET 10 Windows-only.
- **Decision**: Build PROJECT TITAN as a 100% native Kotlin + Jetpack Compose + Material 3 multi-module Android app.
- **Rationale**: Lower RAM footprint, native AccessibilityService/CameraX/Media3/Biometric/Room/WorkManager integration, smooth 60fps Canvas Orb animation, no Rust cross-compilation overhead, and direct Android Studio compatibility.

## ADR-002: Clean Multi-Module Architecture
- **Decision**: Split into `core/*` (13 focused modules: `common`, `security`, `database`, `ai`, `voice`, `memory`, `planner`, `commands`, `research`, `pilot`, `vision`, `notifications`, `companion`) + `app` (Jetpack Compose UI + ViewModels + Hilt DI).
- **Rationale**: Pure JVM unit tests run fast on core engines (`TitanGuard`, `PilotRules`, `LessonsMatcher`, `VoiceSelector`, `DeterministicPlanner`, `MemoryGraph`, `InstantCommandParser`, `NoticeRules`) with zero Android emulator required.

## ADR-003: SDK, Language & Dependency Targets
- **Decision**: `minSdk = 29` (Android 10), `compileSdk = 35`, `targetSdk = 35`, Kotlin `2.1.0`, AGP `8.7.3`, Compose BOM `2024.12.01`, Hilt `2.53.1`, Room `2.6.1`, KSP `2.1.0-1.0.29`, OkHttp `4.12.0`, Retrofit `2.11.0`, CameraX `1.4.1`, Media3 `1.5.1`, WorkManager `2.10.0`, DataStore `1.1.1`, Biometric `1.1.0`, Security Crypto (or direct Android Keystore AES-256-GCM to avoid deprecated `EncryptedSharedPreferences`).
- **Note on Keystore**: We implement `KeystoreVault` directly on `android.security.keystore.KeyGenParameterSpec` + `AES/GCM/NoPadding` + DataStore because Jetpack `security-crypto` (`EncryptedSharedPreferences`) is deprecated/maintenance-only.

## ADR-004: Build Environment Strategy (Termux Constraints)
- **Context**: This development device runs Termux on Android with **2.7 GiB total RAM (425 MiB available)**, full swap, **2.7 GiB free disk**, JDK 21, `aapt2`, `apksigner`, `git`, `python3`, `node`/`pnpm` — and **no** `gradle`, `kotlinc`, `sdkmanager`, or `d8`.
- **Decision**: Do NOT attempt to install Android SDK/Gradle on Termux (exceeds available RAM & disk and violates no-auto-install rule). Instead:
  1. Generate the complete, valid Android Studio Gradle Kotlin DSL project.
  2. Provide `.github/workflows/build-apk.yml` for one-click cloud compilation (Debug APK, Release APK, AAB, unit tests, SHA-256 checksums) on `ubuntu-latest` (16 GB RAM).
  3. Validate XML/Kotlin/Gradle structure locally with automated static checks and honest reporting in `TEST_REPORT.md`.

## ADR-005: Security Architecture (`TITAN GUARD`)
- **Decision**: Merge ITACHI's `GuardianService` (origin authority, taint tracking, hash-chained SHA-256 audit ledger, bound single-use expiring approvals, emergency stop) with OpenUltron's `PilotRules` (app denylist, OTP/card redaction, risky action word list, ambiguous element refusal).
- **Rationale**: Defense-in-depth — neither an AI hallucination nor a prompt-injected web page/notification can execute Level 2/3 actions silently.

## ADR-006: Credential & Backup Safety
- **Decision**: Encrypt API keys and companion pairing tokens using hardware-backed Android Keystore AES-256-GCM; exclude secrets and learned routines from Android Auto Backup via `backup_rules.xml` and `data_extraction_rules.xml`.

## ADR-007: Local-First Offline Mode & Honest AI Limits
- **Decision**: Core assistant features (memory, planner, tasks, reminders, notes, instant commands, routines, local research cache, audit ledger) work completely offline. On-device LLM inference is modeled via a clean `LocalInferenceEngine` interface + hardware-gated `ModelManager` (Wi-Fi + storage + RAM checks, recommending 6 GB+ RAM for Gemma 2B-class models) rather than shipping a multi-gigabyte model or making fake claims about unsupported phones.

## ADR-008: Original Branding & Licence Compliance
- **Decision**: Zero reuse of ITACHI's name/eye design or OpenUltron's name/red orb/head scan. Preserve MIT, Apache-2.0, OpenJarvis, and OpenPhoneUse notices in `NOTICE.md`.
