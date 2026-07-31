package com.amitesh.imagepdftools.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.BrandingWatermark
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.ui.graphics.vector.ImageVector

enum class ToolCategory(val label: String) {
    IMAGE("Image tools"),
    PDF("PDF tools"),
    UTILITY("Utilities"),
}

/** What kind of input a tool consumes, so the launcher can hint it on the home screen. */
enum class ToolInput { IMAGES, PDFS, PDF, IMAGE, NONE }

data class Tool(
    val route: String,
    val title: String,
    val summary: String,
    val icon: ImageVector,
    val category: ToolCategory,
    val input: ToolInput,
    val keywords: List<String> = emptyList(),
) {
    fun matches(query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase()
        return title.lowercase().contains(q) ||
            summary.lowercase().contains(q) ||
            keywords.any { it.lowercase().contains(q) }
    }
}

object Routes {
    const val HOME = "home"

    const val IMAGE_COMPRESS = "image/compress"
    const val IMAGE_RESIZE = "image/resize"
    const val IMAGE_CONVERT = "image/convert"
    const val IMAGE_CROP = "image/crop"
    const val IMAGE_ADJUST = "image/adjust"
    const val IMAGE_WATERMARK = "image/watermark"
    const val IMAGE_BORDER = "image/border"
    const val IMAGE_COLLAGE = "image/collage"
    const val IMAGE_SPLIT = "image/split"
    const val IMAGE_INFO = "image/info"
    const val IMAGE_TO_PDF = "image/to-pdf"

    const val PDF_TO_IMAGES = "pdf/to-images"
    const val PDF_MERGE = "pdf/merge"
    const val PDF_SPLIT = "pdf/split"
    const val PDF_COMPRESS = "pdf/compress"
    const val PDF_ROTATE = "pdf/rotate"
    const val PDF_ORGANIZE = "pdf/organize"
    const val PDF_EXTRACT_TEXT = "pdf/extract-text"
    const val PDF_WATERMARK = "pdf/watermark"
    const val PDF_PAGE_NUMBERS = "pdf/page-numbers"
    const val PDF_PROTECT = "pdf/protect"
    const val PDF_VIEWER = "pdf/viewer"
    const val PDF_INFO = "pdf/info"

    const val TEXT_TO_PDF = "util/text-to-pdf"
    const val CODE_GENERATE = "util/code-generate"
    const val CODE_SCAN = "util/code-scan"
}

object Tools {

    val all: List<Tool> = listOf(
        // ------------------------------------------------------------- image
        Tool(
            route = Routes.IMAGE_COMPRESS,
            title = "Compress image",
            summary = "Shrink photos by quality or to a target file size",
            icon = Icons.Outlined.Compress,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGES,
            keywords = listOf("reduce", "size", "optimise", "optimize", "kb", "mb", "quality"),
        ),
        Tool(
            route = Routes.IMAGE_RESIZE,
            title = "Resize image",
            summary = "Change dimensions by pixels, percentage or preset",
            icon = Icons.Outlined.PhotoSizeSelectLarge,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGES,
            keywords = listOf("scale", "dimensions", "width", "height", "thumbnail"),
        ),
        Tool(
            route = Routes.IMAGE_CONVERT,
            title = "Convert format",
            summary = "Switch between JPEG, PNG and WEBP",
            icon = Icons.Outlined.SwapHoriz,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGES,
            keywords = listOf("jpg", "jpeg", "png", "webp", "heic", "format"),
        ),
        Tool(
            route = Routes.IMAGE_CROP,
            title = "Crop & rotate",
            summary = "Trim to an aspect ratio, rotate and mirror",
            icon = Icons.Outlined.Crop,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGE,
            keywords = listOf("trim", "straighten", "flip", "mirror", "square", "16:9"),
        ),
        Tool(
            route = Routes.IMAGE_ADJUST,
            title = "Filters & adjust",
            summary = "Brightness, contrast, saturation and colour presets",
            icon = Icons.Outlined.Tune,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGES,
            keywords = listOf("grayscale", "greyscale", "sepia", "invert", "brightness", "contrast"),
        ),
        Tool(
            route = Routes.IMAGE_WATERMARK,
            title = "Watermark image",
            summary = "Stamp text over one or many photos",
            icon = Icons.AutoMirrored.Outlined.BrandingWatermark,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGES,
            keywords = listOf("stamp", "copyright", "signature", "tiled", "logo"),
        ),
        Tool(
            route = Routes.IMAGE_BORDER,
            title = "Border & corners",
            summary = "Add a frame or round off the corners",
            icon = Icons.Outlined.RoundedCorner,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGES,
            keywords = listOf("frame", "outline", "rounded", "edge"),
        ),
        Tool(
            route = Routes.IMAGE_COLLAGE,
            title = "Combine images",
            summary = "Stitch photos into a strip or grid collage",
            icon = Icons.Outlined.GridView,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGES,
            keywords = listOf("collage", "merge", "join", "stitch", "montage"),
        ),
        Tool(
            route = Routes.IMAGE_SPLIT,
            title = "Split image",
            summary = "Slice one picture into a grid of tiles",
            icon = Icons.Outlined.GridOn,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGE,
            keywords = listOf("cut", "tiles", "slice", "instagram", "carousel"),
        ),
        Tool(
            route = Routes.IMAGE_INFO,
            title = "Image info & EXIF",
            summary = "Inspect camera data, then strip it for privacy",
            icon = Icons.Outlined.Info,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGE,
            keywords = listOf("exif", "metadata", "gps", "location", "privacy", "camera"),
        ),
        Tool(
            route = Routes.IMAGE_TO_PDF,
            title = "Images to PDF",
            summary = "Bundle photos into one document, in your order",
            icon = Icons.Outlined.PictureAsPdf,
            category = ToolCategory.IMAGE,
            input = ToolInput.IMAGES,
            keywords = listOf("jpg to pdf", "png to pdf", "scan", "document", "a4"),
        ),

        // --------------------------------------------------------------- pdf
        Tool(
            route = Routes.PDF_TO_IMAGES,
            title = "PDF to images",
            summary = "Export pages as JPEG or PNG at any DPI",
            icon = Icons.Outlined.Image,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("export", "render", "jpg", "png", "page", "dpi"),
        ),
        Tool(
            route = Routes.PDF_MERGE,
            title = "Merge PDFs",
            summary = "Join several documents into one file",
            icon = Icons.AutoMirrored.Outlined.MergeType,
            category = ToolCategory.PDF,
            input = ToolInput.PDFS,
            keywords = listOf("combine", "join", "append", "concatenate"),
        ),
        Tool(
            route = Routes.PDF_SPLIT,
            title = "Split & extract",
            summary = "Pull out page ranges or break into chunks",
            icon = Icons.AutoMirrored.Outlined.CallSplit,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("separate", "divide", "range", "pages", "extract"),
        ),
        Tool(
            route = Routes.PDF_COMPRESS,
            title = "Compress PDF",
            summary = "Rebuild at a lower DPI to cut the file size",
            icon = Icons.Outlined.FolderZip,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("reduce", "shrink", "optimise", "optimize", "email"),
        ),
        Tool(
            route = Routes.PDF_ROTATE,
            title = "Rotate pages",
            summary = "Turn selected pages 90, 180 or 270 degrees",
            icon = Icons.Outlined.Rotate90DegreesCw,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("turn", "orientation", "landscape", "portrait", "sideways"),
        ),
        Tool(
            route = Routes.PDF_ORGANIZE,
            title = "Organise pages",
            summary = "Reorder, duplicate or delete pages visually",
            icon = Icons.Outlined.Reorder,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("rearrange", "remove", "delete", "sort", "move", "duplicate"),
        ),
        Tool(
            route = Routes.PDF_EXTRACT_TEXT,
            title = "Extract text",
            summary = "Copy the text layer out of a document",
            icon = Icons.AutoMirrored.Outlined.TextSnippet,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("copy", "txt", "content", "read", "words"),
        ),
        Tool(
            route = Routes.PDF_WATERMARK,
            title = "Watermark PDF",
            summary = "Overlay diagonal or tiled text on pages",
            icon = Icons.Outlined.WaterDrop,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("draft", "confidential", "stamp", "overlay", "copyright"),
        ),
        Tool(
            route = Routes.PDF_PAGE_NUMBERS,
            title = "Add page numbers",
            summary = "Number pages with a custom format and position",
            icon = Icons.Outlined.FormatListNumbered,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("pagination", "footer", "header", "numbering"),
        ),
        Tool(
            route = Routes.PDF_PROTECT,
            title = "Protect & unlock",
            summary = "Add a password, or remove one you know",
            icon = Icons.Outlined.Lock,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("password", "encrypt", "decrypt", "secure", "permissions"),
        ),
        Tool(
            route = Routes.PDF_VIEWER,
            title = "PDF viewer",
            summary = "Flip through pages with pinch to zoom",
            icon = Icons.Outlined.Visibility,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("open", "read", "preview", "zoom"),
        ),
        Tool(
            route = Routes.PDF_INFO,
            title = "PDF info",
            summary = "Page count, sizes, author and encryption state",
            icon = Icons.Outlined.Description,
            category = ToolCategory.PDF,
            input = ToolInput.PDF,
            keywords = listOf("metadata", "properties", "details", "author", "version"),
        ),

        // ----------------------------------------------------------- utility
        Tool(
            route = Routes.TEXT_TO_PDF,
            title = "Text to PDF",
            summary = "Type or paste text and get a paginated document",
            icon = Icons.Outlined.PostAdd,
            category = ToolCategory.UTILITY,
            input = ToolInput.NONE,
            keywords = listOf("note", "write", "txt", "document", "paste"),
        ),
        Tool(
            route = Routes.CODE_GENERATE,
            title = "QR & barcode maker",
            summary = "Create QR, Code 128, EAN, PDF417 and more",
            icon = Icons.Outlined.QrCode2,
            category = ToolCategory.UTILITY,
            input = ToolInput.NONE,
            keywords = listOf("qr", "barcode", "wifi", "url", "ean", "code128", "generate"),
        ),
        Tool(
            route = Routes.CODE_SCAN,
            title = "Scan code from image",
            summary = "Read a QR or barcode out of a screenshot or photo",
            icon = Icons.Outlined.QrCodeScanner,
            category = ToolCategory.UTILITY,
            input = ToolInput.IMAGE,
            keywords = listOf("decode", "read", "qr", "barcode", "screenshot"),
        ),
    )

    val byRoute: Map<String, Tool> = all.associateBy { it.route }

    fun require(route: String): Tool =
        byRoute[route] ?: error("Unknown tool route: $route")

    fun forCategory(category: ToolCategory): List<Tool> = all.filter { it.category == category }

    /** Tools that can accept the mix of files the user shared into the app. */
    fun acceptingImages(): List<Tool> =
        all.filter { it.input == ToolInput.IMAGE || it.input == ToolInput.IMAGES }

    fun acceptingPdfs(): List<Tool> =
        all.filter { it.input == ToolInput.PDF || it.input == ToolInput.PDFS }
}
