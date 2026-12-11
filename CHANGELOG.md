# Changelog

Pre-release changelog for Sleeve.

## [0.1.6] - 2026-12-11 (pre-release)

### Added
- Full-screen photo viewer (tap any card photo).
- Photo adjust/crop in viewer (pinch to zoom, drag to position, save).
- Photo reorder in editor (move front/back order).

### Changed
- Editor photo thumbnails now open viewer and show front/back labels.

## [0.1.5] - 2026-12-11 (pre-release)

### Added
- Apple Wallet-style **Stack** view (overlapping cards) as default.

### Fixed
- OSS Card Wallet / OSS-DocumentScanner backup import now imports card images too (not just metadata/codes).
- Accept image-only backup cards (ID/passport/vehicle cards with no barcode).

## [0.1.4] - 2026-12-11 (pre-release)

### Fixed
- Build fix: renamed view-style setter to avoid JVM signature clash.

## [0.1.3] - 2026-12-11 (pre-release)

### Added
- Wallet view styles: **Cards**, **Grid**, and **List** (wallet toggle + Settings).
- Front & back layout for two-sided ID/vehicle cards in details.
- Card types: `Vehicle` and `Passport`.

### Changed
- Photo cards now show their front image on the wallet/detail card instead of a blank placeholder.
- Launcher icon switched to an adaptive icon with Android 13+ Material You (monochrome) support.
- README fully revamped; credits simplified to OSS-DocumentScanner.
- Changelog cleaned up.

## [0.1.2] - 2026-12-11 (pre-release)

### Added
- Photo and PDF attachments for cards (for ID, passport, vehicle, and other no-code cards).
- PDF import renders pages on-device (Android PdfRenderer) and stores them as card images.

### Changed
- Card details show attached photos/documents alongside code details.

## [0.1.1] - 2026-12-11 (pre-release)

### Added
- Live camera scan (CameraX + ZXing) to detect QR/barcodes and autofill card value/format.
- “From photo” scan to detect QR/barcodes from existing images (including PDF417/ID barcodes).
- OSS Card Wallet / OSS-DocumentScanner backup (`.zip`) import.
- Categorized Settings (Appearance, Security, Backup, About).
- Auto backup to a selected JSON file (SAF), with “Back up now” and last-backup status.
- True black (AMOLED) appearance option.
- Card sort options (Manual, Newest, Name, Favourites).

### Changed
- Card details show the code in a dedicated section with full-screen scan view.

## [0.1.0] - 2026-12-11 (pre-release)

### Added
- Initial Sleeve release (Kotlin + Jetpack Compose).
- Local card wallet for loyalty, gift, ticket, boarding, membership, transit, and ID cards.
- QR/barcode rendering offline (ZXing): QR, Code 128, EAN-13, Code 39, PDF417, Aztec, Data Matrix, UPC-A.
- Card editor with live preview, color styles, folders, favourites, search, and notes.
- Apple Wallet `.pkpass` import.
- JSON export/import backup.
- Screenshot/recents preview protection toggle.
- Stream-inspired dark UI.
