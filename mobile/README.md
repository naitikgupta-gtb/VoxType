# Voxtype for Android (scaffold)

A minimal Android app that completes the dictation loop on mobile: one tap to
record, the clip goes to the transcription endpoint you configure, the
transcript lands in a text view ready to copy.

Plus the **Voxtype voice key**: an input-method service that adds a slim
hold-to-talk bar to any app's keyboard. Hold the ember key, speak, release —
the transcript is typed straight into the field you were writing in.

This is a **starting point**, not a store-ready app. There is no background
service and no cleanup pass yet — those are the next milestones. The desktop
clients implement them; this scaffold is where the mobile port begins.

## Build it

You need [Android Studio](https://developer.android.com/studio) (runs fine on
Windows). No command-line tooling required.

1. Open Android Studio → **Open** → select this `mobile/android` folder.
2. Let Gradle sync. Studio downloads the Gradle distribution declared in
   `gradle/wrapper/gradle-wrapper.properties` (Gradle 8.9, AGP 8.5.2, Kotlin
   2.0.20). The first sync takes a few minutes.
3. Plug in a phone (enable USB debugging) or start an emulator.
4. Press **Run**. An APK installs and launches.

To share an APK without a store: **Build → Build Bundle(s)/APK(s) → Build
APK(s)**, then find it under `app/build/outputs/apk/debug/`.

## Use it

1. Paste your Groq key (from [console.groq.com/keys](https://console.groq.com/keys))
   into the key field. It is stored in the app's private preferences and sent
   only to the transcription endpoint.
2. Pick a model. `whisper-large-v3-turbo` is the fast default.
3. Tap **Record**, speak, tap again. The transcript appears; **Copy** puts it on
   the clipboard.

## The voice key (hold and talk from any keyboard)

1. In the app, tap **Set up the voice key** (or open system Settings →
   System → Keyboards → Manage keyboards).
2. Enable **Voxtype Voice Key**. Android shows its standard attention screen —
   accept it. The key reads nothing except the audio you record on purpose.
3. Allow the microphone when the app asks (once).
4. In any app, switch keyboards (the globe/keyboard icon) and pick **Voxtype
   Voice Key**. A slim bar appears: hold **Hold to talk**, speak, release.
   The transcript lands where your cursor was. **Switch** jumps back to your
   usual keyboard.

It works over any app that accepts text — WhatsApp, Gmail, Notes, browsers —
because it is a standard Android input method, not an overlay.

## What is inside

- `MainActivity.kt` — the app screen: permission handling, recording, model
  choice, clipboard output, and the voice-key setup entry point.
- `VoxtypeKeyboard.kt` — the input-method service: the hold-to-talk bar,
  `MediaRecorder` capture, transcription and `commitText` insertion.
- `Transcriber.kt` — shared engine: recorder configuration, provider settings
  and the multipart upload to the OpenAI-compatible `/audio/transcriptions`
  endpoint. No third-party HTTP client; just `HttpURLConnection`.
- No analytics, no tracking, no crash reporter. The only network call is the
  transcription request you trigger.

## Roadmap

- Cleanup pass with custom vocabulary and tone presets, parity with the
  desktop clients.
- Streaming capture with the realtime endpoint.
- A settings screen for the voice key (model, endpoint) instead of the shared
  app preferences.
