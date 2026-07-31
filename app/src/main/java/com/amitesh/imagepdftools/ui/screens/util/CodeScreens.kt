package com.amitesh.imagepdftools.ui.screens.util

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.CodeType
import com.amitesh.imagepdftools.core.CodeUtils
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.ImageFormat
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
import com.amitesh.imagepdftools.ui.components.SwitchRow
import com.amitesh.imagepdftools.ui.components.ToolPage
import com.amitesh.imagepdftools.ui.screens.ImageBatch
import com.amitesh.imagepdftools.ui.screens.PreviewFrame
import com.amitesh.imagepdftools.ui.screens.rememberSourcePreview
import kotlin.math.roundToInt

// ------------------------------------------------------------------ generate

private enum class Payload(val label: String) {
    PLAIN("Text or URL"),
    WIFI("Wi-Fi network"),
}

private val WIFI_SECURITY = listOf("WPA", "WEP", "nopass")

@Composable
fun CodeGenerateScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var type by remember { mutableStateOf(CodeType.QR) }
    var payload by remember { mutableStateOf(Payload.PLAIN) }
    var content by rememberSaveable { mutableStateOf("") }
    var ssid by rememberSaveable { mutableStateOf("") }
    var wifiPassword by rememberSaveable { mutableStateOf("") }
    var security by remember { mutableStateOf("WPA") }
    var hidden by remember { mutableStateOf(false) }
    var sizePx by remember { mutableFloatStateOf(720f) }
    var margin by remember { mutableFloatStateOf(2f) }
    var format by remember { mutableStateOf(ImageFormat.PNG) }

    val effectiveContent = if (payload == Payload.WIFI && type == CodeType.QR) {
        if (ssid.isBlank()) "" else CodeUtils.wifiPayload(ssid, wifiPassword, hidden, security)
    } else {
        content
    }

    val preview = remember(effectiveContent, type, margin) {
        if (effectiveContent.isBlank()) {
            null
        } else {
            runCatching {
                CodeUtils.generate(effectiveContent, type, 520, margin.roundToInt())
            }.getOrNull()
        }
    }

    ToolPage(
        tool = Tools.require(Routes.CODE_GENERATE),
        onBack = onBack,
        vm = vm,
        mimeTypes = null,
        multiple = false,
        actionLabel = "Create ${type.label}",
        actionEnabled = effectiveContent.isNotBlank(),
        options = {
            SectionCard("Code type", subtitle = type.hint) {
                OptionChips(
                    options = CodeType.entries,
                    selected = type,
                    onSelect = {
                        type = it
                        if (it != CodeType.QR) payload = Payload.PLAIN
                    },
                    label = { it.label },
                )
            }

            if (type == CodeType.QR) {
                SectionCard("Content type") {
                    OptionChips(
                        options = Payload.entries,
                        selected = payload,
                        onSelect = { payload = it },
                        label = { it.label },
                    )
                }
            }

            when {
                payload == Payload.WIFI && type == CodeType.QR -> SectionCard("Wi-Fi details") {
                    OutlinedTextField(
                        value = ssid,
                        onValueChange = { ssid = it.take(64) },
                        label = { Text("Network name (SSID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = wifiPassword,
                        onValueChange = { wifiPassword = it.take(96) },
                        label = { Text("Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    LabeledOptionChips("Security") {
                        OptionChips(
                            options = WIFI_SECURITY,
                            selected = security,
                            onSelect = { security = it },
                            label = { if (it == "nopass") "Open" else it },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    SwitchRow(
                        label = "Hidden network",
                        checked = hidden,
                        onCheckedChange = { hidden = it },
                    )
                    Spacer(Modifier.height(6.dp))
                    InfoNote("Scanning this code joins the network on both Android and iOS.")
                }
                else -> SectionCard("Content") {
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Text to encode") },
                        placeholder = { Text("https://example.com") },
                        minLines = 2,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    InfoNote(type.hint + ".")
                }
            }

            SectionCard("Preview") {
                PreviewFrame(
                    bitmap = preview,
                    emptyLabel = if (effectiveContent.isBlank()) {
                        "Enter content to see the code"
                    } else {
                        "This content does not fit ${type.label}. ${type.hint}."
                    },
                    maxHeight = 260,
                )
            }

            SectionCard("Output") {
                LabeledSlider(
                    label = "Size",
                    value = sizePx,
                    onValueChange = { sizePx = it },
                    valueRange = 256f..2048f,
                    valueLabel = "${sizePx.roundToInt()} px",
                )
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Quiet zone",
                    value = margin,
                    onValueChange = { margin = it },
                    valueRange = 0f..8f,
                    valueLabel = "${margin.roundToInt()} modules",
                )
                Spacer(Modifier.height(8.dp))
                LabeledOptionChips("Format") {
                    OptionChips(
                        options = listOf(ImageFormat.PNG, ImageFormat.JPEG, ImageFormat.WEBP),
                        selected = format,
                        onSelect = { format = it },
                        label = { it.label },
                    )
                }
                Spacer(Modifier.height(6.dp))
                InfoNote("PNG keeps the edges perfectly crisp, which scanners prefer.")
            }
        },
        onRun = { context, _ ->
            report("Encoding", 0.5f)
            val bitmap = CodeUtils.generate(
                content = effectiveContent,
                type = type,
                sizePx = sizePx.roundToInt(),
                marginModules = margin.roundToInt(),
            )
            try {
                val output = ImageBatch.single(
                    context = context,
                    bitmap = bitmap,
                    name = "${type.name.lowercase()}-${FileUtils.timestamp()}",
                    format = format,
                    quality = 100,
                )
                ToolResult(
                    outputs = listOf(output),
                    note = "${bitmap.width} x ${bitmap.height} px  ·  ${FileUtils.humanSize(output.size)}",
                )
            } finally {
                bitmap.recycle()
            }
        },
    )
}

// ---------------------------------------------------------------------- scan

@Composable
fun CodeScanScreen(vm: ToolViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val preview = rememberSourcePreview(vm.inputs.firstOrNull()?.uri, maxDimension = 600)
    val scanned = (vm.state as? com.amitesh.imagepdftools.core.RunState.Done)?.result?.text

    ToolPage(
        tool = Tools.require(Routes.CODE_SCAN),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a photo or screenshot",
        actionLabel = "Scan the image",
        headerNote = "Point your camera app at a code for live scanning. This tool reads codes " +
            "out of pictures you already have.",
        options = {
            SectionCard("Image") {
                PreviewFrame(
                    bitmap = preview,
                    emptyLabel = "Choose an image containing a QR code or barcode",
                    maxHeight = 260,
                )
            }
            if (scanned != null && looksLikeUrl(scanned)) {
                SectionCard("Detected link") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(scanned.trim())),
                                    )
                                }
                            },
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Open link")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    InfoNote("Only open links you trust. Codes can point anywhere.")
                }
            }
            SectionCard("Supported symbologies") {
                InfoNote(
                    CodeType.entries.joinToString(", ") { it.label } +
                        ". Inverted (light on dark) codes are handled automatically.",
                )
            }
        },
        onRun = { runContext, inputs ->
            report("Decoding", 0.5f)
            val bitmap = ImageUtils.decode(runContext, inputs.first().uri, 2400)
            try {
                val result = CodeUtils.scan(bitmap)
                if (result == null) {
                    ToolResult(
                        text = "No code found in this image.\n\nTips:\n" +
                            "  - Crop tighter around the code\n" +
                            "  - Make sure the whole code is visible\n" +
                            "  - Avoid heavy blur, glare or extreme angles",
                        note = "Nothing detected",
                    )
                } else {
                    ToolResult(text = result.text, note = "Detected a ${result.format}")
                }
            } finally {
                bitmap.recycle()
            }
        },
    )
}

private fun looksLikeUrl(text: String): Boolean {
    val t = text.trim()
    return t.startsWith("http://", true) || t.startsWith("https://", true)
}
