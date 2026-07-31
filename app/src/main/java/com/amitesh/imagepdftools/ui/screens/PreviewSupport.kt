// The `value` property is assigned unconditionally in every produceState block below.
// Compose's ProduceStateDoesNotAssignValue lint check misses those assignments under
// Kotlin 2.0's UAST, so it is suppressed here rather than worked around.
@file:Suppress("ProduceStateDoesNotAssignValue")

package com.amitesh.imagepdftools.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Decodes a small copy of [uri] for on-screen previews. */
@Composable
fun rememberSourcePreview(uri: Uri?, maxDimension: Int = 820): Bitmap? {
    val context = LocalContext.current
    return produceState<Bitmap?>(initialValue = null, uri, maxDimension) {
        value = null
        value = if (uri == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { ImageUtils.decode(context, uri, maxDimension) }.getOrNull()
            }
        }
    }.value
}

/**
 * Applies [transform] to [source] off the main thread, debounced so dragging a slider
 * does not queue up dozens of bitmap operations. [transform] must not recycle [source].
 */
@Composable
fun rememberTransformedPreview(
    source: Bitmap?,
    key: Any?,
    debounceMillis: Long = 140,
    transform: (Bitmap) -> Bitmap,
): Bitmap? = produceState<Bitmap?>(initialValue = null, source, key) {
    value = if (source == null || source.isRecycled) {
        null
    } else {
        delay(debounceMillis)
        withContext(Dispatchers.Default) {
            runCatching { transform(source) }.getOrNull()
        }
    }
}.value

/** Standard preview frame: shows a spinner until [bitmap] is ready. */
@Composable
fun PreviewFrame(
    bitmap: Bitmap?,
    modifier: Modifier = Modifier,
    maxHeight: Int = 300,
    emptyLabel: String = "Choose an image to see a preview",
) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 140.dp, max = maxHeight.dp)
            .clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null && !bitmap.isRecycled -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            emptyLabel.isEmpty() -> CircularProgressIndicator(strokeWidth = 2.dp)
            else -> Text(
                emptyLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
