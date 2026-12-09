# FabScan

[Versione italiana](README.md)

**Download the APK:** [latest release](https://github.com/loreficefabio/fabscan/releases/latest) (Android 10 or later; allow installation from unknown sources).

An open-source Android app to scan documents and work on PDFs, fully offline on the phone: it has **no Internet
permission** (checked by `android/verifica.ps1`). Released under the MIT License (see
`LICENSE`); third-party libraries are listed in `NOTICE.md`. The user interface is in Italian only.
It started as a personal app and is published as is, without warranty or guaranteed support.

## Features (version 1.1.0)
- **Scanning** (Google ML Kit) with Original / Grey / Black & white / Colour filters and Brightness, Contrast and
  "Darker" sliders.
- **One "Scansiona" (Scan) button** that opens a small menu upwards: normal pages, ID document, passport, and
  quick scan with immediate sharing.
- **ID document** (front and back of ID card, health card, driving licence, other cards) on a single A4 sheet, at
  real size or enlarged. **Passport**: the data page only, on an A4 sheet.
- **Archive** of scans and PDFs, PDF import (also from "Share"; password-protected PDFs can be unlocked),
  **30-day trash** with an immediate "Undo".
- **Backup** of the whole archive to a .zip file and restore that never overwrites existing documents.
- PDF tools: images to PDF, merge, split, **compress** (by level or to a **maximum file size**), rotate, reorganise,
  crop, OCR, edit (including real **redaction**), sign, PDF to JPG, PDF to Markdown, **password protection**
  (AES-256).
- Save to any folder or share with any app. Adapts to landscape and tablets.

## Build (Windows, PowerShell)
- Requirements: Android Studio (for its JDK) and Android SDK 35. On Linux/macOS run
  `./gradlew testDebugUnitTest assembleDebug` inside the `android` folder.
- Full check (tests, build, no Internet permission): `android\verifica.ps1`.
- Debug build and tests: `android\build.ps1 testDebugUnitTest assembleDebug` (it builds in a copy under
  `C:\Build\FabScan`). The debug app is called "FabScan (test)" and does not touch an installed release.
- Device tests: `android\build.ps1 connectedDebugAndroidTest` (unlocked phone needed for the UI tests).
- Signed APK: create **your own** signing key once and never share it
  (`keytool -genkeypair -keystore fabscan.p12 -storetype PKCS12 -alias fabscan -keyalg RSA -keysize 4096 -validity 9125`),
  create `android\keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`; it is git-ignored)
  and run `android\release.ps1`. Keep the key: without it you cannot update an installed app.

## Good to know
- Scanning needs Google Play services (ML Kit is not open source). OCR recognises the Latin alphabet only.
- "Redact" really removes the covered text: redacted pages become a 200 dpi image.
- Written with the help of AI coding assistants (Claude and Qwen Code) and verified with automated tests on the
  computer and on a real phone. Feel free to fork it and change it; GitHub Issues are turned off.
