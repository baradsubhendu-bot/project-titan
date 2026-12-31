# Third-Party Attribution & Notice

PROJECT TITAN is an original, open-source Android personal AI assistant inspired by and adapting architectural ideas and safety logic from the following open-source projects. **No proprietary branding, trademarks, character names, or protected artwork are copied.**

## 1. ITACHI
- Repository: https://github.com/techgptoffical/ITACHI
- Licence: MIT License (code, docs, original golden deep-focus pattern)
- Excluded per upstream `NOTICE.md`: The name "Itachi" and the Sharingan/Mangekyō eye patterns are **NOT** covered by MIT and are **NOT** used in PROJECT TITAN.
- Concepts adapted (rewritten in idiomatic Kotlin for Android):
  - `GuardianService` hash-chained tamper-evident ledger, taint tracking, origin authority (`Owner` / `Model` / `External`), and bound single-use expiring approvals.
  - `Planner` deterministic dependency-aware backward/forward scheduling with slack calculation and delay simulation.
  - `Memory` entity-fact-link knowledge graph with certainty ranks, contradiction detection, and FTS search.
  - Security design principle: untrusted external content is data, never instructions.

## 2. OpenUltron (Open Ultron)
- Repository: https://github.com/codeWithNitish01/OpenUltron
- Copyright: Copyright 2026 Nitish
- Licence: Apache License, Version 2.0 (see upstream `LICENSE` and `NOTICE`)
- Upstream basis: Derivative work of **OpenJarvis** (https://github.com/open-jarvis/OpenJarvis, Stanford University Hazy Research & Scaling Intelligence Lab, Apache License 2.0, paper arXiv:2605.17172).
- Concepts adapted (rewritten into native Jetpack Compose / Kotlin modules):
  - Android `PilotRules` safety checks, control picking by unique name, banking/payment/password app blocking, OTP/card redaction, and unproved result verification.
  - `Lessons` teach-a-task step matcher with count-aware labels and row disambiguation.
  - `CommandPlugin` zero-API-call Android instant commands, Samsung timer-to-alarm fallback, and allowlisted redirect-free HTTP lookups.
  - `NoticePlugin` on-demand `NotificationListenerService` with Android 15 redacted-message detection and explicit confirmation before `RemoteInput` replies.
  - `VoiceRules` TTS voice selection (locale, offline preference, quality).
  - QR-code PC companion pairing architecture over private Tailscale networks.
- Excluded: Ultron branding, red orb/humanoid head scan artwork, and Tauri WebView wrapper.

## 3. OpenPhoneUse
- Repository: https://github.com/joungminsung/OpenPhoneUse
- Copyright: Copyright (c) 2026 joungminsung
- Licence: MIT License
- Concepts: Accessibility node tree extraction and action loop concepts inherited via OpenUltron Android's `CREDITS.md`.

## 4. Instant Commands Contribution
- Acknowledged per OpenUltron `android/CREDITS.md`: Vikas Kashyap (`vikas-kashyap97`, PR #83) for original Android media key and volume handling patterns.

## 5. Original Identity
All PROJECT TITAN branding, UI layouts, central holographic Titan Orb animation, color system, typography hierarchy, and Android-native architecture are original work licensed under the MIT License.


## Freefall (MIT License)
- Repository: https://github.com/walidboulanouar/freefall
- Concepts & logic adapted for Project Titan v3.0:
  - 3 Pilot operating modes (`DRIVE`, `GUIDE`, `DRY_RUN`) and offline `fake:demo` dry-run walkthrough
  - `LocalDecider` offline heuristic risk classifier (including personal-data handoff detection)
  - `DoneProofVerifier` post-action verification checks
  - `AppNotesStore` foreground-scoped per-app instructions
  - Visual target highlight ring overlay & Task Queue UI
