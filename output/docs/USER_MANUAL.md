# PROJECT TITAN — Installation & User Manual

## Installing on Your Android Phone (Android 10+)
1. Download `app-debug.apk` (or your signed release APK) from GitHub Actions or Android Studio.
2. Open the file on your phone. Android may ask to allow installing from your browser/Files app — allow it once.
3. Tap **Install**, then **Open**.

## First Launch (Beginner Checklist)
1. Choose **Start Offline** (no API key needed for instant commands, local memory, tasks, planner, and routines) or **Start with AI**.
2. To connect cloud AI, open **AI Keys** and paste a key from Google Gemini, OpenRouter, Groq, or NVIDIA NIM.
   - Paid providers (**OpenAI**, **Anthropic Claude**) remain disabled until you explicitly toggle **Allow Paid API Providers** and understand usage charges apply.
3. Keys are encrypted inside your phone's hardware-backed Android Keystore.

## What Works Offline Right Away
- Instant commands: `"what's my battery"`, `"current time"`, `"turn on flashlight"`, `"volume 40"`, `"open Wi-Fi settings"`, `"set alarm for 7:30 am"`, `"set timer for 10 minutes"`, `"open YouTube"`.
- Memory: `"remember that I study at 7 pm"`.
- Planner & Tasks: `"plan my day"`, `"what is pending?"`, `"move unfinished tasks to tomorrow"`.
- Routines & Audit Log.

## Privacy & Safety Controls
- **Emergency STOP**: Tap the red STOP button anytime to halt actions, voice listening, and speaking immediately.
- **Pilot (Accessibility Service)**: Strictly optional. Blocks banking, UPI, wallet, and password manager apps. Never types into password/OTP fields.
- **Camera (Vision)**: Only activates when you explicitly choose to capture.
- **Notifications**: Only reads selected notifications on demand when you grant access. Never uploads silently.
