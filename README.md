<div align="center">

<img src="assets/icon.svg" width="128" height="128" alt="Sleeve icon" />

# Sleeve

**A modern, private card wallet for Android.**

Keep passes, loyalty cards, IDs, and tickets in one place — offline, on your device.

[![Release](https://img.shields.io/github/v/release/HikaruIchijyo/sleeve?include_prereleases&label=release)](https://github.com/HikaruIchijyo/sleeve/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-2ea44f.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-26%2B-3DDC84?logo=android&logoColor=white)](#build)

</div>

---

## Overview

Sleeve is a lightweight card wallet built with **Kotlin + Jetpack Compose**. It stores your cards locally, renders barcodes on-device, and gives image-based cards (like IDs or vehicle cards) a proper place to live.

No account. No tracking. No network.

## Features

### Wallet
- Store loyalty, gift, ticket, boarding, membership, transit, ID, vehicle, and passport cards.
- Fast search, favourites, folders, and manual/newest/name sorting.
- Multiple view styles: **Apple Wallet-style stack**, **Cards**, **Grid**, and **List**.
- Photo-front cards for IDs/vehicle cards (no more blank placeholders).

### Codes & scanning
- Live camera scan (CameraX + ZXing) with automatic QR/barcode detection.
- Scan from an existing photo to autofill code value and format.
- Supports QR, Code 128, EAN-13, Code 39, PDF417, Aztec, Data Matrix, and UPC-A.
- Full-screen code view with max brightness for easy scanning.

### Photos & documents
- Attach photos for cards without codes (ID/passport/vehicle cards).
- Camera capture from the editor with best-effort on-device auto-crop.
- Import PDF pages as card images (on-device rendering).
- Full-screen photo viewer with manual crop/rotate and reorder (front/back).

### Import & backup
- Import Apple Wallet `.pkpass` files.
- Import OSS Card Wallet / OSS-DocumentScanner backup `.zip` files.
- Manual JSON export/import.
- Auto backup to a selected JSON file or SAF folder, with backup status.
- Optional encrypted backups (AES-256-GCM, password-based).
- Import mode: merge or replace duplicates.

### Privacy & appearance
- 100% offline local storage.
- Screenshot/recents preview protection.
- True black (AMOLED) option.
- Material You themed launcher icon (Android 13+).
- Stream-inspired dark UI.
- Sectioned settings (Appearance, Security, Backup, About).

## Download

Get the latest APK from [**Releases**](https://github.com/HikaruIchijyo/sleeve/releases).

> Pre-releases are signed with a CI key unless signing secrets are configured.

## Build

```bash
./gradlew :app:assembleDebug
```

CI builds and publishes release APKs from tags (`v*`) via GitHub Actions.

## Tech

| Area | Stack |
|---|---|
| UI | Jetpack Compose (Material 3) |
| Language | Kotlin |
| Barcode | ZXing (`core`) |
| Camera | CameraX |
| Storage | Local JSON + app files |
| Min SDK | 26 |

## Credits

- [OSS-DocumentScanner](https://github.com/Akylas/OSS-DocumentScanner) by Martin Guillon / Akylas — inspiration for the Card Wallet concept. Sleeve is a clean Kotlin/Compose rewrite (not copied source code) and supports importing OSS Card Wallet backups.

## License

[MIT](LICENSE) © HikaruIchijyo
