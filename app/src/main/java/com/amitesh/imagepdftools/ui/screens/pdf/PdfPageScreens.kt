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
import com.amitesh.imagepdftools.core.OutputFile
import com.amitesh.imagepdftools.core.PageNumberOptions
import com.amitesh.imagepdftools.core.PageNumberPosition
import com.amitesh.imagepdftools.core.PdfUtils
import com.amitesh.imagepdftools.core.ToolResult
import com.amitesh.imagepdftools.core.WatermarkPdfOptions
import com.amitesh.imagepdftools.ui.Routes
import com.amitesh.imagepdftools.ui.ToolViewModel
import com.amitesh.imagepdftools.ui.Tools
import com.amitesh.imagepdftools.ui.components.InfoNote
import com.amitesh.imagepdftools.ui.components.LabeledOptionChips
import com.amitesh.imagepdftools.ui.components.LabeledSlider
import com.amitesh.imagepdftools.ui.components.NumberField
import com.amitesh.imagepdftools.ui.components.OptionChips
import com.amitesh.imagepdftools.ui.components.PDF_MIME_TYPES
import com.amitesh.imagepdftools.ui.components.PageRangeField
import com.amitesh.imagepdftools.ui.components.PasswordField
import com.amitesh.imagepdftools.ui.components.SectionCard
import com.amitesh.imagepdftools.ui.components.SwitchRow
import com.amitesh.imagepdftools.ui.components.ToolPage
import com.amitesh.imagepdftools.ui.components.toPositiveIntOr
import com.amitesh.imagepdftools.ui.screens.NAMED_COLORS
import kotlin.math.roundToInt

// ------------------------------------------------------------------- split

private enum class SplitMode(val label: String) {
    RANGES("One file per range"),
    EVERY_N("Every N pages"),
    EXTRACT("Extract into one file"),
}

@Composable
fun SplitPdfScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var mode by remember { mutableStateOf(SplitMode.EXTRACT) }
    var ranges by rememberSaveable { mutableStateOf("1-3, 4-6") }
    var pages by rememberSaveable { mutableStateOf("") }
    var everyN by rememberSaveable { mutableStateOf("1") }
    var password by rememberSaveable { mutableStateOf("") }

    val input = vm.inputs.firstOrNull()
    val pageCount = rememberPdfPageCount(input?.uri, password)

    ToolPage(
        tool = Tools.require(Routes.PDF_SPLIT),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a PDF",
        actionLabel = "Split",
        options = {
            SectionCard("How to split", subtitle = pageCount?.let { "$it pages" }) {
                OptionChips(
                    options = SplitMode.entries,
                    selected = mode,
                    onSelect = { mode = it },
                    label = { it.label },
                )
                Spacer(Modifier.height(12.dp))
                when (mode) {
                    SplitMode.EXTRACT -> {
                        PageRangeField(
                            value = pages,
                            onValueChange = { pages = it },
                            pageCount = pageCount,
                        )
                        Spacer(Modifier.height(6.dp))
                        InfoNote("All the selected pages end up in a single new document.")
                    }
                    SplitMode.RANGES -> {
                        OutlinedTextField(
                            value = ranges,
                            onValueChange = { ranges = it },
                            label = { Text("Ranges, one output per comma group") },
                            placeholder = { Text("1-3, 4-6, 7-") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        InfoNote(
                            "\"1-3, 4-6\" produces two documents. Each comma separated group " +
                                "becomes its own file.",
                        )
                    }
                    SplitMode.EVERY_N -> {
                        NumberField(
                            label = "Pages per file",
                            value = everyN,
                            onValueChange = { everyN = it },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        InfoNote(
                            if (pageCount != null) {
                                val n = everyN.toPositiveIntOr(1)
                                "$pageCount pages will become ${(pageCount + n - 1) / n} file(s)."
                            } else {
                                "1 splits every page into its own document."
                            },
                        )
                    }
                }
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
            val pw = password.ifBlank { null }
            val total = PdfUtils.pageCount(context, input2.uri, pw)
            val base = FileUtils.baseName(input2.name)

            when (mode) {
                SplitMode.EXTRACT -> {
                    val wanted = PdfUtils.parsePageRanges(pages, total)
                    require(wanted.isNotEmpty()) { "No pages matched. This document has $total pages." }
                    report("Extracting ${wanted.size} page(s)", 0.5f)
                    val target = FileUtils.newOutput(context, "$base - extracted.pdf")
                    PdfUtils.extractPages(context, input2.uri, wanted, target, pw)
                    ToolResult(
                        outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                        note = "${wanted.size} of $total pages  ·  ${FileUtils.humanSize(target.length())}",
                    )
                }
                SplitMode.RANGES -> {
                    val groups = ranges.split(',', ';')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .map { PdfUtils.parsePageRanges(it, total) }
                        .filter { it.isNotEmpty() }
                    require(groups.isNotEmpty()) { "No valid ranges. This document has $total pages." }
                    val files = PdfUtils.splitRanges(
                        context = context,
                        uri = input2.uri,
                        ranges = groups,
                        baseName = base,
                        newFile = { name -> FileUtils.newOutput(context, name) },
                        password = pw,
                        progress = this,
                    )
                    ToolResult(
                        outputs = files.map { OutputFile(it, it.name, "application/pdf") },
                        note = "${files.size} document(s) from $total pages",
                    )
                }
                SplitMode.EVERY_N -> {
                    val files = PdfUtils.splitEvery(
                        context = context,
                        uri = input2.uri,
                        pagesPerFile = everyN.toPositiveIntOr(1),
                        baseName = base,
                        newFile = { name -> FileUtils.newOutput(context, name) },
                        password = pw,
                        progress = this,
                    )
                    ToolResult(
                        outputs = files.map { OutputFile(it, it.name, "application/pdf") },
                        note = "${files.size} document(s) from $total pages",
                    )
                }
            }
        },
    )
}

// ------------------------------------------------------------------ rotate

@Composable
fun RotatePdfScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var degrees by remember { mutableIntStateOf(90) }
    var pages by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    val input = vm.inputs.firstOrNull()
    val pageCount = rememberPdfPageCount(input?.uri, password)

    ToolPage(
        tool = Tools.require(Routes.PDF_ROTATE),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a PDF",
        actionLabel = "Rotate",
        headerNote = "Rotation is stored as page metadata, so nothing is re-rendered and quality " +
            "is untouched.",
        options = {
            SectionCard("Rotation") {
                LabeledOptionChips("Turn by") {
                    OptionChips(
                        options = listOf(90, 180, 270),
                        selected = degrees,
                        onSelect = { degrees = it },
                        label = {
                            when (it) {
                                90 -> "90 right"
                                180 -> "180 flip"
                                else -> "90 left"
                            }
                        },
                    )
                }
            }
            SectionCard("Pages") {
                PageRangeField(value = pages, onValueChange = { pages = it }, pageCount = pageCount)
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
            val pw = password.ifBlank { null }
            val total = PdfUtils.pageCount(context, input2.uri, pw)
            val wanted = PdfUtils.parsePageRanges(pages, total)
            require(wanted.isNotEmpty()) { "No pages matched. This document has $total pages." }
            report("Rotating ${wanted.size} page(s)", 0.6f)
            val target = FileUtils.newOutput(
                context,
                "${FileUtils.baseName(input2.name)} - rotated.pdf",
            )
            PdfUtils.rotate(context, input2.uri, wanted, degrees, target, pw)
            ToolResult(
                outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                note = "${wanted.size} of $total pages turned $degrees degrees",
            )
        },
    )
}

// --------------------------------------------------------------- watermark

@Composable
fun WatermarkPdfScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("DRAFT") }
    var fontSize by remember { mutableFloatStateOf(60f) }
    var opacity by remember { mutableFloatStateOf(0.22f) }
    var rotationDegrees by remember { mutableFloatStateOf(45f) }
    var colorIndex by remember { mutableIntStateOf(3) }
    var tiled by remember { mutableStateOf(false) }
    var pages by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    val input = vm.inputs.firstOrNull()
    val pageCount = rememberPdfPageCount(input?.uri, password)

    ToolPage(
        tool = Tools.require(Routes.PDF_WATERMARK),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a PDF",
        actionLabel = "Add watermark",
        actionEnabled = text.isNotBlank(),
        options = {
            SectionCard("Text") {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(80) },
                    label = { Text("Watermark text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LabeledOptionChips("Quick picks") {
                    OptionChips(
                        options = listOf("DRAFT", "CONFIDENTIAL", "COPY", "SAMPLE", "DO NOT COPY"),
                        selected = text,
                        onSelect = { text = it },
                        label = { it },
                    )
                }
            }
            SectionCard("Appearance") {
                LabeledSlider(
                    label = "Font size",
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    valueRange = 10f..140f,
                    valueLabel = "${fontSize.roundToInt()} pt",
                )
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Opacity",
                    value = opacity,
                    onValueChange = { opacity = it },
                    valueRange = 0.05f..1f,
                    valueLabel = "${(opacity * 100).roundToInt()}%",
                )
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Angle",
                    value = rotationDegrees,
                    onValueChange = { rotationDegrees = it },
                    valueRange = 0f..90f,
                    valueLabel = "${rotationDegrees.roundToInt()} degrees",
                )
                Spacer(Modifier.height(8.dp))
                LabeledOptionChips("Colour") {
                    OptionChips(
                        options = NAMED_COLORS.indices.toList(),
                        selected = colorIndex,
                        onSelect = { colorIndex = it },
                        label = { NAMED_COLORS[it].first },
                    )
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    label = "Tile across the page",
                    checked = tiled,
                    onCheckedChange = { tiled = it },
                    supporting = "Repeats the text instead of one centred stamp",
                )
            }
            SectionCard("Pages") {
                PageRangeField(value = pages, onValueChange = { pages = it }, pageCount = pageCount)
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
            val pw = password.ifBlank { null }
            val total = PdfUtils.pageCount(context, input2.uri, pw)
            val wanted = PdfUtils.parsePageRanges(pages, total)
            require(wanted.isNotEmpty()) { "No pages matched. This document has $total pages." }
            val target = FileUtils.newOutput(
                context,
                "${FileUtils.baseName(input2.name)} - watermarked.pdf",
            )
            PdfUtils.watermark(
                context = context,
                uri = input2.uri,
                options = WatermarkPdfOptions(
                    text = text,
                    fontSize = fontSize,
                    opacity = opacity,
                    rotationDegrees = rotationDegrees,
                    color = NAMED_COLORS[colorIndex].second,
                    tiled = tiled,
                ),
                pages = wanted,
                target = target,
                password = pw,
                progress = this,
            )
            ToolResult(
                outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                note = "Stamped ${wanted.size} of $total pages  ·  " +
                    FileUtils.humanSize(target.length()),
            )
        },
    )
}

// ------------------------------------------------------------ page numbers

@Composable
fun PageNumbersScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var position by remember { mutableStateOf(PageNumberPosition.BOTTOM_CENTER) }
    var format by rememberSaveable { mutableStateOf("{n}") }
    var startAt by rememberSaveable { mutableStateOf("1") }
    var fontSize by remember { mutableFloatStateOf(11f) }
    var margin by remember { mutableFloatStateOf(28f) }
    var skipFirst by remember { mutableStateOf(false) }
    var colorIndex by remember { mutableIntStateOf(1) }
    var password by rememberSaveable { mutableStateOf("") }

    val input = vm.inputs.firstOrNull()
    val pageCount = rememberPdfPageCount(input?.uri, password)
    val samplePreview = remember(format, startAt, pageCount) {
        val start = startAt.toPositiveIntOr(1)
        val total = pageCount ?: 12
        format.replace("{n}", start.toString()).replace("{total}", (start + total - 1).toString())
    }

    ToolPage(
        tool = Tools.require(Routes.PDF_PAGE_NUMBERS),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a PDF",
        actionLabel = "Add page numbers",
        options = {
            SectionCard("Label", subtitle = "First page will read: $samplePreview") {
                OutlinedTextField(
                    value = format,
                    onValueChange = { format = it.take(40) },
                    label = { Text("Format") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LabeledOptionChips("Presets") {
                    OptionChips(
                        options = listOf("{n}", "- {n} -", "Page {n}", "{n} / {total}", "Page {n} of {total}"),
                        selected = format,
                        onSelect = { format = it },
                        label = { it },
                    )
                }
                Spacer(Modifier.height(8.dp))
                InfoNote("{n} is the page number and {total} is the last number in the document.")
                Spacer(Modifier.height(8.dp))
                NumberField(
                    label = "Start numbering at",
                    value = startAt,
                    onValueChange = { startAt = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            SectionCard("Placement") {
                LabeledOptionChips("Position") {
                    OptionChips(
                        options = PageNumberPosition.entries,
                        selected = position,
                        onSelect = { position = it },
                        label = { it.label },
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledSlider(
                    label = "Font size",
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    valueRange = 7f..28f,
                    valueLabel = "${fontSize.roundToInt()} pt",
                )
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Distance from the edge",
                    value = margin,
                    onValueChange = { margin = it },
                    valueRange = 10f..80f,
                    valueLabel = "${margin.roundToInt()} pt",
                )
                Spacer(Modifier.height(8.dp))
                LabeledOptionChips("Colour") {
                    OptionChips(
                        options = NAMED_COLORS.indices.toList(),
                        selected = colorIndex,
                        onSelect = { colorIndex = it },
                        label = { NAMED_COLORS[it].first },
                    )
                }
                Spacer(Modifier.height(4.dp))
                SwitchRow(
                    label = "Skip the first page",
                    checked = skipFirst,
                    onCheckedChange = { skipFirst = it },
                    supporting = "Useful when page one is a cover",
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
                "${FileUtils.baseName(input2.name)} - numbered.pdf",
            )
            PdfUtils.addPageNumbers(
                context = context,
                uri = input2.uri,
                options = PageNumberOptions(
                    position = position,
                    fontSize = fontSize,
                    startAt = startAt.toPositiveIntOr(1),
                    marginPt = margin,
                    format = format,
                    skipFirstPage = skipFirst,
                    color = NAMED_COLORS[colorIndex].second,
                ),
                target = target,
                password = password.ifBlank { null },
                progress = this,
            )
            ToolResult(
                outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                note = FileUtils.humanSize(target.length()),
            )
        },
    )
}
