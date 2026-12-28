# Voxtype roadmap — ideas that make this project ours

A living list of features that would set Voxtype apart, roughly ordered by
"small and shippable" to "big and defining". Anything on this list is fair
game for a first contribution; pick one and open a PR.

## Shipped recently

- **Cleanup style presets** (Windows) — Normal / Professional / Casual /
  Concise / Bullets, switchable from the Dictation page, applied on top of the
  per-app tone rules.
- **One-click shortcut changes** (Windows) — every shortcut keycap on the
  Dictation page now has a Change button; no digging through settings.
- **The Voxtype voice key** (Android) — an input-method bar with hold-to-talk
  that types into any app from any keyboard.

## Next up — small, high-value

- **Voice key polish (Android)** — a small settings screen inside the
  keyboard (model, endpoint, punctuation toggle), and a long-press mode that
  keeps recording through multiple sentences.
- **Windows/Android key parity** — let the desktop app and the phone share
  the same custom vocabulary text; a "sync file" you drop into both is enough
  to start.
- **Spoken punctuation commands** — "new paragraph", "new line", "send it"
  recognised before cleanup and turned into structure.
- **Run log playback on phone** — keep the last five clips on device so a
  failed upload can be retried instead of re-spoken.
- **Dictation goal widget** — words-spoken-today counter, tray tooltip on
  desktop, home-screen widget on Android.

## Bigger swings

- **Persona routing** — the desktop already knows whether the target is a
  terminal, a chat or an editor. Give each destination its own tone preset and
  vocabulary set, chosen automatically.
- **Voxtype Whisper bar (Windows)** — a dockable always-on-top strip with the
  waveform and last transcript, so long dictation feels like a co-pilot
  rather than a hidden service.
- **Hinglish-tuned cleanup** — a cleanup prompt variant specifically tuned for
  Hindi-in-Latin-script conversation flow, names, and common code-switching
  patterns.
- **Voice profile, portable** — export/import the encrypted profile so a new
  machine starts with what the app already learned.
- **Realtime streaming everywhere** — the macOS client has realtime
  transcription; bring it to Windows and Android for near-instant text.
- **iOS voice key** — once the mobile engine is stable, a Capacitor-based
  keyboard extension is the smallest honest path to the App Store.

## Deliberately not planned

- Accounts, cloud sync or a Voxtype server — the privacy stance is the
  product.
- Telemetry of any kind.
