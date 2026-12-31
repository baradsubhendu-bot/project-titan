# PROJECT TITAN — Build Guide (Beginner Friendly)

## Option 1: Automatic Cloud Build via GitHub Actions (Recommended)
No powerful PC or Android Studio install required.

1. Create a free GitHub account at https://github.com if you don't have one.
2. Create a new repository (e.g., `project-titan`).
3. Upload or push the contents of this `project-titan/` folder (keep the `.github/workflows/build-apk.yml` file!).
4. Open the **Actions** tab on GitHub and click **Build Project Titan APK** → **Run workflow**.
5. When it finishes (~5 minutes), download `project-titan-android-builds` to get your APK and AAB plus `SHA256SUMS.txt`.

### Optional Release Signing
Never commit a private keystore file to GitHub! To sign a Release APK, generate your own keystore locally and store it as GitHub repository secrets:
- `TITAN_KEYSTORE_BASE64`
- `TITAN_KEYSTORE_PASSWORD`
- `TITAN_KEY_ALIAS`
- `TITAN_KEY_PASSWORD`

## Option 2: Build in Android Studio (Windows / Mac / Linux)
1. Install Android Studio (latest stable) with **Android SDK 35** and **JDK 17**.
2. Open the `project-titan/` folder.
3. Let Gradle sync download dependencies automatically.
4. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. Run tests with `./gradlew testDebugUnitTest`.
