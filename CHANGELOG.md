# Changelog

## v1.0.0

First stable release. Everything below is included in this release.

- **Real share icon:** the Share button on the card detail screen now uses the standard Material share icon instead of the `↗` text glyph.
- **Consistent share sheet:** PDF is styled the same neutral way as Text, Images and Cancel — no action is singled out as "recommended".
- **Share at the top, readable sheet:** Share sits beside Favourite at the top of the detail screen, and the share sheet uses solid, opaque surfaces so text stays readable. Locked cards still require unlock before sharing.
- Complete history from v0.1.25 through v0.1.1 is below.

## v0.1.25

- **Share is at the top:** the card detail screen now has a Share button beside Favourite, so you no longer need to scroll the action row to find it. The duplicate Share pill was removed from the lower row. Locked cards still ask to unlock before sharing.
- **Readable share sheet:** the share bottom sheet now uses solid, opaque surfaces instead of translucent glass, so the screen behind no longer shows through and the text is easy to read. The layout stays compact: title, PDF-details toggle, and `Text | Images | PDF | Cancel` on one line.

## v0.1.24

- **Share popup redesigned:** share is now a glass bottom sheet (cleaner, easier to reach) with actions on one line: `Text | Images | PDF | Cancel`.
- **PDF photos bigger:** attached card photos render full-width at the top (front/back stacked) instead of tiny side-by-side, making printed ID photos readable.
- **Bottom UI glass:** bottom dock uses the glass style for a more consistent look.

## v0.1.23

- **PDF share fixed:** includes both front and back photos (never drops the back), places photos at the top, adds a new page instead of skipping, and names the file after the card.
- **Image share fixed:** shares both attached photos (front/back) as multiple images instead of only the first.
- **Share options:** new “Include details in PDF” toggle (off = photos only for printing, on = photos + name/QR/details).
- **Lock screen:** fixed unreadable black lock-screen text.

## v0.1.22

- **Folder backup fix:** choosing a backup folder no longer fails with “backup location can’t be written to”. Folder backups now create timestamped files through the SAF tree-document URI (the fix for the tree-URI/`createDocument` mismatch).

## v0.1.21

Backups that actually run, one clear backup screen, and fingerprint/face unlock.

- **Backup now works:** writes on "Back up now", no longer needs the file grant to survive a
  restart, and reports the real reason when a location can't be written.
- **Automatic backup fixed:** saves quietly shortly after each change (debounced), on leaving the
  app, and when a backup location is first chosen; the switch turns itself on once a target has
  been kept.
- **Clearer backup screen:** one status card with a full-width *Back up now*, last backup, location
  and encryption line, plus two-up rows for *Change folder* / *Change file* and *Verify* /
  *Disconnect*. No more three small pills in a row.
- **Folder picker keeps access:** backup folder and file pickers now request persistable read/write
  access, so the chosen location keeps working after a reboot.
- **Fingerprint / face unlock:** the app lock can use biometrics or the Android screen lock, with
  *Device lock*, *Sleeve PIN* or *Both* chosen in Settings → Security. PIN still works as a
  fallback on older devices.
- **Safer folder backups:** a failed write removes the half-written file instead of leaving a
  corrupt restore point.

## v0.1.20

A large wallet upgrade: organisation, safety and everyday speed.

- **Trash & undo:** deleting a card moves it to Trash with an Undo snackbar; Trash can restore cards or be emptied from the home screen, and empty state is shown.
- **Recents & sections:** the home screen shows *Recently used*, *Expiring soon* and *Low balance* rows above *All passes*.
- **Expiry awareness:** cards now show expiry chips (soon/expired) and warn before they lapse.
- **Search & filters:** search names, notes and code values; filter by favourites, expiring, photos, balance and folders.
- **Duplicate warnings:** the editor warns when a new card looks like an existing one; maintenance tools merge or remove exact duplicates and duplicate images.
- **Multi-select:** long-press to select many cards and favourite, move, export or trash them together.
- **Code view controls:** rotate, scale and invert a barcode to fit awkward scanners; the code view honours reduced motion.
- **Share target:** share a photo or PDF *to* Sleeve to start a new card; share a card as text, PNG or PDF from its detail screen.
- **Per-card shortcut:** pin any card to the home screen; opening the shortcut jumps straight to that card.
- **App lock:** PIN or device lock for the whole app, with an auto-lock delay.
- **Per-card lock, masked secrets and vault summary:** lock individual cards, hide secret fields behind Show/Hide, and see lock/secret counts in Settings.
- **Home screen widget & Quick Settings tile:** a resizable widget showing the next expiring card, plus a tile that opens Sleeve.
- **Templates & custom fields:** start a card from 10 templates; add custom fields, optionally secret.
- **Balance tracking:** record gift/store balances, flag low balances, and show them on cards.
- **Auto colour from photo:** pick a card's colour way from its photo.
- **Re-detect all:** rescan every stored photo for codes in one action.
- **Backup history & health:** restore points, a backup health line (target reachable/fresh), selective export by folder or card, and orphan/storage cleanup.
- **Privacy & accessibility:** reduced motion, TalkBack descriptions on icon-only controls, empty states, and secrets kept local.

## v0.1.19

- **Build fix:** fixed crop editor compile issues (gesture API + crop init order) so v0.1.18 features ship in CI.

## v0.1.18

- **Adjustable manual crop (OSS-style):** crop now uses a draggable crop rectangle (move box, drag corners/edges) with dimmed outside area and grid, instead of a fixed frame.
- **Auto-crop suggestion:** opening adjust mode auto-suggests a crop around the card/photo; Auto/Reset let you refine quickly.
- **Crop & detect code:** new Detect code action crops the selected area and runs barcode/QR detection on it (great for small/visible QR codes).
- **Crop flow kept fast:** pinch-zoom/pan image, rotate, save; cropped image re-triggers code detection.
- **Photo management polish:** clearer front/back reorder controls in editor.

## v0.1.17

- **Code detection fixed (false 1D reads):** QR/Aztec/DataMatrix/PDF417 are detected first; 1D formats are used only as fallback with sanity checks, preventing noisy false barcodes from replacing a real QR.
- **Multi-code detection:** scanning/import now reports how many codes were found. One code auto-fills; multiple codes show a picker to select one or keep all. Re-detect works even when a code already exists.
- **Crop & retry:** photo viewer/editor crop/save re-runs detection on the cropped image; when no code is found, the app keeps the image and prompts to crop tighter or enter manually.
- **Manual code kept optional:** manual code/value remains available for printed numbers under a QR when detection fails.
- **Duplicate cleanup improved:** duplicates are split into exact card duplicates (same code format+value), possible duplicates (review only), and exact duplicate images (size + SHA-256 hash). Auto-merge/remove applies only to exact duplicates.
- **Backup settings layout:** auto-backup buttons aligned as Folder/File/Backup now for a cleaner row layout.
- **Card codes model:** cards can store multiple detected codes (with backward-compatible import/export).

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
