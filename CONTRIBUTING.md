# Contributing to Project Titan

Thank you for helping improve Project Titan!

## Guidelines
1. Keep changes modular across `:app` and `:core:*`.
2. Preserve Android 10 (`minSdk = 29`) compatibility and low-RAM performance (4 GB RAM / 32 GB storage target).
3. Never hardcode API keys, tokens, or secrets.
4. Never weaken security guards (banking/UPI/wallet/password blocking, explicit consent for `MediaProjection` and `RECORD_AUDIO`).
5. Add JVM unit tests in `app/src/test/` or module `src/test/` for new core logic.
6. Ensure `.github/workflows/build-apk.yml` passes (`testDebugUnitTest` + `assembleDebug` + `assembleRelease`).

## Pull Request Checklist
- [ ] Clear description of what changed and why
- [ ] Unit tests added or updated
- [ ] No new proprietary/paid-locked dependencies
- [ ] Tested on real Android device or clearly noted as CI/unit-tested only
