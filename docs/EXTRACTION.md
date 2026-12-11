# Card Wallet extraction

Source: `ossappscollective/OSS-DocumentScanner` @ `main` (cloned as `../card wallet`, MIT licence).
Only the Card Wallet app was taken; Document Scanner screens and services were left out.

## What was copied (`reference/cardwallet/`)

| Area | Files |
| --- | --- |
| Card list | `components/list/CardRow*.svelte`, `CardTile*.svelte`, `CardBadges.svelte`, `CardsList.svelte`, `CardsEmpty.svelte` |
| Card detail | `components/view/CardView.svelte`, `CardViewEmpty.svelte`, `CardEditSheet.svelte`, `CardEditCodeRow.svelte`, `CardEditDeleteButton.svelte`, `CardViewLayout.ts` (+ test) |
| Shared card bits | `components/common/CardChip.svelte`, `CardIcon.svelte`, `CardStatusChip(s).svelte` |
| Create card | `components/widgets/CreateCard.svelte` |
| Barcode | `components/qrcode/BarcodeEditor.svelte`, `services/qrcode.ts`, `utils/barcodeFormats.ts`, `utils/barcodeInput.ts` (+ test) |
| PKPass | `components/pkpass/*` (view + cell + fields), `models/PKPass.ts` |
| Data model | `models/OCRDocument.ts` (the card record lives here: barcode, extra fields, folder, photos) |
| Card helpers | `utils/cardCell.ts`, `cardColors.ts` (+ test), `cardStatus.ts` (+ test) |
| Theme | `themes/com.akylas.cardwallet/{default,eink}.json` |
| Design specs | `docs-design/cardwallet-*.md/html` |
| Build config | `.env.ci.cardwallet`, `app-resources/cardwallet/` (Android/iOS resources) |

## Shared code the wallet depends on (not copied, reimplement or port)

From the original app: `~/variables`, `~/utils/{appIcons,constants,ui,safeArea,extraFields,utils.common}`,
`~/helpers/{locale,theme}`, `~/models/OCRDocument`, `~/services/{documents,qrcode,shortcuts}`,
`~/components/list/MainList.svelte`, `~/components/common/{SheetHeader,FormTextField,SVGView,RotableImageView,SyncIndicator}.svelte`,
`@shared/*` (preferences, showError, svelte ui), NativeScript plugins (`@nativescript-community/*`,
`plugin-nativeprocessor`, `@akylas/nativescript`), and dayjs.

In the new Compose app these become: `core/design`, `core/data`, `feature/scanner`, and small
utility files. The Svelte files are reference for behaviour, not code to compile.

## Licence

MIT (Copyright (c) 2022 Martin Guillon). Keep the original licence text and attribution in
`NOTICE` / About screen for the code derived from it.
