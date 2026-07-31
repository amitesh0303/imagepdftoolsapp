package com.amitesh.imagepdftools.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amitesh.imagepdftools.core.FileUtils
import com.amitesh.imagepdftools.core.OutputFile
import com.amitesh.imagepdftools.core.PdfUtils
import com.amitesh.imagepdftools.core.PickedFile
import com.amitesh.imagepdftools.core.ProgressScope
import com.amitesh.imagepdftools.core.RunState
import com.amitesh.imagepdftools.core.ToolResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Holds the picked inputs and the run/result lifecycle for a single tool screen.
 * Scoped to the navigation entry, so it survives configuration changes.
 */
class ToolViewModel(application: Application) : AndroidViewModel(application) {

    var inputs by mutableStateOf<List<PickedFile>>(emptyList())
        private set

    var state by mutableStateOf<RunState>(RunState.Idle)
        private set

    /** One-shot user-facing message (saved to..., copied, etc.). */
    var message by mutableStateOf<String?>(null)

    private var job: Job? = null

    val isBusy: Boolean get() = state is RunState.Working
    val result: ToolResult? get() = (state as? RunState.Done)?.result

    // -------------------------------------------------------------- inputs

    fun setUris(uris: List<Uri>) {
        val ctx = getApplication<Application>()
        PdfUtils.clearRenderCache()
        inputs = uris.distinct().map { FileUtils.describe(ctx, it) }
        resetResult()
    }

    fun addUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val ctx = getApplication<Application>()
        val existing = inputs.map { it.uri }.toSet()
        val added = uris.filter { it !in existing }.map { FileUtils.describe(ctx, it) }
        if (added.isEmpty()) return
        inputs = inputs + added
        resetResult()
    }

    fun removeAt(index: Int) {
        if (index !in inputs.indices) return
        inputs = inputs.toMutableList().also { it.removeAt(index) }
        resetResult()
    }

    fun move(from: Int, to: Int) {
        if (from !in inputs.indices || to !in inputs.indices || from == to) return
        inputs = inputs.toMutableList().also { it.add(to, it.removeAt(from)) }
        resetResult()
    }

    fun sortByName() {
        inputs = inputs.sortedWith(compareBy(NaturalOrder) { it.name })
        resetResult()
    }

    fun reverseOrder() {
        inputs = inputs.reversed()
        resetResult()
    }

    fun clearInputs() {
        inputs = emptyList()
        resetResult()
    }

    // -------------------------------------------------------------- running

    fun resetResult() {
        job?.cancel()
        job = null
        (state as? RunState.Done)?.result?.outputs?.forEach { runCatching { it.file.delete() } }
        state = RunState.Idle
    }

    fun cancel() {
        job?.cancel()
        job = null
        state = RunState.Idle
    }

    /** Runs [block] off the main thread, funnelling progress and errors into [state]. */
    fun run(block: suspend ProgressScope.() -> ToolResult) {
        if (isBusy) return
        (state as? RunState.Done)?.result?.outputs?.forEach { runCatching { it.file.delete() } }
        state = RunState.Working("Starting", null)
        job = viewModelScope.launch {
            val progress = object : ProgressScope {
                override fun report(message: String, progress: Float?) {
                    // State writes must happen on the main thread. The guard stops a late
                    // progress update from overwriting the final result.
                    viewModelScope.launch {
                        if (state is RunState.Working) state = RunState.Working(message, progress)
                    }
                }
            }
            val outcome = withContext(Dispatchers.Default) {
                try {
                    Result.success(progress.block())
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
            state = outcome.fold(
                onSuccess = { RunState.Done(it) },
                onFailure = { RunState.Failed(readableError(it)) },
            )
        }
    }

    private fun readableError(t: Throwable): String = when (t) {
        is OutOfMemoryError ->
            "Ran out of memory. Try fewer files, a lower DPI or a smaller output size."
        is SecurityException ->
            "Permission to read that file was lost. Pick it again."
        else -> t.message?.takeIf { it.isNotBlank() } ?: "Something went wrong (${t.javaClass.simpleName})."
    }

    // -------------------------------------------------------------- output

    fun saveAll() {
        val outputs = result?.outputs.orEmpty()
        if (outputs.isEmpty()) return
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    outputs.forEach { FileUtils.exportToSharedStorage(getApplication(), it) }
                    FileUtils.savedLocationLabel(outputs.first())
                }
            }
            message = outcome.fold(
                onSuccess = { location ->
                    val count = outputs.size
                    if (count == 1) "Saved to $location" else "Saved $count files to $location"
                },
                onFailure = { "Could not save: ${it.message}" },
            )
        }
    }

    fun saveOne(output: OutputFile) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    FileUtils.exportToSharedStorage(getApplication(), output)
                    FileUtils.savedLocationLabel(output)
                }
            }
            message = outcome.fold(
                onSuccess = { "Saved ${output.displayName} to $it" },
                onFailure = { "Could not save: ${it.message}" },
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        job?.cancel()
        (state as? RunState.Done)?.result?.outputs?.forEach { runCatching { it.file.delete() } }
        PdfUtils.clearRenderCache()
    }

    private object NaturalOrder : Comparator<String> {
        private val chunk = Regex("\\d+|\\D+")
        override fun compare(a: String, b: String): Int {
            val left = chunk.findAll(a.lowercase()).map { it.value }.toList()
            val right = chunk.findAll(b.lowercase()).map { it.value }.toList()
            for (i in 0 until minOf(left.size, right.size)) {
                val l = left[i]
                val r = right[i]
                val ln = l.toLongOrNull()
                val rn = r.toLongOrNull()
                val cmp = if (ln != null && rn != null) ln.compareTo(rn) else l.compareTo(r)
                if (cmp != 0) return cmp
            }
            return left.size - right.size
        }
    }
}
