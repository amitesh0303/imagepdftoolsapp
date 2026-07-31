package com.amitesh.imagepdftools.ui.screens.image

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.ImageUtils
import com.amitesh.imagepdftools.ui.Routes
import com.amitesh.imagepdftools.ui.ToolViewModel
import com.amitesh.imagepdftools.ui.Tools
import com.amitesh.imagepdftools.ui.components.IMAGE_MIME_TYPES
import com.amitesh.imagepdftools.ui.components.InfoNote
import com.amitesh.imagepdftools.ui.components.LabeledOptionChips
import com.amitesh.imagepdftools.ui.components.LabeledSlider
import com.amitesh.imagepdftools.ui.components.NumberField
import com.amitesh.imagepdftools.ui.components.OptionChips
import com.amitesh.imagepdftools.ui.components.SectionCard
import com.amitesh.imagepdftools.ui.components.SwitchRow
import com.amitesh.imagepdftools.ui.components.ToolPage
import com.amitesh.imagepdftools.ui.components.toPositiveIntOr
import com.amitesh.imagepdftools.ui.screens.FormatChoice
import com.amitesh.imagepdftools.ui.screens.ImageBatch
import kotlin.math.roundToInt

// ---------------------------------------------------------------- compress

private enum class CompressMode(val label: String) {
    QUALITY("By quality"),
    TARGET_SIZE("To a target size"),
}

@Composable
fun CompressImageScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var mode by remember { mutableStateOf(CompressMode.QUALITY) }
    var quality by remember { mutableFloatStateOf(75f) }
    var targetKb by remember { mutableStateOf("300") }
    var format by remember { mutableStateOf(FormatChoice.KEEP) }
    var limitDimension by remember { mutableStateOf(false) }
    var maxDimension by remember { mutableStateOf("1920") }

    ToolPage(
        tool = Tools.require(Routes.IMAGE_COMPRESS),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = true,
        pickLabel = "Choose images",
        actionLabel = "Compress",
        options = {
            SectionCard("How to compress") {
                OptionChips(
                    options = CompressMode.entries,
                    selected = mode,
                    onSelect = { mode = it },
                    label = { it.label },
                )
                Spacer(Modifier.height(12.dp))
                when (mode) {
                    CompressMode.QUALITY -> {
                        LabeledSlider(
                            label = "Quality",
                            value = quality,
                            onValueChange = { quality = it },
                            valueRange = 20f..100f,
                            valueLabel = "${quality.roundToInt()}%",
                        )
                        InfoNote("75% keeps photos looking clean while cutting most of the size.")
                    }
                    CompressMode.TARGET_SIZE -> {
                        NumberField(
                            label = "Target size per image",
                            value = targetKb,
                            onValueChange = { targetKb = it },
                            suffix = "KB",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        InfoNote(
                            "Quality is searched automatically. If the target is still not reachable, " +
                                "the image is scaled down as well.",
                        )
                    }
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
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    label = "Also limit dimensions",
                    checked = limitDimension,
                    onCheckedChange = { limitDimension = it },
                    supporting = "Very effective for photos straight off a camera",
                )
                if (limitDimension) {
                    NumberField(
                        label = "Longest side",
                        value = maxDimension,
                        onValueChange = { maxDimension = it },
                        suffix = "px",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        onRun = { context, inputs ->
            val cap = if (limitDimension) maxDimension.toPositiveIntOr(1920) else ImageUtils.MAX_WORKING_DIMENSION
            ImageBatch.run(
                progress = this,
                context = context,
                inputs = inputs,
                suffix = "compressed",
                format = format,
                quality = quality.roundToInt(),
                maxWorkingDimension = cap,
                targetBytes = if (mode == CompressMode.TARGET_SIZE) {
                    targetKb.toPositiveIntOr(300) * 1024L
                } else {
                    null
                },
                transform = { it },
            )
        },
    )
}

// ------------------------------------------------------------------ resize

private enum class ResizeMode(val label: String) {
    PERCENT("Percentage"),
    LONGEST_SIDE("Longest side"),
    EXACT("Exact size"),
}

private val SIDE_PRESETS = listOf(640, 1080, 1280, 1920, 2560, 3840)

@Composable
fun ResizeImageScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var mode by remember { mutableStateOf(ResizeMode.LONGEST_SIDE) }
    var percent by remember { mutableFloatStateOf(50f) }
    var longestSide by remember { mutableStateOf("1920") }
    var width by remember { mutableStateOf("1080") }
    var height by remember { mutableStateOf("1080") }
    var keepAspect by remember { mutableStateOf(true) }
    var format by remember { mutableStateOf(FormatChoice.KEEP) }
    var quality by remember { mutableFloatStateOf(90f) }

    val firstDimensions = vm.inputs.firstOrNull()

    ToolPage(
        tool = Tools.require(Routes.IMAGE_RESIZE),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = true,
        pickLabel = "Choose images",
        actionLabel = "Resize",
        options = {
            SectionCard(
                title = "New size",
                subtitle = firstDimensions?.let { "First file: ${it.name}" },
            ) {
                OptionChips(
                    options = ResizeMode.entries,
                    selected = mode,
                    onSelect = { mode = it },
                    label = { it.label },
                )
                Spacer(Modifier.height(12.dp))
                when (mode) {
                    ResizeMode.PERCENT -> LabeledSlider(
                        label = "Scale",
                        value = percent,
                        onValueChange = { percent = it },
                        valueRange = 5f..200f,
                        valueLabel = "${percent.roundToInt()}%",
                    )
                    ResizeMode.LONGEST_SIDE -> {
                        NumberField(
                            label = "Longest side",
                            value = longestSide,
                            onValueChange = { longestSide = it },
                            suffix = "px",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        LabeledOptionChips("Presets") {
                            OptionChips(
                                options = SIDE_PRESETS,
                                selected = longestSide.toPositiveIntOr(-1),
                                onSelect = { longestSide = it.toString() },
                                label = { "$it px" },
                            )
                        }
                        InfoNote("The shorter side follows automatically, so nothing gets distorted.")
                    }
                    ResizeMode.EXACT -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            NumberField(
                                label = "Width",
                                value = width,
                                onValueChange = { width = it },
                                suffix = "px",
                                modifier = Modifier.weight(1f),
                            )
                            NumberField(
                                label = "Height",
                                value = height,
                                onValueChange = { height = it },
                                suffix = "px",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        SwitchRow(
                            label = "Keep aspect ratio",
                            checked = keepAspect,
                            onCheckedChange = { keepAspect = it },
                            supporting = if (keepAspect) {
                                "Fits inside the box you entered"
                            } else {
                                "Stretches to exactly these numbers"
                            },
                        )
                    }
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
                suffix = "resized",
                format = format,
                quality = quality.roundToInt(),
                transform = { source ->
                    when (mode) {
                        ResizeMode.PERCENT -> {
                            val factor = percent / 100f
                            ImageUtils.scaled(
                                source,
                                (source.width * factor).roundToInt(),
                                (source.height * factor).roundToInt(),
                            )
                        }
                        ResizeMode.LONGEST_SIDE -> {
                            val target = longestSide.toPositiveIntOr(1920)
                            val longest = maxOf(source.width, source.height)
                            val factor = target.toFloat() / longest
                            ImageUtils.scaled(
                                source,
                                (source.width * factor).roundToInt(),
                                (source.height * factor).roundToInt(),
                            )
                        }
                        ResizeMode.EXACT -> {
                            val w = width.toPositiveIntOr(source.width)
                            val h = height.toPositiveIntOr(source.height)
                            if (keepAspect) {
                                val factor = minOf(w.toFloat() / source.width, h.toFloat() / source.height)
                                ImageUtils.scaled(
                                    source,
                                    (source.width * factor).roundToInt(),
                                    (source.height * factor).roundToInt(),
                                )
                            } else {
                                ImageUtils.scaled(source, w, h)
                            }
                        }
                    }
                },
            )
        },
    )
}

// ----------------------------------------------------------------- convert

@Composable
fun ConvertImageScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var format by remember { mutableStateOf(FormatChoice.PNG) }
    var quality by remember { mutableFloatStateOf(92f) }

    val target = format.resolve(vm.inputs.firstOrNull())

    ToolPage(
        tool = Tools.require(Routes.IMAGE_CONVERT),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = true,
        pickLabel = "Choose images",
        actionLabel = "Convert",
        headerNote = "HEIC, BMP and GIF inputs are supported too, as long as this device can decode them.",
        options = {
            SectionCard("Convert to") {
                OptionChips(
                    options = listOf(FormatChoice.JPEG, FormatChoice.PNG, FormatChoice.WEBP),
                    selected = format,
                    onSelect = { format = it },
                    label = { it.label },
                )
                Spacer(Modifier.height(12.dp))
                if (target.lossy) {
                    LabeledSlider(
                        label = "Quality",
                        value = quality,
                        onValueChange = { quality = it },
                        valueRange = 40f..100f,
                        valueLabel = "${quality.roundToInt()}%",
                    )
                } else {
                    InfoNote("PNG is lossless, so there is no quality setting. Transparency is preserved.")
                }
                if (target == com.amitesh.imagepdftools.core.ImageFormat.JPEG) {
                    Spacer(Modifier.height(6.dp))
                    InfoNote("JPEG has no transparency, so transparent areas become white.")
                }
            }
        },
        onRun = { context, inputs ->
            ImageBatch.run(
                progress = this,
                context = context,
                inputs = inputs,
                suffix = format.resolve(inputs.firstOrNull()).label.lowercase(),
                format = format,
                quality = quality.roundToInt(),
                transform = { it },
            )
        },
    )
}

// ------------------------------------------------------------------ border

@Composable
fun BorderImageScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var borderPercent by remember { mutableFloatStateOf(3f) }
    var cornerPercent by remember { mutableFloatStateOf(0f) }
    var borderColorIndex by remember { mutableIntStateOf(0) }
    var format by remember { mutableStateOf(FormatChoice.PNG) }
    var quality by remember { mutableFloatStateOf(92f) }

    val colors = com.amitesh.imagepdftools.ui.screens.NAMED_COLORS

    ToolPage(
        tool = Tools.require(Routes.IMAGE_BORDER),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = true,
        pickLabel = "Choose images",
        actionLabel = "Apply",
        options = {
            SectionCard("Frame") {
                LabeledSlider(
                    label = "Border thickness",
                    value = borderPercent,
                    onValueChange = { borderPercent = it },
                    valueRange = 0f..20f,
                    valueLabel = if (borderPercent < 0.5f) "None" else "${borderPercent.roundToInt()}%",
                )
                Spacer(Modifier.height(8.dp))
                LabeledOptionChips("Border colour") {
                    OptionChips(
                        options = colors.indices.toList(),
                        selected = borderColorIndex,
                        onSelect = { borderColorIndex = it },
                        label = { colors[it].first },
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledSlider(
                    label = "Corner rounding",
                    value = cornerPercent,
                    onValueChange = { cornerPercent = it },
                    valueRange = 0f..50f,
                    valueLabel = if (cornerPercent < 0.5f) "Square" else "${cornerPercent.roundToInt()}%",
                )
                if (cornerPercent >= 0.5f && format.resolve(null) == com.amitesh.imagepdftools.core.ImageFormat.JPEG) {
                    InfoNote("Rounded corners need transparency. Choose PNG or WEBP to keep them see-through.")
                }
            }
            SectionCard("Output") {
                LabeledOptionChips("Format") {
                    OptionChips(
                        options = listOf(FormatChoice.PNG, FormatChoice.WEBP, FormatChoice.JPEG),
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
            ImageBatch.run(
                progress = this,
                context = context,
                inputs = inputs,
                suffix = "framed",
                format = format,
                quality = quality.roundToInt(),
                transform = { source ->
                    val shorter = minOf(source.width, source.height)
                    ImageUtils.decorate(
                        bitmap = source,
                        borderPx = (shorter * borderPercent / 100f).roundToInt(),
                        borderColor = colors[borderColorIndex].second,
                        cornerRadiusPx = shorter * cornerPercent / 100f,
                    )
                },
            )
        },
    )
}

// ------------------------------------------------------------- split image

@Composable
fun SplitImageScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var rows by remember { mutableStateOf("3") }
    var cols by remember { mutableStateOf("3") }
    var format by remember { mutableStateOf(FormatChoice.KEEP) }
    var quality by remember { mutableFloatStateOf(92f) }

    val tileCount = rows.toPositiveIntOr(1) * cols.toPositiveIntOr(1)

    ToolPage(
        tool = Tools.require(Routes.IMAGE_SPLIT),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose an image",
        actionLabel = "Split into $tileCount tiles",
        actionEnabled = tileCount in 2..144,
        options = {
            SectionCard("Grid", subtitle = "Tiles are numbered left to right, top to bottom") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(
                        label = "Rows",
                        value = rows,
                        onValueChange = { rows = it },
                        modifier = Modifier.weight(1f),
                    )
                    NumberField(
                        label = "Columns",
                        value = cols,
                        onValueChange = { cols = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                LabeledOptionChips("Common grids") {
                    OptionChips(
                        options = listOf(1 to 3, 3 to 1, 2 to 2, 3 to 3, 1 to 2),
                        selected = rows.toPositiveIntOr(0) to cols.toPositiveIntOr(0),
                        onSelect = { (r, c) -> rows = r.toString(); cols = c.toString() },
                        label = { (r, c) -> "$r x $c" },
                    )
                }
                if (tileCount > 144) {
                    Spacer(Modifier.height(6.dp))
                    InfoNote("That is more than 144 tiles. Reduce the grid a little.")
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
            val input = inputs.first()
            val r = rows.toPositiveIntOr(1)
            val c = cols.toPositiveIntOr(1)
            report("Slicing into ${r * c} tiles", null)
            val resolved = format.resolve(input)
            val source = ImageUtils.decode(context, input.uri)
            val base = FileUtils.baseName(input.name)
            try {
                val tiles = ImageUtils.sliceGrid(source, r, c)
                val outputs = tiles.mapIndexed { index, tile ->
                    val row = index / c + 1
                    val col = index % c + 1
                    report("Writing tile ${index + 1} of ${tiles.size}", (index + 1f) / tiles.size)
                    try {
                        ImageBatch.single(
                            context = context,
                            bitmap = tile,
                            name = "$base - r${row}c$col",
                            format = resolved,
                            quality = quality.roundToInt(),
                        )
                    } finally {
                        tile.recycle()
                    }
                }
                com.amitesh.imagepdftools.core.ToolResult(
                    outputs = outputs,
                    note = "${outputs.size} tiles, ${source.width / c} x ${source.height / r} px each",
                )
            } finally {
                source.recycle()
            }
        },
    )
}
