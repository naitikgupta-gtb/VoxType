<p align="center">
  <img alt="Voxtype" src="./assets/readme/banner.jpg" width="900">
</p>

<h1 align="center">Voxtype</h1>

<p align="center">Talk. It types. Clean, punctuated text in whatever app you're using — your keys, your provider, no middleman.</p>

<p align="center">
  <a href="https://github.com/naitikgupta-gtb/VoxType/actions/workflows/check.yml"><img alt="Check" src="https://github.com/naitikgupta-gtb/VoxType/actions/workflows/check.yml/badge.svg"></a>
  <img alt="macOS 13+" src="https://img.shields.io/badge/macOS-13%2B-E86A33?labelColor=2A1B12">
  <img alt="Windows 10+" src="https://img.shields.io/badge/Windows-10%2B-E86A33?labelColor=2A1B12&logo=windows&logoColor=white">
  <img alt="Linux preview" src="https://img.shields.io/badge/Linux-preview-E86A33?labelColor=2A1B12&logo=linux&logoColor=white">
  <img alt="Android preview" src="https://img.shields.io/badge/Android-scaffold-E86A33?labelColor=2A1B12&logo=android&logoColor=white">
  <img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-E86A33?labelColor=2A1B12">
</p>

You speak roughly three times faster than you type, but most dictation tools either transcribe every "um" or rent you the cleanup by the month. Voxtype takes a different route: it is a native app that uses **your own API key**, cleans the transcript with the context of the app you're in, and puts the result wherever your cursor is.

- **Hold one key, talk, let go.** The text lands in Slack, Gmail, your editor, your terminal, your notes.
- **Cleanup that reads the room.** Nearby text in the target app keeps names, jargon and code identifiers spelled right. Turn it off when you want every word kept.
- **Bring your own model.** Groq by default — free tier, very fast — or any OpenAI-compatible API, including Ollama or LM Studio on localhost.
- **Hinglish by default.** Speak Hindi or a mix and the Hindi words land in Roman letters — "kya haal hai" — never in Devanagari. Windows and Android.

> **Note:** This is an independent project, not affiliated with other open-source projects that share the name "Voxtype". Ours focuses on Windows and Android voice typing with Hinglish output.

## At a glance

| Platform | Status | Stack | Run it with |
| --- | --- | --- | --- |
| Windows 10/11 | Working | Python + Tk | `Windows\app.py` (see below) |
| macOS 13+ | Working | Swift + SwiftUI, no Xcode project | `make run` |
| Linux (GNOME/Wayland) | Preview | Rust + GTK4 | `cargo run` in `linux/` |
| Android | Scaffold | Kotlin, single activity | Android Studio (see `mobile/`) |

## Quick start

### Windows

```powershell
python -m venv Windows\.venv
Windows\.venv\Scripts\python.exe -m pip install -r Windows\requirements.txt
Windows\.venv\Scripts\python.exe Windows\app.py
```

Python 3.11+ required. The setup window walks you through the provider key, microphone, shortcut and a test dictation. Hold `Ctrl + Shift + Space` to dictate; tap `Ctrl + Alt + Space` for long-form start/stop. Closing the window keeps Voxtype in the notification area.

### macOS

```bash
xcode-select --install
make run CODESIGN_IDENTITY=-
```

`CODESIGN_IDENTITY=-` signs the app ad-hoc so it runs without a developer certificate. Grant microphone and accessibility access, paste your key, and hold `Fn` to talk. `Command + Fn` toggles a long dictation.

**Installing the downloaded .dmg:** open it, drag Voxtype to Applications, then on first launch **right-click the app → Open → Open** — macOS shows "can't be opened" on free signatures, but this bypasses it once and forever. The Terminal alternative is `xattr -cr /Applications/Voxtype.app`.

### Linux

```bash
sudo apt install build-essential pkg-config libgtk-4-dev libasound2-dev libdbus-1-dev
cd linux && cargo run --locked --release
```

Then configure the provider and microphone in Settings. On Wayland, approve the global shortcut through your desktop's shortcut portal; where insertion isn't supported, the transcript is copied for pasting instead.

### API key

Create a free key at [console.groq.com/keys](https://console.groq.com/keys) and paste it into the setup screen. That is the only account involved. Keys are stored in the OS keychain (macOS Keychain, Windows Credential Manager, Secret Service on Linux).

## How it works

1. You hold the shortcut and speak; audio is captured locally.
2. The audio goes to the transcription endpoint you configured.
3. A cleanup pass, fed with nearby text from the target app, fixes fillers, punctuation and spelling.
4. The cleaned text is inserted at your cursor — or copied, where the platform can't insert.

## Feature reference

- **Custom shortcuts** — separate hold and toggle bindings, double-tap to lock, modifier latching. Each binding can override the global exact-wording setting.
- **Context-aware cleanup** — the transcript is cleaned with nearby app text in view.
- **Custom vocabulary** — names and jargon that must always be preserved.
- **Edit Mode** — select text, speak an instruction ("make this shorter", "turn into bullets"), and the selection is rewritten in place.
- **Original-field insertion** (opt-in on macOS) — keeps a dictation tied to the field it started in, with a Paste Again fallback.
- **Typewriter** — a distraction-free writing desk with paper, carriage and sound; dictation lands there too.
- **Local models** — point the API base URL at Ollama or LM Studio and nothing leaves your machine.
- **Run Log** — a local, clearable log of recent runs (audio, transcripts, prompts) so you can audit exactly what happened.

## Mobile

`mobile/android` contains a Kotlin scaffold: record with one tap, send the clip to the transcription endpoint you configure, copy the transcript. It is a starting point, not a store-ready app.

1. Install [Android Studio](https://developer.android.com/studio) (Windows works fine).
2. Open the `mobile/android` folder and let Gradle sync.
3. Run on a device or emulator, paste your Groq key in the app, and talk.

## Privacy

There is no Voxtype server and no account. The only network traffic is the API call to the provider you configured. Settings, drafts and the Run Log stay on your device. With a localhost provider, nothing leaves the machine at all.

## Build and test

```bash
make check     # macOS: typecheck, executable tests, plist + script validation
make dmg       # macOS: signed disk image (needs create-dmg, fileicon)
cd linux && cargo test --locked
python -m compileall Windows
powershell -File Windows\build.ps1   # Windows: packaged, single-folder exe
```

For distributable installers, store packages and the Android APK — the whole
process per platform, tool by tool — see [docs/APPS.md](docs/APPS.md).

## License

[MIT](LICENSE) © Voxtype Contributors. Third-party font and code notices are listed in [ThirdPartyNotices.md](ThirdPartyNotices.md).
