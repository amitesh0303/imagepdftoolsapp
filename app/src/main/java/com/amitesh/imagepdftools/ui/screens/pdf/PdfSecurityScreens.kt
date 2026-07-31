package com.amitesh.imagepdftools.ui.screens.pdf

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.OutputFile
import com.amitesh.imagepdftools.core.PdfDocumentInfo
import com.amitesh.imagepdftools.core.PdfUtils
import com.amitesh.imagepdftools.core.ToolResult
import com.amitesh.imagepdftools.ui.Routes
import com.amitesh.imagepdftools.ui.ToolViewModel
import com.amitesh.imagepdftools.ui.Tools
import com.amitesh.imagepdftools.ui.components.InfoNote
import com.amitesh.imagepdftools.ui.components.OptionChips
import com.amitesh.imagepdftools.ui.components.PDF_MIME_TYPES
import com.amitesh.imagepdftools.ui.components.PageRangeField
import com.amitesh.imagepdftools.ui.components.PasswordField
import com.amitesh.imagepdftools.ui.components.SectionCard
import com.amitesh.imagepdftools.ui.components.SwitchRow
import com.amitesh.imagepdftools.ui.components.ToolPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.util.Locale

// --------------------------------------------------------------- extract text

@Composable
fun ExtractTextScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var pages by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var alsoSaveTxt by remember { mutableStateOf(true) }

    val input = vm.inputs.firstOrNull()
    val pageCount = rememberPdfPageCount(input?.uri, password)

    ToolPage(
        tool = Tools.require(Routes.PDF_EXTRACT_TEXT),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a PDF",
        actionLabel = "Extract text",
        headerNote = "This reads the document's text layer. Scanned pages that are just images " +
            "contain no text to extract (that needs OCR).",
        options = {
            SectionCard("Pages") {
                PageRangeField(value = pages, onValueChange = { pages = it }, pageCount = pageCount)
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    label = "Also produce a .txt file",
                    checked = alsoSaveTxt,
                    onCheckedChange = { alsoSaveTxt = it },
                    supporting = "So you can save or share it, not just copy it",
                )
            }
            SectionCard("Protected document") {
                PasswordField(
                    label = "Password (if any)",
                    value = password,
                    onValueChange = { password = it },
                )
            }
        },
        onRun = { context, inputs ->
            val input2 = inputs.first()
            val pw = password.ifBlank { null }
            val total = PdfUtils.pageCount(context, input2.uri, pw)
            val wanted = PdfUtils.parsePageRanges(pages, total)
            val text = PdfUtils.extractText(context, input2.uri, wanted, pw, this)

            if (text.isBlank()) {
                ToolResult(
                    text = "No text found.\n\nThis usually means the pages are scanned images " +
                        "rather than digital text. Try \"PDF to images\" and an OCR app instead.",
                    note = "0 characters",
                )
            } else {
                val outputs = if (alsoSaveTxt) {
                    val file = FileUtils.newOutput(
                        context,
                        "${FileUtils.baseName(input2.name)} - text.txt",
                    )
                    FileOutputStream(file).use { it.write(text.toByteArray()) }
                    listOf(OutputFile(file, file.name, "text/plain"))
                } else {
                    emptyList()
                }
                val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
                ToolResult(
                    outputs = outputs,
                    text = text,
                    note = "${wanted.size} page(s)  ·  $words words  ·  ${text.length} characters",
                )
            }
        },
    )
}

// ---------------------------------------------------------- protect / unlock

private enum class SecurityMode(val label: String) {
    PROTECT("Add a password"),
    UNLOCK("Remove a password"),
}

@Composable
// produceState assigns `value` directly; see the note in PreviewSupport.kt.
@Suppress("ProduceStateDoesNotAssignValue")
fun ProtectPdfScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var mode by remember { mutableStateOf(SecurityMode.PROTECT) }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var ownerPassword by rememberSaveable { mutableStateOf("") }
    var currentPassword by rememberSaveable { mutableStateOf("") }
    var allowPrinting by remember { mutableStateOf(true) }
    var allowCopying by remember { mutableStateOf(false) }
    var allowModification by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val input = vm.inputs.firstOrNull()
    val inputUri = input?.uri
    val encrypted: Boolean? = produceState<Boolean?>(initialValue = null, inputUri) {
        value = null
        value = if (inputUri == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { PdfUtils.isEncrypted(context, inputUri) }.getOrNull()
            }
        }
    }.value

    val canRun = when (mode) {
        SecurityMode.PROTECT -> newPassword.isNotEmpty()
        SecurityMode.UNLOCK -> currentPassword.isNotEmpty()
    }

    ToolPage(
        tool = Tools.require(Routes.PDF_PROTECT),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a PDF",
        actionLabel = if (mode == SecurityMode.PROTECT) "Protect" else "Unlock",
        actionEnabled = canRun,
        options = {
            SectionCard(
                title = "Mode",
                subtitle = when (encrypted) {
                    true -> "The selected file is currently password protected"
                    false -> "The selected file is not protected"
                    null -> null
                },
            ) {
                OptionChips(
                    options = SecurityMode.entries,
                    selected = mode,
                    onSelect = { mode = it },
                    label = { it.label },
                )
            }

            when (mode) {
                SecurityMode.PROTECT -> {
                    SectionCard("New password") {
                        PasswordField(
                            label = "Password to open the document",
                            value = newPassword,
                            onValueChange = { newPassword = it },
                            supporting = "Anyone who wants to read the PDF will need this.",
                        )
                        Spacer(Modifier.height(12.dp))
                        PasswordField(
                            label = "Owner password (optional)",
                            value = ownerPassword,
                            onValueChange = { ownerPassword = it },
                            supporting = "Separate password for changing permissions. Defaults to the same one.",
                        )
                        if (encrypted == true) {
                            Spacer(Modifier.height(12.dp))
                            PasswordField(
                                label = "Current password",
                                value = currentPassword,
                                onValueChange = { currentPassword = it },
                                supporting = "Needed because this file is already protected.",
                            )
                        }
                    }
                    SectionCard("Permissions", subtitle = "Enforced by well behaved PDF readers") {
                        SwitchRow(
                            label = "Allow printing",
                            checked = allowPrinting,
                            onCheckedChange = { allowPrinting = it },
                        )
                        SwitchRow(
                            label = "Allow copying text",
                            checked = allowCopying,
                            onCheckedChange = { allowCopying = it },
                        )
                        SwitchRow(
                            label = "Allow editing and annotating",
                            checked = allowModification,
                            onCheckedChange = { allowModification = it },
                        )
                        Spacer(Modifier.height(6.dp))
                        InfoNote(
                            "128 bit AES encryption is used. Permissions are advisory: they stop " +
                                "casual copying, not a determined attacker.",
                        )
                    }
                }
                SecurityMode.UNLOCK -> {
                    SectionCard("Current password") {
                        PasswordField(
                            label = "Password",
                            value = currentPassword,
                            onValueChange = { currentPassword = it },
                            supporting = "You need to know the password. This tool cannot crack one.",
                        )
                    }
                }
            }
        },
        onRun = { runContext, inputs ->
            val input2 = inputs.first()
            val base = FileUtils.baseName(input2.name)
            when (mode) {
                SecurityMode.PROTECT -> {
                    report("Encrypting", 0.5f)
                    val target = FileUtils.newOutput(runContext, "$base - protected.pdf")
                    PdfUtils.protect(
                        context = runContext,
                        uri = input2.uri,
                        target = target,
                        userPassword = newPassword,
                        ownerPassword = ownerPassword,
                        allowPrinting = allowPrinting,
                        allowCopying = allowCopying,
                        allowModification = allowModification,
                        currentPassword = currentPassword.ifBlank { null },
                    )
                    ToolResult(
                        outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                        note = "Password protected  ·  ${FileUtils.humanSize(target.length())}",
                    )
                }
                SecurityMode.UNLOCK -> {
                    report("Removing protection", 0.5f)
                    val target = FileUtils.newOutput(runContext, "$base - unlocked.pdf")
                    PdfUtils.unlock(runContext, input2.uri, currentPassword, target)
                    ToolResult(
                        outputs = listOf(OutputFile(target, target.name, "application/pdf")),
                        note = "Protection removed  ·  ${FileUtils.humanSize(target.length())}",
                    )
                }
            }
        },
    )
}

// -------------------------------------------------------------------- info

@Composable
// produceState assigns `value` directly; see the note in PreviewSupport.kt.
@Suppress("ProduceStateDoesNotAssignValue")
fun PdfInfoScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var password by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val input = vm.inputs.firstOrNull()

    val infoUri = input?.uri
    val loaded: Result<PdfDocumentInfo>? = produceState<Result<PdfDocumentInfo>?>(
        initialValue = null,
        infoUri,
        password,
    ) {
        value = null
        value = if (infoUri == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { PdfUtils.info(context, infoUri, password.ifBlank { null }) }
            }
        }
    }.value

    ToolPage(
        tool = Tools.require(Routes.PDF_INFO),
        onBack = onBack,
        vm = vm,
        mimeTypes = PDF_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose a PDF",
        actionLabel = "Copy report as text",
        actionEnabled = loaded?.isSuccess == true,
        options = {
            SectionCard("Protected document") {
                PasswordField(
                    label = "Password (if any)",
                    value = password,
                    onValueChange = { password = it },
                )
            }

            when {
                input == null -> Unit
                loaded == null -> SectionCard("Document") { InfoNote("Reading the document...") }
                loaded.isFailure -> SectionCard("Document") {
                    InfoNote(loaded.exceptionOrNull()?.message ?: "Could not read this PDF.")
                }
                else -> {
                    val info = loaded.getOrThrow()
                    SectionCard("Document") {
                        InfoRows(
                            listOf(
                                "Pages" to info.pageCount.toString(),
                                "File size" to FileUtils.humanSize(info.fileSize),
                                "PDF version" to info.version,
                                "Encryption" to info.canPrintLabel,
                            ),
                        )
                    }
                    val meta = listOfNotNull(
                        info.title?.let { "Title" to it },
                        info.author?.let { "Author" to it },
                        info.subject?.let { "Subject" to it },
                        info.keywords?.let { "Keywords" to it },
                        info.creator?.let { "Created with" to it },
                        info.producer?.let { "Producer" to it },
                        info.created?.let { "Created" to it },
                        info.modified?.let { "Modified" to it },
                    )
                    SectionCard("Metadata") {
                        if (meta.isEmpty()) {
                            InfoNote("This document carries no metadata.")
                        } else {
                            InfoRows(meta)
                        }
                    }
                    SectionCard(
                        title = "Page sizes",
                        subtitle = "In millimetres, as printed",
                    ) {
                        InfoRows(summarisePageSizes(info))
                    }
                }
            }
        },
        onRun = { _, _ ->
            val info = loaded?.getOrNull() ?: error("Document details are not loaded yet.")
            ToolResult(text = infoAsText(info), note = "${info.pageCount} pages")
        },
    )
}

@Composable
private fun InfoRows(rows: List<Pair<String, String>>) {
    rows.forEachIndexed { index, (label, value) ->
        if (index > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.42f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                value,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.weight(0.58f),
            )
        }
    }
}

private fun pointsToMm(points: Float): Int = (points * 25.4f / 72f).toInt()

private fun summarisePageSizes(info: PdfDocumentInfo): List<Pair<String, String>> {
    val grouped = info.pages.groupBy {
        "${pointsToMm(it.widthPt)} x ${pointsToMm(it.heightPt)} mm"
    }
    return grouped.entries.map { (size, pages) ->
        val label = if (pages.size == info.pageCount) {
            "All pages"
        } else {
            "${pages.size} page(s)"
        }
        label to "$size${rotationSuffix(pages.map { it.rotation })}"
    }
}

private fun rotationSuffix(rotations: List<Int>): String {
    val distinct = rotations.distinct().filter { it != 0 }
    return if (distinct.isEmpty()) "" else ", rotated ${distinct.joinToString("/")} deg"
}

private fun infoAsText(info: PdfDocumentInfo): String = buildString {
    appendLine("PDF REPORT")
    appendLine("Pages: ${info.pageCount}")
    appendLine("File size: ${FileUtils.humanSize(info.fileSize)}")
    appendLine("PDF version: ${info.version}")
    appendLine("Encrypted: ${if (info.encrypted) "yes" else "no"}")
    info.title?.let { appendLine("Title: $it") }
    info.author?.let { appendLine("Author: $it") }
    info.subject?.let { appendLine("Subject: $it") }
    info.keywords?.let { appendLine("Keywords: $it") }
    info.creator?.let { appendLine("Created with: $it") }
    info.producer?.let { appendLine("Producer: $it") }
    info.created?.let { appendLine("Created: $it") }
    info.modified?.let { appendLine("Modified: $it") }
    appendLine()
    appendLine("PAGES")
    info.pages.forEach { page ->
        appendLine(
            String.format(
                Locale.US,
                "  %d: %.0f x %.0f pt (%d x %d mm)%s",
                page.index + 1,
                page.widthPt,
                page.heightPt,
                pointsToMm(page.widthPt),
                pointsToMm(page.heightPt),
                if (page.rotation != 0) ", rotation ${page.rotation}" else "",
            ),
        )
    }
}.trimEnd()
