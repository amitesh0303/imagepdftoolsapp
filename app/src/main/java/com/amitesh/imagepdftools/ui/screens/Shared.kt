package com.amitesh.imagepdftools.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.ImageFormat
import com.amitesh.imagepdftools.core.ImageUtils
import com.amitesh.imagepdftools.core.OutputFile
import com.amitesh.imagepdftools.core.PickedFile
import com.amitesh.imagepdftools.core.ProgressScope
import com.amitesh.imagepdftools.core.ToolResult
import java.io.FileOutputStream

/** Output format choice that can also mean "same as the input". */
enum class FormatChoice(val label: String) {
    KEEP("Keep original"),
    JPEG("JPEG"),
    PNG("PNG"),
    WEBP("WEBP"),
    ;

    fun resolve(input: PickedFile?): ImageFormat = when (this) {
        JPEG -> ImageFormat.JPEG
        PNG -> ImageFormat.PNG
        WEBP -> ImageFormat.WEBP
        KEEP -> when (input?.mime) {
            "image/png" -> ImageFormat.PNG
            "image/webp" -> ImageFormat.WEBP
            else -> ImageFormat.JPEG
        }
    }
}

val NAMED_COLORS: List<Pair<String, Int>> = listOf(
    "White" to Color.WHITE,
    "Black" to Color.BLACK,
    "Grey" to Color.rgb(128, 128, 128),
    "Red" to Color.rgb(211, 47, 47),
    "Blue" to Color.rgb(25, 118, 210),
    "Green" to Color.rgb(56, 142, 60),
    "Yellow" to Color.rgb(251, 192, 45),
)

val NAMED_COLORS_WITH_TRANSPARENT: List<Pair<String, Int>> =
    NAMED_COLORS + ("Transparent" to Color.TRANSPARENT)

/** Shared batch pipeline: decode -> transform -> encode -> named output file. */
object ImageBatch {

    fun run(
        progress: ProgressScope,
        context: Context,
        inputs: List<PickedFile>,
        suffix: String,
        format: FormatChoice,
        quality: Int,
        maxWorkingDimension: Int = ImageUtils.MAX_WORKING_DIMENSION,
        /** When set, each output is squeezed below this many bytes. */
        targetBytes: Long? = null,
        transform: (Bitmap) -> Bitmap,
    ): ToolResult {
        require(inputs.isNotEmpty()) { "Pick at least one image." }
        val outputs = ArrayList<OutputFile>(inputs.size)
        var before = 0L
        var after = 0L

        inputs.forEachIndexed { index, input ->
            progress.report(
                "Processing ${index + 1} of ${inputs.size}: ${input.name}",
                (index + 1f) / inputs.size,
            )
            val resolved = format.resolve(input)
            var source = ImageUtils.decode(context, input.uri, maxWorkingDimension)
            var transformed: Bitmap? = null
            try {
                transformed = transform(source)
                val bytes = if (targetBytes != null) {
                    ImageUtils.encodeUnderSize(transformed, resolved, targetBytes).first
                } else {
                    ImageUtils.encode(transformed, resolved, quality)
                }
                val name = "${FileUtils.baseName(input.name)} - $suffix.${resolved.ext}"
                val file = FileUtils.newOutput(context, name)
                FileOutputStream(file).use { it.write(bytes) }
                outputs += OutputFile(file, file.name, resolved.mime)
                if (input.size > 0) before += input.size
                after += bytes.size.toLong()
            } finally {
                if (transformed != null && transformed !== source && !transformed.isRecycled) transformed.recycle()
                if (!source.isRecycled) source.recycle()
            }
        }

        val note = if (before > 0) FileUtils.deltaNote(before, after) else FileUtils.humanSize(after)
        return ToolResult(outputs = outputs, note = note)
    }

    /** Writes a single bitmap out as one file. */
    fun single(
        context: Context,
        bitmap: Bitmap,
        name: String,
        format: ImageFormat,
        quality: Int,
    ): OutputFile {
        val bytes = ImageUtils.encode(bitmap, format, quality)
        val file = FileUtils.newOutput(context, "$name.${format.ext}")
        FileOutputStream(file).use { it.write(bytes) }
        return OutputFile(file, file.name, format.mime)
    }
}
