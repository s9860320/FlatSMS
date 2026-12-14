<p align="center">
  <img alt="FlatSMS Logo" src="graphics/icon.svg" width="96" />
</p>

# FlatSMS

[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/s9860320/FlatSMS/releases)
[![Privacy: Offline](https://img.shields.io/badge/privacy-100%25%20offline-brightgreen)](PRIVACY.md)

**Languages:** [English](README.md) · [繁體中文](README_ZH-TW.md) · [简体中文](README_ZH-CN.md) · [日本語](README_JA.md)

**FlatSMS** is a privacy-first, open-source Android SMS client that treats SMS as an **unthreaded inbox** rather than chat threads.

Modern SMS is rarely used for back-and-forth chatting—it is an inbox of one-time verification codes (OTPs), bank alerts, delivery updates, and booking confirmations. Because banks and services frequently share short codes or sender numbers, traditional threaded SMS apps mix unrelated messages together. FlatSMS fixes that.

## Why FlatSMS?

- **Unthreaded Inbox by Default** — Every received message appears as its own row, newest first. Tapping a message opens its conversation at that exact message when you need context or want to reply. You can still switch to *Show conversations* anytime from the menu.
- **Manual Folders via Drawer & Drag-and-Drop** — Organize messages like email. Open the folder drawer from the top bar or by swiping right over the list. Long-press to select messages and drag them straight into a folder. Deleting a folder safely returns its messages to the inbox.
- **1-Tap Copy & Delete on Folded Notifications** — Every message gets its own unbundled notification. Even while folded, it displays direct **Copy** (automatically extracting the OTP code when present) and **Delete** icons—no extra swipe-down required.
- **Smart Offline OTP Extraction** — Parses 4–8 digit verification codes across English, Traditional/Simplified Chinese, and Japanese formats while ignoring card last-4 digits, phone numbers, dates, years, currency amounts, and URLs.
- **Recycle Bin On by Default** — Because deleting from a notification is one tap away, deleted messages go to the recycle bin first so accidental taps are always recoverable.
- **100% Offline & Open Source** — No ads, no analytics, no internet permission in the `foss` build.

## Architecture Notes

- Reads directly from Android's Telephony Provider—messages are never duplicated.
- Folder assignments are stored in a dedicated `inbox.db` (keyed by provider ID, SMS/MMS flag, and timestamp) to stay cleanly decoupled from upstream database migrations.
- Package ID: `io.github.s9860320.flatsms` (can be installed alongside Fossify Messages without conflict).

## Known Limitations

- Folder membership is tied to local Telephony Provider IDs and does not survive migrating to a new phone or restoring an SMS backup.
- Very large MMS-heavy inboxes may load slightly slower because received MMS entries are read individually.

## Installing from GitHub Releases (Android 14+)

Android restricts sideloaded APKs from becoming the default SMS app until allowed:
1. Open **Settings → Apps → FlatSMS**.
2. Tap the **⋮** menu (top-right) → **Allow restricted settings**.
3. Set **FlatSMS** as your default SMS app.

## Building from Source

Requires JDK 17 and Android SDK (compileSdk 36 / minSdk 26).

```bash
# Run unit tests
./gradlew testFossDebugUnitTest

# Build debug APK
./gradlew assembleFossDebug

# Build release APK (set keystore.properties or SIGNING_* env vars for signing)
./gradlew assembleFossRelease
```

## Privacy

FlatSMS processes everything locally on your device and does not collect or transmit any personal data. See [PRIVACY.md](PRIVACY.md) for details.

## License & Attribution

FlatSMS is a fork of [Fossify Messages](https://github.com/FossifyOrg/Messages) by FossifyOrg, licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) for the full license text.

Modified from [Fossify Messages](https://github.com/FossifyOrg/Messages) v1.10.3 starting 2026-12-14; see [CHANGELOG.md](CHANGELOG.md) for dates and changes.
