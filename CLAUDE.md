# PhoneGuard: wrong-password intruder photo + location + email (Android)

Handover notes for Claude. Read this first in every session in this folder.

## What it does
When someone enters a wrong PIN / pattern / password on the lock screen, the app takes a front-camera photo,
reads the location, saves both on the phone, and emails them (with a Google Maps link) from the owner's own Gmail.
For the owner's (Guru's) own phone and friends' phones with their consent. Never for spying on someone else's phone.

## How it works
1. `capture/GuardAdminReceiver.kt`: Device Admin with only the `watch-login` policy. `onPasswordFailed` checks
   protection on, attempts ≥ threshold (1–3), 20 s gap, then starts `CaptureActivity`.
2. `capture/CaptureActivity.kt`: transparent activity shown over the lock screen (`showWhenLocked`). Starting it
   from the background is allowed because the app holds "Display over other apps" (SYSTEM_ALERT_WINDOW).
   Being a visible activity also allows camera + location ("while in use"). Takes one CameraX photo (front, else back),
   gets location (fresh fix ≤4.5 s, else last known), saves a Room row, queues the email, finishes (≤ ~7 s).
3. `data/EmailWorker.kt`: WorkManager job, waits for internet, retries up to 8 times. `data/Mailer.kt`: Gmail SMTP
   (smtp.gmail.com:465) with a Gmail **App Password**. `data/Prefs.kt` stores the App Password encrypted
   (AES-GCM key in Android Keystore).
4. UI (Compose, same style as PaisaTrack, indigo): Home (status, setup checklist, threshold, Test now, recent),
   Intruders list, detail (photo, map, resend, delete), Email settings (App Password help, test email).

## Version 2 features (2026-12-01)
- **Telegram alerts** (`data/Telegram.kt`): Bot API over HTTPS; sendPhoto with caption + sendLocation pin.
  Token stored encrypted; "Find my chat ID" reads getUpdates after the user presses Start in their bot.
- **Low battery last location** (`data/BatteryWorker.kt`): WorkManager every 15 min; at ≤10% and not charging sends
  one alert (reset when charging or >20%). Modes: off / after_alert (default; only within 24 h of a real alert) /
  always. Location needs "Allow all the time" (ACCESS_BACKGROUND_LOCATION); without it the alert has no location.
- **Unlocked after failing** (`GuardAdminReceiver.onPasswordSucceeded`): if ≥ threshold wrong tries happened in the
  last 30 min before a correct PIN/pattern, takes a photo with trigger UNLOCK_AFTER_FAIL. Android does not call
  this for fingerprint/face unlock.
- `data/AlertWorker.kt` replaced EmailWorker: sends email and Telegram separately, tracks each status, retries.
- Room DB version 2 (migration adds telegramStatus, telegramError, note). Email tab is now "Alerts".

## Status (2026-12-01)
- v1 tested by Guru on his phone: working. v2 features above pushed; check CI result.
- Version 1 pushed (commit 16e6ccf). CI run #1 passed: build + unit tests (debug build, signing secrets not set yet).
- Not tested on a real phone yet. Things most likely to need fixes after real tests: brand-specific background
  limits (Xiaomi/Oppo/Vivo "Show on lock screen" / "pop-up windows while in background"), camera not opening while
  locked on some phones, front-camera photo too dark.

## Build / constraints
- Same setup as `C:\intel(1)\expenses-tracker` (PaisaTrack): company laptop, **no Java/Android SDK, do not install**.
  APK is built by GitHub Actions (`.github/workflows/build.yml`), signed with the **same key** as PaisaTrack
  (`C:\intel(1)\paisatrack-signing\`, outside the repo). This repo needs the same 3 secrets:
  KEYSTORE_BASE64, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS. Signed builds are published on the Releases page.
- Repo is public; build status/errors readable via `https://api.github.com/repos/guru-1212/Thief-catcher/actions/runs`
  and `/check-runs/<job id>/annotations`.
- Git identity for this repo only: guru-1212 / guru-1212@users.noreply.github.com. Ask Guru before commits and pushes.
- Versions: AGP 8.7.3, Kotlin 2.0.21, KSP 2.0.21-1.0.28, Room 2.6.1, Compose BOM 2024.12.01, CameraX 1.4.1,
  WorkManager 2.10.0, com.sun.mail android-mail 1.6.7. compileSdk/targetSdk 35, minSdk 26.

## How Guru likes to work
- Plain, simple language (still learning). Short answers with steps. Confirm before starting edits when asked.
