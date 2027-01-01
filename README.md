# Project Titan

**Free, open-source, native Android AI phone automation assistant** built in Kotlin + Jetpack Compose + Material 3.

Minimum supported version: **Android 10 (API 29)** · Target version: **Android 15 (API 35)** · Optimized for **4 GB RAM / 32 GB storage** phones.

## Key Features

- **Real Android Phone Control (`:core:pilot`)** — Official `AccessibilityService` with semantic node walking, tap/type/scroll/back/home/notifications, Teach a Routine replay, glowing Guide highlight ring, Floating Companion Orb, live **Pause / Resume / Restart / Stop**, Volume-Down ×2 killswitch, and permanent blocking of banking/UPI/wallet/password apps.
- **User-Authorized Screen Understanding (`:core:vision`)** — On-demand `MediaProjection` foreground service with persistent notification, adaptive resolution scaling, JPEG compression, perceptual dHash duplicate-frame skipping, throttling, immediate Bitmap recycling, and combined Accessibility UI tree + Vision AI explanation.
- **Multi-Provider AI Brain (`:core:ai`)** — Pluggable provider architecture (Google Gemini, OpenRouter, Groq, NVIDIA NIM, OpenAI, Anthropic, Ollama, Custom OpenAI-compatible endpoints) with encrypted API keys in Android Keystore (AES-256-GCM), key verification, model discovery, custom endpoints, SSE streaming Pilot, fallback routing, and local usage metrics.
- **Natural Voice Interaction (`:core:voice`)** — Android `SpeechRecognizer` + `TextToSpeech` (English, Hindi, Hinglish, Odia), configurable speech rate, voice interruption, and optional Gemini Live WebSocket bidirectional audio.
- **Operating Modes & Data Saver (`:core:common`)** — **Lite**, **Balanced**, and **Performance** modes auto-recommended from hardware RAM/storage, plus **Data Saver** mode governing capture resolution, JPEG quality, throttling, chat memory cap, and orb animations.
- **Local-First Memory, Tasks & History (`:core:database`, `:core:memory`, `:core:planner`)** — Room SQLite v2 storing conversations, entity-fact-link memory graph (with secret blocker), tasks, deterministic schedule planner, routines, saved research, SHA-256 audit ledger, provider usage, and **persistent Task History**, plus JSON data export (excluding API keys).
- **Security Center (`:core:security`)** — 3-level Titan Guard risk gating, explicit permission setup checklist, active services overview, pending approvals, emergency stop, and one-tap local data wipe with confirmation.

## Screens

1. Splash Screen
2. Onboarding
3. Permission Setup (Accessibility, Screen Capture, Mic, Notifications, Camera, Floating Orb)
4. Main Living HUD Dashboard
5. AI Chat (timestamps, copy, retry, mic, stop, clear, live task card)
6. Live Automation (current app/action, progress bar, completed/pending/failed steps, Pause/Resume/Restart/Stop)
7. Screen Understanding (authorized preview, detected UI elements & text, AI explanation, Analyze Again)
8. Pilot & Teach (Drive/Guide/Dry-Run modes, Teach a Routine, quick phone nav)
9. Vision AI (Camera capture OCR/translate/summarize/QA)
10. Voice + Gemini Live
11. Task History (persistent Room history, duration, status, failure reason, expandable step log, delete)
12. Memory Manager (add, search, delete, clear, export JSON)
13. Planner, Tasks, Reminders, Routines, Per-App Notes, Research
14. Offline Models & PC Companion (Tailscale)
15. AI Providers & Keys (masked preview, verify-on-save, custom endpoints, usage stats)
16. Privacy & Security Center + Audit Ledger
17. Settings (Operating Mode, Data Saver, Theme, Accent, Voice, Links)
18. About (version, license, GitHub link, third-party notices, device limitations)

## Module Architecture

- `:app` — Compose UI, Navigation, Hilt DI, `TitanViewModel`, `DeviceProfile`, `MainActivity`, `QuickCommandActivity`
- `:core:common` — `TitanResult`, `Origin`, `ActionLevel`, `OperatingMode`, `EndpointCodec`, `TitanCrypto`
- `:core:security` — `GuardEngine`, `KeystoreVault`, `PrivacyRedactor`
- `:core:database` — Room v2 (`TitanDatabase`), DAOs (incl. `TaskHistoryDao`, `ProviderUsageDao`), DataStore `PreferencesRepository`
- `:core:ai` — `ProviderRegistry`, `TitanAiClient`, `SseLineStreamer`
- `:core:pilot` — `PilotAccessibilityService`, `PilotRunState`, `FloatingCompanionOverlay`, `PilotRules`, `LocalDecider`, `DoneProof`, `LessonsMatcher`, `AppNotesStore`
- `:core:vision` — `ScreenCaptureService` (`MediaProjection`), `ScreenCaptureOptimizer`, `VisionContracts`
- `:core:voice` — `TitanVoiceEngine`, `GeminiLiveEngine`, `VoiceSelector`
- `:core:commands`, `:core:memory`, `:core:planner`, `:core:research`, `:core:notifications`, `:core:companion`

## Build Instructions

### Option 1: GitHub Actions (Recommended for low-RAM hosts)
Push to `main` or manually trigger **Build Project Titan APK** (`.github/workflows/build-apk.yml`). It runs `gradle testDebugUnitTest`, `:app:assembleDebug`, `:app:assembleRelease`, and `:app:bundleRelease`, then uploads APKs, AAB, SHA-256 checksums, and test reports as workflow artifacts.

### Option 2: Android Studio
1. Open the repository root in Android Studio (JDK 17, Android SDK API 35).
2. Let Gradle sync using `gradle/libs.versions.toml`.
3. Run unit tests: `gradle testDebugUnitTest`.
4. Build debug APK: `gradle :app:assembleDebug`.
5. Configure signing secrets (`TITAN_KEYSTORE_BASE64`, `TITAN_KEYSTORE_PASSWORD`, `TITAN_KEY_ALIAS`, `TITAN_KEY_PASSWORD`) for signed release builds.

## Installation on Android 10+
1. Download the debug APK from GitHub Actions artifacts (`project-titan-android-builds`).
2. Install on your Android 10+ device (allow installing unknown apps if prompted).
3. Complete Onboarding → **Permission Setup** to enable only the permissions you want (Accessibility Service, Screen Capture, Microphone, Notifications).
4. Optionally add a free API key in **Settings → AI Providers & Keys** (keys stay encrypted in Android Keystore and are never committed).

## Security & Privacy Notes
- Never bypasses Android permissions, DRM/FLAG_SECURE screens, app authentication, or payment protections.
- No secret screen capture or silent microphone recording.
- `android:allowBackup="false"` and `android:usesCleartextTraffic="false"`.
- No hardcoded API keys.

## Documentation
- [FEATURE_MATRIX.md](FEATURE_MATRIX.md)
- [ARCHITECTURE_DECISIONS.md](ARCHITECTURE_DECISIONS.md)
- [CONTRIBUTING.md](CONTRIBUTING.md)
- [CHANGELOG.md](CHANGELOG.md)
- [NOTICE.md](NOTICE.md)
- [output/docs/PRIVACY.md](output/docs/PRIVACY.md)

## License
Released under the [MIT License](LICENSE). Open-source, free forever, no subscriptions, no ads.
