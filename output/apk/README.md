# Output APK Directory

## Built & Signed APK (Ready to Install on Android 10+)
- **File:** `ProjectTitan-1.0.0-debug.apk` (`61 KB`)
- **Package:** `com.titan.assistant.lite` (version `1.0.0`, `minSdk=29`, `targetSdk=34`)
- **SHA-256:** `88868acc6e68bf7e025dd5332bbb748c0fc9818e07e697a23feb894d762689b5`
- **Signing:** Debug self-signed RSA-2048 (`apksigner verify` passed, `resources.arsc` stored & 4-byte aligned)
- **Built via:** `titan-apk/build-apk.sh` (`aapt2` + `javac --release 11` + `d8` + `apksigner` using Android API 34 `android.jar`)

### Notes
- This is the lightweight native Android + futuristic glassmorphic HUD edition of **PROJECT TITAN** (built directly on-phone because the 14-module Jetpack Compose / Hilt / Room / CameraX project requires more RAM/disk than this Termux device has).
- The full 14-module Kotlin + Jetpack Compose Android Studio project remains intact in the root folder and includes `.github/workflows/build-apk.yml` for cloud compilation of the Compose Debug/Release APKs and AAB.
