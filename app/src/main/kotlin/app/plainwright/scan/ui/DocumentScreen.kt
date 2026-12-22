package app.plainwright.scan.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plainwright.scan.R
import app.plainwright.scan.image.Images
import app.plainwright.scan.model.Naming
import app.plainwright.scan.model.pageNumbers
import kotlinx.coroutines.launch

/**
 * One saved scan: its pages one under another, each with a Text button for the text read on it,
 * and Share, Save PDF, Rename and Delete along the bottom.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScreen(
    id: String,
    vm: DocumentsViewModel,
    onBack: () -> Unit,
    onTrashed: (String) -> Unit,
    /** The phone's Back. The same as [onBack], except for a scan just made from another app's photos. */
    onSystemBack: () -> Unit = onBack,
    /** More pages for this scan, with the camera (true) or from photos already taken. */
    onAddPages: (camera: Boolean) -> Unit = {},
    onArrange: () -> Unit = {},
) {
    BackHandler(onBack = onSystemBack)
    val flow = remember(id) { vm.observe(id) }
    val doc by flow.collectAsStateWithLifecycle(null)
    var loaded by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var choosingShare by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    /** The page whose text is open, as it is shown, counted from 1, or 0 for none. */
    var textPage by rememberSaveable { mutableIntStateOf(0) }
    val textFlow = remember(id) { vm.observeText(id) }
    val pageTexts by textFlow.collectAsStateWithLifecycle(emptyList())
    val textUnavailable by vm.textUnavailable.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current

    LaunchedEffect(doc) {
        if (doc != null) loaded = true
        // Gone, or moved to the Trash elsewhere.
        if (loaded && (doc == null || doc?.deletedAt != null)) onBack()
    }

    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val d = doc
        if (uri != null && d != null) {
            scope.launch {
                working = true
                val ok = vm.savePdf(d, uri)
                working = false
                snackbar.showSnackbar(resources.getString(if (ok) R.string.pdf_saved else R.string.pdf_save_failed))
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = {
                    val d = doc
                    if (d != null) {
                        Column {
                            Text(d.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                pluralStringResource(R.plurals.pages_and_date, d.pageCount, d.pageCount, Naming.day(d.createdAt)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    val d = doc
                    Box {
                        IconButton(onClick = { adding = true }, enabled = d != null) {
                            Icon(Icons.Outlined.AddAPhoto, contentDescription = stringResource(R.string.add_pages))
                        }
                        DropdownMenu(expanded = adding, onDismissRequest = { adding = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.add_with_camera)) },
                                leadingIcon = { Icon(Icons.Outlined.CameraAlt, contentDescription = null) },
                                onClick = {
                                    adding = false
                                    onAddPages(true)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.add_photos)) },
                                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                                onClick = {
                                    adding = false
                                    onAddPages(false)
                                },
                            )
                        }
                    }
                    if (d != null && d.pageCount > 1) {
                        IconButton(onClick = onArrange) {
                            Icon(Icons.Outlined.GridView, contentDescription = stringResource(R.string.arrange_pages))
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 2.dp) {
                // An equal share each, so with large text on a narrow phone no button is squeezed out.
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp)) {
                    val d = doc
                    val share = Modifier.weight(1f)
                    ToolButton(Icons.Outlined.Share, stringResource(R.string.share), modifier = share, enabled = d != null && !working, onClick = {
                        if (d != null) choosingShare = true
                    })
                    ToolButton(Icons.Outlined.PictureAsPdf, stringResource(R.string.save_pdf), modifier = share, enabled = d != null && !working, onClick = {
                        if (d != null) savePdf.launch(Naming.pdfFileName(d.name))
                    })
                    ToolButton(
                        Icons.Outlined.DriveFileRenameOutline,
                        stringResource(R.string.rename),
                        modifier = share,
                        enabled = d != null,
                        onClick = { renaming = true },
                    )
                    ToolButton(Icons.Outlined.Delete, stringResource(R.string.delete), modifier = share, enabled = d != null, tint = MaterialTheme.colorScheme.error, onClick = {
                        if (d != null) {
                            vm.moveToTrash(d.id)
                            onTrashed(d.id)
                        }
                    })
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val d = doc
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (d != null) {
                val pages = remember(d.id, d.pageCount, d.pageOrder) { vm.store.pages(d) }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    itemsIndexed(pages, key = { _, f -> f.path }) { i, file ->
                        val picture by rememberFileBitmap(file, Images.PREVIEW_SIDE)
                        // On a tablet a page as wide as the screen would be far taller than it; keep it readable.
                        Column(Modifier.widthIn(max = 640.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                                val bmp = picture
                                if (bmp != null) {
                                    Image(
                                        bmp,
                                        contentDescription = stringResource(R.string.page_n_of_m, i + 1, pages.size),
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height),
                                    )
                                } else {
                                    Box(Modifier.fillMaxWidth().aspectRatio(0.707f))
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${i + 1}",
                                    // The page picture above already says "Page 1 of 3".
                                    modifier = Modifier.weight(1f).padding(start = 4.dp).clearAndSetSemantics {},
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(
                                    onClick = { textPage = i + 1 },
                                    modifier = Modifier.semantics {
                                        contentDescription = resources.getString(R.string.page_text_of_n, i + 1)
                                    },
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.Notes, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(stringResource(R.string.page_text), modifier = Modifier.padding(start = 6.dp))
                                }
                            }
                        }
                    }
                }
            }
            if (working) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }

    val d = doc
    if (renaming && d != null) {
        RenameDialog(
            current = d.name,
            onRename = {
                vm.rename(d.id, it)
                renaming = false
            },
            onDismiss = { renaming = false },
        )
    }

    if (textPage > 0 && d != null) {
        PageTextDialog(
            page = textPage,
            pageCount = d.pageCount,
            text = d.pageNumbers.getOrNull(textPage - 1)?.let { number -> pageTexts.firstOrNull { it.page == number } }?.text,
            unavailable = textUnavailable,
            onCopy = { text ->
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText(resources.getString(R.string.page_n_of_m, textPage, d.pageCount), text))
                textPage = 0
                // Android 13 and newer show their own note when something is copied.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    scope.launch { snackbar.showSnackbar(resources.getString(R.string.text_copied)) }
                }
            },
            onDismiss = { textPage = 0 },
        )
    }

    if (choosingShare && d != null) {
        ShareChoiceDialog(
            pageCount = d.pageCount,
            onChoose = { how ->
                choosingShare = false
                scope.launch {
                    working = true
                    val ok = shareScans(context, vm, listOf(d), how)
                    working = false
                    if (!ok) snackbar.showSnackbar(resources.getString(R.string.share_failed))
                }
            },
            onDismiss = { choosingShare = false },
        )
    }
}

/**
 * The text read on one page, to read, select or copy. [text] is null while the page hasn't been read yet, and empty
 * when no text was found on it.
 */
@Composable
private fun PageTextDialog(
    page: Int,
    pageCount: Int,
    text: String?,
    unavailable: Boolean,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.page_text_title, page, pageCount)) },
        text = {
            when {
                text == null && unavailable -> Text(stringResource(R.string.text_unavailable))
                text == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.text_reading), modifier = Modifier.padding(start = 16.dp))
                }
                text.isBlank() -> Text(stringResource(R.string.text_none))
                else -> SelectionContainer {
                    Text(text, modifier = Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            if (!text.isNullOrBlank()) {
                TextButton(onClick = { onCopy(text) }) { Text(stringResource(R.string.copy_text)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}
