# Pvelo privacy

**Effective date:** 2026-12-17

Pvelo is an offline file compression app. Compression happens on your device.
Pvelo does not require an account and does not upload your files to Pvelo
servers — the Android app ships without the `INTERNET` permission, and the
Linux Flatpak is not granted network access.

## What stays on your device

- Files you choose to compress
- Compressed outputs (for example `~/Pvelo/output` on Desktop, or the app’s
  private storage on Android)
- Local compression history and preferences (SQLDelight / local database)

## What we do not collect

- No analytics SDK
- No cloud sync operated by Pvelo
- No advertising identifiers

## Android backup

If Android Auto Backup / cloud backup is enabled for your Google account,
the system may back up app data (including local history and files stored in
the app’s private directories). That is controlled by Android / your Google
account, not by a Pvelo network call. Release builds disable Auto Backup for
Pvelo to keep history and outputs on-device by default.

## Linux Flatpak sandbox

The Flatpak can read/write common user folders needed to pick and save files
(`Documents`, `Downloads`, `Pictures`, `Videos`, and `~/Pvelo`). It does not
request full home-directory access.

## Contact

Questions: hello@pvelo.app
