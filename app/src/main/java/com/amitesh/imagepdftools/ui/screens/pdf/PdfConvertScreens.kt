package com.amitesh.imagepdftools.ui.screens.pdf

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.ImageFormat
import com.amitesh.imagepdftools.core.ImageUtils
import com.amitesh.imagepdftools.core.OutputFile
import com.amitesh.imagepdftools.core.PdfUtils
import com.amitesh.imagepdftools.core.ToolResult
import com.amitesh.imagepdftools.ui.Routes
import com.amitesh.imagepdftools.ui.ToolViewModel
import com.amitesh.imagepdftools.ui.Tools
import com.amitesh.imagepdftools.ui.components.InfoNote
import com.amitesh.imagepdftools.ui.components.LabeledOptionChips
import com.amitesh.imagepdftools.ui.components.LabeledSlider
import com.amitesh.imagepdftools.ui.components.OptionChips
import com.amitesh.imagepdftools.ui.components.PDF_MIME_TYPES
import com.amitesh.imagepdftools.ui.components.PageRangeField
import com.amitesh.imagepdftools.ui.components.PasswordField
import com.amitesh.imagepdftools.ui.components.SectionCard
import com.amitesh.imagepdftools.ui.components.SwitchRow
import com.amitesh.imagepdftools.ui.components.ToolPage
import java.io.FileOutputStream
import kotlin.math.roundToInt

private val DPI_CHOICES = listOf(72, 110, 150, 200, 300, 400)

// ------------------------------------------------------------ PDF -> images

@Composable
fun PdfToImagesScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var format by remember { mutableStateOf(ImageFormat.JPEG) }
    var dpi by remember { mutableIntStateOf(150) }
    var quality by remember { mutableFloatStateOf(92f) }
    var pages by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    val input = vm.inputs.firstOrNull()
    val pageCount = rememberPdfPageCount(input?.uri, password)

    ToolPage(
        tool = Tools.require(Routes.PDF_TO_IMAGES),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a PDF",
        actionLabel = "Export pages",
        options = {
            SectionCard("Pages") {
                PageRangeField(value = pages, onValueChange = { pages = it }, pageCount = pageCount)
            }
            SectionCard("Image settings") {
                LabeledOptionChips("Format") {
                    OptionChips(
                        options = listOf(ImageFormat.JPEG, ImageFormat.PNG, ImageFormat.WEBP),
                        selected = format,
                        onSelect = { format = it },
                        label = { it.label },
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledOptionChips("Resolution") {
                    OptionChips(
                        options = DPI_CHOICES,
                        selected = dpi,
                        onSelect = { dpi = it },
                        label = { "$it DPI" },
                    )
                }
                Spacer(Modifier.height(6.dp))
                InfoNote(
                    when {
                        dpi <= 110 -> "Good for on-screen reading and small files."
                        dpi <= 200 -> "150-200 DPI is the sweet spot for most documents."
                        else -> "High resolution. Expect large files and slower export."
                    },
                )
                if (format.lossy) {
                    Spacer(Modifier.height(12.dp))
                    LabeledSlider(
                        label = "Quality",
                        value = quality,
                        onValueChange = { quality = it },
                        valueRange = 50f..100f,
                        valueLabel = "${quality.roundToInt()}%",
                    )
                }
            }
            SectionCard("Protected document") {
                PasswordField(
                    label = "Password (if any)",
                    value = password,
                    onValueChange = { password = it },
                    supporting = "Leave empty for normal documents.",
                )
            }
        },
        onRun = { context, inputs ->
            val input2 = inputs.first()
            val total = PdfUtils.pageCount(context, input2.uri, password.ifBlank { null })
            val wanted = PdfUtils.parsePageRanges(pages, total)
            require(wanted.isNotEmpty()) { "No pages matched \"$pages\". This document has $total pages." }

            val base = FileUtils.baseName(input2.name)
            val outputs = ArrayList<OutputFile>(wanted.size)
            var done = 0
            PdfUtils.renderPages(
                context = context,
                uri = input2.uri,
                pages = wanted,
                dpi = dpi,
                password = password.ifBlank { null },
            ) { index, bitmap ->
                done++
                report("Rendering page ${index + 1} (${done} of ${wanted.size})", done.toFloat() / wanted.size)
                val bytes = ImageUtils.encode(bitmap, format, quality.roundToInt())
                val file = FileUtils.newOutput(
                    context,
                    "$base - page ${index + 1}.${format.ext}",
                )
                FileOutputStream(file).use { it.write(bytes) }
                outputs += OutputFile(file, file.name, format.mime)
            }
            ToolResult(
                outputs = outputs,
                note = "${outputs.size} image(s) at $dpi DPI  ·  " +
                    FileUtils.humanSize(outputs.sumOf { it.size }),
            )
        },
    )
}

// ---------------------------------------------------------------- merge

@Composable
fun MergePdfScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var fileName by rememberSaveable { mutableStateOf("") }

    ToolPage(
        tool = Tools.require(Routes.PDF_MERGE),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = true,
        pickLabel = "Choose PDFs",
        reorderable = true,
        minInputs = 2,
        actionLabel = "Merge ${vm.inputs.size} file(s)",
        headerNote = "Documents are joined top to bottom in the order shown below.",
        options = {
            SectionCard("Output name") {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it.take(80) },
                    label = { Text("Name (optional)") },
                    placeholder = { Text("merged-${FileUtils.timestamp()}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                InfoNote("Password protected files must be unlocked first (Protect & unlock tool).")
            }
        },
        onRun = { context, inputs ->
            val base = fileName.ifBlank { "merged-${FileUtils.timestamp()}" }
            val target = FileUtils.newOutput(context, "$base.pdf")
            PdfUtils.merge(context, inputs.map { it.uri }, target, this)
            val pageTotal = runCatching {
                PdfUtils.pageCount(context, FileUtils.contentUri(context, target))
            }.getOrNull()
            ToolResult(
                outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                note = buildString {
                    if (pageTotal != null) append("$pageTotal pages  ·  ")
                    append(FileUtils.humanSize(target.length()))
                },
            )
        },
    )
}

// -------------------------------------------------------------- compress

@Composable
fun CompressPdfScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var dpi by remember { mutableIntStateOf(150) }
    var quality by remember { mutableFloatStateOf(70f) }
    var grayscale by remember { mutableStateOf(false) }
    var password by rememberSaveable { mutableStateOf("") }

    val input = vm.inputs.firstOrNull()
    val pageCount = rememberPdfPageCount(input?.uri, password)

    ToolPage(
        tool = Tools.require(Routes.PDF_COMPRESS),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a PDF",
        actionLabel = "Compress",
        headerNote = "Pages are re-rendered as images. Very effective for scans, but selectable " +
            "text and links are lost.",
        options = {
            SectionCard(
                title = "Compression",
                subtitle = pageCount?.let { "$it pages" },
            ) {
                LabeledOptionChips("Resolution") {
                    OptionChips(
                        options = listOf(72, 96, 110, 150, 200, 300),
                        selected = dpi,
                        onSelect = { dpi = it },
                        label = { "$it DPI" },
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledSlider(
                    label = "Image quality",
                    value = quality,
                    onValueChange = { quality = it },
                    valueRange = 30f..95f,
                    valueLabel = "${quality.roundToInt()}%",
                )
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    label = "Convert to greyscale",
                    checked = grayscale,
                    onCheckedChange = { grayscale = it },
                    supporting = "Cuts the size further on colour scans",
                )
                Spacer(Modifier.height(6.dp))
                InfoNote(
                    when {
                        dpi <= 96 -> "Smallest files. Fine for reading on a phone."
                        dpi <= 150 -> "Balanced: readable on screen and still prints acceptably."
                        else -> "Closest to the original, with a more modest size saving."
                    },
                )
            }
            SectionCard("Protected document") {
                PasswordField(
                    label = "Password (if any)",
                    value = password,
                    onValueChange = { password = it },
                )
            }
        },
        onRun = { context, inputs ->
            val input2 = inputs.first()
            val target = FileUtils.newOutput(
                context,
                "${FileUtils.baseName(input2.name)} - compressed.pdf",
            )
            PdfUtils.compress(
                context = context,
                uri = input2.uri,
                target = target,
                dpi = dpi,
                jpegQuality = quality.roundToInt(),
                grayscale = grayscale,
                password = password.ifBlank { null },
                progress = this,
            )
            ToolResult(
                outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                note = FileUtils.deltaNote(input2.size, target.length()),
            )
        },
    )
}
