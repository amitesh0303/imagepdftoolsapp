package com.amitesh.imagepdftools.ui.screens.image

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Rotate90DegreesCcw
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.amitesh.imagepdftools.core.FileUtils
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
import com.amitesh.imagepdftools.ui.components.ToolPage
import com.amitesh.imagepdftools.ui.screens.FormatChoice
import com.amitesh.imagepdftools.ui.screens.ImageBatch
import com.amitesh.imagepdftools.ui.screens.rememberSourcePreview
import com.amitesh.imagepdftools.ui.screens.rememberTransformedPreview
import kotlin.math.abs
import kotlin.math.roundToInt

/** Crop window in fractions of the image, 0..1 from the top left. */
private data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isFull: Boolean get() = left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f
}

private enum class AspectChoice(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    THREE_FOUR("3:4", 3f / 4f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    NINE_SIXTEEN("9:16", 9f / 16f),
    THREE_TWO("3:2", 3f / 2f),
    TWO_THREE("2:3", 2f / 3f),
}

private enum class Handle { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE, NONE }

private const val MIN_CROP = 0.06f
private const val HANDLE_RADIUS_PX = 64f

@Composable
fun CropRotateScreen(vm: ToolViewModel, onBack: () -> Unit) {
    var rotation by remember { mutableIntStateOf(0) }
    var flipH by remember { mutableStateOf(false) }
    var flipV by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf(CropRect()) }
    var aspect by remember { mutableStateOf(AspectChoice.FREE) }
    var format by remember { mutableStateOf(FormatChoice.KEEP) }
    var quality by remember { mutableFloatStateOf(92f) }

    val input = vm.inputs.firstOrNull()
    val source = rememberSourcePreview(input?.uri)
    val oriented = rememberTransformedPreview(
        source = source,
        key = Triple(rotation, flipH, flipV),
        debounceMillis = 0,
    ) { ImageUtils.orient(it, rotation.toFloat(), flipH, flipV) }

    // A new file or a new orientation invalidates the crop window.
    LaunchedEffect(input?.uri, rotation, flipH, flipV) {
        crop = CropRect()
        aspect = AspectChoice.FREE
    }

    val previewBitmap = oriented ?: source
    val cropped = previewBitmap?.let { bmp ->
        val w = (bmp.width * crop.width).roundToInt().coerceAtLeast(1)
        val h = (bmp.height * crop.height).roundToInt().coerceAtLeast(1)
        w to h
    }

    ToolPage(
        tool = Tools.require(Routes.IMAGE_CROP),
        onBack = onBack,
        vm = vm,
        mimeTypes = IMAGE_MIME_TYPES,
        multiple = false,
        pickLabel = "Choose an image",
        actionLabel = "Apply crop",
        options = {
            SectionCard(
                title = "Crop area",
                subtitle = cropped?.let { (w, h) ->
                    "Result: ${w} x ${h} px  ·  drag the corners or the middle"
                } ?: "Pick an image to begin",
            ) {
                if (previewBitmap != null) {
                    CropCanvas(
                        bitmap = previewBitmap,
                        rect = crop,
                        aspectRatio = aspect.ratio,
                        onRectChange = { crop = it },
                    )
                    Spacer(Modifier.height(12.dp))
                } else {
                    Box(
                        Modifier.fillMaxWidth().height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (input == null) "No image selected" else "Loading preview...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                LabeledOptionChips("Aspect ratio") {
                    OptionChips(
                        options = AspectChoice.entries,
                        selected = aspect,
                        onSelect = { choice ->
                            aspect = choice
                            val bmp = previewBitmap
                            crop = if (choice.ratio == null || bmp == null) {
                                CropRect()
                            } else {
                                centeredRect(choice.ratio, bmp.width, bmp.height)
                            }
                        },
                        label = { it.label },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { crop = CropRect(); aspect = AspectChoice.FREE }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset crop")
                    }
                }
            }

            SectionCard("Rotate & mirror", subtitle = "Applied before the crop") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { rotation = (rotation + 270) % 360 }) {
                        Icon(Icons.Outlined.Rotate90DegreesCcw, contentDescription = "Rotate left")
                    }
                    OutlinedButton(onClick = { rotation = (rotation + 90) % 360 }) {
                        Icon(Icons.Outlined.Rotate90DegreesCw, contentDescription = "Rotate right")
                    }
                    OutlinedButton(onClick = { flipH = !flipH }) {
                        Icon(Icons.Outlined.Flip, contentDescription = "Mirror horizontally")
                        Spacer(Modifier.width(6.dp))
                        Text("H")
                    }
                    OutlinedButton(onClick = { flipV = !flipV }) {
                        Icon(Icons.Outlined.Flip, contentDescription = "Mirror vertically")
                        Spacer(Modifier.width(6.dp))
                        Text("V")
                    }
                }
                Spacer(Modifier.height(8.dp))
                InfoNote(
                    "Rotation $rotation degrees" +
                        (if (flipH) ", mirrored horizontally" else "") +
                        (if (flipV) ", mirrored vertically" else ""),
                )
            }

            SectionCard("Output") {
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
                    valueRange = 40f..100f,
                    valueLabel = "${quality.roundToInt()}%",
                )
            }
        },
        onRun = { context, inputs ->
            val file = inputs.first()
            report("Loading image", null)
            val decoded = ImageUtils.decode(context, file.uri)
            var working: Bitmap = decoded
            var croppedBitmap: Bitmap? = null
            try {
                report("Applying rotation", 0.4f)
                working = ImageUtils.orient(decoded, rotation.toFloat(), flipH, flipV)
                if (working !== decoded) decoded.recycle()

                report("Cropping", 0.7f)
                croppedBitmap = ImageUtils.cropFractional(
                    working,
                    crop.left,
                    crop.top,
                    crop.right,
                    crop.bottom,
                )
                report("Encoding", 0.9f)
                val resolved = format.resolve(file)
                val output = ImageBatch.single(
                    context = context,
                    bitmap = croppedBitmap,
                    name = "${FileUtils.baseName(file.name)} - cropped",
                    format = resolved,
                    quality = quality.roundToInt(),
                )
                ToolResult(
                    outputs = listOf(output),
                    note = "${croppedBitmap.width} x ${croppedBitmap.height} px  ·  " +
                        FileUtils.humanSize(output.size),
                )
            } finally {
                croppedBitmap?.let { if (it !== working && !it.isRecycled) it.recycle() }
                if (!working.isRecycled) working.recycle()
            }
        },
    )
}

/** Centres the largest rect with [ratio] (width / height) inside the image. */
private fun centeredRect(ratio: Float, imageWidth: Int, imageHeight: Int): CropRect {
    val imageRatio = imageWidth.toFloat() / imageHeight
    return if (ratio >= imageRatio) {
        // Limited by width.
        val h = imageRatio / ratio
        val top = (1f - h) / 2f
        CropRect(0f, top, 1f, top + h)
    } else {
        val w = ratio / imageRatio
        val left = (1f - w) / 2f
        CropRect(left, 0f, left + w, 1f)
    }
}

@Composable
private fun CropCanvas(
    bitmap: Bitmap,
    rect: CropRect,
    aspectRatio: Float?,
    onRectChange: (CropRect) -> Unit,
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var handle by remember { mutableStateOf(Handle.NONE) }
    val imageAspect = bitmap.width.toFloat() / bitmap.height

    val frameModifier = if (imageAspect >= 0.8f) {
        Modifier.fillMaxWidth().aspectRatio(imageAspect)
    } else {
        Modifier.height(360.dp).aspectRatio(imageAspect)
    }

    Box(Modifier.fillMaxWidth().heightIn(max = 420.dp), contentAlignment = Alignment.Center) {
        Box(
            frameModifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF101114))
                .onSizeChanged { boxSize = it }
                .pointerInput(bitmap, aspectRatio) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            handle = pickHandle(offset, rect, boxSize)
                        },
                        onDragEnd = { handle = Handle.NONE },
                        onDragCancel = { handle = Handle.NONE },
                        onDrag = { _, drag ->
                            if (boxSize.width == 0 || boxSize.height == 0) return@detectDragGestures
                            onRectChange(
                                updateRect(
                                    rect = rect,
                                    handle = handle,
                                    drag = drag,
                                    size = Size(boxSize.width.toFloat(), boxSize.height.toFloat()),
                                    aspectRatio = aspectRatio,
                                ),
                            )
                        },
                    )
                },
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Crop preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val l = rect.left * w
                val t = rect.top * h
                val r = rect.right * w
                val b = rect.bottom * h

                val shade = Color(0x99000000)
                drawRect(shade, topLeft = Offset(0f, 0f), size = Size(w, t))
                drawRect(shade, topLeft = Offset(0f, b), size = Size(w, h - b))
                drawRect(shade, topLeft = Offset(0f, t), size = Size(l, b - t))
                drawRect(shade, topLeft = Offset(r, t), size = Size(w - r, b - t))

                // Frame and rule-of-thirds guides.
                drawRect(
                    color = Color.White,
                    topLeft = Offset(l, t),
                    size = Size(r - l, b - t),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
                )
                val thin = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f)
                for (i in 1..2) {
                    val x = l + (r - l) * i / 3f
                    val y = t + (b - t) * i / 3f
                    drawLine(Color(0x66FFFFFF), Offset(x, t), Offset(x, b), strokeWidth = thin.width)
                    drawLine(Color(0x66FFFFFF), Offset(l, y), Offset(r, y), strokeWidth = thin.width)
                }
                // Corner handles.
                val handleLength = 28f
                val stroke = 6f
                listOf(
                    Offset(l, t) to listOf(Offset(handleLength, 0f), Offset(0f, handleLength)),
                    Offset(r, t) to listOf(Offset(-handleLength, 0f), Offset(0f, handleLength)),
                    Offset(l, b) to listOf(Offset(handleLength, 0f), Offset(0f, -handleLength)),
                    Offset(r, b) to listOf(Offset(-handleLength, 0f), Offset(0f, -handleLength)),
                ).forEach { (corner, arms) ->
                    arms.forEach { arm ->
                        drawLine(
                            Color.White,
                            corner,
                            Offset(corner.x + arm.x, corner.y + arm.y),
                            strokeWidth = stroke,
                        )
                    }
                }
            }
        }
    }
}

private fun pickHandle(offset: Offset, rect: CropRect, size: IntSize): Handle {
    if (size.width == 0 || size.height == 0) return Handle.NONE
    val w = size.width.toFloat()
    val h = size.height.toFloat()
    val corners = mapOf(
        Handle.TOP_LEFT to Offset(rect.left * w, rect.top * h),
        Handle.TOP_RIGHT to Offset(rect.right * w, rect.top * h),
        Handle.BOTTOM_LEFT to Offset(rect.left * w, rect.bottom * h),
        Handle.BOTTOM_RIGHT to Offset(rect.right * w, rect.bottom * h),
    )
    val nearest = corners.minByOrNull { (_, point) ->
        abs(point.x - offset.x) + abs(point.y - offset.y)
    }
    if (nearest != null) {
        val point = nearest.value
        if (abs(point.x - offset.x) < HANDLE_RADIUS_PX && abs(point.y - offset.y) < HANDLE_RADIUS_PX) {
            return nearest.key
        }
    }
    val inside = offset.x in (rect.left * w)..(rect.right * w) &&
        offset.y in (rect.top * h)..(rect.bottom * h)
    return if (inside) Handle.MOVE else Handle.NONE
}

private fun updateRect(
    rect: CropRect,
    handle: Handle,
    drag: Offset,
    size: Size,
    aspectRatio: Float?,
): CropRect {
    val dx = drag.x / size.width
    val dy = drag.y / size.height

    if (handle == Handle.MOVE) {
        val shiftX = dx.coerceIn(-rect.left, 1f - rect.right)
        val shiftY = dy.coerceIn(-rect.top, 1f - rect.bottom)
        return rect.copy(
            left = rect.left + shiftX,
            right = rect.right + shiftX,
            top = rect.top + shiftY,
            bottom = rect.bottom + shiftY,
        )
    }
    if (handle == Handle.NONE) return rect

    // Anchor is the corner diagonally opposite the one being dragged.
    val anchorX = if (handle == Handle.TOP_LEFT || handle == Handle.BOTTOM_LEFT) rect.right else rect.left
    val anchorY = if (handle == Handle.TOP_LEFT || handle == Handle.TOP_RIGHT) rect.bottom else rect.top
    val movingX = (if (handle == Handle.TOP_LEFT || handle == Handle.BOTTOM_LEFT) rect.left else rect.right) + dx
    val movingY = (if (handle == Handle.TOP_LEFT || handle == Handle.TOP_RIGHT) rect.top else rect.bottom) + dy

    val dirX = if (movingX < anchorX) -1f else 1f
    val dirY = if (movingY < anchorY) -1f else 1f

    var width = abs(movingX - anchorX)
    var height = abs(movingY - anchorY)

    if (aspectRatio != null) {
        // The preview box shares the image aspect, so px-space ratios map straight through.
        val boxRatio = size.width / size.height
        val normalizedRatio = aspectRatio / boxRatio
        if (width / normalizedRatio >= height) height = width / normalizedRatio else width = height * normalizedRatio
    }

    // Keep the rect inside the image and above the minimum size.
    val maxWidth = if (dirX < 0) anchorX else 1f - anchorX
    val maxHeight = if (dirY < 0) anchorY else 1f - anchorY
    if (width > maxWidth) {
        width = maxWidth
        if (aspectRatio != null) height = width / (aspectRatio / (size.width / size.height))
    }
    if (height > maxHeight) {
        height = maxHeight
        if (aspectRatio != null) width = height * (aspectRatio / (size.width / size.height))
    }
    width = width.coerceAtLeast(MIN_CROP)
    height = height.coerceAtLeast(MIN_CROP)

    val newLeft = if (dirX < 0) anchorX - width else anchorX
    val newRight = if (dirX < 0) anchorX else anchorX + width
    val newTop = if (dirY < 0) anchorY - height else anchorY
    val newBottom = if (dirY < 0) anchorY else anchorY + height

    return CropRect(
        left = newLeft.coerceIn(0f, 1f - MIN_CROP),
        top = newTop.coerceIn(0f, 1f - MIN_CROP),
        right = newRight.coerceIn(MIN_CROP, 1f),
        bottom = newBottom.coerceIn(MIN_CROP, 1f),
    )
}
