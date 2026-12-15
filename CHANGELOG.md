# Changelog

## v1.0.0

First stable release of Sleeve — a local-first, open-source Android wallet for passes, IDs and cards.

### Wallet & organisation
- Card types: loyalty, membership, gift, vehicle, passport, and more.
- Apple Wallet-style stack view (default), plus cards, grid, and list.
- Recently used, Expiring soon, and Low balance sections on home.
- Search by name, notes, and code values; filters for favourites, expiring, photos, balance, and folders.
- Folders, favourites, manual ordering (move up/down), and long-press quick move.
- Multi-select to favourite, move, export, or trash cards together.
- Expiry dates with calendar picker, expiry chips (soon/expired), and expiry warnings.
- Balance tracking with low-balance flags.
- Templates and custom fields (optionally secret).
- Trash with Undo; restore or empty from home.
- Duplicate detection on add; maintenance tools to merge/remove exact card duplicates and exact duplicate images (possible duplicates are review-only).

### Sharing & export
- Share button at the top of the card detail (beside Favourite). Locked cards require unlock before sharing.
- Share as text, images, or PDF from a solid, readable share sheet.
- PDF export includes front/back photos (full-width), optional details (name/QR/fields), correct file name, and adds pages instead of skipping.
- Image share includes both front and back photos.
- Share a photo or PDF to Sleeve to start a new card.
- Per-card home screen shortcut.

### Photos & code scanning
- Attach photos and PDFs (IDs, passports, vehicle cards, or any card).
- Camera capture with crop/rotate editor; manual crop with draggable rectangle, auto-crop suggestion, and dimmed grid.
- Reorder front/back photos; full-screen photo viewer with rotate/save.
- Auto-detect QR/barcodes from photos, camera captures, and imported PDFs (multi-pass, QR/Aztec/DataMatrix/PDF417 first; 1D fallback with sanity checks).
- Multi-code detection with picker (select one or keep all); “Crop & detect code” and re-detect for existing photos.
- Manual code entry remains available as an optional fallback.
- Code view controls: rotate, scale, and invert barcodes; honours reduced motion.

### Backup, import & security
- JSON export/import (merge or replace). Import supports OSS Card Wallet backup ZIPs including attached images.
- Automatic local backups to a chosen folder or file (SAF), with persistable access, backup-now, restore points, and backup health status.
- Encrypted backups (AES-256-GCM) on by default; optional password for extra protection.
- App lock with PIN and/or device lock (biometric/screen lock), auto-lock delay, and per-card lock with masked secret fields.
- Orphan/storage cleanup.

### UI, privacy & accessibility
- Clean card look with optional photo-on-home toggle and readable overlays.
- Auto colour from photo, true black option.
- Home screen widget and Quick Settings tile.
- Reduced motion support and TalkBack descriptions on icon-only controls.
- Local-first: card data stays on-device.
