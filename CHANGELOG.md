# Changelog

## v6.0.0 — 2027-01-01
### Added
- **Operating Modes & Data Saver** (`Lite`, `Balanced`, `Performance`) auto-recommended from hardware RAM/storage and wired into vision resolution, JPEG quality, capture throttling, orb density, and chat memory caps.
- **Permission Setup Screen** (`permissions`) with live `ON_RESUME` status checks, plain-language explanations, progress bar, and individual grant controls for Accessibility, Screen Capture (`MediaProjection`), Microphone, Notifications & Listener, Camera, and Floating Orb.
- **Real MediaProjection Screen Capture** (`ScreenCaptureService` + `ScreenCaptureOptimizer`) with persistent visible notification, adaptive scaling, JPEG compression, perceptual dHash duplicate-frame skipping, throttling, and immediate bitmap recycling.
- **Screen Understanding Screen** (`screen_understanding`) combining authorized screen previews, detected Accessibility UI elements/text, AI explanation, and Analyze Again / Clear controls.
- **Live Automation Screen** (`live_automation`) with real `PilotRunState`, **Pause / Resume / Restart / Stop** controls inside `PilotAccessibilityService.runGoal()`, progress indicator, and completed/pending/failed step cards.
- **Persistent Task History** (`TaskHistoryEntity`, `TaskHistoryDao`, Room DB v2, `TaskHistoryScreen`) recording goal, mode, status, duration, summary, failure reason, app name, and expandable step log.
- **About Screen** (`about`) with version, license, GitHub repository link, privacy policy summary, third-party notices, and honest device limitations.
- **AI Provider Custom Endpoints & Usage Metrics** (`EndpointCodec`, `ProviderUsageDao`) wired into `IntegrationsScreen`, `chatWithFallback`, `fetchModels`, and `pilotStepStream`.
- **Enhanced Chat & Memory Screens**: timestamps, copy, retry, mic, stop, clear conversation, active task card, and **JSON Data Export** (excluding API keys) via `FileProvider`.
- **Privacy & Security Center** upgrades: active services status overview and confirmed **Clear All Local Data** action.
- Root `README.md`, `CONTRIBUTING.md`, `CHANGELOG.md`, and GitHub issue templates.
- Unit tests (`V6CoreTest.kt`) covering `OperatingMode`, `EndpointCodec`, and `ScreenCaptureOptimizer`.

### Fixed
- Nullable key handling when streaming against key-optional providers (`ollama`, `custom_openai`) in `TitanAiClient.pilotStepStream`.
- Scoped `customBaseUrl` override in `TitanAiClient.chatWithFallback` to the preferred provider so fallback providers use their own base URLs.
- Race-free `readScreenOnce(ignoreStop = true)` inspection path for `snapshotVisibleControls()` and `snapshotVisibleText()`.
- Outdated `v3.0.0` version label inside `SettingsScreen`.

## v5.1.0 — 2026-12-31
- Masked saved API key previews, verify-on-save, Test Saved Key, Delete, Use Active, blank-save guard, and Keystore error safety.

## v5.0.0 — 2026-12-31
- Freefall always-on Floating Companion Orb, animated flying cursor/ripple/speech bubble, `QuickCommandActivity`, and SSE streaming Pilot.
