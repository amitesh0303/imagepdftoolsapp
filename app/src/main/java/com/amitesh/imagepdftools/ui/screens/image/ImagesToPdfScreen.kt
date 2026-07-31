package com.amitesh.imagepdftools.ui.screens.image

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
import com.amitesh.imagepdftools.core.ImageFit
import com.amitesh.imagepdftools.core.OutputFile
import com.amitesh.imagepdftools.core.PageOrientation
import com.amitesh.imagepdftools.core.PageSizePreset
import com.amitesh.imagepdftools.core.PdfUtils
import com.amitesh.imagepdftools.core.ToolResult
import com.amitesh.imagepdftools.ui.Routes
import com.amitesh.imagepdftools.ui.ToolViewModel
import com.amitesh.imagepdftools.ui.Tools
import com.amitesh.imagepdftools.ui.components.IMAGE_MIME_TYPES
import com.amitesh.imagepdftools.ui.components.InfoNote
import com.amitesh.imagepdftools.ui.components.LabeledOptionChips
import com.amitesh.imagepdftools.ui.components.LabeledSlider
import com.amitesh.imagepdftools.ui.components.OptionChips
import com.amitesh.imagepdftools.ui.components.SectionCard
import com.amitesh.imagepdftools.ui.components.ToolPage
import kotlin.math.roundToInt

private val MARGIN_PRESETS = listOf(0 to "None", 18 to "Small", 36 to "Medium", 56 to "Large")

@Composable
fun ImagesToPdfScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var pageSize by remember { mutableStateOf(PageSizePreset.A4) }
    var orientation by remember { mutableStateOf(PageOrientation.AUTO) }
    var fit by remember { mutableStateOf(ImageFit.FIT) }
    var marginPt by remember { mutableIntStateOf(18) }
    var quality by remember { mutableFloatStateOf(85f) }
    var maxDimension by remember { mutableFloatStateOf(2200f) }
    var fileName by rememberSaveable { mutableStateOf("") }

    ToolPage(
        tool = Tools.require(Routes.IMAGE_TO_PDF),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = true,
        pickLabel = "Choose images",
        reorderable = true,
        actionLabel = "Create PDF from ${vm.inputs.size} image(s)",
        headerNote = "Pages follow the list order. Use the arrows to rearrange.",
        options = {
            SectionCard("Page setup") {
                LabeledOptionChips("Page size") {
                    OptionChips(
                        options = PageSizePreset.entries,
                        selected = pageSize,
                        onSelect = { pageSize = it },
                        label = { it.label },
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledOptionChips("Orientation") {
                    OptionChips(
                        options = PageOrientation.entries,
                        selected = orientation,
                        onSelect = { orientation = it },
                        label = { it.label },
                    )
                }
                Spacer(Modifier.height(6.dp))
                InfoNote(
                    if (pageSize == PageSizePreset.FIT_IMAGE) {
                        "Each page matches its image exactly, so nothing is cropped or letterboxed."
                    } else {
                        "Auto orientation picks portrait or landscape per image."
                    },
                )
            }

            SectionCard("Image placement") {
                LabeledOptionChips("Fit mode") {
                    OptionChips(
                        options = ImageFit.entries,
                        selected = fit,
                        onSelect = { fit = it },
                        label = { it.label },
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledOptionChips("Margin") {
                    OptionChips(
                        options = MARGIN_PRESETS,
                        selected = MARGIN_PRESETS.firstOrNull { it.first == marginPt } ?: MARGIN_PRESETS[1],
                        onSelect = { marginPt = it.first },
                        label = { it.second },
                    )
                }
            }

            SectionCard("Quality & size") {
                LabeledSlider(
                    label = "Image quality",
                    value = quality,
                    onValueChange = { quality = it },
                    valueRange = 50f..100f,
                    valueLabel = if (quality >= 100f) "Lossless (large)" else "${quality.roundToInt()}%",
                )
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Max pixels per side",
                    value = maxDimension,
                    onValueChange = { maxDimension = it },
                    valueRange = 800f..4096f,
                    valueLabel = "${maxDimension.roundToInt()} px",
                )
                Spacer(Modifier.height(6.dp))
                InfoNote(
                    "85% quality at 2200 px keeps scanned documents readable while staying " +
                        "small enough to email.",
                )
            }

            SectionCard("File name") {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it.take(80) },
                    label = { Text("Name (optional)") },
                    placeholder = { Text("images-${FileUtils.timestamp()}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        onRun = { context, inputs ->
            val base = fileName.ifBlank { "images-${FileUtils.timestamp()}" }
            val target = FileUtils.newOutput(context, "$base.pdf")
            PdfUtils.imagesToPdf(
                context = context,
                images = inputs.map { it.uri },
                target = target,
                preset = pageSize,
                orientation = orientation,
                fit = fit,
                marginPt = marginPt.toFloat(),
                jpegQuality = quality.roundToInt(),
                maxImageDimension = maxDimension.roundToInt(),
                progress = this,
            )
            ToolResult(
                outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                note = "${inputs.size} page(s)  ·  ${FileUtils.humanSize(target.length())}",
            )
        },
    )
}
