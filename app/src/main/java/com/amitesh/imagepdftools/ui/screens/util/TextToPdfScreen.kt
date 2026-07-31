package com.amitesh.imagepdftools.ui.screens.util

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.OutputFile
import com.amitesh.imagepdftools.core.PageOrientation
import com.amitesh.imagepdftools.core.PageSizePreset
import com.amitesh.imagepdftools.core.PdfUtils
import com.amitesh.imagepdftools.core.ToolResult
import com.amitesh.imagepdftools.ui.Routes
import com.amitesh.imagepdftools.ui.ToolViewModel
import com.amitesh.imagepdftools.ui.Tools
import com.amitesh.imagepdftools.ui.components.InfoNote
import com.amitesh.imagepdftools.ui.components.LabeledOptionChips
import com.amitesh.imagepdftools.ui.components.LabeledSlider
import com.amitesh.imagepdftools.ui.components.OptionChips
import com.amitesh.imagepdftools.ui.components.SectionCard
import com.amitesh.imagepdftools.ui.components.SwitchRow
import com.amitesh.imagepdftools.ui.components.ToolPage
import kotlin.math.roundToInt

@Composable
fun TextToPdfScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var fileName by rememberSaveable { mutableStateOf("") }
    var pageSize by remember { mutableStateOf(PageSizePreset.A4) }
    var orientation by remember { mutableStateOf(PageOrientation.PORTRAIT) }
    var fontSize by remember { mutableFloatStateOf(12f) }
    var margin by remember { mutableFloatStateOf(48f) }
    var monospace by remember { mutableStateOf(false) }

    val words = remember(text) { text.split(Regex("\\s+")).count { it.isNotBlank() } }

    ToolPage(
        tool = Tools.require(Routes.TEXT_TO_PDF),
        onBack = onBack,
        vm = vm,
        mimeTypes = null,
        multiple = false,
        actionLabel = "Create PDF",
        actionEnabled = text.isNotBlank(),
        options = {
            SectionCard(
                title = "Text",
                subtitle = if (text.isBlank()) "Type or paste your content" else "$words words, ${text.length} characters",
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Content") },
                    placeholder = { Text("Paste or type anything here...") },
                    minLines = 8,
                    maxLines = 16,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                InfoNote(
                    "Line breaks are kept and long lines wrap automatically. Characters outside " +
                        "the Latin-1 range are replaced, because the built-in PDF fonts cannot encode them.",
                )
            }

            SectionCard("Page setup") {
                LabeledOptionChips("Page size") {
                    OptionChips(
                        options = PageSizePreset.entries.filter { it != PageSizePreset.FIT_IMAGE },
                        selected = pageSize,
                        onSelect = { pageSize = it },
                        label = { it.label },
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledOptionChips("Orientation") {
                    OptionChips(
                        options = listOf(PageOrientation.PORTRAIT, PageOrientation.LANDSCAPE),
                        selected = orientation,
                        onSelect = { orientation = it },
                        label = { it.label },
                    )
                }
            }

            SectionCard("Typography") {
                LabeledSlider(
                    label = "Font size",
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    valueRange = 7f..28f,
                    valueLabel = "${fontSize.roundToInt()} pt",
                )
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Margin",
                    value = margin,
                    onValueChange = { margin = it },
                    valueRange = 18f..96f,
                    valueLabel = "${margin.roundToInt()} pt",
                )
                Spacer(Modifier.height(4.dp))
                SwitchRow(
                    label = "Monospaced font",
                    checked = monospace,
                    onCheckedChange = { monospace = it },
                    supporting = "Courier instead of Helvetica; good for code and tables",
                )
            }

            SectionCard("File name") {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it.take(80) },
                    label = { Text("Name (optional)") },
                    placeholder = { Text("document-${FileUtils.timestamp()}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        onRun = { context, _ ->
            report("Laying out the text", 0.4f)
            val base = fileName.ifBlank { "document-${FileUtils.timestamp()}" }
            val target = FileUtils.newOutput(context, "$base.pdf")
            PdfUtils.textToPdf(
                text = text,
                target = target,
                preset = pageSize,
                orientation = orientation,
                fontSize = fontSize,
                marginPt = margin,
                monospace = monospace,
            )
            val pages = runCatching {
                PdfUtils.pageCount(context, FileUtils.contentUri(context, target))
            }.getOrNull()
            ToolResult(
                outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                note = buildString {
                    if (pages != null) append("$pages page(s)  ·  ")
                    append(FileUtils.humanSize(target.length()))
                },
            )
        },
    )
}
