# PROJECT TITAN — Test Report

Date: 2026-12-31  
Environment: Termux (`aarch64` Linux on Android, 2.7 GiB RAM, 2.7 GiB free disk)

## Honest Test Status

| Layer | Status | Details |
|---|---|---|
| Local static validation (XML, Kotlin lexer balance, Gradle module graph, `aapt2 compile`, hardcoded-key scan) | **PASSED** | 8 XML files (0 errors), `aapt2 compile` OK, 14/14 Gradle modules present, 37 Kotlin files / 4,525 LOC (0 lexer errors, 0 hardcoded keys) |
| JVM unit tests (`TitanGuardTest`, `PilotAndLessonsTest`, `CoreEnginesTest`) | **Written, pending CI/PC execution** | Cannot execute Gradle/`kotlinc` locally on Termux (missing SDK/Gradle + insufficient RAM/disk). Runs automatically in `.github/workflows/build-apk.yml`. |
| Android instrumented & UI tests | **Not yet executed** | Requires Android emulator or physical device via Android Studio / CI. |
| On-device hardware checks (Mic, TTS Odia/Hindi, CameraX, Flashlight, AccessibilityService, NotificationListenerService, BiometricPrompt, Tailscale PC link) | **Requires real Android device & user permissions** | Cannot be automated inside Termux headless environment. |

## Recommended Verification Flow
1. Push `project-titan/` to GitHub → `.github/workflows/build-apk.yml` executes `gradle testDebugUnitTest`, `:app:assembleDebug`, `:app:assembleRelease`, and `:app:bundleRelease`.
2. Inspect uploaded `project-titan-test-reports` artifact.
3. Install `app-debug.apk` on Android 10+ device and walk through the Onboarding Checklist.
