# Building Harvey without a capable PC (GitHub Actions)

This lets GitHub's servers compile the APK for you. Your computer only needs a browser to
upload the code and download the finished file at the end — no Android Studio, no local
build, no heavy RAM/disk use.

## 1. Create a free GitHub account (if you don't have one)
https://github.com/signup

## 2. Create a new repository
- Click "+" → "New repository" (top right on github.com)
- Name it `harvey` (or anything), set it to **Private** (recommended, since it'll reference
  your project), don't initialize with a README (we already have one).
- Click "Create repository".

## 3. Upload this project to it
Easiest way without a terminal:
- On the new repo's page, click "uploading an existing file".
- Drag the **unzipped** `harvey` folder's contents in (or unzip `harvey-android-project.zip`
  first, then drag everything inside the `harvey/` folder — not the zip itself, and not a
  wrapping folder).
- Commit directly to `main`.

(If you're comfortable with Git: `git init`, `git remote add origin <your repo URL>`,
`git add .`, `git commit -m "Harvey"`, `git push -u origin main` works too, and is more
reliable than drag-and-drop for a folder this size.)

## 4. Add your Gemini API key as a GitHub secret (never committed to the code)
- In your repo: Settings → Secrets and variables → Actions → "New repository secret"
- Name: `GEMINI_API_KEY`
- Value: your key from https://ai.google.dev
- Save.

## 5. Run the build
- Go to the "Actions" tab in your repo.
- You should see a workflow called "Build Harvey APK". If GitHub asks you to enable Actions
  for the repo, click to enable.
- Click "Run workflow" → "Run workflow" (green button) on the `main` branch.
- Wait a few minutes. A green checkmark means it succeeded; red means it failed (see
  Troubleshooting below).

## 6. Download the APK
- Click into the finished run.
- Scroll to "Artifacts" at the bottom → download `harvey-debug-apk` (a zip containing
  `app-debug.apk`).
- Unzip it on your phone or computer.

## 7. Install it on your Nord 2T
- Transfer `app-debug.apk` to your phone (via USB, Google Drive, email to yourself, etc.)
- On the phone, open the file. Android will ask to allow installing from this source the
  first time — allow it for that one app/file.
- Tap Install.
- Open Harvey and continue from "Grant permissions and finish setup in-app" in the earlier
  instructions (mic/call/contacts permissions, battery exemption, flip Listening on).

## 8. The wake-word model files still need adding
This cloud build does **not** do the `docs/WAKE_WORD_SETUP.md` step for you — that still
needs you to download sherpa-onnx's model files and run one command (`text2token`) on any
computer (even a weak one; it's just a small Python script, not a build). Options:
- Run it on your current PC — this part is NOT a heavy Android build, it's a lightweight
  `pip install sherpa-onnx` + one CLI command.
- Or do it in a free browser-based environment (e.g. Google Colab) if even that is too much
  for your PC — tell me and I'll write the exact Colab-ready commands.
Then commit the resulting files into `app/src/main/assets/kws/` in your GitHub repo and
re-run the Action to get an APK with working wake-word detection.

## Troubleshooting a failed run
Click the red ✗ run → click the failed step → copy the error text → send it to me and I'll
fix the workflow or project file it's pointing at.
