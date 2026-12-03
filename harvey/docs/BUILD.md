# Building and running HARVEY

## Prerequisites
- Android Studio (Hedgehog 2023.1.1 or newer)
- JDK 17 (bundled with recent Android Studio)
- Android SDK Platform 34, NDK 26.1.10909125 (installed via SDK Manager if missing)
- A OnePlus Nord 2T (or any Android 10+ device) with Developer Options + USB debugging on
- A free Gemini API key from https://ai.google.dev

## Steps
1. Clone/copy this project folder, open it in Android Studio ("Open" an existing project,
   point at the `harvey/` root containing `settings.gradle.kts`).
2. Copy `local.properties.example` to `local.properties`:
   ```bash
   cp local.properties.example local.properties
   ```
   Then edit it:
   - `sdk.dir` -> your Android SDK path (Android Studio usually fills this automatically on
     first sync; leave it if already present).
   - `GEMINI_API_KEY` -> your key from ai.google.dev.
3. Follow `docs/WAKE_WORD_SETUP.md` to populate `app/src/main/assets/kws/` with the model
   files. **The app will build and install without these**, but wake-word listening will show
   "Wake-word model missing" in the notification until you do this step -- that's intentional,
   not a bug, so you're never told it's listening when it isn't.
4. Gradle sync. If `com.k2fsa.sherpa.onnx:sherpa-onnx-android` fails to resolve from Maven
   Central (coordinates/versions for sherpa-onnx's Android artifact have moved before and may
   move again), fall back to:
   a. Download the prebuilt `.aar` from the sherpa-onnx GitHub releases page for your target
      ABI (arm64-v8a for the Nord 2T).
   b. Place it in a new `app/libs/` folder.
   c. In `app/build.gradle.kts`, replace the Maven dependency line with:
      ```kotlin
      implementation(files("libs/sherpa-onnx-android-release.aar"))
      ```
5. Connect your Nord 2T over USB, authorize the computer on the device when prompted, then
   Run ▶ in Android Studio targeting your device.
6. On first launch:
   - Grant microphone, call, contacts, and notification permissions when prompted.
   - Tap "Allow background listening (battery settings)" and approve the battery
     optimization exemption -- required for reliable screen-off listening on OxygenOS
     (see README §5).
   - Flip the Listening switch on.
7. Say "Harvey", wait for the short chime/"Yes?" TTS prompt, then speak a command.

## Troubleshooting
- **No sound output / TTS silent**: check a TTS engine is installed and set as default under
  Android Settings -> System -> Languages & input -> Text-to-speech output.
- **"Didn't catch that" every time**: SpeechRecognizer needs network connectivity on most
  devices for full accuracy; check mobile data/Wi-Fi.
- **Service dies after a few minutes with screen off**: battery optimization is still active
  for Harvey -- re-check step 6's battery exemption, and on OxygenOS also check
  Settings -> Battery -> Battery optimization -> Harvey -> "Don't optimize", plus any
  OnePlus-specific "Auto-launch" / "Sleep standby optimization" toggle for the app.
