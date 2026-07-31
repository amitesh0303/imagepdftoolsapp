package com.amitesh.imagepdftools.ui.screens.image

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.CollageLayout
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.ImageUtils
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
import com.amitesh.imagepdftools.ui.screens.FormatChoice
import com.amitesh.imagepdftools.ui.screens.ImageBatch
import com.amitesh.imagepdftools.ui.screens.NAMED_COLORS_WITH_TRANSPARENT
import kotlin.math.roundToInt

@Composable
fun CollageScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var layout by remember { mutableStateOf(CollageLayout.VERTICAL) }
    var spacing by remember { mutableFloatStateOf(8f) }
    var columns by remember { mutableIntStateOf(2) }
    var backgroundIndex by remember { mutableIntStateOf(0) }
    var format by remember { mutableStateOf(FormatChoice.JPEG) }
    var quality by remember { mutableFloatStateOf(92f) }

    val colors = NAMED_COLORS_WITH_TRANSPARENT
    val transparentBackground = colors[backgroundIndex].first == "Transparent"

    ToolPage(
        tool = Tools.require(Routes.IMAGE_COLLAGE),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = true,
        pickLabel = "Choose images",
        reorderable = true,
        minInputs = 2,
        actionLabel = "Combine ${vm.inputs.size} image(s)",
        headerNote = "Use the arrows in the list to set the order before combining.",
        options = {
            SectionCard("Layout") {
                OptionChips(
                    options = CollageLayout.entries,
                    selected = layout,
                    onSelect = { layout = it },
                    label = { it.label },
                )
                if (layout == CollageLayout.GRID) {
                    Spacer(Modifier.height(12.dp))
                    LabeledOptionChips("Columns") {
                        OptionChips(
                            options = listOf(2, 3, 4),
                            selected = columns,
                            onSelect = { columns = it },
                            label = { "$it" },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    InfoNote("Grid cells are equal in size, and each image is fitted inside its cell.")
                } else {
                    Spacer(Modifier.height(6.dp))
                    InfoNote(
                        if (layout == CollageLayout.VERTICAL) {
                            "Images are scaled to a common width and stacked top to bottom."
                        } else {
                            "Images are scaled to a common height and placed left to right."
                        },
                    )
                }
            }

            SectionCard("Spacing & background") {
                LabeledSlider(
                    label = "Gap between images",
                    value = spacing,
                    onValueChange = { spacing = it },
                    valueRange = 0f..80f,
                    valueLabel = if (spacing < 1f) "None" else "${spacing.roundToInt()} px",
                )
                Spacer(Modifier.height(8.dp))
                LabeledOptionChips("Background") {
                    OptionChips(
                        options = colors.indices.toList(),
                        selected = backgroundIndex,
                        onSelect = { backgroundIndex = it },
                        label = { colors[it].first },
                    )
                }
                if (transparentBackground && format == FormatChoice.JPEG) {
                    Spacer(Modifier.height(6.dp))
                    InfoNote("JPEG cannot store transparency; pick PNG or WEBP to keep it.")
                }
            }

            SectionCard("Output") {
                LabeledOptionChips("Format") {
                    OptionChips(
                        options = listOf(FormatChoice.JPEG, FormatChoice.PNG, FormatChoice.WEBP),
                        selected = format,
                        onSelect = { format = it },
                        label = { it.label },
                    )
                }
                if (format != FormatChoice.PNG) {
                    Spacer(Modifier.height(12.dp))
                    LabeledSlider(
                        label = "Quality",
                        value = quality,
                        onValueChange = { quality = it },
                        valueRange = 40f..100f,
                        valueLabel = "${quality.roundToInt()}%",
                    )
                }
            }
        },
        onRun = { context, inputs ->
            val bitmaps = ArrayList<android.graphics.Bitmap>(inputs.size)
            try {
                inputs.forEachIndexed { index, input ->
                    report("Loading ${index + 1} of ${inputs.size}", (index + 1f) / (inputs.size + 1))
                    bitmaps += ImageUtils.decode(context, input.uri, 2200)
                }
                report("Building the collage", 0.9f)
                val combined = ImageUtils.collage(
                    bitmaps = bitmaps,
                    layout = layout,
                    spacingPx = spacing.roundToInt(),
                    backgroundColor = colors[backgroundIndex].second,
                    columns = columns,
                )
                try {
                    val resolved = format.resolve(inputs.first())
                    val output = ImageBatch.single(
                        context = context,
                        bitmap = combined,
                        name = "collage-${FileUtils.timestamp()}",
                        format = resolved,
                        quality = quality.roundToInt(),
                    )
                    ToolResult(
                        outputs = listOf(output),
                        note = "${combined.width} x ${combined.height} px from ${inputs.size} images  ·  " +
                            FileUtils.humanSize(output.size),
                    )
                } finally {
                    if (!bitmaps.contains(combined) && !combined.isRecycled) combined.recycle()
                }
            } finally {
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            }
        },
    )
}
