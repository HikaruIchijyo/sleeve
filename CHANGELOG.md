# Changelog

## v0.1.16

- Simplified add/edit flow: one Camera / Photo / PDF row; images auto-save and auto-detect QR/barcodes.
- Improved QR/barcode detection (multi-pass: scale/rotate/crops, hybrid + histogram binarizers, inverted).
- Camera capture now opens a crop/rotate editor before saving (adjust, rotate, save).
- Manual code fields moved under optional "Manual code" section (image/QR-first flow).

## v0.1.15

- Auto-scan QR/barcodes from already-added photos when opening a card (and in editor).
- Added per-card front view option: Default / Photo / Color card.
- Expiry field now uses a calendar date picker (with clear).
- Fixed expiry reminder mis-parsing year-only values (e.g. 2036) and triggering false notifications.

## v0.1.14

- Auto-detect QR/barcode from added photos, camera captures, and imported PDFs.
- Added "Detect code" action for existing photo cards (detail/editor).
- Show detected code/QR alongside card photos in details.

## v0.1.13

- Encrypted backups are now enabled by default (AES-256-GCM), even without a password.
- Added optional backup password for extra protection (set/change/remove in Backup settings).
- Added option to show or hide card photos on the home screen (clean colorful card look).
- Improved card image overlay/text contrast so titles stay readable on light photos.
- Photo viewer crop button is now clearly labeled ("Crop") with rotate/save flow.
- Fixed move up/down not taking effect when card order wasn't Manual (now switches to Manual and shows feedback).
- Added long-press on home screen cards for quick Move up / Move down.

All notable changes to Sleeve are documented here.

## 0.1.10 (pre-release)

### Fixed
- Duplicate cleanup dialog redesigned: actions are now clear separate rows (no overlapping buttons).
- Photo viewer now supports rotation (↻) and saves rotated/cropped images.
- Back/swipe from photo viewer stays in the image context (returns to editor/detail image list) instead of closing the whole screen.

### Changed
- Release notes now use the changelog entry for the version.
- README now shows the app icon and clarifies attribution/licensing.
- Attribution wording clarified: Sleeve is a clean Kotlin/Compose rewrite inspired by OSS Card Wallet, with backup import compatibility.

## 0.1.9 (pre-release)

### Changed
- Updated launcher icon assets (foreground/background) and refreshed monochrome themed icon.

## 0.1.8 (pre-release)

### Fixed
- Back gesture from photo viewer now returns to the image list/editor/detail context instead of closing the whole screen.

### Added
- Duplicate management in Backup > Maintenance: find duplicates, merge duplicate cards, clear duplicate cards, remove duplicate images, or leave them as is.

## 0.1.7 (pre-release)

### Added
- Settings split into separate category screens: Appearance, Security, Backup, and About.
- Backup folder selection (SAF folder) for automatic backups, plus manual "Back up now".
- Optional encrypted backups (AES-256-GCM, password-based) for export and automatic backups.
- Import mode option: merge or replace when restoring/importing backups.
- Camera photo capture in the card editor with best-effort auto-crop for IDs/documents.

### Fixed
- Re-importing an OSS Card Wallet backup no longer reports "not supported" when cards were already imported; duplicates are reported clearly.
- Sleeve JSON import trims UTF-8 BOM and supports encrypted backup files.

### Notes
- Auto-crop is a lightweight on-device heuristic (no ML model). You can still adjust/crop photos manually in the photo viewer.
- Encrypted backups use a Sleeve JSON wrapper and require the backup password to restore.

## 0.1.6 (pre-release)

### Added
- Full-screen photo viewer for card images.
- Manual crop & rotate editor for card photos (saves over the original image).
- Photo reorder controls in the card editor (move left/right) so front/back order is easy to fix.

### Changed
- Image cards now prefer the selected front image.
- Pre-release changelog and README refreshed.

## 0.1.5 (pre-release)

### Fixed
- OSS Card Wallet backup import now also imports attached card images from the backup.

### Added
- Default card view switched to an Apple Wallet-style stacked view.
- Separate "Scannable code" section in card details, with the QR/barcode shown on its own.

## 0.1.4 (pre-release)

### Fixed
- Fixed a Kotlin compile clash in settings (`setViewStyle` JVM signature collision).

## 0.1.3 (pre-release)

### Added
- Extra wallet view styles: Apple Wallet-style stack, cards, grid, and list.
- Image-front card rendering when a card has no QR/barcode but has photos.
- Larger two-sided photo layout in card details.

## 0.1.2 (pre-release)

### Added
- Photo and PDF attachments for cards (IDs, passports, vehicle cards, or any card without QR/barcode).
- Vehicle and Passport card types.
- Two-sided/front-image display in card details.

### Changed
- Card details show attached images/PDF pages instead of an empty QR placeholder when no code is present.

## 0.1.1 (pre-release)

### Added
- Camera barcode/QR scanning when adding or editing a card (ZXing, on-device).
- "From photo" import to detect QR/barcodes from existing images (including ID cards with PDF417/Aztec codes).
- Import support for OSS Card Wallet / OSS-DocumentScanner backup ZIP files.
- Categorized settings screen (Appearance, Security, Backup, About).
- Automatic local JSON backup to a user-selected file (Storage Access Framework).
- True black appearance option and wallet view/sort options.

### Changed
- Card details now show a dedicated "Scannable code" section so codes can be scanned easily.
- README updated with feature overview, import/backup notes, and credits.

### Notes
- This is a pre-release APK built by GitHub Actions.
- Sleeve is local-first: card data stays on-device.
