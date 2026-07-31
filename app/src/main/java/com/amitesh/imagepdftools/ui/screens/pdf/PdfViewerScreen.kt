@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amitesh.imagepdftools.ui.screens.pdf

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.ui.Routes
import com.amitesh.imagepdftools.ui.ToolViewModel
import com.amitesh.imagepdftools.ui.Tools
import com.amitesh.imagepdftools.ui.components.InfoNote
import com.amitesh.imagepdftools.ui.components.PDF_MIME_TYPES
import com.amitesh.imagepdftools.ui.components.PasswordField
import com.amitesh.imagepdftools.ui.components.SectionCard
import com.amitesh.imagepdftools.ui.components.ToolScaffold
import com.amitesh.imagepdftools.ui.components.rememberDocumentPicker
import kotlin.math.roundToInt
import java.util.Locale

@Composable
fun PdfViewerScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var pageIndex by remember { mutableIntStateOf(0) }
    var password by remember { mutableStateOf("") }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val context = LocalContext.current
    val input = vm.inputs.firstOrNull()
    val pageCount = rememberPdfPageCount(input?.uri, password)
    val bitmap = rememberPdfPagePreview(input?.uri, pageIndex, widthPx = 1400, password = password)

    LaunchedEffect(input?.uri) {
        pageIndex = 0
        scale = 1f
        offsetX = 0f
        offsetY = 0f
    }
    LaunchedEffect(pageIndex) {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
    }

    val pick = rememberDocumentPicker(PDF_MIME_TYPES, multiple = false) { vm.setUris(it) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 6f)
        if (scale > 1f) {
            offsetX += panChange.x
            offsetY += panChange.y
        } else {
            offsetX = 0f
            offsetY = 0f
        }
    }

    ToolScaffold(
        title = Tools.require(Routes.PDF_VIEWER).title,
        onBack = onBack,
        actions = {
            if (input != null) {
                IconButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                    setDataAndType(input.uri, "application/pdf")
                                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                },
                            )
                        }
                    },
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open in another app")
                }
            }
        },
        bottomBar = {
            if (input != null && (pageCount ?: 0) > 0) {
                BottomAppBar {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { pageIndex = (pageIndex - 1).coerceAtLeast(0) },
                            enabled = pageIndex > 0,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Previous page",
                            )
                        }
                        Text(
                            "Page ${pageIndex + 1} / ${pageCount ?: "?"}",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Spacer(Modifier.width(8.dp))
                        Slider(
                            value = pageIndex.toFloat(),
                            onValueChange = { pageIndex = it.roundToInt() },
                            valueRange = 0f..((pageCount ?: 1) - 1).coerceAtLeast(0).toFloat(),
                            steps = ((pageCount ?: 1) - 2).coerceAtLeast(0),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                pageIndex = (pageIndex + 1).coerceAtMost(((pageCount ?: 1) - 1))
                            },
                            enabled = pageIndex < (pageCount ?: 1) - 1,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowForward,
                                contentDescription = "Next page",
                            )
                        }
                    }
                }
            }
        },
    ) {
        if (input == null) {
            SectionCard("Open a document") {
                InfoNote("Pick a PDF to read it here. Pinch to zoom, double tap to reset.")
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(onClick = pick) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Choose a PDF")
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(input.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    Text(
                        buildString {
                            append(FileUtils.humanSize(input.size))
                            if (pageCount != null) append("  ·  $pageCount pages")
                            if (scale > 1.01f) append("  ·  ${String.format(Locale.US, "%.1fx", scale)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = pick) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Choose another PDF")
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(560.dp)
                    .background(Color(0xFF15161A))
                    .transformable(transformState)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.01f) {
                                    scale = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                } else {
                                    scale = 2.5f
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    bitmap != null && !bitmap.isRecycled -> Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Page ${pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY,
                            ),
                    )
                    pageCount == null -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Opening the document",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                        )
                    }
                    else -> Text(
                        "This page could not be rendered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                    )
                }
            }

            if (pageCount == null) {
                SectionCard("Protected document") {
                    PasswordField(
                        label = "Password (if any)",
                        value = password,
                        onValueChange = { password = it },
                        supporting = "If the document will not open, it may be protected.",
                    )
                }
            }

            InfoNote(
                "Pinch to zoom, drag to pan while zoomed, double tap to toggle 2.5x. Pages are " +
                    "rendered on demand so long documents open instantly.",
            )
        }
    }
}
