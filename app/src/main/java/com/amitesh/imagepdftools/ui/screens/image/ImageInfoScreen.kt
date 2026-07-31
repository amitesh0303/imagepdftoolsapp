package com.amitesh.imagepdftools.ui.screens.image

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.ExifUtils
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.ImageUtils
import com.amitesh.imagepdftools.core.MetaGroup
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
import com.amitesh.imagepdftools.ui.screens.PreviewFrame
import com.amitesh.imagepdftools.ui.screens.rememberSourcePreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
// produceState assigns `value` directly; see the note in PreviewSupport.kt.
@Suppress("ProduceStateDoesNotAssignValue")
fun ImageInfoScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var format by remember { mutableStateOf(FormatChoice.KEEP) }
    var quality by remember { mutableFloatStateOf(97f) }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val input = vm.inputs.firstOrNull()
    val preview = rememberSourcePreview(input?.uri, maxDimension = 600)

    val groups: List<MetaGroup> = produceState(initialValue = emptyList(), input?.uri) {
        value = emptyList()
        value = if (input == null) {
            emptyList()
        } else {
            withContext(Dispatchers.IO) {
                runCatching { ExifUtils.read(context, input) }.getOrDefault(emptyList())
            }
        }
    }.value

    ToolPage(
        tool = Tools.require(Routes.IMAGE_INFO),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose an image",
        actionLabel = "Save a clean copy without metadata",
        headerNote = "Re-encoding the pixels drops every EXIF tag, including GPS coordinates.",
        options = {
            if (input != null) {
                SectionCard("Preview") {
                    PreviewFrame(bitmap = preview, emptyLabel = "", maxHeight = 240)
                }
            }

            groups.forEach { group ->
                SectionCard(
                    title = group.title,
                    trailing = {
                        if (group.rows.size > 1) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(
                                        AnnotatedString(ExifUtils.asPlainText(listOf(group))),
                                    )
                                },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    horizontal = 10.dp,
                                    vertical = 4.dp,
                                ),
                            ) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy ${group.title}",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    },
                ) {
                    group.rows.forEachIndexed { index, row ->
                        if (index > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Text(
                                row.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.45f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                row.value,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                modifier = Modifier.weight(0.55f),
                            )
                        }
                    }
                }
            }

            if (input != null && groups.isEmpty()) {
                SectionCard("Metadata") { InfoNote("Reading metadata...") }
            }

            if (input != null) {
                SectionCard("Clean copy output") {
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
                        valueRange = 70f..100f,
                        valueLabel = "${quality.roundToInt()}%",
                    )
                    Spacer(Modifier.height(6.dp))
                    InfoNote(
                        "The saved copy keeps the visible orientation but carries no camera, " +
                            "software or location tags.",
                    )
                }
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(ExifUtils.asPlainText(groups)))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copy the full report")
                    }
                }
            }
        },
        onRun = { context2, inputs ->
            val picked = inputs.first()
            report("Re-encoding without metadata", 0.5f)
            val bitmap = ImageUtils.decode(context2, picked.uri)
            try {
                val resolved = format.resolve(picked)
                val output = ImageBatch.single(
                    context = context2,
                    bitmap = bitmap,
                    name = "${FileUtils.baseName(picked.name)} - no metadata",
                    format = resolved,
                    quality = quality.roundToInt(),
                )
                ToolResult(
                    outputs = listOf(output),
                    note = "EXIF removed  ·  ${bitmap.width} x ${bitmap.height} px  ·  " +
                        FileUtils.humanSize(output.size),
                )
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        },
    )
}
