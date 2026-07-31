package com.amitesh.imagepdftools.core

import android.net.Uri
import java.io.File

/** A file the user picked from the system document picker (or shared into the app). */
data class PickedFile(
    val uri: Uri,
    val name: String,
    val size: Long,
    val mime: String,
) {
    val isPdf: Boolean get() = mime == "application/pdf" || name.endsWith(".pdf", true)
    val isImage: Boolean get() = mime.startsWith("image/")
}

/** A produced file living in the app cache, ready to be saved or shared. */
data class OutputFile(
    val file: File,
    val displayName: String,
    val mime: String,
) {
    val size: Long get() = file.length()
    val isImage: Boolean get() = mime.startsWith("image/")
    val isPdf: Boolean get() = mime == "application/pdf"
}

/** Result of running a tool. */
data class ToolResult(
    val outputs: List<OutputFile> = emptyList(),
    /** Short human readable summary, e.g. "1.4 MB -> 260 KB (-81%)". */
    val note: String? = null,
    /** Free-form textual result, used by Extract Text / PDF Info / code scanner. */
    val text: String? = null,
)

sealed interface RunState {
    data object Idle : RunState
    data class Working(val message: String, val progress: Float?) : RunState
    data class Done(val result: ToolResult) : RunState
    data class Failed(val message: String) : RunState
}

/** Lets long-running work publish progress back to the UI. */
interface ProgressScope {
    fun report(message: String, progress: Float? = null)
}
