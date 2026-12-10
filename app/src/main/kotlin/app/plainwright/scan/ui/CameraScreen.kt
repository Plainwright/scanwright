package app.plainwright.scan.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Grid3x3
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.selected
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plainwright.scan.R
import kotlinx.coroutines.launch

private val flashModes = listOf(ImageCapture.FLASH_MODE_OFF, ImageCapture.FLASH_MODE_AUTO, ImageCapture.FLASH_MODE_ON)

/**
 * The camera, filling the screen. A big round shutter at the bottom centre takes one page after another;
 * the counter at the bottom right shows how many pages there are and opens the review.
 */
@Composable
fun CameraScreen(
    vm: ScanViewModel,
    onClose: () -> Unit,
    onReview: () -> Unit,
    onImport: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val pages by vm.pages.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val retakeIndex by vm.retakeIndex.collectAsStateWithLifecycle()
    val count = pages.size + pending
    val batch by vm.batch.collectAsStateWithLifecycle()
    val grid by vm.grid.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }

    var flash by rememberSaveable { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var hasFlash by remember { mutableStateOf(false) }
    var cameraFailed by remember { mutableStateOf(false) }
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    val blink = remember { Animatable(0f) }

    val previewView = remember {
        PreviewView(context).apply {
            // Show the whole photo, so what you see is what gets saved.
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val fourByThree = remember {
        ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
    }
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(fourByThree)
            .build()
    }
    LaunchedEffect(flash) { capture.flashMode = flash }

    DisposableEffect(lifecycleOwner) {
        var provider: ProcessCameraProvider? = null
        val job = scope.launch {
            try {
                val p = ProcessCameraProvider.awaitInstance(context)
                provider = p
                val preview = Preview.Builder().setResolutionSelector(fourByThree).build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                p.unbindAll()
                val camera = p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                hasFlash = camera.cameraInfo.hasFlashUnit()
                cameraFailed = false
            } catch (e: Exception) {
                cameraFailed = true
            }
        }
        onDispose {
            job.cancel()
            provider?.unbindAll()
        }
    }

    fun leave() {
        when {
            retakeIndex != null -> {
                vm.startRetake(null)
                onReview()
            }
            count > 0 -> askDiscard = true
            else -> onClose()
        }
    }
    BackHandler { leave() }

    fun shoot() {
        scope.launch {
            blink.snapTo(0.8f)
            blink.animateTo(0f, tween(220))
        }
        // Single: straight to the corners after each photo. Batch: keep the camera open.
        val goToReview = retakeIndex != null || !batch
        capture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    vm.addCapture(image)
                    if (goToReview) onReview()
                }

                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(context, R.string.photo_failed, Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            // Top bar: close on the left; flash and more options on the right.
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { leave() }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), tint = Color.White)
                }
                Text(
                    text = retakeIndex?.let { stringResource(R.string.retake_page_n, it + 1) } ?: "",
                    modifier = Modifier.weight(1f),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold,
                )
                if (hasFlash) {
                    val (icon, label) = when (flash) {
                        ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn to R.string.flash_on
                        ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto to R.string.flash_auto
                        else -> Icons.Filled.FlashOff to R.string.flash_off
                    }
                    IconButton(onClick = { flash = flashModes[(flashModes.indexOf(flash) + 1) % flashModes.size] }) {
                        Icon(icon, contentDescription = stringResource(label), tint = Color.White)
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.camera_options), tint = Color.White)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.grid_lines)) },
                            leadingIcon = { Icon(Icons.Outlined.Grid3x3, contentDescription = null) },
                            trailingIcon = { Switch(checked = grid, onCheckedChange = null) },
                            onClick = { vm.setGrid(!grid) },
                        )
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                if (grid) GridLines(Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = blink.value)))
                if (cameraFailed) {
                    Text(
                        stringResource(R.string.camera_failed),
                        modifier = Modifier.padding(32.dp),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            if (retakeIndex == null) {
                SingleBatchSwitch(
                    batch = batch,
                    onChange = vm::setBatch,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp),
                )
            }

            // Bottom bar: import on the left, shutter in the middle, pages on the right.
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.size(width = 80.dp, height = 64.dp), contentAlignment = Alignment.Center) {
                    if (retakeIndex == null) {
                        ToolButton(Icons.Outlined.PhotoLibrary, stringResource(R.string.import_short), onImport, tint = Color.White)
                    }
                }
                Shutter(enabled = !cameraFailed, onClick = { shoot() })
                Box(Modifier.size(width = 80.dp, height = 64.dp), contentAlignment = Alignment.Center) {
                    if (count > 0 && retakeIndex == null) PagesButton(vm, pages.lastOrNull(), count, onReview)
                }
            }
        }
    }

    if (askDiscard) {
        DiscardDialog(
            pages = count,
            onDiscard = {
                askDiscard = false
                vm.discard()
                onClose()
            },
            onKeep = { askDiscard = false },
        )
    }
}

@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.take_photo)
    Box(
        modifier = Modifier
            .size(80.dp)
            .border(4.dp, MaterialTheme.colorScheme.primary, CircleShape)
            .padding(7.dp)
            .clip(CircleShape)
            .background(if (enabled) Color.White else Color.Gray)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
    )
}

/** The last page taken, with the number of pages on top. Tapping it opens the review. */
@Composable
private fun PagesButton(vm: ScanViewModel, last: DraftPage?, count: Int, onClick: () -> Unit) {
    val picture: ImageBitmap? by produceState<ImageBitmap?>(null, last) {
        value = last?.let { vm.result(it)?.asImageBitmap() }
    }
    val label = stringResource(R.string.review_pages, count)
    Box(
        modifier = Modifier
            .size(60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        Surface(
            modifier = Modifier.size(52.dp).align(Alignment.BottomStart),
            shape = RoundedCornerShape(8.dp),
            color = Color.DarkGray,
            border = androidx.compose.foundation.BorderStroke(2.dp, Color.White),
        ) {
            val bmp = picture
            if (bmp != null) {
                Image(bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                }
            }
        }
        Surface(
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Text(
                "$count",
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Single or Batch, a small two-part switch just above the shutter. */
@Composable
private fun SingleBatchSwitch(batch: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), contentColor = Color.White) {
        Row(Modifier.padding(3.dp)) {
            listOf(false to R.string.single, true to R.string.batch).forEach { (value, label) ->
                val chosen = batch == value
                Surface(
                    onClick = { onChange(value) },
                    shape = CircleShape,
                    color = if (chosen) Color.White.copy(alpha = 0.25f) else Color.Transparent,
                    contentColor = Color.White,
                    modifier = Modifier.semantics { selected = chosen },
                ) {
                    Text(
                        stringResource(label),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** Lines dividing the picture into thirds, to help line the page up straight. */
@Composable
private fun GridLines(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val c = Color.White.copy(alpha = 0.5f)
        val w = 1.dp.toPx()
        for (i in 1..2) {
            drawLine(c, Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), w)
            drawLine(c, Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), w)
        }
    }
}
