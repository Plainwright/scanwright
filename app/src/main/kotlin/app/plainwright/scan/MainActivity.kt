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
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.plainwright.common.about.AboutPlainwrightScreen
import app.plainwright.common.theme.PlainwrightColors
import app.plainwright.common.theme.PlainwrightTheme
import app.plainwright.scan.ui.BusyDialog
import app.plainwright.scan.ui.CameraScreen
import app.plainwright.scan.ui.DocumentScreen
import app.plainwright.scan.ui.DocumentsViewModel
import app.plainwright.scan.ui.HomeMessage
import app.plainwright.scan.ui.HomeScreen
import app.plainwright.scan.ui.ReviewScreen
import app.plainwright.scan.ui.ScanViewModel
import app.plainwright.scan.ui.TrashScreen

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
                val pages by scan.pages.collectAsStateWithLifecycle()
                val pending by scan.pending.collectAsStateWithLifecycle()
                val importing by scan.importing.collectAsStateWithLifecycle()
                val importSkipped by scan.importSkipped.collectAsStateWithLifecycle()

                // A scan in progress lives only while the app runs; after a restart, or an import where no photo
                // could be opened, there is nothing to review. The check reads the view model itself, not the
                // values above: an import that has only just started must count already.
                LaunchedEffect(route, pages.isEmpty(), pending, importing) {
                    if (route == Routes.REVIEW && scan.pages.value.isEmpty() && scan.pending.value == 0 && !scan.importing.value) {
                        route = Routes.HOME
                    }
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
                    scan.showNextPage()
                    val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) route = Routes.CAMERA else askCamera.launch(Manifest.permission.CAMERA)
                }

                // The system photo picker: no storage permission needed.
                val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_IMPORT)) { uris ->
                    if (uris.isNotEmpty()) {
                        scan.import(uris)
                        route = Routes.REVIEW
                    }
                }
                LaunchedEffect(importSkipped) {
                    if (importSkipped > 0) {
                        val text = resources.getQuantityString(R.plurals.import_skipped, importSkipped, importSkipped)
                        Toast.makeText(this@MainActivity, text, Toast.LENGTH_LONG).show()
                        scan.importNoticeShown()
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
                        onDiscarded = { if (!scan.importing.value) route = Routes.HOME },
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

                if (importing) BusyDialog(stringResource(R.string.adding_photos))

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
