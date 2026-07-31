package com.amitesh.imagepdftools.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Output encoding for a raster image. */
enum class ImageFormat(val label: String, val mime: String, val ext: String, val lossy: Boolean) {
    JPEG("JPEG", "image/jpeg", "jpg", true),
    PNG("PNG", "image/png", "png", false),
    WEBP("WEBP", "image/webp", "webp", true),
    ;

    fun toCompressFormat(): Bitmap.CompressFormat = when (this) {
        JPEG -> Bitmap.CompressFormat.JPEG
        PNG -> Bitmap.CompressFormat.PNG
        WEBP -> @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
    }
}

enum class FilterPreset(val label: String) {
    NONE("Original"),
    GRAYSCALE("Grayscale"),
    SEPIA("Sepia"),
    INVERT("Invert"),
    VINTAGE("Vintage"),
    COOL("Cool"),
    WARM("Warm"),
    HIGH_CONTRAST("Punch"),
}

enum class CollageLayout(val label: String) {
    VERTICAL("Vertical strip"),
    HORIZONTAL("Horizontal strip"),
    GRID("Grid"),
}

enum class WatermarkPosition(val label: String) {
    TOP_LEFT("Top left"),
    TOP_CENTER("Top center"),
    TOP_RIGHT("Top right"),
    CENTER("Center"),
    BOTTOM_LEFT("Bottom left"),
    BOTTOM_CENTER("Bottom center"),
    BOTTOM_RIGHT("Bottom right"),
    TILED("Tiled"),
}

data class WatermarkStyle(
    val text: String,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    /** Font size as a fraction of the image's shorter side. */
    val sizeFraction: Float = 0.06f,
    val opacity: Float = 0.55f,
    val color: Int = Color.WHITE,
    val rotationDegrees: Float = 0f,
    val bold: Boolean = true,
    val shadow: Boolean = true,
)

object ImageUtils {

    /** Hard ceiling so huge photos cannot blow up the heap. */
    const val MAX_WORKING_DIMENSION = 4096

    // ------------------------------------------------------------ decoding

    fun readDimensions(context: Context, uri: Uri): Pair<Int, Int>? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        val rotated = exifRotation(context, uri) % 180 != 0
        return if (rotated) opts.outHeight to opts.outWidth else opts.outWidth to opts.outHeight
    }

    private fun exifRotation(context: Context, uri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            when (ExifInterface(input).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    }.getOrDefault(0)

    /**
     * Decodes [uri] into a bitmap, honouring EXIF orientation and never exceeding
     * [maxDimension] on the longer edge.
     */
    fun decode(context: Context, uri: Uri, maxDimension: Int = MAX_WORKING_DIMENSION): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: error("Could not open image.")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) error("Unsupported or corrupt image file.")

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: error("Could not decode image.")

        val oriented = applyExifOrientation(context, uri, decoded)
        return capTo(oriented, maxDimension)
    }

    private fun sampleSizeFor(width: Int, height: Int, maxDimension: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (max(w, h) > maxDimension * 2) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }

    private fun capTo(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / longest
        val w = max(1, (bitmap.width * scale).roundToInt())
        val h = max(1, (bitmap.height * scale).roundToInt())
        return scaled(bitmap, w, h)
    }

    private fun applyExifOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val exif = runCatching {
            context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
        }.getOrNull() ?: return bitmap
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return bitmap
        }
        return recycleAfter(bitmap) { Bitmap.createBitmap(it, 0, 0, it.width, it.height, m, true) }
    }

    // ------------------------------------------------------------ geometry

    fun scaled(bitmap: Bitmap, width: Int, height: Int): Bitmap {
        val w = max(1, width)
        val h = max(1, height)
        if (w == bitmap.width && h == bitmap.height) return bitmap
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    /** Resizes so the result fits inside [boxW] x [boxH] while keeping the aspect ratio. */
    fun fitInside(bitmap: Bitmap, boxW: Int, boxH: Int): Bitmap {
        val scale = min(boxW.toFloat() / bitmap.width, boxH.toFloat() / bitmap.height)
        if (scale >= 1f) return bitmap
        return scaled(bitmap, (bitmap.width * scale).roundToInt(), (bitmap.height * scale).roundToInt())
    }

    fun rotate(bitmap: Bitmap, degrees: Float): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0f) return bitmap
        val m = Matrix().apply { postRotate(normalized) }
        return recycleAfter(bitmap) { Bitmap.createBitmap(it, 0, 0, it.width, it.height, m, true) }
    }

    /**
     * Rotates and mirrors in one pass **without recycling** [bitmap], so the caller can
     * keep reusing the source (used by the live crop preview).
     */
    fun orient(bitmap: Bitmap, degrees: Float, flipHorizontal: Boolean, flipVertical: Boolean): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0f && !flipHorizontal && !flipVertical) return bitmap
        val m = Matrix().apply {
            if (flipHorizontal || flipVertical) {
                postScale(if (flipHorizontal) -1f else 1f, if (flipVertical) -1f else 1f)
            }
            if (normalized != 0f) postRotate(normalized)
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    fun flip(bitmap: Bitmap, horizontal: Boolean, vertical: Boolean): Bitmap {
        if (!horizontal && !vertical) return bitmap
        val m = Matrix().apply {
            postScale(if (horizontal) -1f else 1f, if (vertical) -1f else 1f)
        }
        return recycleAfter(bitmap) { Bitmap.createBitmap(it, 0, 0, it.width, it.height, m, true) }
    }

    /** Crops using fractional (0..1) insets so the caller does not need pixel maths. */
    fun cropFractional(bitmap: Bitmap, left: Float, top: Float, right: Float, bottom: Float): Bitmap {
        val l = (left.coerceIn(0f, 1f) * bitmap.width).roundToInt()
        val t = (top.coerceIn(0f, 1f) * bitmap.height).roundToInt()
        val r = (right.coerceIn(0f, 1f) * bitmap.width).roundToInt()
        val b = (bottom.coerceIn(0f, 1f) * bitmap.height).roundToInt()
        val w = max(1, r - l)
        val h = max(1, b - t)
        if (l == 0 && t == 0 && w == bitmap.width && h == bitmap.height) return bitmap
        return Bitmap.createBitmap(bitmap, l.coerceIn(0, bitmap.width - 1), t.coerceIn(0, bitmap.height - 1), min(w, bitmap.width - l), min(h, bitmap.height - t))
    }

    /** Cuts the bitmap into [rows] x [cols] tiles, in reading order. */
    fun sliceGrid(bitmap: Bitmap, rows: Int, cols: Int): List<Bitmap> {
        val r = rows.coerceAtLeast(1)
        val c = cols.coerceAtLeast(1)
        val tileW = bitmap.width / c
        val tileH = bitmap.height / r
        if (tileW < 1 || tileH < 1) error("Image is too small to split into ${r}x$c tiles.")
        val out = ArrayList<Bitmap>(r * c)
        for (row in 0 until r) {
            for (col in 0 until c) {
                val x = col * tileW
                val y = row * tileH
                val w = if (col == c - 1) bitmap.width - x else tileW
                val h = if (row == r - 1) bitmap.height - y else tileH
                out += Bitmap.createBitmap(bitmap, x, y, w, h)
            }
        }
        return out
    }

    // ------------------------------------------------------------ colour

    fun adjust(
        bitmap: Bitmap,
        brightness: Float = 0f,
        contrast: Float = 1f,
        saturation: Float = 1f,
        preset: FilterPreset = FilterPreset.NONE,
    ): Bitmap {
        val matrix = ColorMatrix()
        presetMatrix(preset)?.let { matrix.postConcat(it) }
        if (saturation != 1f) matrix.postConcat(ColorMatrix().apply { setSaturation(saturation) })
        if (contrast != 1f || brightness != 0f) {
            val t = 255f * brightness
            val c = contrast
            // Contrast around mid grey, then brightness offset.
            val shift = (1f - c) * 127.5f + t
            matrix.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, shift,
                        0f, c, 0f, 0f, shift,
                        0f, 0f, c, 0f, shift,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(
            bitmap,
            0f,
            0f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) },
        )
        return out
    }

    private fun presetMatrix(preset: FilterPreset): ColorMatrix? = when (preset) {
        FilterPreset.NONE -> null
        FilterPreset.GRAYSCALE -> ColorMatrix().apply { setSaturation(0f) }
        FilterPreset.SEPIA -> ColorMatrix().apply {
            setSaturation(0f)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1.15f, 0f, 0f, 0f, 0f,
                        0f, 1.0f, 0f, 0f, 0f,
                        0f, 0f, 0.75f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
        FilterPreset.INVERT -> ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        FilterPreset.VINTAGE -> ColorMatrix(
            floatArrayOf(
                0.9f, 0.1f, 0.1f, 0f, 12f,
                0.05f, 0.85f, 0.1f, 0f, 8f,
                0.05f, 0.1f, 0.7f, 0f, 4f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        FilterPreset.COOL -> ColorMatrix(
            floatArrayOf(
                0.9f, 0f, 0f, 0f, 0f,
                0f, 1.0f, 0f, 0f, 0f,
                0f, 0f, 1.2f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        FilterPreset.WARM -> ColorMatrix(
            floatArrayOf(
                1.2f, 0f, 0f, 0f, 10f,
                0f, 1.03f, 0f, 0f, 0f,
                0f, 0f, 0.85f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        FilterPreset.HIGH_CONTRAST -> ColorMatrix().apply {
            setSaturation(1.35f)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1.3f, 0f, 0f, 0f, -38f,
                        0f, 1.3f, 0f, 0f, -38f,
                        0f, 0f, 1.3f, 0f, -38f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
    }

    // ------------------------------------------------------------ decoration

    fun addTextWatermark(bitmap: Bitmap, style: WatermarkStyle): Bitmap {
        if (style.text.isBlank()) return bitmap
        val out = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val shorter = min(out.width, out.height)
        val fontSize = max(10f, shorter * style.sizeFraction)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = style.color
            alpha = (style.opacity.coerceIn(0f, 1f) * 255).roundToInt()
            textSize = fontSize
            typeface = Typeface.create(Typeface.DEFAULT, if (style.bold) Typeface.BOLD else Typeface.NORMAL)
            if (style.shadow) setShadowLayer(fontSize * 0.08f, fontSize * 0.04f, fontSize * 0.04f, Color.argb(140, 0, 0, 0))
        }
        val textWidth = paint.measureText(style.text)
        val metrics = paint.fontMetrics
        val textHeight = metrics.descent - metrics.ascent
        val pad = fontSize * 0.5f

        if (style.position == WatermarkPosition.TILED) {
            val stepX = textWidth + pad * 3
            val stepY = textHeight + pad * 3
            canvas.save()
            canvas.rotate(-30f, out.width / 2f, out.height / 2f)
            var y = -out.height.toFloat()
            while (y < out.height * 2f) {
                var x = -out.width.toFloat()
                while (x < out.width * 2f) {
                    canvas.drawText(style.text, x, y, paint)
                    x += stepX
                }
                y += stepY
            }
            canvas.restore()
            return out
        }

        val x = when (style.position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> pad
            WatermarkPosition.TOP_CENTER, WatermarkPosition.CENTER, WatermarkPosition.BOTTOM_CENTER ->
                (out.width - textWidth) / 2f
            else -> out.width - textWidth - pad
        }
        val y = when (style.position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_CENTER, WatermarkPosition.TOP_RIGHT ->
                pad - metrics.ascent
            WatermarkPosition.CENTER -> out.height / 2f - (metrics.ascent + metrics.descent) / 2f
            else -> out.height - pad - metrics.descent
        }
        canvas.save()
        if (style.rotationDegrees != 0f) {
            canvas.rotate(style.rotationDegrees, x + textWidth / 2f, y)
        }
        canvas.drawText(style.text, x, y, paint)
        canvas.restore()
        return out
    }

    fun addImageWatermark(
        bitmap: Bitmap,
        stamp: Bitmap,
        position: WatermarkPosition,
        scaleFraction: Float,
        opacity: Float,
    ): Bitmap {
        val out = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val targetW = max(1, (out.width * scaleFraction.coerceIn(0.02f, 1f)).roundToInt())
        val targetH = max(1, (stamp.height * (targetW.toFloat() / stamp.width)).roundToInt())
        val scaledStamp = Bitmap.createScaledBitmap(stamp, targetW, targetH, true)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = (opacity.coerceIn(0f, 1f) * 255).roundToInt()
        }
        val pad = min(out.width, out.height) * 0.04f
        if (position == WatermarkPosition.TILED) {
            var y = 0f
            while (y < out.height) {
                var x = 0f
                while (x < out.width) {
                    canvas.drawBitmap(scaledStamp, x, y, paint)
                    x += targetW + pad
                }
                y += targetH + pad
            }
        } else {
            val x = when (position) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> pad
                WatermarkPosition.TOP_CENTER, WatermarkPosition.CENTER, WatermarkPosition.BOTTOM_CENTER ->
                    (out.width - targetW) / 2f
                else -> out.width - targetW - pad
            }
            val y = when (position) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_CENTER, WatermarkPosition.TOP_RIGHT -> pad
                WatermarkPosition.CENTER -> (out.height - targetH) / 2f
                else -> out.height - targetH - pad
            }
            canvas.drawBitmap(scaledStamp, x, y, paint)
        }
        if (scaledStamp != stamp) scaledStamp.recycle()
        return out
    }

    /** Adds a solid border and/or rounds the corners. */
    fun decorate(
        bitmap: Bitmap,
        borderPx: Int,
        borderColor: Int,
        cornerRadiusPx: Float,
        backgroundColor: Int = Color.TRANSPARENT,
    ): Bitmap {
        val rounded = if (cornerRadiusPx > 0f) roundCorners(bitmap, cornerRadiusPx) else bitmap
        if (borderPx <= 0) return rounded
        val out = Bitmap.createBitmap(
            rounded.width + borderPx * 2,
            rounded.height + borderPx * 2,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(out)
        if (backgroundColor != Color.TRANSPARENT) canvas.drawColor(backgroundColor)
        val outerRadius = if (cornerRadiusPx > 0f) cornerRadiusPx + borderPx else 0f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = borderColor }
        if (outerRadius > 0f) {
            canvas.drawRoundRect(RectF(0f, 0f, out.width.toFloat(), out.height.toFloat()), outerRadius, outerRadius, paint)
        } else {
            canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), paint)
        }
        canvas.drawBitmap(rounded, borderPx.toFloat(), borderPx.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG))
        if (rounded != bitmap) rounded.recycle()
        return out
    }

    fun roundCorners(bitmap: Bitmap, radiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
        canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        return out
    }

    /** Combines bitmaps into one image. */
    fun collage(
        bitmaps: List<Bitmap>,
        layout: CollageLayout,
        spacingPx: Int,
        backgroundColor: Int,
        columns: Int = 2,
    ): Bitmap {
        require(bitmaps.isNotEmpty()) { "Pick at least one image." }
        if (bitmaps.size == 1 && layout != CollageLayout.GRID) return bitmaps.first()

        return when (layout) {
            CollageLayout.VERTICAL -> {
                val width = bitmaps.maxOf { it.width }
                val scaledList = bitmaps.map { scaled(it, width, (it.height * (width.toFloat() / it.width)).roundToInt()) }
                val height = scaledList.sumOf { it.height } + spacingPx * (scaledList.size - 1)
                val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out).apply { drawColor(backgroundColor) }
                var y = 0
                scaledList.forEach {
                    canvas.drawBitmap(it, ((width - it.width) / 2f), y.toFloat(), null)
                    y += it.height + spacingPx
                }
                out
            }
            CollageLayout.HORIZONTAL -> {
                val height = bitmaps.maxOf { it.height }
                val scaledList = bitmaps.map { scaled(it, (it.width * (height.toFloat() / it.height)).roundToInt(), height) }
                val width = scaledList.sumOf { it.width } + spacingPx * (scaledList.size - 1)
                val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out).apply { drawColor(backgroundColor) }
                var x = 0
                scaledList.forEach {
                    canvas.drawBitmap(it, x.toFloat(), ((height - it.height) / 2f), null)
                    x += it.width + spacingPx
                }
                out
            }
            CollageLayout.GRID -> {
                val cols = columns.coerceAtLeast(1)
                val rows = ceil(bitmaps.size / cols.toFloat()).toInt()
                val cellW = bitmaps.maxOf { it.width }.coerceAtMost(MAX_WORKING_DIMENSION / cols)
                val cellH = bitmaps.maxOf { it.height }.coerceAtMost(MAX_WORKING_DIMENSION / rows)
                val width = cellW * cols + spacingPx * (cols - 1)
                val height = cellH * rows + spacingPx * (rows - 1)
                val out = Bitmap.createBitmap(max(1, width), max(1, height), Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out).apply { drawColor(backgroundColor) }
                bitmaps.forEachIndexed { i, bmp ->
                    val row = i / cols
                    val col = i % cols
                    val cellX = col * (cellW + spacingPx)
                    val cellY = row * (cellH + spacingPx)
                    val scale = min(cellW.toFloat() / bmp.width, cellH.toFloat() / bmp.height)
                    val w = max(1, (bmp.width * scale).roundToInt())
                    val h = max(1, (bmp.height * scale).roundToInt())
                    val dst = Rect(
                        cellX + (cellW - w) / 2,
                        cellY + (cellH - h) / 2,
                        cellX + (cellW - w) / 2 + w,
                        cellY + (cellH - h) / 2 + h,
                    )
                    canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                }
                out
            }
        }
    }

    /** Draws a checkerboard-free flattened copy over [background], for JPEG output of transparent images. */
    fun flatten(bitmap: Bitmap, background: Int = Color.WHITE): Bitmap {
        if (!bitmap.hasAlpha()) return bitmap
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(background)
            drawBitmap(bitmap, 0f, 0f, null)
        }
        return out
    }

    // ------------------------------------------------------------ encoding

    fun encode(bitmap: Bitmap, format: ImageFormat, quality: Int): ByteArray {
        val source = if (format == ImageFormat.JPEG) flatten(bitmap) else bitmap
        val bos = ByteArrayOutputStream()
        val ok = source.compress(format.toCompressFormat(), quality.coerceIn(1, 100), bos)
        if (source != bitmap) source.recycle()
        if (!ok) error("Could not encode image as ${format.label}.")
        return bos.toByteArray()
    }

    fun writeTo(file: File, bitmap: Bitmap, format: ImageFormat, quality: Int): File {
        val bytes = encode(bitmap, format, quality)
        FileOutputStream(file).use { it.write(bytes) }
        return file
    }

    /**
     * Encodes repeatedly, lowering quality then resolution, until the result fits in
     * [maxBytes]. Returns the bytes actually written plus the quality that was used.
     */
    fun encodeUnderSize(
        bitmap: Bitmap,
        format: ImageFormat,
        maxBytes: Long,
        minQuality: Int = 25,
    ): Pair<ByteArray, Int> {
        if (!format.lossy) {
            var current = bitmap
            var bytes = encode(current, format, 100)
            var guard = 0
            while (bytes.size > maxBytes && guard < 8 && min(current.width, current.height) > 80) {
                val next = scaled(current, (current.width * 0.8f).roundToInt(), (current.height * 0.8f).roundToInt())
                if (current != bitmap) current.recycle()
                current = next
                bytes = encode(current, format, 100)
                guard++
            }
            if (current != bitmap) current.recycle()
            return bytes to 100
        }

        var low = minQuality
        var high = 100
        var best = encode(bitmap, format, low)
        var bestQuality = low
        if (best.size > maxBytes) {
            // Even the lowest quality is too big: shrink the pixels too.
            var current = bitmap
            var guard = 0
            var bytes = best
            while (bytes.size > maxBytes && guard < 10 && min(current.width, current.height) > 80) {
                val next = scaled(current, (current.width * 0.8f).roundToInt(), (current.height * 0.8f).roundToInt())
                if (current != bitmap) current.recycle()
                current = next
                bytes = encode(current, format, low)
                guard++
            }
            if (current != bitmap) current.recycle()
            return bytes to low
        }
        while (low <= high) {
            val mid = (low + high) / 2
            val candidate = encode(bitmap, format, mid)
            if (candidate.size <= maxBytes) {
                best = candidate
                bestQuality = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return best to bestQuality
    }

    // ------------------------------------------------------------ helpers

    private inline fun recycleAfter(source: Bitmap, block: (Bitmap) -> Bitmap): Bitmap {
        val result = block(source)
        if (result != source) source.recycle()
        return result
    }

    /** Builds a rounded-rect path, used by the crop overlay preview. */
    fun roundedPath(rect: RectF, radius: Float): Path =
        Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
}
