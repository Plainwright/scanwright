package app.plainwright.scan

import android.Manifest
import android.content.ActivityNotFoundException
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
import app.plainwright.scan.ui.ArrangePagesScreen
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

/** Where the app is: the list, the camera, the review of a new scan, one saved scan ("doc/<id>"), arranging its pages ("pages/<id>"), the Trash or About. */
private object Routes {
    const val HOME = "home"
    const val CAMERA = "camera"
    const val REVIEW = "review"
    const val TRASH = "trash"
    const val ABOUT = "about"
    fun doc(id: String) = "doc/$id"
    fun pages(id: String) = "pages/$id"
}

/** Most photos one import may add; well under what the system photo picker allows. */
private const val MAX_IMPORT = 30

class MainActivity : ComponentActivity() {
    /** What the widget, an app shortcut or another app's Share asked for, until the screen has acted on it. */
    private var request by mutableStateOf<LaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A tap on the app icon while ScanWright is already open shows the open window, not a second one on top.
        if (!isTaskRoot && LaunchRequest.isPlainLaunch(intent)) {
            finish()
            return
        }
        // Reopened from Recents, Android hands back the intent the window first opened with. The widget tap or the
        // shared photos it carried were handled then, so they aren't acted on again.
        val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromRecents) request = LaunchRequest.from(intent)
        enableEdgeToEdge()
        setContent {
            PlainwrightTheme(accent = ScanTeal, onAccent = PlainwrightColors.Ink) {
                val documents: DocumentsViewModel = viewModel()
                val scan: ScanViewModel = viewModel()
                // Photos shared from another app open straight on the review, without the list showing first.
                var route by rememberSaveable { mutableStateOf(if (request is LaunchRequest.Photos) Routes.REVIEW else Routes.HOME) }
                // Opened by another app's Share: Back goes back to that app once the scan is saved or thrown away.
                val openedByShare by rememberSaveable { mutableStateOf(request is LaunchRequest.Photos) }
                var message by remember { mutableStateOf<HomeMessage?>(null) }
                var cameraRefused by rememberSaveable { mutableStateOf(false) }
                val pages by scan.pages.collectAsStateWithLifecycle()
                val pending by scan.pending.collectAsStateWithLifecycle()
                val importing by scan.importing.collectAsStateWithLifecycle()
                val importSkipped by scan.importSkipped.collectAsStateWithLifecycle()

                /** The saved scan more pages are being added to, or null while making a new scan. */
                var addingTo by rememberSaveable { mutableStateOf<String?>(null) }
                /** The folder that was open when a new scan was started; it goes in there. */
                var scanFolder by rememberSaveable { mutableStateOf<String?>(null) }
                LaunchedEffect(addingTo, scanFolder) { scan.saveInto(addingTo, scanFolder) }

                // Back to the list, to the scan pages were being added to, or, for photos shared from another app,
                // back to that app.
                fun leave() {
                    val back = addingTo
                    addingTo = null
                    when {
                        back != null -> route = Routes.doc(back)
                        openedByShare -> finish()
                        else -> route = Routes.HOME
                    }
                }
                // A scan in progress lives only while the app runs; after a restart, or an import where no photo
                // could be opened, there is nothing to review. The check reads the view model itself, not the
                // values above: an import that has only just started must count already. A request not yet acted
                // on (photos shared from another app) is about to fill the review, so it waits for that.
                LaunchedEffect(route, pages.isEmpty(), pending, importing) {
                    if (route == Routes.REVIEW && request == null && scan.pages.value.isEmpty() && scan.pending.value == 0 &&
                        !scan.importing.value
                    ) {
                        leave()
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
                    } else if (route != Routes.REVIEW && route != Routes.CAMERA) {
                        // Nothing picked, so nothing is being added to a scan any more.
                        addingTo = null
                    }
                }
                LaunchedEffect(importSkipped) {
                    if (importSkipped > 0) {
                        val text = resources.getQuantityString(R.plurals.import_skipped, importSkipped, importSkipped)
                        Toast.makeText(this@MainActivity, text, Toast.LENGTH_LONG).show()
                        scan.importNoticeShown()
                    }
                }
                val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) {
                        scan.importPdf(uri)
                        route = Routes.REVIEW
                    }
                }
                val pdfProblem by scan.pdfProblem.collectAsStateWithLifecycle()
                LaunchedEffect(pdfProblem) {
                    val problem = pdfProblem ?: return@LaunchedEffect
                    val text = if (problem == ScanViewModel.PdfProblem.LOCKED) R.string.pdf_locked else R.string.pdf_unreadable
                    Toast.makeText(this@MainActivity, text, Toast.LENGTH_LONG).show()
                    scan.pdfProblemShown()
                }
                fun import() = pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

                LaunchedEffect(request) {
                    val r = request ?: return@LaunchedEffect
                    // A scan started from outside is a new one, unless pages are waiting to be added somewhere already.
                    if (scan.pages.value.isEmpty()) {
                        addingTo = null
                        scanFolder = null
                    }
                    when (r) {
                        LaunchRequest.Scan -> {
                            scan.startRetake(null)
                            startScan()
                        }
                        LaunchRequest.Import -> import()
                        is LaunchRequest.Photos -> {
                            if (r.uris.size > MAX_IMPORT) {
                                val text = resources.getQuantityString(R.plurals.shared_too_many, MAX_IMPORT, MAX_IMPORT)
                                Toast.makeText(this@MainActivity, text, Toast.LENGTH_LONG).show()
                            }
                            scan.import(r.uris.take(MAX_IMPORT))
                            route = Routes.REVIEW
                        }
                    }
                    request = null
                }

                when {
                    route == Routes.CAMERA -> CameraScreen(
                        vm = scan,
                        onClose = { leave() },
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
                        onSaved = { id ->
                            addingTo = null
                            route = Routes.doc(id)
                        },
                        onDiscarded = { if (!scan.importing.value) leave() },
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
                    route.startsWith("pages/") -> {
                        val id = route.removePrefix("pages/")
                        ArrangePagesScreen(id = id, vm = documents, onDone = { route = Routes.doc(id) })
                    }
                    route.startsWith("doc/") -> DocumentScreen(
                        id = route.removePrefix("doc/"),
                        vm = documents,
                        onBack = { route = Routes.HOME },
                        onSystemBack = { leave() },
                        onAddPages = { camera ->
                            addingTo = route.removePrefix("doc/")
                            if (camera) startScan() else import()
                        },
                        onArrange = { route = Routes.pages(route.removePrefix("doc/")) },
                        onTrashed = { id ->
                            message = HomeMessage(id)
                            route = Routes.HOME
                        },
                    )
                    else -> HomeScreen(
                        vm = documents,
                        message = message,
                        onMessageShown = { message = null },
                        onScan = {
                            addingTo = null
                            scanFolder = documents.folder.value
                            startScan()
                        },
                        onImport = {
                            addingTo = null
                            scanFolder = documents.folder.value
                            import()
                        },
                        onImportPdf = {
                            addingTo = null
                            scanFolder = documents.folder.value
                            try {
                                pickPdf.launch(arrayOf("application/pdf"))
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(this@MainActivity, R.string.pdf_no_picker, Toast.LENGTH_LONG).show()
                            }
                        },
                        onOpen = { doc -> route = Routes.doc(doc.id) },
                        onTrash = { route = Routes.TRASH },
                        onAbout = { route = Routes.ABOUT },
                    )
                }

                if (importing) BusyDialog(stringResource(R.string.adding_pages))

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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        LaunchRequest.from(intent)?.let { request = it }
    }
}
