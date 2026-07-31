package com.amitesh.imagepdftools.core

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

enum class CodeType(
    val label: String,
    val format: BarcodeFormat,
    val square: Boolean,
    val hint: String,
) {
    QR("QR code", BarcodeFormat.QR_CODE, true, "Any text, URL, Wi-Fi or contact payload"),
    AZTEC("Aztec", BarcodeFormat.AZTEC, true, "Compact 2D code, common on tickets"),
    DATA_MATRIX("Data Matrix", BarcodeFormat.DATA_MATRIX, true, "Small 2D code for labelling"),
    PDF417("PDF417", BarcodeFormat.PDF_417, false, "High capacity 2D code (IDs, boarding passes)"),
    CODE_128("Code 128", BarcodeFormat.CODE_128, false, "Any ASCII, variable length"),
    CODE_39("Code 39", BarcodeFormat.CODE_39, false, "A-Z, 0-9 and - . $ / + % space"),
    EAN_13("EAN-13", BarcodeFormat.EAN_13, false, "Exactly 12 or 13 digits"),
    EAN_8("EAN-8", BarcodeFormat.EAN_8, false, "Exactly 7 or 8 digits"),
    UPC_A("UPC-A", BarcodeFormat.UPC_A, false, "Exactly 11 or 12 digits"),
    ITF("ITF", BarcodeFormat.ITF, false, "An even number of digits"),
    CODABAR("Codabar", BarcodeFormat.CODABAR, false, "Digits plus - $ : / . +"),
}

data class ScanResult(
    val text: String,
    val format: String,
)

object CodeUtils {

    /** Renders [content] as a barcode bitmap. Throws with a readable message on bad input. */
    fun generate(
        content: String,
        type: CodeType,
        sizePx: Int,
        marginModules: Int = 2,
        foreground: Int = Color.BLACK,
        background: Int = Color.WHITE,
    ): Bitmap {
        require(content.isNotEmpty()) { "Enter the content to encode." }
        val width = sizePx.coerceIn(128, 2048)
        val height = if (type.square) width else (width * 0.42f).toInt().coerceAtLeast(96)
        val hints = buildMap<EncodeHintType, Any> {
            put(EncodeHintType.MARGIN, marginModules.coerceIn(0, 16))
            put(EncodeHintType.CHARACTER_SET, "UTF-8")
            if (type == CodeType.QR) put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M)
        }
        val matrix = try {
            MultiFormatWriter().encode(content, type.format, width, height, hints)
        } catch (t: Throwable) {
            throw IllegalStateException(
                "${type.label} could not encode this content. Expected: ${type.hint}.",
            )
        }
        val pixels = IntArray(matrix.width * matrix.height)
        for (y in 0 until matrix.height) {
            val row = y * matrix.width
            for (x in 0 until matrix.width) {
                pixels[row + x] = if (matrix.get(x, y)) foreground else background
            }
        }
        return Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
        }
    }

    /** Attempts to read a barcode out of [bitmap], retrying inverted for light-on-dark codes. */
    fun scan(bitmap: Bitmap): ScanResult? {
        decode(bitmap, invert = false)?.let { return it }
        return decode(bitmap, invert = true)
    }

    private fun decode(bitmap: Bitmap, invert: Boolean): ScanResult? {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        if (invert) {
            for (i in pixels.indices) {
                val p = pixels[i]
                pixels[i] = Color.argb(
                    Color.alpha(p),
                    255 - Color.red(p),
                    255 - Color.green(p),
                    255 - Color.blue(p),
                )
            }
        }
        val source = RGBLuminanceSource(width, height, pixels)
        val reader = MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.TRY_HARDER to true,
                    DecodeHintType.ALSO_INVERTED to true,
                    DecodeHintType.POSSIBLE_FORMATS to CodeType.entries.map { it.format },
                ),
            )
        }
        return runCatching {
            val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
            ScanResult(result.text, prettyFormat(result.barcodeFormat))
        }.getOrNull()
    }

    private fun prettyFormat(format: BarcodeFormat): String =
        CodeType.entries.firstOrNull { it.format == format }?.label
            ?: format.name.replace('_', ' ')

    /** Builds a `WIFI:` payload understood by Android and iOS camera apps. */
    fun wifiPayload(ssid: String, password: String, hidden: Boolean, security: String): String {
        fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;")
            .replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"")
        return buildString {
            append("WIFI:T:").append(security).append(';')
            append("S:").append(esc(ssid)).append(';')
            if (password.isNotEmpty()) append("P:").append(esc(password)).append(';')
            if (hidden) append("H:true;")
            append(';')
        }
    }
}
