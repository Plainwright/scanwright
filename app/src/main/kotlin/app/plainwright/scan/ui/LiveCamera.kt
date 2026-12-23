package app.plainwright.scan.ui

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.plainwright.scan.R
import app.plainwright.scan.model.CameraFrame
import app.plainwright.scan.model.CodeContent
import app.plainwright.scan.model.PageFinder
import app.plainwright.scan.model.Quad
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

/** The picture's brightness bytes, all rows of them. */
private fun ImageProxy.luma(): ByteArray {
    val buffer = planes[0].buffer
    buffer.rewind()
    // The last row may stop at its last pixel instead of filling the whole stride.
    return ByteArray(maxOf(buffer.remaining(), planes[0].rowStride * height)).also { buffer.get(it, 0, buffer.remaining()) }
}

/** Finds the page in the live picture, a few times a second, on the thread it is given. [onPage] gets null when there is none. */
class PageLooker(private val onPage: (Quad?) -> Unit) : ImageAnalysis.Analyzer {
    private var last = 0L

    override fun analyze(image: ImageProxy) {
        image.use {
            val now = System.nanoTime() / 1_000_000
            // Often enough to follow a hand, seldom enough to keep the phone cool.
            if (now - last < 120) return
            last = now
            val quad = runCatching {
                val frame = CameraFrame.of(it.luma(), it.width, it.height, it.planes[0].rowStride, it.imageInfo.rotationDegrees, PageFinder.WORK_SIDE)
                PageFinder.find(frame.argb, frame.width, frame.height)
            }.getOrNull()
            onPage(quad)
        }
    }
}

/** Reads QR codes and barcodes in the live picture. All of it happens on the phone. */
class CodeLooker(private val onCode: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC, BarcodeFormat.EAN_13, BarcodeFormat.EAN_8,
                    BarcodeFormat.UPC_A, BarcodeFormat.UPC_E, BarcodeFormat.CODE_128, BarcodeFormat.CODE_39,
                ),
                DecodeHintType.TRY_HARDER to true,
            ),
        )
    }

    override fun analyze(image: ImageProxy) = image.use {
        val text = try {
            val source = PlanarYUVLuminanceSource(it.luma(), it.planes[0].rowStride, it.height, 0, 0, it.width, it.height, false)
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: NotFoundException) {
            null
        } catch (_: RuntimeException) {
            // An odd code can trip the reader; the next picture gets another try.
            null
        } finally {
            reader.reset()
        }
        if (!text.isNullOrBlank()) onCode(text)
    }
}

/** Draws [quad] over the camera picture, which is [aspect] wide for its height and shown whole. [strength] goes to 1 as the wait ends. */
@Composable
fun PageOutline(quad: Quad?, aspect: Float, color: Color, strength: Float, modifier: Modifier = Modifier, dim: Boolean = false) {
    Canvas(modifier) {
        val shown = if (size.width / size.height > aspect) Size(size.height * aspect, size.height) else Size(size.width, size.width / aspect)
        val origin = Offset((size.width - shown.width) / 2, (size.height - shown.height) / 2)
        val path = Path()
        quad?.corners?.forEachIndexed { i, p ->
            val x = origin.x + p.x * shown.width
            val y = origin.y + p.y * shown.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        if (quad == null) return@Canvas
        path.close()
        if (!dim) drawPath(path, color.copy(alpha = 0.12f + 0.25f * strength))
        drawPath(path, color, style = Stroke(width = (if (dim) 2.dp else 3.dp).toPx()))
    }
}

/** What a code says, and what can be done with it. Nothing opens by itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeSheet(content: CodeContent, onOpen: (String) -> Unit, onCopy: (String) -> Unit, onShare: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                when (content) {
                    is CodeContent.Web -> content.host
                    is CodeContent.Wifi -> stringResource(R.string.code_wifi, content.name)
                    else -> stringResource(R.string.code_says)
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            SelectionContainer {
                Text(
                    when (content) {
                        is CodeContent.Wifi ->
                            if (content.password.isEmpty()) stringResource(R.string.code_wifi_open) else stringResource(R.string.code_wifi_password, content.password)
                        else -> content.text
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (content is CodeContent.Web) {
                Text(
                    stringResource(R.string.code_web_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (content is CodeContent.Web || content is CodeContent.Other) {
                    Button(onClick = { onOpen(content.text) }) { Text(stringResource(R.string.open)) }
                }
                if (content is CodeContent.Wifi) {
                    if (content.password.isNotEmpty()) {
                        Button(onClick = { onCopy(content.password) }) { Text(stringResource(R.string.code_copy_password)) }
                    }
                } else {
                    OutlinedButton(onClick = { onCopy(content.text) }) { Text(stringResource(R.string.copy)) }
                    OutlinedButton(onClick = { onShare(content.text) }) { Text(stringResource(R.string.share)) }
                }
            }
        }
    }
}
