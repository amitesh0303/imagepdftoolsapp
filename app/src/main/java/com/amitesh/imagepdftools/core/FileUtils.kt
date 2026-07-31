package com.amitesh.imagepdftools.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileUtils {

    const val ALBUM = "ImagePDFTools"

    /** Working directory for produced files. Cleared on demand, wiped by the OS with the cache. */
    fun outputsDir(context: Context): File =
        File(context.cacheDir, "outputs").apply { mkdirs() }

    fun workDir(context: Context): File =
        File(context.cacheDir, "work").apply { mkdirs() }

    fun clearOutputs(context: Context) {
        outputsDir(context).listFiles()?.forEach { it.delete() }
    }

    fun clearWork(context: Context) {
        workDir(context).listFiles()?.forEach { it.delete() }
    }

    /** Creates an unused file inside the outputs dir for [desiredName]. */
    fun newOutput(context: Context, desiredName: String): File {
        val dir = outputsDir(context)
        val safe = sanitize(desiredName)
        var candidate = File(dir, safe)
        if (!candidate.exists()) return candidate
        val base = baseName(safe)
        val ext = extension(safe)
        var i = 1
        while (candidate.exists()) {
            val suffix = if (ext.isEmpty()) "" else ".$ext"
            candidate = File(dir, "$base ($i)$suffix")
            i++
        }
        return candidate
    }

    fun newOutputFile(context: Context, desiredName: String, mime: String): OutputFile {
        val f = newOutput(context, desiredName)
        return OutputFile(f, f.name, mime)
    }

    fun tempFile(context: Context, prefix: String, ext: String): File =
        File(workDir(context), "$prefix-${System.nanoTime()}.${ext.trimStart('.')}")

    // ---------------------------------------------------------------- naming

    fun sanitize(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), "_").trim()
        val collapsed = cleaned.replace(Regex("_{2,}"), "_")
        return collapsed.ifBlank { "file" }.take(120)
    }

    fun baseName(name: String): String {
        val i = name.lastIndexOf('.')
        return if (i > 0) name.substring(0, i) else name
    }

    fun extension(name: String): String {
        val i = name.lastIndexOf('.')
        return if (i in 1 until name.length - 1) name.substring(i + 1).lowercase(Locale.ROOT) else ""
    }

    fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())

    fun humanSize(bytes: Long): String = when {
        bytes < 0 -> "-"
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
        else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    }

    fun deltaNote(before: Long, after: Long): String {
        if (before <= 0) return humanSize(after)
        val pct = ((after - before).toDouble() / before * 100).toInt()
        val sign = if (pct > 0) "+" else ""
        return "${humanSize(before)} -> ${humanSize(after)} ($sign$pct%)"
    }

    // ---------------------------------------------------------------- reading

    fun describe(context: Context, uri: Uri): PickedFile {
        var name: String? = null
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
        }
        val mime = context.contentResolver.getType(uri)
            ?: guessMime(name ?: uri.lastPathSegment ?: "")
        val finalName = name ?: (uri.lastPathSegment?.substringAfterLast('/') ?: "file")
        return PickedFile(uri, finalName, size, mime)
    }

    fun guessMime(name: String): String = when (extension(name)) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "heic", "heif" -> "image/heif"
        "jpg", "jpeg" -> "image/jpeg"
        "txt" -> "text/plain"
        else -> "application/octet-stream"
    }

    fun extensionFor(mime: String): String = when (mime) {
        "application/pdf" -> "pdf"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/jpeg" -> "jpg"
        "text/plain" -> "txt"
        else -> "bin"
    }

    /** Copies a content uri into a real file, which several Android APIs require. */
    fun copyToWorkFile(context: Context, uri: Uri, prefix: String = "in"): File {
        val ext = extension(describe(context, uri).name).ifEmpty { "tmp" }
        val out = tempFile(context, prefix, ext)
        context.contentResolver.openInputStream(uri)
            ?.use { input -> FileOutputStream(out).use { input.copyTo(it) } }
            ?: error("Could not open the selected file.")
        return out
    }

    // ---------------------------------------------------------------- exporting

    /**
     * Copies an output into the user's shared storage: images land in
     * `Pictures/ImagePDFTools`, everything else in `Download/ImagePDFTools`.
     */
    fun exportToSharedStorage(context: Context, output: OutputFile): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportViaMediaStore(context, output)
        } else {
            exportViaLegacyFile(context, output)
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun exportViaMediaStore(context: Context, output: OutputFile): Uri {
        val isImage = output.isImage
        val collection = if (isImage) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val relative = if (isImage) {
            "${Environment.DIRECTORY_PICTURES}/$ALBUM"
        } else {
            "${Environment.DIRECTORY_DOWNLOADS}/$ALBUM"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, output.displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, output.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val target = resolver.insert(collection, values)
            ?: error("Could not create ${output.displayName} in shared storage.")
        try {
            resolver.openOutputStream(target)?.use { os ->
                output.file.inputStream().use { it.copyTo(os) }
            } ?: error("Could not write ${output.displayName}.")
        } catch (t: Throwable) {
            runCatching { resolver.delete(target, null, null) }
            throw t
        }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(target, values, null, null)
        return target
    }

    private fun exportViaLegacyFile(context: Context, output: OutputFile): Uri {
        val root = Environment.getExternalStoragePublicDirectory(
            if (output.isImage) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS,
        )
        val dir = File(root, ALBUM).apply { mkdirs() }
        var dest = File(dir, output.displayName)
        var i = 1
        while (dest.exists()) {
            dest = File(dir, "${baseName(output.displayName)} ($i).${extension(output.displayName)}")
            i++
        }
        output.file.inputStream().use { input -> FileOutputStream(dest).use { input.copyTo(it) } }
        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(output.mime), null)
        }
        return Uri.fromFile(dest)
    }

    fun savedLocationLabel(output: OutputFile): String =
        if (output.isImage) "Pictures/$ALBUM" else "Download/$ALBUM"

    // ---------------------------------------------------------------- sharing

    fun contentUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareIntent(context: Context, outputs: List<OutputFile>): Intent {
        val uris = outputs.map { contentUri(context, it.file) }
        val mime = outputs.map { it.mime }.distinct().singleOrNull() ?: "*/*"
        return if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.let { Intent.createChooser(it, "Share") }
    }

    fun openIntent(context: Context, output: OutputFile): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri(context, output.file), output.mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun shareTextIntent(text: String, subject: String): Intent =
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
            },
            "Share",
        )
}
