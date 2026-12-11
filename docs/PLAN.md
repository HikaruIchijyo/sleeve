# Sleeve (Stream) — build plan

## 1. Goal

A new repository and app whose ancestor is the Card Wallet app inside
`OSS-DocumentScanner`, rebuilt with the **Stream / Modern** look already used by
**Osler** and **PulseEMR**, and extended with more useful features.

One design language, three apps:

| App | Role | UI |
| --- | --- | --- |
| Osler | exam prep | Stream |
| PulseEMR | clinic EMR | Stream (`UiStyle.Stream`, user-facing "Modern") |
| **Card Wallet (new)** | loyalty / membership / ID / bank cards | Stream |

The Stream tokens live in one small `:core:design` module so the same theme can be
copied or shared into Osler and PulseEMR without a redesign.

## 2. What we start from

- Extracted source in `reference/cardwallet/` (131 files, MIT): card list + card detail,
  barcode editor, PKPass viewer, card model, card colour/status helpers, theme JSON,
  and the full Card Wallet design spec (`docs-design/`).
- Behaviour to keep 1:1 where it matters: create card (name + colour + optional code),
  multiple codes and photos per card, folders, favourites, search, grid/list styles,
  fullscreen code with max brightness + keep-awake, PKPass import, backup, lock.

## 3. Platform decision (recommended)

**Build the new app in Kotlin + Jetpack Compose, Android first.**

Why:
- Osler and PulseEMR are Kotlin/Compose; a Compose app can literally share the Stream
  theme module and components, which is what "Stream UI in both" requires.
- The original wallet is NativeScript/Svelte; it cannot share Compose tokens, and its
  native builds need the scanner's heavy C++ toolchain (opencv, zxing, nativeprocessor).
- Compose gives first-class Material 3 Expressive, widgets, CameraX, biometrics.

Trade-off: iOS is not covered on day one. The extracted app is cross-platform; if iOS
must ship at the same time, the alternative is **keep NativeScript/Svelte**, restyle it
with the Stream tokens from `docs-design/`, and drop the scanner dependency. That keeps
iOS but does not share code with Osler/PulseEMR.

Decision needed: *Android-first Compose (recommended)* or *cross-platform NativeScript*.

## 4. Architecture

```
card-wallet-next/
├─ app/                     navigation, DI, app shell
├─ core/
│  ├─ design/               Stream theme (tokens, type, shapes, motion), components
│  ├─ data/                 Room (+SQLCipher), DataStore, repositories, import/export
│  ├─ common/               barcode formats, card colours, status logic, date utils
│  └─ security/             biometric lock, encrypted storage, FLAG_SECURE
├─ feature/
│  ├─ wallet/               list, folders, detail, editor
│  ├─ scanner/              CameraX + ML Kit barcode scan, image import
│  ├─ pkpass/               .pkpass parser + viewer
│  ├─ settings/             backup, sync, theme, about
│  └─ widget/               Glance widgets, QS tile
├─ sync/                    optional WebDAV / S3 / local Wi-Fi
└─ reference/cardwallet/    extracted original (read-only)
```

Stack: Kotlin 2.x, Compose BOM + Material 3, Navigation Compose, Room + SQLCipher,
DataStore, Hilt, CameraX, ML Kit Barcode Scanning (ZXing fallback for rendering),
Coil, WorkManager, kotlinx-datetime, Glance.

## 5. Design system port (Stream)

Reuse the Stream tokens from Osler/PulseEMR:

- Ground: soft glow backdrop, glass surfaces, 1 dp hairline borders.
- Type: Bricolage Grotesque for display/numbers, Figtree for body (bundled, offline).
- Shapes: pills for controls, 24–26 dp cards, 28 dp code tile; one shape language.
- Colour: accent-first (default lime), AMOLED/black option, Material You opt-in only.
- Motion: 200–300 ms colour/size only; reduce-motion path.
- Navigation: floating dock (Wallet, Folders, + New, Scan, Settings).
- Every screen ships empty / loading / error states.

Wallet-specific signatures kept from the original spec: card colour drives the whole
detail screen; codes always on white with quiet zone; two stacked hero zones
(codes on top, photos below); fullscreen code with brightness boost.

## 5b. Apple Wallet-style look (mimic, not copy)

Yes — the *interaction and pass layout* can be reproduced in Compose without any Apple
assets or trademarks:

| Apple Wallet cue | Android/Compose implementation |
| --- | --- |
| Stacked cards with depth | `LazyColumn`/custom layout: each card offset by ~14 dp and scaled 0.96^n, drawn back-to-front; tap springs the stack open; drag reorders |
| Card = a "pass" | Rounded pass surface (16–20 dp), brand colour header, logo + title, field grid, white barcode foot with quiet zone |
| Pass types | Store card, coupon, event ticket, boarding pass, gift card, generic — same field slots as PassKit (`headerFields`, `primaryFields`, `secondaryFields`, `auxiliaryFields`, `backFields`) |
| Blurred photo backdrop | Downscaled, blurred card photo behind the detail screen (cached texture, no live blur) |
| Sheen / press tilt | Subtle `graphicsLayer` rotationX/rotationY on press, spring back; disabled with Reduce Motion |
| Add-to-wallet feel | "Add card" sheet with live preview of the pass being built |
| Lock-screen relevance | Ongoing notification + widget (Android has no Live Activities) |

Constraints: no Apple logo, no "Apple Wallet" name in the UI, no copied pass artwork;
use the Stream accent and our own icons. Where Apple uses San Francisco, use the bundled
Figtree/Bricolage. Keep Android back/gesture behaviour native.

## 6. Feature set

### Parity (from the original)
- Cards: name, colour, type/category, notes, favourite.
- Multiple QR/barcodes per card, many formats, custom width, optional code name.
- Multiple photos per card (front/back), cropper.
- Folders, tags, archive/trash, search, sort, grid / list / stacked styles.
- Fullscreen code: brightness max, keep-awake, swipe between codes, long-press copy/share.
- PKPass (.pkpass) import and viewer.
- Encrypted local backup / restore, biometric app lock, e-ink and dark themes.
- Home-screen widget showing favourite cards.

### New (proposed)
1. **Scan to add** — CameraX + ML Kit: point at a card, auto-detect barcode, crop the
   card photo, suggest name/colour from the image.
2. **Card templates** — Loyalty, gym, insurance, ID, bank, gift, membership, transport;
   each with fields, icon and default colour. Custom fields per card.
3. **Expiry & balance tracking** — expiry date, balance, low-balance threshold; status
   chips on tiles; local notifications 30/7/1 days before expiry; home widget shows
   "expiring soon".
4. **Vault-grade security** — SQLCipher DB, biometric/PIN unlock, optional hide-previews
   (`FLAG_SECURE`), auto-lock timer, encrypted export.
5. **Backup & sync** — encrypted JSON/ZIP to a SAF folder (Drive folder supported),
   scheduled via WorkManager; optional WebDAV and S3; conflict-safe merge.
6. **Import/export** — Google Wallet pass links, `.pkpass`, barcode image import, CSV/JSON,
   share a card as PNG/PDF, print.
7. **Duplicate detection** — same barcode payload or same name+colour warns before saving.
8. **Smart search** — fuzzy name, folder, tag, barcode payload; recent cards.
9. **Widgets** — 2×2, 4×1, lock-screen (where allowed), Quick Settings tile to open the
   most-used code.
10. **Accessibility & i18n** — TalkBack labels, 200% font scaling, reduced motion,
    high contrast, reuse the existing Weblate translations.
11. **Pass types (Apple-Wallet-like)** — store card, coupon, event ticket, boarding
    pass, gift card and generic pass, each with its own field layout (header, primary,
    secondary, auxiliary, back). This is how "wallet" cards stop looking like a list.
12. **Stacked wallet home** — cards overlap in a depth stack, drag to reorder, tap to
    fan out and open; optional 3D tilt on press (see section 5b).
13. **Relevance rules** — optional geofence "you're near this store" reminder, time
    windows for event/boarding passes, and lock-screen/ongoing notification for the
    next relevant pass. All local, opt-in, no location history stored.
14. **Rotating / time-based codes** — support cards whose barcode changes (TOTP-style
    payload) with an on-screen refresh; manual refresh for others.
15. **Secure fields** — card number, IBAN, PIN, member ID: masked by default, reveal
    and copy behind biometrics, never in backups unless opted in.
16. **Attachments** — PDFs/photos per card (insurance policy, ID back, receipt),
    stored encrypted, searchable by name.
17. **Bulk import** — CSV/JSON wizard, folder picker, Google Wallet pass links,
    screenshot barcode detection.
18. **Auto colour from photo** — extract dominant colour from the card photo and use
    it for the card theme; manual override stays.
19. **Usage history** — last shown / times shown per card, "recently used" row.
20. **Print & share all** — print a wallet sheet (all favourite codes on one page),
    share a single pass as PNG/PDF.
21. **Per-card home-screen shortcuts** and a **Quick Settings tile** for the top card.
22. **Travel mode** — boarding passes and transit cards pinned to the top with local
    time and gate/seat fields.
23. **Nice-to-haves later** — Wear OS tile/code display, shared household wallet
    (local-only), card usage stats, multi-profile support, HTML wallet export.

## 6b. App size budget (keep it small)

Targets: **≤ 6 MB per-ABI APK**, **≤ 9 MB universal**, **≤ 12 MB installed** excluding user data.

| Choice | Saving |
| --- | --- |
| No OpenCV / C++ scanner stack (original was heavy) | tens of MB |
| ZXing `core` for generating barcodes (~600 KB) instead of a renderer library | ~2–5 MB |
| ML Kit **unbundled** barcode (downloaded by Play Services), ZXing fallback when absent | ~2–9 MB vs bundled |
| Compose with R8 full mode + resource shrinking | 30–50% of code |
| Manual DI (no Hilt/Koin) | ~0.5–1 MB |
| Room only for non-sensitive data; field-level encryption instead of full SQLCipher on the base build (SQLCipher as optional "vault" flavour) | ~1.5–2 MB per ABI |
| 2 bundled fonts, subset to Latin + UI glyphs (or system font fallback) | ~0.4–0.8 MB |
| Vector drawables only; no PNG card art, no stock images | several MB |
| Split APKs per ABI (arm64, armv7) + language splits | half of universal |
| No analytics, ads, WebView, crash SDKs, remote images | several MB |
| Glance widgets are a separate optional module if size matters | ~0.8 MB |

Rules: check the APK size on every release build (`apkanalyzer apk summary`), block a
release that grows > 10% without a reason, and keep an eye on the largest entries.

## 7. Phases

| Phase | Deliverable | Exit criteria |
| --- | --- | --- |
| 0. Extract | repo scaffold, reference source, plan | repo initialised, build skeleton runs |
| 1. Design | `:core:design` Stream theme + components + sample screen | matches Osler/PulseEMR tokens, screenshot review |
| 2. Data | Room schema, migrations, repositories, import from original backup | unit tests green, 10k-card perf ok |
| 3. Core UI | list (3 styles incl. Apple-style stack), folders, search, card detail, editor, pass preview | create/edit/delete/favourite/folder all work offline; stack animates at 60 fps |
| 4. Codes | barcode renderer, fullscreen, brightness/keep-awake, scanner add, rotating codes | 15+ formats render and scan correctly |
| 5. Extras | PKPass, backup/restore, lock, widgets, reminders | restore round-trip verified on device |
| 6. Polish | empty states, a11y, performance, release signing | internal APK, checklist passed |

Order matters: data model before screens; barcode renderer before scanner (scanner
verifies the renderer).

## 8. Data model (first draft)

`Card(id, name, type, colour, notes, favourite, folderId, sortKey, createdAt, updatedAt, archivedAt)`
`Code(id, cardId, format, payload, label, widthMm, sort)`
`Photo(id, cardId, uri, role(front/back/other), sort)`
`ExtraField(id, cardId, kind(name/expiry/balance/custom), label, value, type)`
`Folder(id, name, colour, sort)` · `Tag(id, name)` · `CardTag(cardId, tagId)`

Indexes on `name`, `folderId`, and a hash of `Code.payload` for duplicate detection.

## 9. Risks / notes

- **Barcode correctness** is the product. Test every format against real scanners;
  quiet zone, module width and contrast are non-negotiable (spec already covers this).
- **PKPass** format is undocumented-ish; parse defensively and degrade to a generic card.
- **Original native helpers** (image crop, PDF) are NativeScript plugins; in Compose use
  CameraX + Coil + Android PDF APIs instead of porting them.
- **Licence**: MIT — keep copyright notice and an open-source licences screen.
- **Not copying** the scanner's C++/OpenCV stack keeps the new app small and buildable
  without native toolchains.

## 10. Open questions

1. Android-first Compose, or cross-platform NativeScript?
2. Package id / app name (`app.cardwallet`? `com.<you>.cardwallet`?).
3. Is cloud sync wanted, or local backup only?
4. Should the Stream theme be a shared Gradle module consumed by Osler/PulseEMR, or
   copied into each repo?
