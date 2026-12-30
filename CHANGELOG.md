# Changelog

All notable changes to Voxtype are documented here. This project follows [Semantic Versioning](https://semver.org/).

## [1.2.3] - 2026-12-30

### Fixed

- **Android: the silence gate now reads the recording itself, not the device's level meter.** Screenshot diagnostics showed "peak 0" on a phone whose MediaRecorder never reports amplitude, however loud the room — every real sentence was being turned away as silence. Voxtype now decodes the finished clip and measures the true loudness of its audio; MediaRecorder's reading is kept only as a bonus. A genuinely silent hold is still refused, and clips whose loudness cannot be measured are transcribed on their length, guarded by the echo filters.
- **The Indonesian YouTube outro is filtered on both platforms**: the whisper-large models fill silence and short clips with "Terima kasih telah menonton!" — Indonesian for "thanks for watching" — which typed over a spoken Hinglish sentence on Windows. That line and its variants now join the hallucination filter, so "kya kar rahe ho" is no longer answered with an Indonesian thank-you note.

## [1.2.2] - 2026-12-30

### Fixed

- **Android: real speech is no longer rejected as silence.** The 1.2.1 silence gate measured the mic level once at the end of the hold, and on several devices that single reading comes back near zero even after a full sentence — so every attempt said "Mic didn't catch any speech". The level is now sampled every 150 ms during the hold and the highest reading is kept, the silence threshold is lower, and a clip a full second long with even a faint peak still gets transcribed instead of being turned away. A silent hold is still refused, so hallucinated text on silence stays impossible.
- **The "no speech" status now shows its numbers** (Android): when a clip is refused, the message includes the measured duration and mic peak ("Mic didn't catch any speech (1.2s, peak 5400) — …"), so a wrong rejection can be diagnosed from a screenshot.

## [1.2.1] - 2026-12-29

### Fixed

- **Urdu script is gone** (Windows and Android): speech models mishear Hindi as Urdu and answer in the Arabic-based script, which the Hinglish converter never touched. Voxtype now notices the wrong script and asks the speech model again with the language pinned to Hindi, so the answer arrives in Devanagari — which the converter spells out reliably as Roman letters. English dictation is untouched; the retry only fires when Roman-letters output is on and the transcription language was auto-detected.
- **Silence no longer types garbage** (Android): quiet or too-short clips used to be uploaded anyway, and the model hallucinated — "I'm not sure what I'm saying", "thank you for watching", fragments of the instruction prompt. The recorder now measures the clip before uploading: below a small loudness floor or under a third of a second long, nothing is sent, and the app says "Mic didn't catch any speech — hold the key and talk again".
- **Prompt echo removed on both platforms**: the Roman-letters instruction given to the speech model was coming back as dictation (the phone typed "Never use Degrees, like, and the other words" — an echo of "Never use Devanagari script"). The instruction is now shorter and avoids echo-prone phrasing, and every transcript is filtered sentence-by-sentence for echoed instructions and famous filler lines before it reaches the page.
- **Hinglish now survives the cleanup step** (Windows): the cleanup model could reintroduce Devanagari even when the raw transcript was already Roman; the converter now runs on the final text too, so what lands in your document is always in the letters you chose.

## [1.2.0] - 2026-12-29

### Added

- **Hinglish output, guaranteed** (Windows and Android): speak English and you get English; speak Hindi or a mix and the Hindi words land in Roman letters — "kya haal hai", "mujhe lagta hai", "karna", "matlab" — never Devanagari. The speech model is style-biased with a Roman-letters prompt, and a built-in zero-dependency Devanagari-to-Roman converter rewrites every transcript client-side as a safety net, so the model ignoring the instruction can no longer put Devanagari on screen. Follows how people actually type: medial vowels shrink ("karna", "milna", "matlab"), word-final vowels drop ("kar", "kal"), nasal endings spell out naturally ("main", "mein", "hain", "hun"). Windows toggle: "Hinglish output (Hindi in English letters)" on the Writing help page, now on by default. Android toggle on the app home screen.
- **Voxtype voice key with a full keyboard** (Android): the voice key is now a complete QWERTY input method — letters, shift, numbers, symbols, space, enter, delete with press-and-hold repeat — plus the ember hold-to-talk pill on top. Talk, spot a mistake, fix it right there on the keys, hold to talk again; the "Switch" button still hands control to your usual keyboard. Warm ember styling.

### Fixed

- Download buttons on the landing page now point straight at the release file (`releases/latest/download/<asset>`), so clicking Download starts the download immediately instead of teleporting to the Releases page. No GitHub API call is needed for downloads any more — the API only decorates the version label, and even if it fails the buttons still work.
- The Linux asset is renamed to a fixed `Voxtype-Linux.deb` during the release build so the website can deep-link to it.
- macOS help: the landing page FAQ and the README explain the Gatekeeper popup on free-signed builds (right-click → Open, or `xattr -cr /Applications/Voxtype.app`), and the macOS download card links to the fix.

### Changed

- New brand mark: a bold rounded "V" with three rising sound bars, terracotta-to-amber on warm cream — applied to the Windows/macOS app icon, the Android launcher icon, the site favicon and logo, and the repository banner. Dev builds get a roast-brown variant.
- Windows `build.ps1` bootstraps its own `.venv` (installs requirements and PyInstaller into it) before building, so a plain `.\build.ps1` works on a clean machine and no longer crashes with `PackageNotFoundError: uiautomation` when only the system Python has PyInstaller. Pass `-SkipVenv` to build with the current interpreter instead.

## [1.1.0] - 2026-12-29

### Changed

- Full visual refresh: warm ember palette, Fraunces + Nunito typefaces, a new microphone icon, and a top navigation bar in the Windows app.
- The landing page is rebuilt around a new hero, marquee and download cards.

### Added

- Release pipeline: one tag push (`v*.*.*`) builds Windows (.zip), macOS (.dmg, universal), Linux (.deb) and Android (.apk) on GitHub-hosted runners and publishes all four on the Release page — no local Mac or Linux machine required.
- GitHub Pages deploy workflow: the landing page publishes to https://naitikgupta-gtb.github.io/VoxType/ on every website change.
- Smart download buttons on the landing page that link straight to the latest release asset for each platform.
- Android scaffold in `mobile/android`: one-tap recording, configurable transcription endpoint, transcript copy, now themed to match the ember palette.
- Voxtype voice key (Android): an input-method bar with hold-to-talk that types into any app from any keyboard, with a setup button in the app.
- Cleanup style presets on Windows (Normal, Professional, Casual, Concise, Bullets) — one combobox on the Dictation page, applied on top of per-app tone rules.
- Shortcut keycaps on the Windows Dictation page now have a Change button, so shortcuts can be re-recorded without opening settings.

## [1.0.0] - 2026-12-28

### Added

- Voxtype brand: new name, icon, banner, DMG art and the warm ember palette across macOS, Windows, Android and the landing page.
- Hold-to-talk and tap-to-toggle dictation with custom shortcuts.
- Context-aware cleanup, custom vocabulary, Edit Mode, and OpenAI-compatible providers.
- Typewriter: a distraction-free writing desk with carriage, paper and sound.
- Native clients for macOS (Swift), Windows (Python) and Linux (Rust + GTK4).
