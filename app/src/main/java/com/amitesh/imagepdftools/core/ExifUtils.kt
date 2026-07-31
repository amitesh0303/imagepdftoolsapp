package com.amitesh.imagepdftools.core

import android.content.Context
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.util.Locale

data class MetaRow(val label: String, val value: String)

data class MetaGroup(val title: String, val rows: List<MetaRow>)

object ExifUtils {

    private val CAMERA_TAGS = listOf(
        ExifInterface.TAG_MAKE to "Camera make",
        ExifInterface.TAG_MODEL to "Camera model",
        ExifInterface.TAG_LENS_MODEL to "Lens",
        ExifInterface.TAG_F_NUMBER to "Aperture (f)",
        ExifInterface.TAG_EXPOSURE_TIME to "Exposure time (s)",
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY to "ISO",
        ExifInterface.TAG_FOCAL_LENGTH to "Focal length (mm)",
        ExifInterface.TAG_FLASH to "Flash",
        ExifInterface.TAG_WHITE_BALANCE to "White balance",
        ExifInterface.TAG_METERING_MODE to "Metering mode",
    )

    private val IMAGE_TAGS = listOf(
        ExifInterface.TAG_IMAGE_WIDTH to "Width (px)",
        ExifInterface.TAG_IMAGE_LENGTH to "Height (px)",
        ExifInterface.TAG_ORIENTATION to "Orientation flag",
        ExifInterface.TAG_X_RESOLUTION to "X resolution",
        ExifInterface.TAG_Y_RESOLUTION to "Y resolution",
        ExifInterface.TAG_COLOR_SPACE to "Colour space",
        ExifInterface.TAG_BITS_PER_SAMPLE to "Bits per sample",
    )

    private val DATE_TAGS = listOf(
        ExifInterface.TAG_DATETIME_ORIGINAL to "Taken",
        ExifInterface.TAG_DATETIME to "Modified",
        ExifInterface.TAG_DATETIME_DIGITIZED to "Digitised",
        ExifInterface.TAG_OFFSET_TIME to "UTC offset",
    )

    private val OTHER_TAGS = listOf(
        ExifInterface.TAG_SOFTWARE to "Software",
        ExifInterface.TAG_ARTIST to "Artist",
        ExifInterface.TAG_COPYRIGHT to "Copyright",
        ExifInterface.TAG_IMAGE_DESCRIPTION to "Description",
        ExifInterface.TAG_USER_COMMENT to "Comment",
    )

    fun read(context: Context, picked: PickedFile): List<MetaGroup> {
        val groups = mutableListOf<MetaGroup>()

        val fileRows = mutableListOf(
            MetaRow("File name", picked.name),
            MetaRow("Type", picked.mime),
            MetaRow("Size", if (picked.size >= 0) FileUtils.humanSize(picked.size) else "unknown"),
        )
        ImageUtils.readDimensions(context, picked.uri)?.let { (w, h) ->
            fileRows += MetaRow("Dimensions", "$w x $h px")
            fileRows += MetaRow("Megapixels", String.format(Locale.US, "%.1f MP", w.toLong() * h / 1_000_000.0))
            fileRows += MetaRow("Aspect ratio", aspectLabel(w, h))
        }
        groups += MetaGroup("File", fileRows)

        val exif = runCatching {
            context.contentResolver.openInputStream(picked.uri)?.use { ExifInterface(it) }
        }.getOrNull()

        if (exif == null) {
            groups += MetaGroup("Metadata", listOf(MetaRow("EXIF", "Not available for this file")))
            return groups
        }

        fun collect(title: String, tags: List<Pair<String, String>>) {
            val rows = tags.mapNotNull { (tag, label) ->
                exif.getAttribute(tag)?.takeIf { it.isNotBlank() }?.let { MetaRow(label, prettify(tag, it)) }
            }
            if (rows.isNotEmpty()) groups += MetaGroup(title, rows)
        }

        collect("Image", IMAGE_TAGS)
        collect("Camera", CAMERA_TAGS)
        collect("Dates", DATE_TAGS)

        val latLong = FloatArray(2)
        @Suppress("DEPRECATION")
        val hasLocation = exif.getLatLong(latLong)
        val gpsRows = mutableListOf<MetaRow>()
        if (hasLocation) {
            gpsRows += MetaRow("Latitude", String.format(Locale.US, "%.6f", latLong[0]))
            gpsRows += MetaRow("Longitude", String.format(Locale.US, "%.6f", latLong[1]))
        }
        exif.getAttribute(ExifInterface.TAG_GPS_ALTITUDE)?.let { gpsRows += MetaRow("Altitude", it) }
        exif.getAttribute(ExifInterface.TAG_GPS_DATESTAMP)?.let { gpsRows += MetaRow("GPS date", it) }
        if (gpsRows.isNotEmpty()) {
            groups += MetaGroup("Location (privacy sensitive)", gpsRows)
        }

        collect("Other", OTHER_TAGS)

        if (groups.size == 1) {
            groups += MetaGroup("Metadata", listOf(MetaRow("EXIF", "No EXIF tags found in this image")))
        }
        return groups
    }

    fun hasSensitiveMetadata(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val exif = ExifInterface(input)
            val latLong = FloatArray(2)
            @Suppress("DEPRECATION")
            exif.getLatLong(latLong) ||
                exif.getAttribute(ExifInterface.TAG_MAKE) != null ||
                exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) != null
        } ?: false
    }.getOrDefault(false)

    fun asPlainText(groups: List<MetaGroup>): String = buildString {
        groups.forEach { group ->
            appendLine(group.title.uppercase())
            group.rows.forEach { appendLine("  ${it.label}: ${it.value}") }
            appendLine()
        }
    }.trimEnd()

    private fun aspectLabel(w: Int, h: Int): String {
        fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
        val d = gcd(w, h).coerceAtLeast(1)
        val rw = w / d
        val rh = h / d
        return if (rw <= 40 && rh <= 40) "$rw:$rh" else String.format(Locale.US, "%.2f:1", w.toFloat() / h)
    }

    private fun prettify(tag: String, raw: String): String = when (tag) {
        ExifInterface.TAG_ORIENTATION -> when (raw.toIntOrNull()) {
            ExifInterface.ORIENTATION_NORMAL -> "Normal (1)"
            ExifInterface.ORIENTATION_ROTATE_90 -> "Rotate 90 (6)"
            ExifInterface.ORIENTATION_ROTATE_180 -> "Rotate 180 (3)"
            ExifInterface.ORIENTATION_ROTATE_270 -> "Rotate 270 (8)"
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "Mirrored (2)"
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> "Flipped (4)"
            else -> raw
        }
        ExifInterface.TAG_FLASH -> when (raw.toIntOrNull()?.and(1)) {
            0 -> "Did not fire"
            1 -> "Fired"
            else -> raw
        }
        ExifInterface.TAG_WHITE_BALANCE -> when (raw.toIntOrNull()) {
            0 -> "Auto"
            1 -> "Manual"
            else -> raw
        }
        ExifInterface.TAG_COLOR_SPACE -> when (raw.toIntOrNull()) {
            1 -> "sRGB"
            65535 -> "Uncalibrated"
            else -> raw
        }
        ExifInterface.TAG_EXPOSURE_TIME -> {
            val seconds = raw.toDoubleOrNull()
            when {
                seconds == null -> raw
                seconds >= 1 -> String.format(Locale.US, "%.2f s", seconds)
                else -> "1/${(1 / seconds).toInt()} s"
            }
        }
        else -> raw
    }
}
