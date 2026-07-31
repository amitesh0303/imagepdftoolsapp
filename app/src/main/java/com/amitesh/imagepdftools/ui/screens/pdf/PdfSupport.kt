// The `value` property is assigned unconditionally in every produceState block below.
// Compose's ProduceStateDoesNotAssignValue lint check misses those assignments under
// Kotlin 2.0's UAST, so it is suppressed here rather than worked around.
@file:Suppress("ProduceStateDoesNotAssignValue")

package com.amitesh.imagepdftools.ui.screens.pdf

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.amitesh.imagepdftools.core.PdfUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Page count for the selected document, or null while loading / on failure. */
@Composable
fun rememberPdfPageCount(uri: Uri?, password: String = ""): Int? {
    val context = LocalContext.current
    return produceState<Int?>(initialValue = null, uri, password) {
        value = null
        value = if (uri == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { PdfUtils.pageCount(context, uri, password.ifBlank { null }) }.getOrNull()
            }
        }
    }.value
}

/** Renders a single page for preview purposes. */
@Composable
fun rememberPdfPagePreview(
    uri: Uri?,
    pageIndex: Int,
    widthPx: Int = 900,
    password: String = "",
): Bitmap? {
    val context = LocalContext.current
    return produceState<Bitmap?>(initialValue = null, uri, pageIndex, widthPx, password) {
        value = null
        value = if (uri == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    PdfUtils.renderSinglePage(context, uri, pageIndex, widthPx, password.ifBlank { null })
                }.getOrNull()
            }
        }
    }.value
}
