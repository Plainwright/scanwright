package app.plainwright.scan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.plainwright.scan.model.Pt
import app.plainwright.scan.model.Quad
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The page photo with its four corners on top. Drag a round handle to move a corner; the part outside
 * the corners is dimmed. [onChange] gets the new corners, put back in order, when a drag ends.
 */
@Composable
fun CropEditor(
    photo: ImageBitmap,
    quad: Quad,
    description: String,
    onChange: (Quad) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val density = LocalDensity.current
    val grabRadius = with(density) { 40.dp.toPx() }
    val handleRadius = with(density) { 11.dp.toPx() }
    val lineWidth = with(density) { 2.dp.toPx() }
    // One state object for the editor's whole life, so the gesture code below always sees the current corners.
    val live = remember { mutableStateOf(quad) }
    val dragging = remember { mutableStateOf(false) }
    LaunchedEffect(quad) { if (!dragging.value) live.value = quad }
    val currentOnChange by rememberUpdatedState(onChange)
    val currentQuad by rememberUpdatedState(quad)

    BoxWithConstraints(modifier.semantics { contentDescription = description }) {
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        val scale = min(boxW / photo.width, boxH / photo.height)
        val imageRect = remember(boxW, boxH, photo) {
            val w = photo.width * scale
            val h = photo.height * scale
            Rect(Offset((boxW - w) / 2, (boxH - h) / 2), androidx.compose.ui.geometry.Size(w, h))
        }
        fun toScreen(p: Pt) = Offset(imageRect.left + p.x * imageRect.width, imageRect.top + p.y * imageRect.height)

        Image(
            photo,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .offset { IntOffset(imageRect.left.roundToInt(), imageRect.top.roundToInt()) }
                .size(with(density) { imageRect.width.toDp() }, with(density) { imageRect.height.toDp() }),
        )
        Canvas(
            Modifier.fillMaxSize().pointerInput(imageRect) {
                var active = -1
                detectDragGestures(
                    onDragStart = { start ->
                        val corners = live.value.corners.map(::toScreen)
                        val nearest = corners.indices.minBy { hypot(corners[it].x - start.x, corners[it].y - start.y) }
                        val d = hypot(corners[nearest].x - start.x, corners[nearest].y - start.y)
                        active = if (d <= grabRadius) nearest else -1
                        dragging.value = active >= 0
                    },
                    onDrag = { change, drag ->
                        if (active >= 0) {
                            change.consume()
                            val p = live.value.corners[active]
                            live.value = live.value.moved(active, Pt(p.x + drag.x / imageRect.width, p.y + drag.y / imageRect.height))
                        }
                    },
                    onDragEnd = {
                        if (active >= 0) {
                            live.value = live.value.ordered()
                            currentOnChange(live.value)
                        }
                        active = -1
                        dragging.value = false
                    },
                    onDragCancel = {
                        active = -1
                        dragging.value = false
                        live.value = currentQuad
                    },
                )
            },
        ) {
            val shown = live.value
            val points = shown.corners.map(::toScreen)
            val outline = Path().apply {
                moveTo(points[0].x, points[0].y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
                close()
            }
            val shade = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(imageRect)
                addPath(outline)
            }
            drawPath(shade, Color.Black.copy(alpha = 0.45f))
            val lineColor = if (shown.isConvex()) accent else error
            drawPath(outline, lineColor, style = Stroke(width = lineWidth))
            points.forEach {
                drawCircle(Color.White, radius = handleRadius, center = it)
                drawCircle(lineColor, radius = handleRadius, center = it, style = Stroke(width = lineWidth * 1.5f))
            }
        }
    }
}
