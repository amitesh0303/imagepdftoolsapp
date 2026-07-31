@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.amitesh.imagepdftools.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.OutputFile
import com.amitesh.imagepdftools.core.PickedFile
import com.amitesh.imagepdftools.core.ProgressScope
import com.amitesh.imagepdftools.core.RunState
import com.amitesh.imagepdftools.core.ToolResult
import com.amitesh.imagepdftools.ui.Tool
import com.amitesh.imagepdftools.ui.ToolViewModel

/** Top bar + scrolling body shared by every tool screen. */
@Composable
fun ToolScaffold(
    title: String,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    actions: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = { actions() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * The standard tool layout: pick input, tweak options, run, then save or share.
 *
 * Pass `mimeTypes = null` for tools that generate output from scratch.
 */
@Composable
fun ToolPage(
    tool: Tool,
    onBack: () -> Unit,
    vm: ToolViewModel,
    mimeTypes: Array<String>?,
    multiple: Boolean,
    onRun: suspend ProgressScope.(Context, List<PickedFile>) -> ToolResult,
    pickLabel: String = if (multiple) "Choose files" else "Choose file",
    reorderable: Boolean = false,
    minInputs: Int = if (mimeTypes == null) 0 else 1,
    actionLabel: String = "Run",
    actionEnabled: Boolean = true,
    headerNote: String? = null,
    options: @Composable ColumnScope.() -> Unit = {},
) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val runBlock by rememberUpdatedState(onRun)

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    val pick = rememberDocumentPicker(
        mimeTypes = mimeTypes ?: emptyArray(),
        multiple = multiple,
    ) { uris -> if (multiple) vm.addUris(uris) else vm.setUris(uris) }

    val enoughInputs = vm.inputs.size >= minInputs
    val canRun = enoughInputs && actionEnabled && !vm.isBusy

    ToolScaffold(
        title = tool.title,
        onBack = onBack,
        snackbarHostState = snackbar,
    ) {
        Text(
            tool.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (headerNote != null) InfoNote(headerNote)

        if (mimeTypes != null) {
            InputSection(
                files = vm.inputs,
                pickLabel = pickLabel,
                onPick = pick,
                onRemove = vm::removeAt,
                multiple = multiple,
                reorderable = reorderable,
                onMove = vm::move,
                onSortByName = if (reorderable) vm::sortByName else null,
                onReverse = if (reorderable) vm::reverseOrder else null,
            )
        }

        options()

        Button(
            onClick = { vm.run { runBlock(this, context, vm.inputs) } },
            enabled = canRun,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(actionLabel)
        }
        if (!enoughInputs) {
            InfoNote(
                if (minInputs > 1) {
                    "Select at least $minInputs files to continue."
                } else {
                    "Select a file to continue."
                },
            )
        }

        when (val state = vm.state) {
            is RunState.Working -> ProgressBanner(state.message, state.progress, onCancel = vm::cancel)
            is RunState.Failed -> ErrorBanner(state.message, onDismiss = vm::resetResult)
            is RunState.Done -> ResultSection(
                result = state.result,
                onSaveAll = vm::saveAll,
                onSaveOne = vm::saveOne,
                onReset = vm::resetResult,
            )
            RunState.Idle -> Unit
        }
    }
}

@Composable
fun ResultSection(
    result: ToolResult,
    onSaveAll: () -> Unit,
    onSaveOne: (OutputFile) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard: ClipboardManager = LocalClipboardManager.current

    Card(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Done",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    val subtitle = result.note ?: when {
                        result.outputs.size > 1 -> "${result.outputs.size} files created"
                        result.outputs.size == 1 -> FileUtils.humanSize(result.outputs.first().size)
                        else -> null
                    }
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                IconButton(onClick = onReset) {
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = "Start over",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            if (result.text != null) {
                Spacer(Modifier.height(12.dp))
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        MonoTextBlock(result.text)
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(result.text)) }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copy")
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(FileUtils.shareTextIntent(result.text, "Text"))
                        },
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share text")
                    }
                }
            }

            if (result.outputs.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                OutputPreviewGrid(result.outputs, onSaveOne = onSaveOne)
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = onSaveAll) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (result.outputs.size > 1) "Save all" else "Save")
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(FileUtils.shareIntent(context, result.outputs))
                        },
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share")
                    }
                    if (result.outputs.size == 1) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(FileUtils.openIntent(context, result.outputs.first()))
                                }
                            },
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open")
                        }
                    }
                }
                InfoNote(
                    "Save writes into ${FileUtils.savedLocationLabel(result.outputs.first())}. " +
                        "Unsaved results are cleared when the app's cache is emptied.",
                )
            }
        }
    }
}

@Composable
private fun OutputPreviewGrid(
    outputs: List<OutputFile>,
    onSaveOne: (OutputFile) -> Unit,
) {
    val context = LocalContext.current
    val previewable = outputs.take(24)
    Column(Modifier.fillMaxWidth()) {
        previewable.chunked(3).forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { output ->
                    Card(
                        Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (output.isImage) {
                                AsyncImage(
                                    model = output.file,
                                    contentDescription = output.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    Icons.Outlined.PictureAsPdf,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Column(Modifier.padding(8.dp)) {
                            Text(
                                output.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                FileUtils.humanSize(output.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row {
                                TextButton(
                                    onClick = { onSaveOne(output) },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp),
                                ) { Text("Save", style = MaterialTheme.typography.labelSmall) }
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(FileUtils.openIntent(context, output))
                                        }
                                    },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp),
                                ) { Text("Open", style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (outputs.size > previewable.size) {
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Text(
                "+ ${outputs.size - previewable.size} more file(s) not previewed",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}
