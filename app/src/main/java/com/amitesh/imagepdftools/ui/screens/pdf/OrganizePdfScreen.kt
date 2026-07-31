package com.amitesh.imagepdftools.ui.screens.pdf

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.OutputFile
import com.amitesh.imagepdftools.core.PdfUtils
import com.amitesh.imagepdftools.core.ToolResult
import com.amitesh.imagepdftools.ui.Routes
import com.amitesh.imagepdftools.ui.ToolViewModel
import com.amitesh.imagepdftools.ui.Tools
import com.amitesh.imagepdftools.ui.components.InfoNote
import com.amitesh.imagepdftools.ui.components.PDF_MIME_TYPES
import com.amitesh.imagepdftools.ui.components.PasswordField
import com.amitesh.imagepdftools.ui.components.SectionCard
import com.amitesh.imagepdftools.ui.components.ToolPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One entry in the working page list. [sourceIndex] points back into the original document. */
private data class PageSlot(val sourceIndex: Int, val rotation: Int = 0)

/** Beyond this many pages the previews are skipped to keep memory in check. */
private const val MAX_THUMBNAILS = 150
private const val THUMBNAIL_WIDTH_PX = 190

@Composable
fun OrganizePdfScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var password by remember { mutableStateOf("") }
    val slots = remember { mutableStateListOf<PageSlot>() }
    val thumbs = remember { mutableStateMapOf<Int, Bitmap>() }
    var loading by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val input = vm.inputs.firstOrNull()
    val pageCount = rememberPdfPageCount(input?.uri, password)

    // Reset the working list whenever a different document is selected.
    LaunchedEffect(input?.uri, pageCount) {
        slots.clear()
        thumbs.clear()
        val total = pageCount ?: return@LaunchedEffect
        slots.addAll((0 until total).map { PageSlot(it) })
    }

    // Render thumbnails one by one so a long document stays responsive. Very long
    // documents skip previews entirely to stay well clear of the memory budget.
    val thumbnailBudget = MAX_THUMBNAILS
    LaunchedEffect(input?.uri, pageCount, password) {
        val uri = input?.uri ?: return@LaunchedEffect
        val total = pageCount ?: return@LaunchedEffect
        if (total > thumbnailBudget) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        for (index in 0 until total) {
            if (thumbs.containsKey(index)) continue
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    PdfUtils.renderSinglePage(context, uri, index, THUMBNAIL_WIDTH_PX, password.ifBlank { null })
                }.getOrNull()
            }
            if (bitmap != null) thumbs[index] = bitmap
        }
        loading = false
    }

    val deletedCount = (pageCount ?: 0) - slots.map { it.sourceIndex }.distinct().size
    val changed = pageCount != null && (
        slots.size != pageCount ||
            slots.mapIndexed { i, slot -> slot.sourceIndex != i }.any { it } ||
            slots.any { it.rotation != 0 }
        )

    ToolPage(
        tool = Tools.require(Routes.PDF_ORGANIZE),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a PDF",
        actionLabel = "Save ${slots.size} page(s)",
        actionEnabled = slots.isNotEmpty() && changed,
        headerNote = "Move, duplicate, rotate or delete pages, then save the rebuilt document.",
        options = {
            SectionCard("Protected document") {
                PasswordField(
                    label = "Password (if any)",
                    value = password,
                    onValueChange = { password = it },
                )
            }

            SectionCard(
                title = "Pages",
                subtitle = when {
                    input == null -> "Choose a document to begin"
                    pageCount == null -> "Reading the document..."
                    else -> buildString {
                        append("${slots.size} page(s) in the new document")
                        if (deletedCount > 0) append(", $deletedCount removed")
                    }
                },
                trailing = {
                    if (slots.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                val total = pageCount ?: 0
                                slots.clear()
                                slots.addAll((0 until total).map { PageSlot(it) })
                            },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 10.dp,
                                vertical = 4.dp,
                            ),
                        ) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = "Reset",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                },
            ) {
                if ((pageCount ?: 0) > MAX_THUMBNAILS) {
                    InfoNote(
                        "This document has ${pageCount} pages, so previews are turned off. " +
                            "Reordering, rotating and deleting all still work.",
                    )
                    Spacer(Modifier.height(12.dp))
                }
                if (loading && thumbs.size < (pageCount ?: 0)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Rendering previews (${thumbs.size} of ${pageCount ?: 0})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }

                if (slots.isEmpty() && pageCount != null) {
                    InfoNote("Every page was removed. Reset to start again.")
                }

                slots.chunked(2).forEachIndexed { rowIndex, row ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEachIndexed { colIndex, slot ->
                            val position = rowIndex * 2 + colIndex
                            PageSlotCard(
                                modifier = Modifier.weight(1f),
                                position = position,
                                slot = slot,
                                thumbnail = thumbs[slot.sourceIndex],
                                previewsEnabled = (pageCount ?: 0) <= MAX_THUMBNAILS,
                                canMoveLeft = position > 0,
                                canMoveRight = position < slots.lastIndex,
                                onMove = { delta ->
                                    val to = position + delta
                                    if (to in slots.indices) {
                                        val item = slots.removeAt(position)
                                        slots.add(to, item)
                                    }
                                },
                                onRotate = {
                                    slots[position] = slot.copy(rotation = (slot.rotation + 90) % 360)
                                },
                                onDuplicate = { slots.add(position + 1, slot.copy()) },
                                onDelete = { slots.removeAt(position) },
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        },
        onRun = { runContext, inputs ->
            val input2 = inputs.first()
            report("Rebuilding the document", 0.5f)
            val target = FileUtils.newOutput(
                runContext,
                "${FileUtils.baseName(input2.name)} - organised.pdf",
            )
            // Rotation is per output position, so build the document one page at a time.
            PdfUtils.reorderWithRotations(
                context = runContext,
                uri = input2.uri,
                order = slots.map { it.sourceIndex to it.rotation },
                target = target,
                password = password.ifBlank { null },
                progress = this,
            )
            ToolResult(
                outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                note = "${slots.size} page(s)  ·  ${FileUtils.humanSize(target.length())}",
            )
        },
    )
}

@Composable
private fun PageSlotCard(
    modifier: Modifier,
    position: Int,
    slot: PageSlot,
    thumbnail: Bitmap?,
    previewsEnabled: Boolean,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onMove: (Int) -> Unit,
    onRotate: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .background(Color(0xFFE9EBEF))
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnail != null && !thumbnail.isRecycled) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = "Page ${slot.sourceIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .rotate(slot.rotation.toFloat()),
                    )
                } else if (previewsEnabled) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        "Page ${slot.sourceIndex + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .background(
                            MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(6.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        "${position + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Text(
                "from page ${slot.sourceIndex + 1}" +
                    if (slot.rotation != 0) " · ${slot.rotation}deg" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(onClick = { onMove(-1) }, enabled = canMoveLeft, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Move earlier",
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onRotate, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Outlined.Rotate90DegreesCw,
                        contentDescription = "Rotate",
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onDuplicate, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = "Duplicate",
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "Delete",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
                IconButton(onClick = { onMove(1) }, enabled = canMoveRight, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = "Move later",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
