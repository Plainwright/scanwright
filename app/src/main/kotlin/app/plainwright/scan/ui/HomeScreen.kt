package app.plainwright.scan.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plainwright.scan.R
import app.plainwright.scan.data.ScanDocument
import app.plainwright.scan.image.Images
import app.plainwright.scan.model.Naming
import kotlinx.coroutines.launch

/** Something the scans list announces once: a scan moved to the Trash, with Undo. */
data class HomeMessage(val trashedId: String)

/** The scans list, newest first, with the big round camera button at the bottom centre. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: DocumentsViewModel,
    message: HomeMessage?,
    onMessageShown: () -> Unit,
    onScan: () -> Unit,
    onImport: () -> Unit,
    onOpen: (ScanDocument) -> Unit,
    onTrash: () -> Unit,
    onAbout: () -> Unit,
) {
    val documents by vm.documents.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun announceTrash(id: String) {
        scope.launch {
            val result = snackbar.showSnackbar(
                context.getString(R.string.moved_to_trash),
                context.getString(R.string.undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) vm.restore(id)
        }
    }

    LaunchedEffect(message) {
        if (message != null) {
            announceTrash(message.trashedId)
            onMessageShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.ExtraBold) },
                actions = {
                    IconButton(onClick = onImport) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = stringResource(R.string.import_photos))
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.trash)) },
                                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onTrash()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.about_app)) },
                                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onAbout()
                                },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onScan,
                shape = CircleShape,
                modifier = Modifier.size(76.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = stringResource(R.string.new_scan), modifier = Modifier.size(34.dp))
            }
        },
        floatingActionButtonPosition = FabPosition.Center,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = documents
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(padding))
            list.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState(stringResource(R.string.empty_title), stringResource(R.string.empty_body))
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = "count") {
                    Text(
                        pluralStringResource(R.plurals.scans_count, list.size, list.size).uppercase(),
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(list, key = { it.id }) { doc ->
                    DocumentRow(
                        vm = vm,
                        doc = doc,
                        onClick = { onOpen(doc) },
                        modifier = Modifier.animateItem(),
                    ) {
                        RowAction(Icons.Outlined.Share, stringResource(R.string.share_pdf)) {
                            scope.launch { runCatching { vm.pdfForSharing(doc) }.onSuccess { sharePdf(context, it, doc.name) } }
                        }
                        RowAction(Icons.Outlined.DriveFileRenameOutline, stringResource(R.string.rename)) { renaming = doc.id }
                        RowAction(Icons.Outlined.Delete, stringResource(R.string.move_to_trash)) {
                            vm.moveToTrash(doc.id)
                            announceTrash(doc.id)
                        }
                    }
                }
            }
        }
    }

    val renameDoc = documents?.firstOrNull { it.id == renaming }
    if (renameDoc != null) {
        RenameDialog(
            current = renameDoc.name,
            onRename = {
                vm.rename(renameDoc.id, it)
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }
}

/** An item in a row's ⋮ menu. */
class RowMenuScope(val close: () -> Unit)

@Composable
private fun RowMenuScope.RowAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = {
            close()
            onClick()
        },
    )
}

/** One scan in a list: first page, name, number of pages and date. */
@Composable
fun DocumentRow(
    vm: DocumentsViewModel,
    doc: ScanDocument,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    footer: String? = null,
    menu: (@Composable RowMenuScope.() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val thumb by rememberFileBitmap(vm.store.thumbnail(doc.id), Images.THUMB_SIDE)
            Surface(
                modifier = Modifier.width(56.dp).height(72.dp),
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 1.dp,
                shadowElevation = 1.dp,
            ) {
                thumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(doc.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    pluralStringResource(R.plurals.pages_and_date, doc.pageCount, doc.pageCount, Naming.day(doc.createdAt)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (footer != null) {
                    Text(footer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            if (menu != null) {
                Box {
                    IconButton(onClick = { open = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.scan_options, doc.name))
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        RowMenuScope { open = false }.menu()
                    }
                }
            }
        }
    }
}
