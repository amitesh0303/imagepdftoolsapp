# Image & PDF Tools

A single offline Android app that bundles 26 image, PDF and code utilities. Everything runs
on the device: the app declares no `INTERNET` permission, so nothing can be uploaded.

- **Language / UI:** Kotlin, Jetpack Compose, Material 3 (with dynamic colour on Android 12+)
- **minSdk 24, targetSdk 35** — single activity, Compose Navigation
- **No account, no network, no analytics**

---

## Tools

### Image (11)

| Tool | What it does |
| --- | --- |
| Compress image | Reduce by quality, or binary-search the quality to hit a target KB size (falls back to downscaling) |
| Resize image | By percentage, longest side (with presets) or exact WxH, with optional aspect lock |
| Convert format | JPEG / PNG / WEBP, batch |
| Crop & rotate | Draggable crop overlay with corner handles, aspect presets (1:1, 4:3, 16:9, 3:2 and portrait variants), rotate in 90° steps, mirror H/V |
| Filters & adjust | Brightness, contrast, saturation sliders plus Grayscale / Sepia / Invert / Vintage / Cool / Warm / Punch presets, with a live preview |
| Watermark image | Text stamp with 8 placements including diagonal tiling, size, opacity, rotation, colour, bold, drop shadow, live preview |
| Border & corners | Solid frame and/or rounded corners, sized as a percentage of the image |
| Combine images | Vertical strip, horizontal strip or an N-column grid, with gap and background colour |
| Split image | Slice into an R×C grid of tiles |
| Image info & EXIF | Inspect file, image, camera, date and GPS tags, then export a re-encoded copy with all metadata stripped |
| Images to PDF | Multi-image document with page size, orientation, fit mode, margin, quality and pixel cap |

### PDF (12)

| Tool | What it does |
| --- | --- |
| PDF to images | Export selected pages as JPEG / PNG / WEBP at 72–400 DPI |
| Merge PDFs | Join documents in a user-controlled order |
| Split & extract | Extract a page selection into one file, one file per range, or chunks of N pages |
| Compress PDF | Re-render pages at a chosen DPI/quality, with optional greyscale |
| Rotate pages | Rotate a page selection by 90/180/270 as page metadata (no re-encoding) |
| Organise pages | Thumbnail grid — reorder, duplicate, rotate and delete pages, then rebuild |
| Extract text | Pull the text layer out per page; optionally also write a `.txt` |
| Watermark PDF | Centred diagonal or tiled text with size, opacity, angle and colour |
| Add page numbers | 6 positions, `{n}` / `{total}` format tokens, start offset, skip-first-page |
| Protect & unlock | Add 128-bit AES encryption with print/copy/edit permissions, or remove a password you know |
| PDF viewer | Page-by-page reader with pinch zoom, pan and double-tap zoom |
| PDF info | Page count, sizes in mm, rotation, version, encryption state and document metadata |

### Utilities (3)

| Tool | What it does |
| --- | --- |
| Text to PDF | Paginated document with page size, orientation, font size, margin and monospace option |
| QR & barcode maker | QR, Aztec, Data Matrix, PDF417, Code 128, Code 39, EAN-13/8, UPC-A, ITF, Codabar, plus a Wi-Fi payload builder |
| Scan code from image | Decode a code out of a photo or screenshot; retries inverted for light-on-dark codes |

Page selections accept ranges like `1-3, 5, 9-` and the keywords `odd`, `even`, `all`.

---

## How files move through the app

1. Files are read through the **Storage Access Framework** document picker, so on Android 10+
   the app needs no storage permission at all. `WRITE_EXTERNAL_STORAGE` is declared only with
   `maxSdkVersion="28"` for the legacy save path.
2. Results are written to the app's **cache** first (`cacheDir/outputs`), which is what the
   preview, **Share** and **Open** actions use via a `FileProvider`.
3. **Save** copies the result into shared storage — images to `Pictures/ImagePDFTools`,
   everything else to `Download/ImagePDFTools` (MediaStore on Android 10+, direct file write
   plus a media scan below that).

The app also accepts `ACTION_SEND` / `ACTION_SEND_MULTIPLE` for images and PDFs and
`ACTION_VIEW` for PDFs; shared files open a sheet that offers the compatible tools with the
files pre-loaded.

## Project layout

```
app/src/main/java/com/amitesh/imagepdftools/
  MainActivity.kt            single activity, handles share/view intents
  ImagePdfToolsApp.kt        PDFBox resource loader init, stale cache cleanup
  core/                      all processing, no Compose dependencies
    Models.kt                PickedFile, OutputFile, ToolResult, RunState, ProgressScope
    FileUtils.kt             cache outputs, MediaStore export, share/open intents, naming
    ImageUtils.kt            decode (EXIF-aware, memory capped), resize, crop, rotate,
                             colour matrices, watermark, border, collage, slicing, encoding
    PdfUtils.kt              PDFBox + PdfRenderer: build, merge, split, compress, rotate,
                             reorder, text, watermark, page numbers, encrypt, info
    ExifUtils.kt             grouped metadata reporting
    CodeUtils.kt             ZXing encode/decode, Wi-Fi payloads
  ui/
    Tools.kt                 tool registry (title, summary, icon, category, keywords)
    AppRoot.kt               NavHost, share-target sheet
    HomeScreen.kt            searchable tool grid
    ToolViewModel.kt         inputs, run lifecycle, progress, save/share
    components/              ToolPage scaffold + reusable option controls
    screens/                 one file (or group) per tool
```

`ToolPage` is the shared skeleton for most screens — input picker, an options slot, the run
button, progress, errors and the result card — so an individual tool screen is mostly just
its options plus one `onRun` lambda. Long-running work goes through
`ToolViewModel.run { ... }`, which runs off the main thread, streams progress back and turns
exceptions into readable messages.

## Building

Requires JDK 17 and the Android SDK (platform 35, build-tools 35.0.0).

```bash
./gradlew assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease   # minified + resource-shrunk, unsigned
./gradlew lintDebug
```

Point Gradle at a JDK 17 explicitly if your default JDK is newer:

```bash
./gradlew -Dorg.gradle.java.home=/path/to/jdk-17 assembleDebug
```

The release build is unsigned — add a `signingConfig` before publishing.

Approximate sizes: debug APK ~28 MB, release APK ~8.4 MB. Most of the weight is
`pdfbox-android`, which ships its own font and CMap resources.

## Libraries

| Library | Used for |
| --- | --- |
| [pdfbox-android](https://github.com/TomRoush/PdfBox-Android) (Apache-2.0) | All PDF writing: merge, split, encrypt, text extraction, watermarks, page numbers |
| Android `PdfRenderer` | Rasterising pages for previews, PDF→image and PDF compression |
| [ZXing core](https://github.com/zxing/zxing) (Apache-2.0) | Barcode encoding and decoding |
| [Coil](https://coil-kt.github.io/coil/) | Loading result thumbnails |
| AndroidX ExifInterface | Reading image metadata |

## Known limitations

- **Compress PDF re-renders pages as images.** It is very effective on scans, but selectable
  text, links and annotations do not survive. This is stated on the screen.
- **Extract text needs a text layer.** Scanned pages contain no text; the app says so and
  points at PDF→images instead. There is no OCR.
- **PDF text uses the built-in Type 1 fonts**, which are WinAnsi-only, so characters outside
  Latin-1 are substituted in Text→PDF, watermarks and page numbers.
- **Page organiser previews are capped** at 150 pages to bound memory; beyond that the grid
  still works but shows page numbers instead of thumbnails.
- **Images are decoded to at most 4096 px** on the longest side to stay clear of the heap
  limit, so extremely large source images are downscaled.
- **Permissions on protected PDFs are advisory** — they discourage casual copying, nothing more.

## Verification status

Verified in CI/sandbox:

- `clean assembleDebug assembleRelease lintDebug` all pass with **zero compiler warnings and
  zero Android Lint warnings or errors** (`lint.abortOnError = true`)
- R8 minification and resource shrinking produce a working release package
- The packaged manifest was checked with `apkanalyzer`: the only permissions are
  `WRITE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE`, both `maxSdkVersion="28"`, and there is
  **no `INTERNET` permission**
- Launcher icon resolves for both pre-26 (layer-list) and 26+ (adaptive, with a monochrome
  layer for themed icons)

Not yet verified: **the app has not been run on a device or emulator.** The build environment
had no KVM, so no emulator could be started. Compilation, linting and packaging are green, but
the runtime behaviour of each tool still needs a manual pass on real hardware.
