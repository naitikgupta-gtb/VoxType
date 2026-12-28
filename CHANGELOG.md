# Changelog

All notable changes to Voxtype are documented here. This project follows [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Fixed

- Windows `build.ps1` now bootstraps its own `.venv` (installs requirements and PyInstaller into it) before building, so a plain `.\build.ps1` works on a clean machine and no longer crashes with `PackageNotFoundError: uiautomation` when only the system Python has PyInstaller. Pass `-SkipVenv` to build with the current interpreter instead.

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
