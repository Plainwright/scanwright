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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.plainwright.scan.model.Pt
import app.plainwright.scan.model.Quad
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** How much the magnifier enlarges the photo around the corner being dragged. */
private const val ZOOM = 2.5f

/**
 * The page photo with its four corners on top. Drag a round handle to move a corner; the part outside
 * the corners is dimmed, and a magnifier at the top shows the corner under your finger. [onChange] gets the
 * new corners, put back in order, when a drag ends.
 *
 * The photo sits [margin] inside the editor, but the whole editor takes touches, so a corner at the very
 * edge of the photo is as easy to grab as one in the middle.
 */
@Composable
fun CropEditor(
    photo: ImageBitmap,
    quad: Quad,
    description: String,
    onChange: (Quad) -> Unit,
    modifier: Modifier = Modifier,
    margin: Dp = 24.dp,
) {
    val accent = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val density = LocalDensity.current
    val grabRadius = with(density) { 40.dp.toPx() }
    val handleRadius = with(density) { 11.dp.toPx() }
    val lineWidth = with(density) { 2.dp.toPx() }
    val marginPx = with(density) { margin.toPx() }
    val loupeRadius = with(density) { 52.dp.toPx() }
    val loupeGap = with(density) { 8.dp.toPx() }
    // One state object for the editor's whole life, so the gesture code below always sees the current corners.
    val live = remember { mutableStateOf(quad) }
    val dragging = remember { mutableIntStateOf(-1) }
    LaunchedEffect(quad) { if (dragging.intValue < 0) live.value = quad }
    val currentOnChange by rememberUpdatedState(onChange)
    val currentQuad by rememberUpdatedState(quad)

    BoxWithConstraints(modifier.semantics { contentDescription = description }) {
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        val imageRect = remember(boxW, boxH, photo, marginPx) {
            val availW = (boxW - 2 * marginPx).coerceAtLeast(1f)
            val availH = (boxH - 2 * marginPx).coerceAtLeast(1f)
            val scale = min(availW / photo.width, availH / photo.height)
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
                detectDragGestures(
                    onDragStart = { start ->
                        val corners = live.value.corners.map(::toScreen)
                        val nearest = corners.indices.minBy { hypot(corners[it].x - start.x, corners[it].y - start.y) }
                        val d = hypot(corners[nearest].x - start.x, corners[nearest].y - start.y)
                        dragging.intValue = if (d <= grabRadius) nearest else -1
                    },
                    onDrag = { change, drag ->
                        val active = dragging.intValue
                        if (active >= 0) {
                            change.consume()
                            val p = live.value.corners[active]
                            live.value = live.value.moved(active, Pt(p.x + drag.x / imageRect.width, p.y + drag.y / imageRect.height))
                        }
                    },
                    onDragEnd = {
                        if (dragging.intValue >= 0) {
                            live.value = live.value.ordered()
                            currentOnChange(live.value)
                        }
                        dragging.intValue = -1
                    },
                    onDragCancel = {
                        dragging.intValue = -1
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
            val active = dragging.intValue
            if (active >= 0) {
                // At the top, on the side away from the finger.
                val at = points[active]
                val x = if (at.x < size.width / 2) size.width - loupeRadius - loupeGap else loupeRadius + loupeGap
                magnifier(photo, imageRect, outline, at, Offset(x, loupeRadius + loupeGap), loupeRadius, lineColor, lineWidth)
            }
        }
    }
}

/** A round window at [center] showing the photo around [at], enlarged, with a cross on the exact spot. */
private fun DrawScope.magnifier(
    photo: ImageBitmap,
    imageRect: Rect,
    outline: Path,
    at: Offset,
    center: Offset,
    radius: Float,
    lineColor: Color,
    lineWidth: Float,
) {
    val window = Path().apply { addOval(Rect(center, radius)) }
    clipPath(window) {
        drawCircle(Color.Black, radius = radius, center = center)
        withTransform({
            translate(center.x - at.x * ZOOM, center.y - at.y * ZOOM)
            scale(ZOOM, ZOOM, pivot = Offset.Zero)
        }) {
            drawImage(
                photo,
                dstOffset = IntOffset(imageRect.left.roundToInt(), imageRect.top.roundToInt()),
                dstSize = IntSize(imageRect.width.roundToInt(), imageRect.height.roundToInt()),
            )
            drawPath(outline, lineColor, style = Stroke(width = lineWidth / ZOOM))
        }
        val arm = radius * 0.25f
        drawLine(lineColor, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), lineWidth)
        drawLine(lineColor, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), lineWidth)
    }
    drawCircle(Color.White, radius = radius, center = center, style = Stroke(width = lineWidth * 1.5f))
}
