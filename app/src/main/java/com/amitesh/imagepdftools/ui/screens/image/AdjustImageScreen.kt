package com.amitesh.imagepdftools.ui.screens.image

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.FilterPreset
import com.amitesh.imagepdftools.core.ImageUtils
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
import com.amitesh.imagepdftools.ui.screens.FormatChoice
import com.amitesh.imagepdftools.ui.screens.ImageBatch
import com.amitesh.imagepdftools.ui.screens.PreviewFrame
import com.amitesh.imagepdftools.ui.screens.rememberSourcePreview
import com.amitesh.imagepdftools.ui.screens.rememberTransformedPreview
import kotlin.math.roundToInt
import java.util.Locale

@Composable
fun AdjustImageScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var preset by remember { mutableStateOf(FilterPreset.NONE) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var format by remember { mutableStateOf(FormatChoice.KEEP) }
    var quality by remember { mutableFloatStateOf(92f) }

    val source = rememberSourcePreview(vm.inputs.firstOrNull()?.uri, maxDimension = 700)
    val preview = rememberTransformedPreview(
        source = source,
        key = listOf(preset, brightness, contrast, saturation),
    ) { ImageUtils.adjust(it, brightness, contrast, saturation, preset) }

    val isDefault = preset == FilterPreset.NONE &&
        brightness == 0f && contrast == 1f && saturation == 1f

    ToolPage(
        tool = Tools.require(Routes.IMAGE_ADJUST),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = true,
        pickLabel = "Choose images",
        actionLabel = "Apply to ${vm.inputs.size.coerceAtLeast(1)} image(s)",
        actionEnabled = !isDefault,
        options = {
            SectionCard(
                title = "Preview",
                subtitle = if (vm.inputs.size > 1) {
                    "Showing the first image; settings apply to all ${vm.inputs.size}"
                } else {
                    null
                },
            ) {
                PreviewFrame(
                    bitmap = preview ?: source,
                    emptyLabel = if (vm.inputs.isEmpty()) "Choose an image to see a preview" else "",
                )
            }

            SectionCard("Colour preset") {
                OptionChips(
                    options = FilterPreset.entries,
                    selected = preset,
                    onSelect = { preset = it },
                    label = { it.label },
                )
            }

            SectionCard("Fine tuning") {
                LabeledSlider(
                    label = "Brightness",
                    value = brightness,
                    onValueChange = { brightness = it },
                    valueRange = -0.5f..0.5f,
                    valueLabel = "${(brightness * 200).roundToInt()}%",
                )
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Contrast",
                    value = contrast,
                    onValueChange = { contrast = it },
                    valueRange = 0.4f..2f,
                    valueLabel = String.format(Locale.US, "%.2fx", contrast),
                )
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Saturation",
                    value = saturation,
                    onValueChange = { saturation = it },
                    valueRange = 0f..2.5f,
                    valueLabel = if (saturation == 0f) "Grey" else String.format(Locale.US, "%.2fx", saturation),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            preset = FilterPreset.NONE
                            brightness = 0f
                            contrast = 1f
                            saturation = 1f
                        },
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset")
                    }
                }
                if (isDefault) {
                    Spacer(Modifier.height(6.dp))
                    InfoNote("Change a preset or a slider to enable the button.")
                }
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
                suffix = if (preset == FilterPreset.NONE) "adjusted" else preset.label.lowercase(),
                format = format,
                quality = quality.roundToInt(),
                transform = { ImageUtils.adjust(it, brightness, contrast, saturation, preset) },
            )
        },
    )
}
