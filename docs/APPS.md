# Building and shipping Voxtype apps

The whole process for turning this repository into installable apps on every
platform: what to install, which command to run, what comes out, and how to
distribute it. Written for a maintainer building on any machine — including a
Windows-only setup, where every step below is possible except the macOS and iOS
builds themselves (those need Apple hardware).

---

## Windows

**You need:** Python 3.11+ ([python.org](https://www.python.org/downloads/) —
tick "Add to PATH" during install). Nothing else.

### Run from source

```powershell
cd voxtype
python -m venv Windows\.venv
Windows\.venv\Scripts\python.exe -m pip install -r Windows\requirements.txt
Windows\.venv\Scripts\python.exe Windows\app.py
```

The setup window walks you through the provider key, microphone, shortcuts and
a test dictation. Closing the window keeps Voxtype running in the tray.

### Package into a distributable folder

```powershell
Windows\.venv\Scripts\python.exe -m pip install pyinstaller
powershell -ExecutionPolicy Bypass -File Windows\build.ps1
```

The script produces a self-contained folder (or exe, depending on the
switches inside `build.ps1`) under `Windows\dist\`. Zip that folder and anyone
can run Voxtype without installing Python. Add `-SelfTest` to run the built-in
diagnostics pass first.

### Distribute

- **Zip + share** — simplest. Rename the zip `Voxtype-Windows.zip`, upload to
  a GitHub Release (Releases → Draft a new release → attach files).
- **Code signing (optional)** — without a certificate, SmartScreen shows
  "unknown publisher"; users click "More info → Run anyway". An OV certificate
  (~€100–300/yr from Certum, Sectigo, DigiCert) removes the warning.
- **Installer (optional)** — wrap the `dist` folder with
  [Inno Setup](https://jrsoftware.org/isinfo.php) (free): one `setup.exe` with
  Start-menu shortcuts and an uninstaller.

---

## macOS

**You need:** a Mac (borrow one, or use a cloud Mac service) with macOS 13+,
then:

```bash
xcode-select --install        # the command-line tools, full Xcode not required
cd voxtype
make run CODESIGN_IDENTITY=-  # build and launch the app ad-hoc signed
```

### What the Makefile produces

| Command | Output |
| --- | --- |
| `make all` | `build/Voxtype.app` (or `Voxtype Dev.app`) |
| `make dmg` | `build/Voxtype.dmg` — a real disk image with the branded background |
| `make check` | typecheck + executable tests + plist validation |
| `make icon` | regenerates `Resources/AppIcon.icns` from the source PNG |
| `make notarize` | submits a build for Apple notarization (needs a Developer ID) |

`CODESIGN_IDENTITY=-` signs ad-hoc: the app runs on your machine without any
paid account. The app auto-requests microphone and accessibility permission on
first launch.

### Distribute

- **Ad-hoc build shared with friends** — zip the `.app` or the `.dmg`. On
  another Mac, Gatekeeper warns; the user right-clicks → Open (once), or runs
  `xattr -cr /Applications/Voxtype.app`.
- **Clean distribution** — join the Apple Developer Program ($99/yr), create a
  "Developer ID Application" certificate, then `make codesign-dmg` and
  `make notarize`. Notarized downloads open with no warnings.

---

## Linux

**You need:** a Debian/Ubuntu-class system (or any distro with GTK4 dev
packages) and Rust via [rustup](https://rustup.rs):

```bash
sudo apt install build-essential pkg-config libgtk-4-dev libasound2-dev libdbus-1-dev
cd linux
cargo run --locked --release          # run from source
cargo build --locked --release        # binary only: target/release/voxtype
```

### Package a .deb

```bash
python3 packaging/deb.py
```

The script assembles `voxtype-linux.deb` (binary, `.desktop` file, metainfo,
icons) so the app installs cleanly with `sudo apt install ./voxtype-linux.deb`.

### Distribute

- The `.deb` goes straight onto a GitHub Release.
- Other distros: build from source with `cargo`, or wrap the binary in an
  AppImage (with [linuxdeploy](https://github.com/linuxdeploy/linuxdeploy)) or
  a Flatpak (needs a Flathub repo you control). Arch users can be pointed at a
  simple PKGBUILD that installs the prebuilt binary.

---

## Android

**You need:** [Android Studio](https://developer.android.com/studio) — it runs
fine on Windows. The app source lives in `mobile/android` (Kotlin, one
activity, no external SDKs beyond the platform).

### Debug APK (fastest path, ~10 minutes)

1. Android Studio → **Open** → select the `mobile/android` folder.
2. Wait for the first Gradle sync (it downloads Gradle 8.9 + AGP 8.5.2).
3. **Build → Build Bundle(s)/APK(s) → Build APK(s)**.
4. The APK appears at `app/build/outputs/apk/debug/app-debug.apk`. Send it to
   any phone; installing it is a two-tap job ("install unknown apps" prompt).

### Signed release APK (for a public release)

```bash
keytool -genkey -v -keystore voxtype.keystore -alias voxtype -keyalg RSA -keysize 2048 -validity 10000
```

Put the keystore details in `gradle.properties` (never commit them), set
`signingConfig` on the release build type in `app/build.gradle.kts`, then
**Build → Generate Signed Bundle / APK**. Guard the keystore file — losing it
means you can never update the same app listing.

### Play Store (optional)

One-time $25 registration at
[play.google.com/console](https://play.google.com/console), then upload the
signed `.aab` (Build → Generate Signed Bundle). Fill the privacy form: the app
sends audio only to the endpoint the user configures, stores nothing else.
Before a store listing, the scaffold needs polish: an insert-keyboard service,
streaming mode and proper settings screens are the roadmap in
[`mobile/README.md`](../mobile/README.md).

### iPhone / iPad — the honest status

There is no iOS client in this repository, and there is no way around two
Apple constraints: iOS builds require a Mac running Xcode, and publishing on
the App Store requires the $99/yr Apple Developer Program. Realistic options,
in order of effort:

1. **Today, no code (works for any iPhone):** the built-in Shortcuts app can
   do "Dictate text → transcribe via API → copy". A shareable shortcut file
   can be offered on the website while a native client matures.
2. **Same UI on both phones:** a small web app (PWA) that records in the
   browser and calls the same OpenAI-compatible endpoint, wrapped with
   [Capacitor](https://capacitorjs.com) for store distribution. Still needs a
   Mac for the final iOS build; Android gets an APK from any machine.
3. **Native iOS port:** port `mobile/android`'s Kotlin flow (MediaRecorder →
   multipart upload → clipboard) to Swift `AVAudioRecorder` + `URLSession`.
   A focused week of work on a Mac.

---

## Release checklist (all platforms)

1. Bump the version in `Info.plist`, `Windows/branding.py` metadata,
   `linux/Cargo.toml` and the Android `build.gradle.kts`.
2. Add a CHANGELOG entry under a new heading.
3. Build every artifact you can on your machine.
4. Draft a GitHub Release, attach `Voxtype-Windows.zip`, `Voxtype.dmg`,
   `voxtype-linux.deb`, `app-release.apk`, and paste the CHANGELOG section as
   the notes.
5. The Windows app's update checker reads this releases feed, so regular
   releases keep built-in updater users current.

## Brand assets

The icon, DMG background and README banner are regenerated from
`Resources/AppIcon-Source.png` and the scripts described in the repository
tooling. Swap the source PNG and rebuild the platform you are shipping to keep
every surface on-brand.
