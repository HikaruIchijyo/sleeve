# Sleeve

Offline-first pass and loyalty-card wallet for Android, built with **Kotlin + Jetpack Compose** and a glass **Stream** UI.

- Stacked pass pile, tap to open, full-screen code on white at max brightness
- Live camera scan auto-detects QR/barcodes (incl. ID cards / PDF417) and autofills the pass; or pick a photo to detect a code
- QR, Code 128, EAN-13, Code 39, PDF417, Aztec, Data Matrix, UPC-A (ZXing, on-device)
- Search, favourites, folders, 8 colour ways, live preview in the editor, move up/down
- JSON backup/restore and Apple Wallet `.pkpass` import (also opens `.pkpass` files shared to the app)
- Hide previews (FLAG_SECURE). No accounts, no analytics, no network permission.

Status bar stays a normal system bar (no edge-to-edge).

## Version

`0.1.0` (versionCode 1) — set in `app/build.gradle.kts`.

## Build

APKs are built by GitHub Actions (no local Android SDK/Gradle required).

- CI workflow: [`.github/workflows/release.yml`](.github/workflows/release.yml)
- On tag push (`v*`) or manual dispatch it builds a signed, R8-minified release APK (minify + resource shrink are on in the release build type) and publishes a **pre-release** on GitHub Releases.

To build locally (needs Android SDK + Gradle): `gradle :app:assembleRelease`.

## Project layout

```
app/
  build.gradle.kts
  src/main/
    AndroidManifest.xml
    kotlin/dev/shadow/sleeve/   # app code (Kotlin + Compose)
    res/                           # drawables, fonts, values
settings.gradle.kts
build.gradle.kts
```

## Credits & license

This app is derived from the **Card Wallet** app in [OSS-DocumentScanner](https://github.com/Akylas/OSS-DocumentScanner) (MIT) by **Martin Guillon / Akylas**. See `LICENSE-original` and `NOTICE.md`.

- Original work: Copyright (c) 2022 Martin Guillon — MIT License (`LICENSE-original`).
- Sleeve (this rework): MIT License (`LICENSE`).

Barcode rendering/decoding uses [ZXing](https://github.com/zxing/zxing) core (`com.google.zxing:core`, Apache-2.0). Camera uses CameraX.

Fonts: [Figtree](https://fonts.google.com/specimen/Figtree) and [Bricolage Grotesque](https://fonts.google.com/specimen/Bricolage) (SIL Open Font License).

If you redistribute this app or substantial portions of it, keep the copyright and license notices above.
