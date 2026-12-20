# JARVIS AI for Android

This repository now includes an Android app version of JARVIS, adapted from the original Python desktop clap-listener project.

## Features
- Tap-to-talk voice input using Android speech recognition.
- Spoken responses using Android Text-to-Speech.
- Basic commands: open YouTube, Google/search, browser, Spotify, say hello, and tell the time.
- GitHub Actions builds a debug APK automatically on every push to `main`.

## Build APK
1. Open the **Actions** tab in this repository.
2. Select **Build JARVIS Android APK**.
3. Wait for the workflow to finish successfully.
4. Open the completed run and download the **JARVIS-Android-APK** artifact.

## Run on Android
Install the downloaded APK and allow microphone permission. Tap **TALK TO JARVIS** and speak a supported command. Speech recognition may require Google's speech service and an internet connection depending on the device.

## Original project
The original Python desktop project is preserved in `jarvis-main.zip`. Its desktop-only clap detection and Windows automation are not used by the Android app.

## Notes
This is an initial Android port, not a full conversational AI yet. It does not include an LLM/API backend or always-on wake-word listening. Do not put API keys or passwords in source code.

## Secure AI backend (in progress)

The `backend/` folder contains a small Node.js gateway for an OpenAI-compatible chat API.

1. Deploy the backend on a trusted Node.js host.
2. Add `AI_API_KEY`, `AI_BASE_URL`, and `AI_MODEL` in the host's private environment/secrets settings.
3. Keep real credentials out of GitHub, APK files, screenshots, and chat messages.

The gateway is only a starter scaffold. The Android app is not connected to it yet, and no AI provider or hosting service has been selected. Do not deploy it publicly without adding stronger authentication and an app-specific access control mechanism.
