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
import com.amitesh.imagepdftools.core.ImageUtils
import com.amitesh.imagepdftools.core.WatermarkPosition
import com.amitesh.imagepdftools.core.WatermarkStyle
import com.amitesh.imagepdftools.ui.Routes
import com.amitesh.imagepdftools.ui.ToolViewModel
import com.amitesh.imagepdftools.ui.Tools
import com.amitesh.imagepdftools.ui.components.IMAGE_MIME_TYPES
import com.amitesh.imagepdftools.ui.components.InfoNote
import com.amitesh.imagepdftools.ui.components.LabeledOptionChips
import com.amitesh.imagepdftools.ui.components.LabeledSlider
import com.amitesh.imagepdftools.ui.components.OptionChips
import com.amitesh.imagepdftools.ui.components.SectionCard
import com.amitesh.imagepdftools.ui.components.SwitchRow
import com.amitesh.imagepdftools.ui.components.ToolPage
import com.amitesh.imagepdftools.ui.screens.FormatChoice
import com.amitesh.imagepdftools.ui.screens.ImageBatch
import com.amitesh.imagepdftools.ui.screens.NAMED_COLORS
import com.amitesh.imagepdftools.ui.screens.PreviewFrame
import com.amitesh.imagepdftools.ui.screens.rememberSourcePreview
import com.amitesh.imagepdftools.ui.screens.rememberTransformedPreview
import kotlin.math.roundToInt

@Composable
fun WatermarkImageScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var position by remember { mutableStateOf(WatermarkPosition.BOTTOM_RIGHT) }
    var sizePercent by remember { mutableFloatStateOf(6f) }
    var opacity by remember { mutableFloatStateOf(0.6f) }
    var rotationDegrees by remember { mutableFloatStateOf(0f) }
    var colorIndex by remember { mutableIntStateOf(0) }
    var bold by remember { mutableStateOf(true) }
    var shadow by remember { mutableStateOf(true) }
    var format by remember { mutableStateOf(FormatChoice.KEEP) }
    var quality by remember { mutableFloatStateOf(92f) }

    val style = WatermarkStyle(
        text = text,
        position = position,
        sizeFraction = sizePercent / 100f,
        opacity = opacity,
        color = NAMED_COLORS[colorIndex].second,
        rotationDegrees = if (position == WatermarkPosition.TILED) 0f else rotationDegrees,
        bold = bold,
        shadow = shadow,
    )

    val source = rememberSourcePreview(vm.inputs.firstOrNull()?.uri, maxDimension = 700)
    val preview = rememberTransformedPreview(source = source, key = style) {
        ImageUtils.addTextWatermark(it, style)
    }

    ToolPage(
        tool = Tools.require(Routes.IMAGE_WATERMARK),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = true,
        pickLabel = "Choose images",
        actionLabel = "Add watermark",
        actionEnabled = text.isNotBlank(),
        options = {
            SectionCard("Watermark text") {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(120) },
                    label = { Text("Text") },
                    placeholder = { Text("(c) Your Name 2026") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (text.isBlank()) {
                    Spacer(Modifier.height(6.dp))
                    InfoNote("Enter some text to enable the button.")
                }
            }

            SectionCard("Preview") {
                PreviewFrame(
                    bitmap = preview ?: source,
                    emptyLabel = if (vm.inputs.isEmpty()) "Choose an image to see a preview" else "",
                )
            }

            SectionCard("Placement") {
                LabeledOptionChips("Position") {
                    OptionChips(
                        options = WatermarkPosition.entries,
                        selected = position,
                        onSelect = { position = it },
                        label = { it.label },
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledSlider(
                    label = "Text size",
                    value = sizePercent,
                    onValueChange = { sizePercent = it },
                    valueRange = 2f..20f,
                    valueLabel = "${sizePercent.roundToInt()}% of the short side",
                )
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Opacity",
                    value = opacity,
                    onValueChange = { opacity = it },
                    valueRange = 0.05f..1f,
                    valueLabel = "${(opacity * 100).roundToInt()}%",
                )
                if (position != WatermarkPosition.TILED) {
                    Spacer(Modifier.height(8.dp))
                    LabeledSlider(
                        label = "Rotation",
                        value = rotationDegrees,
                        onValueChange = { rotationDegrees = it },
                        valueRange = -90f..90f,
                        valueLabel = "${rotationDegrees.roundToInt()} degrees",
                    )
                } else {
                    Spacer(Modifier.height(6.dp))
                    InfoNote("Tiled watermarks are drawn diagonally across the whole image.")
                }
            }

            SectionCard("Style") {
                LabeledOptionChips("Colour") {
                    OptionChips(
                        options = NAMED_COLORS.indices.toList(),
                        selected = colorIndex,
                        onSelect = { colorIndex = it },
                        label = { NAMED_COLORS[it].first },
                    )
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow(label = "Bold", checked = bold, onCheckedChange = { bold = it })
                SwitchRow(
                    label = "Drop shadow",
                    checked = shadow,
                    onCheckedChange = { shadow = it },
                    supporting = "Keeps light text readable on bright photos",
                )
            }

            SectionCard("Output") {
                LabeledOptionChips("Format") {
                    OptionChips(
                        options = FormatChoice.entries,
                        selected = format,
                        onSelect = { format = it },
                        label = { it.label },
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledSlider(
                    label = "Quality",
                    value = quality,
                    onValueChange = { quality = it },
                    valueRange = 40f..100f,
                    valueLabel = "${quality.roundToInt()}%",
                )
            }
        },
        onRun = { context, inputs ->
            ImageBatch.run(
                progress = this,
                context = context,
                inputs = inputs,
                suffix = "watermarked",
                format = format,
                quality = quality.roundToInt(),
                transform = { ImageUtils.addTextWatermark(it, style) },
            )
        },
    )
}
