# PROJECT TITAN — Test Report

Date: 2026-12-31  
Environment: Termux (`aarch64` Linux on Android, 2.7 GiB RAM, 2.7 GiB free disk)

## Honest Test Status

| Layer | Status | Details |
|---|---|---|
| Local static validation (XML, Kotlin lexer balance, Gradle module graph, `aapt2 compile`, hardcoded-key scan) | **PASSED** | 8 XML files (0 errors), `aapt2 compile` OK, 14/14 Gradle modules present, 37 Kotlin files / 4,525 LOC (0 lexer errors, 0 hardcoded keys) |
| JVM unit tests (`TitanGuardTest`, `PilotAndLessonsTest`, `CoreEnginesTest`) | **PASSED (13/13)** | Executed on GitHub Actions run `52996323440` (`gradle testDebugUnitTest` green) |
| Full Gradle + Kotlin 2.1 + Jetpack Compose build (`:app:assembleDebug`, `:app:assembleRelease`, `:app:bundleRelease`) | **PASSED** | `app-debug.apk` (71 MB, v2-signed, API 35), `app-release-unsigned.apk` (3.9 MB R8 shrunk), `app-release.aab` (4.4 MB) |
| Android instrumented & UI tests | **Not yet executed** | Requires Android emulator or physical device via Android Studio / CI. |
| On-device hardware checks (Mic, TTS Odia/Hindi, CameraX, Flashlight, AccessibilityService, NotificationListenerService, BiometricPrompt, Tailscale PC link) | **Requires real Android device & user permissions** | Cannot be automated inside Termux headless environment. |

## Recommended Verification Flow
1. Push `project-titan/` to GitHub → `.github/workflows/build-apk.yml` executes `gradle testDebugUnitTest`, `:app:assembleDebug`, `:app:assembleRelease`, and `:app:bundleRelease`.
2. Inspect uploaded `project-titan-test-reports` artifact.
3. Install `app-debug.apk` on Android 10+ device and walk through the Onboarding Checklist.
