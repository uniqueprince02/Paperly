# Paperly

**Every document, made simple.**

Paperly is a 100% on-device Android document viewer, editor, compressor, converter, and OCR studio built with Kotlin, Jetpack Compose, and Material Design 3. Every file operation runs locally on your phone or tablet—no cloud uploads, no server storage, and no accounts required.

## Setup

1. Open the project in Android Studio or build from the command line using Gradle (`gradle :app:assembleDebug`).
2. Requires Android SDK 36 (`minSdk 24`, `targetSdk 36`) and JDK 17+.
3. No API keys or external backend configuration are needed.

## Feature Checklist

- **Branding & UI**: Custom burnt-orange (`#C4501B`) folded-corner page & sparkle adaptive icon, Fraunces serif display typography + Plus Jakarta Sans body + JetBrains Mono code font, Light/Dark/System theme toggle, edge-to-edge safe areas, adaptive tablet layouts.
- **Home & Tools**: Open single or multiple files via Storage Access Framework, New Document (DOCX), New Text File (MD), Images to PDF via Android Photo Picker, Recent Files metadata list (names & sizes only, zero file content storage), Tool shortcuts grid.
- **PDF Studio**:
  - View: Lazy page rendering (`PdfRenderer`), continuous scroll or single-page mode, pinch-to-zoom, fit width/page, dark reading mode, page jump, thumbnail strip, text search with match counts.
  - Pages: Reorder, rotate, delete, duplicate, insert blank page, extract selected pages, split by range or every N pages into `.zip`, merge multiple PDFs.
  - Edit: Text boxes, highlight/underline/strikethrough, freehand ink, shapes (rect, ellipse, arrow, line), image stamps, drawn/typed/uploaded signatures, whiteout, watermark, header/footer/page numbers, crop margins, undo/redo.
  - Forms: Detect AcroForm fields, fill text/checkboxes, flatten option.
  - Text & On-Device OCR: Per-page extraction, copy, export `.txt`/`.md`, ML Kit OCR with language selection and Searchable PDF creation.
  - Compress: Light, Balanced, Strong modes, DPI & quality sliders, target-size auto-tuner, before/after % saved, non-selectable text warning.
  - Protect: Password unlock/encrypt, edit or strip metadata.
  - Convert: PDF pages to PNG/JPG ZIP, Images to PDF (A4/Letter/Fit Image, margins, orientation).
- **DOCX / Rich Text**: Parse & write `.docx`, headings, bold/italic/underline/strike, alignment, lists, blockquotes, horizontal rules, tables (add/remove rows & cols), links, find/replace, word/char/reading-time counter, outline navigation, page-style preview, export `.docx`/`.pdf`/`.html`/`.md`/`.txt`.
- **Spreadsheets (XLSX / CSV)**: Multi-sheet tabs, scrollable grid, cell editing, add/delete rows & cols, sort, filter, freeze header row, formulas (`SUM`, `AVERAGE`, `COUNT`, `MIN`, `MAX`), CSV delimiter option, export `.xlsx`/`.csv`/`.json`/`.pdf`.
- **Presentations (PPTX)**: Read-only slide viewer with thumbnail strip, slide previews, speaker notes, export text (`.txt`/`.md`) and slide PNGs (`.zip`).
- **Text & Code (TXT / MD / JSON / HTML)**: Line numbers, syntax highlighting, word wrap toggle, JSON prettify/minify/validation, Markdown & HTML live preview, find & replace, PDF/DOCX conversion, two-file line-by-line Diff comparison.
- **Images**: Interactive before/after comparison slider, JPG/WebP/PNG compression, quality slider, max width, target KB auto-tuner, strip EXIF, rotate, flip, grayscale, aspect-ratio crop, OCR text extraction, Image-to-PDF, batch ZIP compression.
- **Universal**: Batch processing queue with progress & cancel, Save As (SAF) & Share Sheet (`FileProvider`), Settings page with privacy notice, and in-app GitHub Releases updater with SHA-256 verification.

## Release Signing

In-place Android updates (keeping all user settings, starred documents, recents, and the Paperly file counter without uninstalling) require every release APK to keep the exact same package ID (`com.aistudio.paperly.k7m2xq` in `PACKAGE_NAME`) and the exact same release signing key, with a strictly increasing `versionCode`.

1. **Create the release keystore once** (never commit `.jks` or `.keystore` files to Git, and back it up in at least two secure offline places):
   ```bash
   keytool -genkeypair -v -keystore paperly-release.jks -alias paperly \
     -keyalg RSA -keysize 4096 -validity 10000
   ```
2. **Add the 4 GitHub Actions repository secrets** (`Settings → Secrets and variables → Actions`):
   - `KEYSTORE_BASE64`: base64-encoded `paperly-release.jks` (`base64 -w 0 paperly-release.jks`)
   - `KEYSTORE_PASSWORD`: keystore password
   - `KEY_ALIAS`: key alias (e.g. `paperly`)
   - `KEY_PASSWORD`: key password
3. **Optionally set repository variable `EXPECTED_CERT_SHA256`**: lowercase or colon-separated SHA-256 certificate fingerprint so CI rejects any mismatched signing key before publishing.
4. **Publish a signed release** by pushing a version tag (e.g. `v1.18.0`) or running the `Release APK` workflow manually:
   ```bash
   git tag v1.18.0
   git push origin v1.18.0
   ```
   CI verifies `PACKAGE_NAME`, computes a monotonic `versionCode`, builds and signs the release APK with v2 + v3 schemes, and publishes `paperly-<versionName>-<versionCode>.apk`, its `.sha256`, and `update.json` to GitHub Releases. Never change `applicationId` or the signing key, and always bump `versionCode` in every release.

