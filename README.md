# Royal AI Tracker

A native Android (Kotlin) companion tracker prototype for Clash Royale:
opponent-elixir estimate, observed opponent-card cycle, screen capture, and
a floating overlay. Version **0.4.0**.

## What works

- **Floating overlay** — draggable, refreshes twice a second, shows the
  opponent elixir estimate, last recorded play, recent card cycle, and
  capture status.
- **Screen capture** — Android MediaProjection consent flow with a
  foreground service (`mediaProjection` type, Android 14+ callback
  registered before the virtual display is created). Frames are counted
  and released on-device; they are **never saved or uploaded**.
- **Manual opponent-play recording** — tap the elixir cost (1–10) of a
  play you saw, optionally with the card name. The estimate, cycle, and
  overlay update immediately. Includes ±1 elixir correction, a
  double-elixir toggle, and match reset.
- **Offline elixir estimator** — regenerates at 2.8 s/elixir (1.4 s in
  double elixir), bounded to 0–10, with unit tests.
- **Card-cycle history** — last recorded plays, newest first.

## Important status

Automatic card recognition is **not** included: there is no trained
recognition model, card dataset, or frame analyzer yet. The capture
service has a clearly marked integration point where a future recognizer
would consume frames; until then, tracker updates come from the manual
controls. This is a companion prototype, not a finished AI tracker.

## Build

Requirements: JDK 17, Android SDK Platform 35, Build-Tools 35.0.0.

```bash
chmod +x gradlew
./gradlew testDebugUnitTest lintDebug assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Or open the project in Android Studio and use
**Build > Build Bundle(s) / APK(s) > Build APK(s)**.

The included `gradlew` / `gradlew.bat` bootstrap scripts download the
official Gradle 8.9 distribution on first use (internet required), so no
binary wrapper JAR is committed.

## GitHub Actions

`.github/workflows/android.yml` runs on every push to `main` and on
manual dispatch: unit tests, Android lint, `assembleDebug`, and uploads
`RoyalAITracker-v0.4.0-debug.apk` as a workflow artifact.

## Permissions and privacy

- Screen capture requires the Android system consent prompt each session.
- The floating overlay requires **Display over other apps**.
- Notifications (Android 13+) show the ongoing capture session, with a
  Stop action.
- Captured frames stay on the device and are not persisted.
- Respect Android secure-content restrictions and the game's terms.

Independent companion prototype; not affiliated with or endorsed by
Supercell.
