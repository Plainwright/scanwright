package app.plainwright.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import app.plainwright.common.about.AboutPlainwrightScreen
import app.plainwright.common.theme.PlainwrightColors
import app.plainwright.common.theme.PlainwrightTheme
import app.plainwright.scan.ui.CameraScreen
import app.plainwright.scan.ui.DocumentScreen
import app.plainwright.scan.ui.DocumentsViewModel
import app.plainwright.scan.ui.HomeMessage
import app.plainwright.scan.ui.HomeScreen
import app.plainwright.scan.ui.ReviewScreen
import app.plainwright.scan.ui.ScanViewModel
import app.plainwright.scan.ui.TrashScreen
import kotlinx.coroutines.launch

/** ScanWright's colour: teal, with ink text on top of it. */
val ScanTeal = Color(0xFF0D9488)

/** Where the app is: the list, the camera, the review of a new scan, one saved scan ("doc/<id>"), the Trash or About. */
private object Routes {
    const val HOME = "home"
    const val CAMERA = "camera"
    const val REVIEW = "review"
    const val TRASH = "trash"
    const val ABOUT = "about"
    fun doc(id: String) = "doc/$id"
}

/** Most photos one import may add; well under what the system photo picker allows. */
private const val MAX_IMPORT = 30

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PlainwrightTheme(accent = ScanTeal, onAccent = PlainwrightColors.Ink) {
                val documents: DocumentsViewModel = viewModel()
                val scan: ScanViewModel = viewModel()
                var route by rememberSaveable { mutableStateOf(Routes.HOME) }
                var message by remember { mutableStateOf<HomeMessage?>(null) }
                var cameraRefused by rememberSaveable { mutableStateOf(false) }
                var importing by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()

                // A scan in progress lives only while the app runs; after a restart there is nothing to review.
                if ((route == Routes.REVIEW) && scan.pages.value.isEmpty() && scan.pending.value == 0 && !importing) {
                    route = Routes.HOME
                }

                val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) {
                        route = Routes.CAMERA
                    } else {
                        scan.startRetake(null)
                        cameraRefused = true
                    }
                }
                fun startScan() {
                    val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) route = Routes.CAMERA else askCamera.launch(Manifest.permission.CAMERA)
                }

                // The system photo picker: no storage permission needed.
                val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_IMPORT)) { uris ->
                    if (uris.isNotEmpty()) {
                        importing = true
                        route = Routes.REVIEW
                        scope.launch {
                            scan.import(uris)
                            importing = false
                        }
                    }
                }
                fun import() = pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

                when {
                    route == Routes.CAMERA -> CameraScreen(
                        vm = scan,
                        onClose = { route = Routes.HOME },
                        onReview = { route = Routes.REVIEW },
                        onImport = { import() },
                    )
                    route == Routes.REVIEW -> ReviewScreen(
                        vm = scan,
                        onAddPage = { startScan() },
                        onRetake = { index ->
                            scan.startRetake(index)
                            startScan()
                        },
                        onSaved = { id -> route = Routes.doc(id) },
                        onDiscarded = { if (!importing) route = Routes.HOME },
                    )
                    route == Routes.TRASH -> TrashScreen(vm = documents, onBack = { route = Routes.HOME })
                    route == Routes.ABOUT -> {
                        BackHandler { route = Routes.HOME }
                        AboutPlainwrightScreen(
                            appName = getString(R.string.app_name),
                            versionName = BuildConfig.VERSION_NAME,
                            repo = "scanwright",
                            onBack = { route = Routes.HOME },
                        )
                    }
                    route.startsWith("doc/") -> DocumentScreen(
                        id = route.removePrefix("doc/"),
                        vm = documents,
                        onBack = { route = Routes.HOME },
                        onTrashed = { id ->
                            message = HomeMessage(id)
                            route = Routes.HOME
                        },
                    )
                    else -> HomeScreen(
                        vm = documents,
                        message = message,
                        onMessageShown = { message = null },
                        onScan = { startScan() },
                        onImport = { import() },
                        onOpen = { doc -> route = Routes.doc(doc.id) },
                        onTrash = { route = Routes.TRASH },
                        onAbout = { route = Routes.ABOUT },
                    )
                }

                if (importing) {
                    Dialog(onDismissRequest = {}) {
                        Surface(shape = RoundedCornerShape(16.dp)) {
                            Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(28.dp))
                                Text(stringResource(R.string.adding_photos), modifier = Modifier.padding(start = 16.dp))
                            }
                        }
                    }
                }

                if (cameraRefused) {
                    AlertDialog(
                        onDismissRequest = { cameraRefused = false },
                        title = { Text(stringResource(R.string.camera_refused_title)) },
                        text = { Text(stringResource(R.string.camera_refused_body)) },
                        confirmButton = {
                            TextButton(onClick = {
                                cameraRefused = false
                                startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
                                )
                            }) { Text(stringResource(R.string.open_settings)) }
                        },
                        dismissButton = {
                            Row {
                                TextButton(onClick = {
                                    cameraRefused = false
                                    import()
                                }) { Text(stringResource(R.string.import_photos)) }
                                TextButton(onClick = { cameraRefused = false }) { Text(stringResource(R.string.not_now)) }
                            }
                        },
                    )
                }
            }
        }
    }
}
