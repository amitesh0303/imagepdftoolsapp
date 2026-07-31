package com.amitesh.imagepdftools.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Named page sizes offered by the Images -> PDF and Text -> PDF tools. */
enum class PageSizePreset(val label: String, val rect: PDRectangle?) {
    FIT_IMAGE("Fit to image", null),
    A4("A4", PDRectangle.A4),
    LETTER("US Letter", PDRectangle.LETTER),
    LEGAL("US Legal", PDRectangle.LEGAL),
    A3("A3", PDRectangle.A3),
    A5("A5", PDRectangle.A5),
}

enum class PageOrientation(val label: String) { AUTO("Auto"), PORTRAIT("Portrait"), LANDSCAPE("Landscape") }

enum class ImageFit(val label: String) { FIT("Fit (letterbox)"), FILL("Fill (crop)"), STRETCH("Stretch") }

enum class PageNumberPosition(val label: String) {
    BOTTOM_CENTER("Bottom center"),
    BOTTOM_RIGHT("Bottom right"),
    BOTTOM_LEFT("Bottom left"),
    TOP_CENTER("Top center"),
    TOP_RIGHT("Top right"),
    TOP_LEFT("Top left"),
}

data class PdfPageInfo(
    val index: Int,
    val widthPt: Float,
    val heightPt: Float,
    val rotation: Int,
)

data class PdfDocumentInfo(
    val pageCount: Int,
    val encrypted: Boolean,
    val version: String,
    val title: String?,
    val author: String?,
    val subject: String?,
    val keywords: String?,
    val creator: String?,
    val producer: String?,
    val created: String?,
    val modified: String?,
    val pages: List<PdfPageInfo>,
    val fileSize: Long,
) {
    val canPrintLabel: String get() = if (encrypted) "Encrypted" else "Not encrypted"
}

data class WatermarkPdfOptions(
    val text: String,
    val fontSize: Float = 48f,
    val opacity: Float = 0.25f,
    val rotationDegrees: Float = 45f,
    val color: Int = Color.RED,
    val diagonalCenter: Boolean = true,
    val tiled: Boolean = false,
)

data class PageNumberOptions(
    val position: PageNumberPosition = PageNumberPosition.BOTTOM_CENTER,
    val fontSize: Float = 11f,
    val startAt: Int = 1,
    val marginPt: Float = 28f,
    /** Supports the tokens {n} for the current page and {total} for the page count. */
    val format: String = "{n}",
    val skipFirstPage: Boolean = false,
    val color: Int = Color.BLACK,
)

object PdfUtils {

    // ------------------------------------------------------------ page ranges

    /**
     * Parses a human page range such as `1-3, 5, 9-` into sorted, distinct **zero based**
     * page indices. Blank input means "every page".
     */
    fun parsePageRanges(input: String, pageCount: Int): List<Int> {
        if (pageCount <= 0) return emptyList()
        if (input.isBlank()) return (0 until pageCount).toList()
        val result = LinkedHashSet<Int>()
        input.split(',', ';', '\n').forEach { rawPart ->
            val part = rawPart.trim()
            if (part.isEmpty()) return@forEach
            when {
                part.equals("all", true) -> result += 0 until pageCount
                part.equals("odd", true) -> result += (0 until pageCount).filter { it % 2 == 0 }
                part.equals("even", true) -> result += (0 until pageCount).filter { it % 2 == 1 }
                part.contains('-') -> {
                    val bits = part.split('-', limit = 2)
                    val from = bits[0].trim().toIntOrNull() ?: 1
                    val to = bits[1].trim().toIntOrNull() ?: pageCount
                    val lo = min(from, to).coerceAtLeast(1)
                    val hi = max(from, to).coerceAtMost(pageCount)
                    for (p in lo..hi) result += p - 1
                }
                else -> part.toIntOrNull()?.let { if (it in 1..pageCount) result += it - 1 }
            }
        }
        return result.sorted()
    }

    fun describeSelection(indices: List<Int>, pageCount: Int): String = when {
        indices.isEmpty() -> "No pages selected"
        indices.size == pageCount -> "All $pageCount pages"
        else -> "${indices.size} of $pageCount pages"
    }

    // ------------------------------------------------------------ opening

    /** Opens a document, transparently supplying [password] when the file is protected. */
    private fun load(context: Context, uri: Uri, password: String? = null): PDDocument {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Could not open the selected PDF.")
        return input.use {
            try {
                if (password.isNullOrEmpty()) PDDocument.load(it) else PDDocument.load(it, password)
            } catch (t: Throwable) {
                throw friendlyPdfError(t)
            }
        }
    }

    private fun loadFile(file: File, password: String? = null): PDDocument = try {
        if (password.isNullOrEmpty()) PDDocument.load(file) else PDDocument.load(file, password)
    } catch (t: Throwable) {
        throw friendlyPdfError(t)
    }

    private fun friendlyPdfError(t: Throwable): Throwable {
        val msg = t.message.orEmpty()
        return when {
            msg.contains("password", true) ->
                IllegalStateException("This PDF is password protected. Unlock it first (Protect / Unlock tool).")
            t is OutOfMemoryError ->
                IllegalStateException("The PDF is too large to process on this device. Try a lower quality or fewer pages.")
            else -> IllegalStateException(
                msg.ifBlank { "The file could not be read as a PDF." },
            )
        }
    }

    fun pageCount(context: Context, uri: Uri, password: String? = null): Int =
        load(context, uri, password).use { it.numberOfPages }

    fun isEncrypted(context: Context, uri: Uri): Boolean = runCatching {
        load(context, uri).use { it.isEncrypted }
    }.getOrElse { true }

    fun info(context: Context, uri: Uri, password: String? = null): PdfDocumentInfo {
        val picked = FileUtils.describe(context, uri)
        return load(context, uri, password).use { doc ->
            val di = doc.documentInformation
            val fmt = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
            PdfDocumentInfo(
                pageCount = doc.numberOfPages,
                encrypted = doc.isEncrypted,
                version = String.format(Locale.US, "%.1f", doc.version),
                title = di?.title?.takeIf { it.isNotBlank() },
                author = di?.author?.takeIf { it.isNotBlank() },
                subject = di?.subject?.takeIf { it.isNotBlank() },
                keywords = di?.keywords?.takeIf { it.isNotBlank() },
                creator = di?.creator?.takeIf { it.isNotBlank() },
                producer = di?.producer?.takeIf { it.isNotBlank() },
                created = runCatching { di?.creationDate?.time?.let { fmt.format(it) } }.getOrNull(),
                modified = runCatching { di?.modificationDate?.time?.let { fmt.format(it) } }.getOrNull(),
                pages = (0 until doc.numberOfPages).map { i ->
                    val p = doc.getPage(i)
                    PdfPageInfo(i, p.mediaBox.width, p.mediaBox.height, p.rotation)
                },
                fileSize = picked.size,
            )
        }
    }

    /**
     * Returns a plain, decrypted file that [PdfRenderer] can open. Protected input is
     * silently decrypted into the cache first.
     *
     * The result is cached per document because page-at-a-time UIs (the viewer and the
     * page organiser) would otherwise re-copy the whole PDF for every single page.
     */
    private class RenderableCache(val key: String, val file: File)

    private var renderableCache: RenderableCache? = null
    private val cacheLock = Any()

    private fun renderableFile(context: Context, uri: Uri, password: String? = null): File {
        val key = "$uri|${password.orEmpty().hashCode()}"
        synchronized(cacheLock) {
            renderableCache?.let { cached ->
                if (cached.key == key && cached.file.exists() && cached.file.length() > 0) {
                    return cached.file
                }
            }
        }
        val produced = buildRenderableFile(context, uri, password)
        synchronized(cacheLock) {
            val previous = renderableCache
            renderableCache = RenderableCache(key, produced)
            if (previous != null && previous.file != produced) runCatching { previous.file.delete() }
        }
        return produced
    }

    private fun buildRenderableFile(context: Context, uri: Uri, password: String?): File {
        val raw = FileUtils.copyToWorkFile(context, uri, "pdf")
        val needsDecrypt = runCatching { loadFile(raw).use { it.isEncrypted } }.getOrDefault(true)
        if (!needsDecrypt) return raw
        val decrypted = FileUtils.tempFile(context, "dec", "pdf")
        loadFile(raw, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(decrypted)
        }
        raw.delete()
        return decrypted
    }

    /** Drops the cached working copy; call when leaving a document behind. */
    fun clearRenderCache() {
        synchronized(cacheLock) {
            renderableCache?.let { runCatching { it.file.delete() } }
            renderableCache = null
        }
    }

    // ------------------------------------------------------------ rendering

    /**
     * Renders the requested [pages] (zero based) and hands each bitmap to [onPage].
     * The bitmap is recycled after the callback returns.
     */
    fun renderPages(
        context: Context,
        uri: Uri,
        pages: List<Int>,
        dpi: Int,
        password: String? = null,
        maxDimension: Int = ImageUtils.MAX_WORKING_DIMENSION,
        onPage: (index: Int, bitmap: Bitmap) -> Unit,
    ) {
        val file = renderableFile(context, uri, password)
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            val total = renderer.pageCount
            val wanted = pages.filter { it in 0 until total }
            for (index in wanted) {
                val page = renderer.openPage(index)
                try {
                    val scale = dpi / 72f
                    var w = (page.width * scale).roundToInt().coerceAtLeast(1)
                    var h = (page.height * scale).roundToInt().coerceAtLeast(1)
                    val longest = max(w, h)
                    if (longest > maxDimension) {
                        val shrink = maxDimension.toFloat() / longest
                        w = (w * shrink).roundToInt().coerceAtLeast(1)
                        h = (h * shrink).roundToInt().coerceAtLeast(1)
                    }
                    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    try {
                        onPage(index, bitmap)
                    } finally {
                        bitmap.recycle()
                    }
                } finally {
                    page.close()
                }
            }
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            // The working copy is owned by the render cache, so it is deliberately kept.
        }
    }

    /** Renders one page for preview/thumbnail use. Caller owns the returned bitmap. */
    fun renderSinglePage(
        context: Context,
        uri: Uri,
        index: Int,
        targetWidthPx: Int,
        password: String? = null,
    ): Bitmap? {
        val file = renderableFile(context, uri, password)
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            if (index !in 0 until renderer.pageCount) return null
            val page = renderer.openPage(index)
            try {
                val scale = targetWidthPx.toFloat() / page.width
                val w = targetWidthPx.coerceAtLeast(1)
                val h = (page.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(Color.WHITE)
                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            } finally {
                page.close()
            }
        } catch (t: Throwable) {
            null
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            // The working copy is owned by the render cache, so it is deliberately kept.
        }
    }

    // ------------------------------------------------------------ building

    /** Builds a PDF from images. */
    fun imagesToPdf(
        context: Context,
        images: List<Uri>,
        target: File,
        preset: PageSizePreset,
        orientation: PageOrientation,
        fit: ImageFit,
        marginPt: Float,
        jpegQuality: Int,
        maxImageDimension: Int,
        background: Int = Color.WHITE,
        progress: ProgressScope? = null,
    ): File {
        require(images.isNotEmpty()) { "Pick at least one image." }
        PDDocument().use { doc ->
            images.forEachIndexed { i, uri ->
                progress?.report("Adding image ${i + 1} of ${images.size}", (i + 1f) / images.size)
                var bitmap = ImageUtils.decode(context, uri, maxImageDimension)
                try {
                    bitmap = ImageUtils.flatten(bitmap, background)
                    val pageRect = resolvePageRect(preset, orientation, bitmap.width, bitmap.height, marginPt)
                    val page = PDPage(pageRect)
                    doc.addPage(page)
                    val image = if (jpegQuality >= 100) {
                        LosslessFactory.createFromImage(doc, bitmap)
                    } else {
                        JPEGFactory.createFromImage(doc, bitmap, jpegQuality / 100f)
                    }
                    PDPageContentStream(doc, page).use { cs ->
                        if (background != Color.TRANSPARENT) {
                            cs.setNonStrokingColor(
                                Color.red(background) / 255f,
                                Color.green(background) / 255f,
                                Color.blue(background) / 255f,
                            )
                            cs.addRect(0f, 0f, pageRect.width, pageRect.height)
                            cs.fill()
                        }
                        val box = PDRectangle(
                            marginPt,
                            marginPt,
                            (pageRect.width - marginPt * 2).coerceAtLeast(1f),
                            (pageRect.height - marginPt * 2).coerceAtLeast(1f),
                        )
                        drawImageInBox(cs, image, box, bitmap.width.toFloat(), bitmap.height.toFloat(), fit)
                    }
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            doc.save(target)
        }
        return target
    }

    private fun resolvePageRect(
        preset: PageSizePreset,
        orientation: PageOrientation,
        imageWidth: Int,
        imageHeight: Int,
        marginPt: Float,
    ): PDRectangle {
        val base = preset.rect
        if (base == null) {
            // Page follows the image, plus the requested margin.
            val w = imageWidth + marginPt * 2
            val h = imageHeight + marginPt * 2
            return when (orientation) {
                PageOrientation.PORTRAIT -> if (w > h) PDRectangle(h, w) else PDRectangle(w, h)
                PageOrientation.LANDSCAPE -> if (h > w) PDRectangle(h, w) else PDRectangle(w, h)
                PageOrientation.AUTO -> PDRectangle(w, h)
            }
        }
        val portrait = PDRectangle(base.width, base.height)
        val landscape = PDRectangle(base.height, base.width)
        return when (orientation) {
            PageOrientation.PORTRAIT -> portrait
            PageOrientation.LANDSCAPE -> landscape
            PageOrientation.AUTO -> if (imageWidth > imageHeight) landscape else portrait
        }
    }

    private fun drawImageInBox(
        cs: PDPageContentStream,
        image: com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject,
        box: PDRectangle,
        imageWidth: Float,
        imageHeight: Float,
        fit: ImageFit,
    ) {
        when (fit) {
            ImageFit.STRETCH -> cs.drawImage(image, box.lowerLeftX, box.lowerLeftY, box.width, box.height)
            ImageFit.FIT -> {
                val scale = min(box.width / imageWidth, box.height / imageHeight)
                val w = imageWidth * scale
                val h = imageHeight * scale
                cs.drawImage(image, box.lowerLeftX + (box.width - w) / 2f, box.lowerLeftY + (box.height - h) / 2f, w, h)
            }
            ImageFit.FILL -> {
                val scale = max(box.width / imageWidth, box.height / imageHeight)
                val w = imageWidth * scale
                val h = imageHeight * scale
                // Overflow is clipped by the page edges.
                cs.saveGraphicsState()
                cs.addRect(box.lowerLeftX, box.lowerLeftY, box.width, box.height)
                cs.clip()
                cs.drawImage(image, box.lowerLeftX + (box.width - w) / 2f, box.lowerLeftY + (box.height - h) / 2f, w, h)
                cs.restoreGraphicsState()
            }
        }
    }

    /** Renders a plain-text document into a paginated PDF. */
    fun textToPdf(
        text: String,
        target: File,
        preset: PageSizePreset,
        orientation: PageOrientation,
        fontSize: Float,
        marginPt: Float,
        monospace: Boolean,
        lineSpacing: Float = 1.35f,
    ): File {
        val rect = resolvePageRect(
            if (preset == PageSizePreset.FIT_IMAGE) PageSizePreset.A4 else preset,
            if (orientation == PageOrientation.AUTO) PageOrientation.PORTRAIT else orientation,
            0,
            1,
            0f,
        )
        val font: PDFont = if (monospace) PDType1Font.COURIER else PDType1Font.HELVETICA
        val usableWidth = rect.width - marginPt * 2
        val leading = fontSize * lineSpacing
        val lines = wrapText(sanitizeForPdf(text), font, fontSize, usableWidth)

        PDDocument().use { doc ->
            var cursor = -1f
            var cs: PDPageContentStream? = null
            fun startPage() {
                cs?.let { it.endText(); it.close() }
                val page = PDPage(rect)
                doc.addPage(page)
                cs = PDPageContentStream(doc, page).apply {
                    beginText()
                    setFont(font, fontSize)
                    newLineAtOffset(marginPt, rect.height - marginPt - fontSize)
                    setLeading(leading)
                }
                cursor = rect.height - marginPt - fontSize
            }
            startPage()
            lines.forEach { line ->
                if (cursor - leading < marginPt) startPage()
                cs?.showText(line)
                cs?.newLine()
                cursor -= leading
            }
            cs?.let { it.endText(); it.close() }
            if (doc.numberOfPages == 0) doc.addPage(PDPage(rect))
            doc.save(target)
        }
        return target
    }

    private fun wrapText(text: String, font: PDFont, fontSize: Float, maxWidth: Float): List<String> {
        val out = ArrayList<String>()
        text.split('\n').forEach { rawLine ->
            val line = rawLine.replace('\t', ' ')
            if (line.isEmpty()) {
                out += ""
                return@forEach
            }
            var current = StringBuilder()
            line.split(' ').forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (stringWidth(font, candidate, fontSize) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) out += current.toString()
                    // A single word longer than the line has to be hard-split.
                    var chunk = StringBuilder()
                    word.forEach { ch ->
                        if (stringWidth(font, "$chunk$ch", fontSize) > maxWidth && chunk.isNotEmpty()) {
                            out += chunk.toString()
                            chunk = StringBuilder()
                        }
                        chunk.append(ch)
                    }
                    current = chunk
                }
            }
            if (current.isNotEmpty()) out += current.toString()
        }
        return out
    }

    private fun stringWidth(font: PDFont, text: String, fontSize: Float): Float =
        runCatching { font.getStringWidth(text) / 1000f * fontSize }.getOrDefault(Float.MAX_VALUE)

    /** PDType1Font only speaks WinAnsi, so replace anything it cannot encode. */
    fun sanitizeForPdf(text: String): String = buildString(text.length) {
        text.forEach { ch ->
            when {
                ch == '\n' || ch == '\r' -> append(ch)
                ch == '\t' -> append("    ")
                ch.code in 0x20..0x7E -> append(ch)
                ch.code in 0xA0..0xFF -> append(ch)
                ch == '\u2018' || ch == '\u2019' -> append('\'')
                ch == '\u201C' || ch == '\u201D' -> append('"')
                ch == '\u2013' || ch == '\u2014' -> append('-')
                ch == '\u2026' -> append("...")
                else -> append('?')
            }
        }
    }

    // ------------------------------------------------------------ transforms

    fun merge(context: Context, uris: List<Uri>, target: File, progress: ProgressScope? = null): File {
        require(uris.size >= 2) { "Pick at least two PDF files to merge." }
        val dest = PDDocument()
        val sources = ArrayList<PDDocument>(uris.size)
        try {
            val merger = PDFMergerUtility()
            uris.forEachIndexed { i, uri ->
                progress?.report("Merging file ${i + 1} of ${uris.size}", (i + 1f) / uris.size)
                val src = load(context, uri)
                sources += src
                merger.appendDocument(dest, src)
            }
            dest.save(target)
        } finally {
            runCatching { dest.close() }
            sources.forEach { runCatching { it.close() } }
        }
        return target
    }

    /** Copies the given [pages] (zero based, in order) into a new document. */
    fun extractPages(
        context: Context,
        uri: Uri,
        pages: List<Int>,
        target: File,
        password: String? = null,
    ): File {
        require(pages.isNotEmpty()) { "No pages selected." }
        load(context, uri, password).use { src ->
            PDDocument().use { out ->
                pages.forEach { index ->
                    if (index in 0 until src.numberOfPages) out.importPage(src.getPage(index))
                }
                if (out.numberOfPages == 0) error("None of the selected pages exist in this document.")
                out.save(target)
            }
        }
        return target
    }

    /** Splits into chunks of [pagesPerFile] pages, returning one file per chunk. */
    fun splitEvery(
        context: Context,
        uri: Uri,
        pagesPerFile: Int,
        baseName: String,
        newFile: (String) -> File,
        password: String? = null,
        progress: ProgressScope? = null,
    ): List<File> {
        val step = pagesPerFile.coerceAtLeast(1)
        val results = ArrayList<File>()
        load(context, uri, password).use { src ->
            val total = src.numberOfPages
            var start = 0
            var part = 1
            while (start < total) {
                val end = min(start + step, total)
                progress?.report("Writing part $part", end.toFloat() / total)
                val label = if (end - start == 1) "p${start + 1}" else "p${start + 1}-$end"
                val target = newFile("$baseName - $label.pdf")
                PDDocument().use { out ->
                    for (i in start until end) out.importPage(src.getPage(i))
                    out.save(target)
                }
                results += target
                start = end
                part++
            }
        }
        return results
    }

    /** Writes one file per requested range. */
    fun splitRanges(
        context: Context,
        uri: Uri,
        ranges: List<List<Int>>,
        baseName: String,
        newFile: (String) -> File,
        password: String? = null,
        progress: ProgressScope? = null,
    ): List<File> {
        require(ranges.isNotEmpty()) { "Add at least one page range." }
        val results = ArrayList<File>()
        load(context, uri, password).use { src ->
            ranges.forEachIndexed { i, pages ->
                if (pages.isEmpty()) return@forEachIndexed
                progress?.report("Writing part ${i + 1} of ${ranges.size}", (i + 1f) / ranges.size)
                val label = if (pages.size == 1) {
                    "p${pages.first() + 1}"
                } else {
                    "p${pages.first() + 1}-${pages.last() + 1}"
                }
                val target = newFile("$baseName - $label.pdf")
                PDDocument().use { out ->
                    pages.forEach { p -> if (p in 0 until src.numberOfPages) out.importPage(src.getPage(p)) }
                    out.save(target)
                }
                results += target
            }
        }
        return results
    }

    /**
     * Re-creates the PDF by rasterising each page. Text becomes pixels, but for
     * scan-heavy documents this is by far the most effective size reduction.
     */
    fun compress(
        context: Context,
        uri: Uri,
        target: File,
        dpi: Int,
        jpegQuality: Int,
        grayscale: Boolean,
        password: String? = null,
        progress: ProgressScope? = null,
    ): File {
        val sizes = load(context, uri, password).use { doc ->
            (0 until doc.numberOfPages).map { i ->
                val p = doc.getPage(i)
                val rotated = p.rotation % 180 != 0
                if (rotated) p.mediaBox.height to p.mediaBox.width else p.mediaBox.width to p.mediaBox.height
            }
        }
        if (sizes.isEmpty()) error("This PDF has no pages.")

        PDDocument().use { out ->
            var done = 0
            renderPages(context, uri, sizes.indices.toList(), dpi, password) { index, bitmap ->
                done++
                progress?.report("Compressing page $done of ${sizes.size}", done.toFloat() / sizes.size)
                val prepared = if (grayscale) {
                    ImageUtils.adjust(bitmap, preset = FilterPreset.GRAYSCALE)
                } else {
                    bitmap.copy(Bitmap.Config.ARGB_8888, false)
                }
                try {
                    val (wPt, hPt) = sizes[index]
                    val page = PDPage(PDRectangle(wPt, hPt))
                    out.addPage(page)
                    val flat = ImageUtils.flatten(prepared, Color.WHITE)
                    val image = JPEGFactory.createFromImage(out, flat, jpegQuality.coerceIn(1, 100) / 100f)
                    if (flat != prepared) flat.recycle()
                    PDPageContentStream(out, page).use { cs ->
                        cs.drawImage(image, 0f, 0f, wPt, hPt)
                    }
                } finally {
                    if (!prepared.isRecycled) prepared.recycle()
                }
            }
            if (out.numberOfPages == 0) error("Nothing could be rendered from this PDF.")
            out.save(target)
        }
        return target
    }

    /** Rotates the given pages by [degrees] (relative to their current rotation). */
    fun rotate(
        context: Context,
        uri: Uri,
        pages: List<Int>,
        degrees: Int,
        target: File,
        password: String? = null,
    ): File {
        load(context, uri, password).use { doc ->
            val wanted = pages.toSet()
            for (i in 0 until doc.numberOfPages) {
                if (i in wanted) {
                    val page = doc.getPage(i)
                    page.rotation = ((page.rotation + degrees) % 360 + 360) % 360
                }
            }
            doc.save(target)
        }
        return target
    }

    /** Sets an absolute rotation per page index. */
    fun applyRotations(
        context: Context,
        uri: Uri,
        rotations: Map<Int, Int>,
        target: File,
        password: String? = null,
    ): File {
        load(context, uri, password).use { doc ->
            rotations.forEach { (index, deg) ->
                if (index in 0 until doc.numberOfPages) {
                    doc.getPage(index).rotation = ((deg % 360) + 360) % 360
                }
            }
            doc.save(target)
        }
        return target
    }

    /** Rebuilds the document following [order] (zero based; omit a page to delete it). */
    fun reorder(
        context: Context,
        uri: Uri,
        order: List<Int>,
        target: File,
        rotations: Map<Int, Int> = emptyMap(),
        password: String? = null,
    ): File {
        require(order.isNotEmpty()) { "The document needs at least one page." }
        load(context, uri, password).use { src ->
            PDDocument().use { out ->
                order.forEach { index ->
                    if (index in 0 until src.numberOfPages) {
                        val imported = out.importPage(src.getPage(index))
                        rotations[index]?.let { imported.rotation = ((it % 360) + 360) % 360 }
                    }
                }
                if (out.numberOfPages == 0) error("No valid pages were selected.")
                out.save(target)
            }
        }
        return target
    }

    /**
     * Rebuilds the document from an explicit list of `(sourcePageIndex, extraRotation)`
     * pairs. The same source page may appear more than once, each copy with its own
     * rotation, which is what the page organiser needs.
     */
    fun reorderWithRotations(
        context: Context,
        uri: Uri,
        order: List<Pair<Int, Int>>,
        target: File,
        password: String? = null,
        progress: ProgressScope? = null,
    ): File {
        require(order.isNotEmpty()) { "The document needs at least one page." }
        load(context, uri, password).use { src ->
            PDDocument().use { out ->
                order.forEachIndexed { position, (sourceIndex, extraRotation) ->
                    if (sourceIndex !in 0 until src.numberOfPages) return@forEachIndexed
                    progress?.report(
                        "Writing page ${position + 1} of ${order.size}",
                        (position + 1f) / order.size,
                    )
                    val sourcePage = src.getPage(sourceIndex)
                    val imported = out.importPage(sourcePage)
                    imported.rotation = ((sourcePage.rotation + extraRotation) % 360 + 360) % 360
                }
                if (out.numberOfPages == 0) error("No valid pages were selected.")
                out.save(target)
            }
        }
        return target
    }

    fun extractText(
        context: Context,
        uri: Uri,
        pages: List<Int>,
        password: String? = null,
        progress: ProgressScope? = null,
    ): String {
        load(context, uri, password).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            val total = doc.numberOfPages
            val wanted = pages.filter { it in 0 until total }.ifEmpty { (0 until total).toList() }
            val sb = StringBuilder()
            wanted.forEachIndexed { i, index ->
                progress?.report("Reading page ${index + 1}", (i + 1f) / wanted.size)
                stripper.startPage = index + 1
                stripper.endPage = index + 1
                val pageText = runCatching { stripper.getText(doc) }.getOrDefault("")
                if (wanted.size > 1) sb.append("--- Page ${index + 1} ---\n")
                sb.append(pageText.trimEnd()).append("\n\n")
            }
            return sb.toString().trimEnd()
        }
    }

    fun watermark(
        context: Context,
        uri: Uri,
        options: WatermarkPdfOptions,
        pages: List<Int>,
        target: File,
        password: String? = null,
        progress: ProgressScope? = null,
    ): File {
        val text = sanitizeForPdf(options.text)
        require(text.isNotBlank()) { "Enter the watermark text." }
        load(context, uri, password).use { doc ->
            val font = PDType1Font.HELVETICA_BOLD
            val wanted = pages.toSet()
            val total = doc.numberOfPages
            for (i in 0 until total) {
                if (i !in wanted) continue
                progress?.report("Stamping page ${i + 1} of $total", (i + 1f) / total)
                val page = doc.getPage(i)
                val box = page.mediaBox
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = options.opacity.coerceIn(0.02f, 1f)
                        strokingAlphaConstant = options.opacity.coerceIn(0.02f, 1f)
                    }
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(
                        Color.red(options.color) / 255f,
                        Color.green(options.color) / 255f,
                        Color.blue(options.color) / 255f,
                    )
                    val width = stringWidth(font, text, options.fontSize).takeIf { it < Float.MAX_VALUE }
                        ?: (text.length * options.fontSize * 0.5f)

                    if (options.tiled) {
                        val stepX = width + options.fontSize * 3
                        val stepY = options.fontSize * 5
                        var y = 0f
                        while (y < box.height + stepY) {
                            var x = -stepX
                            while (x < box.width + stepX) {
                                cs.beginText()
                                cs.setFont(font, options.fontSize)
                                cs.setTextMatrix(
                                    Matrix.getRotateInstance(
                                        Math.toRadians(options.rotationDegrees.toDouble()),
                                        box.lowerLeftX + x,
                                        box.lowerLeftY + y,
                                    ),
                                )
                                cs.showText(text)
                                cs.endText()
                                x += stepX
                            }
                            y += stepY
                        }
                    } else {
                        val cx = box.lowerLeftX + (box.width - width) / 2f
                        val cy = box.lowerLeftY + box.height / 2f
                        cs.beginText()
                        cs.setFont(font, options.fontSize)
                        cs.setTextMatrix(
                            Matrix.getRotateInstance(
                                Math.toRadians(options.rotationDegrees.toDouble()),
                                cx,
                                cy,
                            ),
                        )
                        cs.showText(text)
                        cs.endText()
                    }
                }
            }
            doc.save(target)
        }
        return target
    }

    fun addPageNumbers(
        context: Context,
        uri: Uri,
        options: PageNumberOptions,
        target: File,
        password: String? = null,
        progress: ProgressScope? = null,
    ): File {
        load(context, uri, password).use { doc ->
            val font = PDType1Font.HELVETICA
            val total = doc.numberOfPages
            for (i in 0 until total) {
                if (options.skipFirstPage && i == 0) continue
                progress?.report("Numbering page ${i + 1} of $total", (i + 1f) / total)
                val label = sanitizeForPdf(
                    options.format
                        .replace("{n}", (options.startAt + i).toString())
                        .replace("{total}", (options.startAt + total - 1).toString()),
                )
                if (label.isBlank()) continue
                val page = doc.getPage(i)
                val box = page.mediaBox
                val textWidth = stringWidth(font, label, options.fontSize)
                    .takeIf { it < Float.MAX_VALUE } ?: (label.length * options.fontSize * 0.5f)
                val x = when (options.position) {
                    PageNumberPosition.BOTTOM_LEFT, PageNumberPosition.TOP_LEFT ->
                        box.lowerLeftX + options.marginPt
                    PageNumberPosition.BOTTOM_CENTER, PageNumberPosition.TOP_CENTER ->
                        box.lowerLeftX + (box.width - textWidth) / 2f
                    else -> box.upperRightX - options.marginPt - textWidth
                }
                val y = when (options.position) {
                    PageNumberPosition.TOP_LEFT, PageNumberPosition.TOP_CENTER, PageNumberPosition.TOP_RIGHT ->
                        box.upperRightY - options.marginPt - options.fontSize
                    else -> box.lowerLeftY + options.marginPt
                }
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.setNonStrokingColor(
                        Color.red(options.color) / 255f,
                        Color.green(options.color) / 255f,
                        Color.blue(options.color) / 255f,
                    )
                    cs.beginText()
                    cs.setFont(font, options.fontSize)
                    cs.newLineAtOffset(x, y)
                    cs.showText(label)
                    cs.endText()
                }
            }
            doc.save(target)
        }
        return target
    }

    fun protect(
        context: Context,
        uri: Uri,
        target: File,
        userPassword: String,
        ownerPassword: String,
        allowPrinting: Boolean,
        allowCopying: Boolean,
        allowModification: Boolean,
        currentPassword: String? = null,
    ): File {
        require(userPassword.isNotEmpty() || ownerPassword.isNotEmpty()) {
            "Enter a password."
        }
        load(context, uri, currentPassword).use { doc ->
            if (doc.isEncrypted) doc.isAllSecurityToBeRemoved = true
            val permissions = AccessPermission().apply {
                setCanPrint(allowPrinting)
                setCanPrintFaithful(allowPrinting)
                setCanExtractContent(allowCopying)
                setCanExtractForAccessibility(true)
                setCanModify(allowModification)
                setCanModifyAnnotations(allowModification)
                setCanFillInForm(allowModification)
                setCanAssembleDocument(allowModification)
            }
            val policy = StandardProtectionPolicy(
                ownerPassword.ifEmpty { userPassword },
                userPassword,
                permissions,
            ).apply { encryptionKeyLength = 128 }
            doc.isAllSecurityToBeRemoved = false
            doc.protect(policy)
            doc.save(target)
        }
        return target
    }

    fun unlock(context: Context, uri: Uri, password: String, target: File): File {
        load(context, uri, password).use { doc ->
            if (!doc.isEncrypted) error("This PDF is not password protected.")
            doc.isAllSecurityToBeRemoved = true
            doc.save(target)
        }
        return target
    }
}
