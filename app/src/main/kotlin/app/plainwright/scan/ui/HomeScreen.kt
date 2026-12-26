package app.plainwright.scan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Deselect
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import app.plainwright.scan.model.SortOrder
import app.plainwright.scan.model.ViewMode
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
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SettingsBackupRestore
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plainwright.scan.R
import app.plainwright.scan.data.ScanDocument
import app.plainwright.scan.image.Images
import app.plainwright.scan.model.Backup
import app.plainwright.scan.model.Naming
import kotlinx.coroutines.launch

/** Something the scans list announces once: a scan moved to the Trash, with Undo. */
data class HomeMessage(val trashedId: String)

/**
 * The scans list. Like the scanners people know: the count and sort and view buttons above the list,
 * search in the top bar, and the big round camera button at the bottom.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: DocumentsViewModel,
    message: HomeMessage?,
    onMessageShown: () -> Unit,
    onScan: () -> Unit,
    onImport: () -> Unit,
    onImportPdf: () -> Unit,
    onOpen: (ScanDocument) -> Unit,
    onTrash: () -> Unit,
    onAbout: () -> Unit,
) {
    val all by vm.documents.collectAsStateWithLifecycle()
    val shown by vm.shown.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val snippets by vm.snippets.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val folder by vm.folder.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(query.isNotEmpty()) }
    // Only a tap on Search brings up the keyboard; coming back from a scan to the search results doesn't.
    var focusSearch by remember { mutableStateOf(false) }
    var preparingShare by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var languages by rememberSaveable { mutableStateOf(false) }
    var showSort by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var sharing by rememberSaveable { mutableStateOf<String?>(null) }
    // Choosing several scans: long-press one, or tap the tick-list button above the list.
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var sharingSelected by rememberSaveable { mutableStateOf(false) }
    // Folders: the scans being put in one, naming a new one (for them, or just to have it), renaming and deleting.
    var movingToFolder by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var namingFolder by rememberSaveable { mutableStateOf(false) }
    var renamingFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingFolder by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current

    fun announceTrash(ids: List<String>) {
        scope.launch {
            val result = snackbar.showSnackbar(
                resources.getQuantityString(R.plurals.moved_to_trash, ids.size, ids.size),
                resources.getString(R.string.undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) vm.restore(ids)
        }
    }

    fun stopSelecting() {
        selecting = false
        selected = emptyList()
    }

    fun toggle(id: String) {
        selected = if (id in selected) selected - id else selected + id
    }

    // Scans that left the list (moved to the Trash elsewhere, or hidden by the search) stop being chosen.
    LaunchedEffect(shown) {
        val ids = shown?.map { it.id }?.toSet() ?: return@LaunchedEffect
        if (selected.any { it !in ids }) selected = selected.filter { it in ids }
        if (all?.isEmpty() == true) stopSelecting()
    }

    LaunchedEffect(message) {
        if (message != null) {
            announceTrash(listOf(message.trashedId))
            onMessageShown()
        }
    }

    // Backups go through Android's own file picker, so ScanWright needs no storage permission.
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Backup.MIME_TYPE)) { uri ->
        if (uri != null) vm.backups.save(uri)
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.backups.open(uri)
    }
    val backupWork by vm.backups.work.collectAsStateWithLifecycle()
    val pendingRestore by vm.backups.pending.collectAsStateWithLifecycle()
    LaunchedEffect(vm) {
        vm.backups.messages.collect { snackbar.showSnackbar(it, withDismissAction = true, duration = SnackbarDuration.Long) }
    }

    /** Opens the file picker, or says so when the phone has none. */
    fun pickFile(open: () -> Unit) {
        menuOpen = false
        try {
            open()
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(resources.getString(R.string.no_file_picker)) }
        }
    }

    // Back first leaves an open folder for all scans. Registered first, so searching and choosing go before it.
    BackHandler(enabled = folder != null) { vm.openFolder(null) }
    BackHandler(enabled = searching) {
        searching = false
        vm.setQuery("")
    }
    // Registered after the search one, so Back first stops choosing scans, then closes the search.
    BackHandler(enabled = selecting) { stopSelecting() }

    Scaffold(
        topBar = {
            val list = shown.orEmpty()
            if (selecting) {
                val allChosen = list.isNotEmpty() && list.all { it.id in selected }
                SelectionBar(
                    count = selected.size,
                    allChosen = allChosen,
                    onClose = { stopSelecting() },
                    onSelectAll = { selected = if (allChosen) emptyList() else list.map { it.id } },
                    onShare = { sharingSelected = true },
                    onFolder = { movingToFolder = selected },
                    onTrash = {
                        val ids = selected
                        vm.moveToTrash(ids)
                        stopSelecting()
                        announceTrash(ids)
                    },
                )
            } else if (searching) {
                SearchBar(
                    query = query,
                    focus = focusSearch,
                    onQuery = vm::setQuery,
                    onClose = {
                        searching = false
                        vm.setQuery("")
                    },
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.ExtraBold) },
                    actions = {
                        IconButton(onClick = {
                            focusSearch = true
                            searching = true
                        }) {
                            Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                        }
                        Box {
                            var importMenu by remember { mutableStateOf(false) }
                            IconButton(onClick = { importMenu = true }) {
                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = stringResource(R.string.import_short))
                            }
                            DropdownMenu(expanded = importMenu, onDismissRequest = { importMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.import_photos)) },
                                    leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                                    onClick = {
                                        importMenu = false
                                        onImport()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.import_pdf)) },
                                    leadingIcon = { Icon(Icons.Outlined.PictureAsPdf, contentDescription = null) },
                                    onClick = {
                                        importMenu = false
                                        onImportPdf()
                                    },
                                )
                            }
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.new_folder)) },
                                    leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        namingFolder = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.trash)) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onTrash()
                                    },
                                )
                                // Nothing to save yet: a backup of no scans would only look like one.
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.back_up)) },
                                    leadingIcon = { Icon(Icons.Outlined.Backup, contentDescription = null) },
                                    enabled = all?.isNotEmpty() == true,
                                    onClick = { pickFile { createBackup.launch(Backup.fileName(System.currentTimeMillis())) } },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.restore_from_backup)) },
                                    leadingIcon = { Icon(Icons.Outlined.SettingsBackupRestore, contentDescription = null) },
                                    onClick = {
                                        pickFile {
                                            openBackup.launch(
                                                arrayOf(Backup.MIME_TYPE, "application/x-zip-compressed", "application/octet-stream"),
                                            )
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.text_languages)) },
                                    leadingIcon = { Icon(Icons.Outlined.Language, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        languages = true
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
            }
        },
        floatingActionButton = {
            // Hidden while choosing scans, so it covers none of them and can't start a scan by mistake.
            if (!selecting) FloatingActionButton(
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
        val total = all
        val list = shown
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (total == null || list == null) return@Column
            if (total.isEmpty() && folders.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(stringResource(R.string.empty_title), stringResource(R.string.empty_body))
                }
                return@Column
            }
            // Searching looks in every folder, so the folders step aside.
            if (folders.isNotEmpty() && !searching) {
                FolderRow(folders, selected = folder, onSelect = vm::openFolder, onNew = { namingFolder = true })
            }
            val open = folders.firstOrNull { it.id == folder }.takeIf { !searching }
            ListHeader(
                folderMenu = if (open == null) null else ({ renamingFolder = open.id } to { deletingFolder = open.id }),
                label = if (open != null) {
                    stringResource(R.string.folder_count, open.name, list.size)
                } else if (query.isBlank()) {
                    stringResource(R.string.all_count, total.size)
                } else {
                    stringResource(R.string.found_count, list.size)
                },
                view = view,
                onSelect = { selecting = true },
                onSort = { showSort = true },
                onToggleView = { vm.setView(if (view == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST) },
            )
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when {
                        query.isNotBlank() -> EmptyState(stringResource(R.string.no_results, query.trim()), null)
                        folder != null -> EmptyState(stringResource(R.string.empty_folder_title), stringResource(R.string.empty_folder_body))
                        else -> EmptyState(stringResource(R.string.empty_title), stringResource(R.string.empty_body))
                    }
                }
                return@Column
            }
            val menu: @Composable RowMenuScope.(ScanDocument) -> Unit = { doc ->
                RowAction(Icons.Outlined.Share, stringResource(R.string.share)) { sharing = doc.id }
                RowAction(Icons.Outlined.DriveFileRenameOutline, stringResource(R.string.rename)) { renaming = doc.id }
                RowAction(Icons.Outlined.Folder, stringResource(R.string.move_to_folder)) { movingToFolder = listOf(doc.id) }
                RowAction(Icons.Outlined.Delete, stringResource(R.string.move_to_trash)) {
                    vm.moveToTrash(doc.id)
                    announceTrash(listOf(doc.id))
                }
            }
            fun tap(doc: ScanDocument) = if (selecting) toggle(doc.id) else onOpen(doc)
            fun longPress(doc: ScanDocument) {
                selecting = true
                toggle(doc.id)
            }
            if (view == ViewMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    gridItems(list, key = { it.id }) { doc ->
                        DocumentCard(
                            vm = vm,
                            doc = doc,
                            onClick = { tap(doc) },
                            onLongClick = { longPress(doc) },
                            selecting = selecting,
                            chosen = doc.id in selected,
                            snippet = snippets[doc.id],
                            modifier = Modifier.animateItem(),
                        ) { menu(doc) }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(list, key = { it.id }) { doc ->
                        DocumentRow(
                            vm = vm,
                            doc = doc,
                            onClick = { tap(doc) },
                            onLongClick = { longPress(doc) },
                            selecting = selecting,
                            chosen = doc.id in selected,
                            snippet = snippets[doc.id],
                            modifier = Modifier.animateItem(),
                        ) { menu(doc) }
                    }
                }
            }
        }
    }

    if (movingToFolder.isNotEmpty()) {
        val inFolders = all?.filter { it.id in movingToFolder }?.map { it.folderId }?.distinct()
        FolderSheet(
            folders = folders,
            // Scans from different folders: none is marked as theirs. No folder has this id.
            current = if (inFolders?.size == 1) inFolders.single() else "/",
            onPick = { id ->
                vm.setFolder(movingToFolder, id)
                movingToFolder = emptyList()
                stopSelecting()
            },
            onNew = { namingFolder = true },
            onDismiss = { movingToFolder = emptyList() },
        )
    }
    if (namingFolder) {
        FolderNameDialog(
            folders = folders,
            current = null,
            onSave = { name ->
                val id = vm.createFolder(name)
                if (movingToFolder.isNotEmpty()) {
                    vm.setFolder(movingToFolder, id)
                    movingToFolder = emptyList()
                    stopSelecting()
                } else {
                    vm.openFolder(id)
                }
                namingFolder = false
            },
            onDismiss = { namingFolder = false },
        )
    }
    folders.firstOrNull { it.id == renamingFolder }?.let { target ->
        FolderNameDialog(
            folders = folders,
            current = target,
            onSave = {
                vm.renameFolder(target.id, it)
                renamingFolder = null
            },
            onDismiss = { renamingFolder = null },
        )
    }
    folders.firstOrNull { it.id == deletingFolder }?.let { target ->
        DeleteFolderDialog(
            folder = target,
            onDelete = {
                vm.deleteFolder(target.id)
                deletingFolder = null
            },
            onDismiss = { deletingFolder = null },
        )
    }

    if (showSort) {
        SortSheet(current = sort, onPick = {
            vm.setSort(it)
            showSort = false
        }, onDismiss = { showSort = false })
    }

    val renameDoc = all?.firstOrNull { it.id == renaming }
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

    val shareDoc = all?.firstOrNull { it.id == sharing }
    if (shareDoc != null) {
        ShareChoiceDialog(
            pageCount = shareDoc.pageCount,
            onChoose = { how ->
                sharing = null
                scope.launch {
                    preparingShare = true
                    val ok = shareScans(context, vm, listOf(shareDoc), how)
                    preparingShare = false
                    if (!ok) snackbar.showSnackbar(resources.getString(R.string.share_failed))
                }
            },
            onDismiss = { sharing = null },
        )
    }

    val chosenDocs = shown.orEmpty().filter { it.id in selected }
    if (sharingSelected && chosenDocs.isNotEmpty()) {
        ShareChoiceDialog(
            pageCount = chosenDocs.sumOf { it.pageCount },
            scanCount = chosenDocs.size,
            onChoose = { how ->
                sharingSelected = false
                scope.launch {
                    preparingShare = true
                    val ok = shareScans(context, vm, chosenDocs, how)
                    preparingShare = false
                    if (ok) stopSelecting() else snackbar.showSnackbar(resources.getString(R.string.share_failed))
                }
            },
            onDismiss = { sharingSelected = false },
        )
    }

    // Making a PDF of many pages takes a moment; without this, it looks as if the tap did nothing.
    if (preparingShare) BusyDialog(stringResource(R.string.preparing_share))

    if (languages) LanguagesDialog(vm.textLanguages, onReadAgain = vm::readAllAgain, onDismiss = { languages = false })
    pendingRestore?.let { RestoreDialog(it.contents, onRestore = vm.backups::restore, onCancel = vm.backups::cancelRestore) }
    backupWork?.let { BackupBusyDialog(it) }
}

/** The top bar while choosing scans: how many, select all, and Share and Move to Trash for all of them at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(
    count: Int,
    allChosen: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onShare: () -> Unit,
    onFolder: () -> Unit,
    onTrash: () -> Unit,
) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.stop_selecting))
            }
        },
        title = {
            Text(
                if (count == 0) stringResource(R.string.select_scans) else pluralStringResource(R.plurals.selected_count, count, count),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        actions = {
            IconButton(onClick = onSelectAll) {
                if (allChosen) {
                    Icon(Icons.Outlined.Deselect, contentDescription = stringResource(R.string.select_none))
                } else {
                    Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(R.string.select_all))
                }
            }
            IconButton(onClick = onShare, enabled = count > 0) {
                Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.share))
            }
            IconButton(onClick = onFolder, enabled = count > 0) {
                Icon(Icons.Outlined.Folder, contentDescription = stringResource(R.string.move_to_folder))
            }
            IconButton(onClick = onTrash, enabled = count > 0) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.move_to_trash))
            }
        },
    )
}

/**
 * "All (3)", the open folder's "Bills (2)", or "Found (1)" while searching, on the left; choose several, sort, and
 * list-or-grid on the right. [folderMenu] renames and deletes the open folder.
 */
@Composable
private fun ListHeader(
    label: String,
    view: ViewMode,
    onSelect: () -> Unit,
    onSort: () -> Unit,
    onToggleView: () -> Unit,
    folderMenu: Pair<() -> Unit, () -> Unit>? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (folderMenu != null) {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreHoriz, contentDescription = stringResource(R.string.folder_options))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.rename_folder)) },
                        onClick = {
                            menuOpen = false
                            folderMenu.first()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete_folder)) },
                        onClick = {
                            menuOpen = false
                            folderMenu.second()
                        },
                    )
                }
            }
        }
        IconButton(onClick = onSelect) {
            Icon(Icons.Outlined.Checklist, contentDescription = stringResource(R.string.select_scans))
        }
        IconButton(onClick = onSort) {
            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.sort))
        }
        IconButton(onClick = onToggleView) {
            if (view == ViewMode.LIST) {
                Icon(Icons.Outlined.GridView, contentDescription = stringResource(R.string.show_grid))
            } else {
                Icon(Icons.AutoMirrored.Outlined.ViewList, contentDescription = stringResource(R.string.show_list))
            }
        }
    }
}

private fun sortName(order: SortOrder): Int = when (order) {
    SortOrder.EDITED_NEWEST -> R.string.sort_edited_newest
    SortOrder.EDITED_OLDEST -> R.string.sort_edited_oldest
    SortOrder.CREATED_NEWEST -> R.string.sort_created_newest
    SortOrder.CREATED_OLDEST -> R.string.sort_created_oldest
    SortOrder.NAME_A_TO_Z -> R.string.sort_name_a_to_z
    SortOrder.NAME_Z_TO_A -> R.string.sort_name_z_to_a
}

/** The six sort orders in a sheet from the bottom, the chosen one ticked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortSheet(current: SortOrder, onPick: (SortOrder) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.sort_by),
            modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Column(Modifier.selectableGroup()) {
            SortOrder.entries.forEach { order ->
                val chosen = order == current
                // A radio button to TalkBack, so it says which order is chosen.
                Surface(Modifier.fillMaxWidth().selectable(selected = chosen, role = Role.RadioButton, onClick = { onPick(order) })) {
                    Row(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(sortName(order)),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                        )
                        if (chosen) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        Box(Modifier.navigationBarsPadding().height(16.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchBar(query: String, focus: Boolean, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (focus) requester.requestFocus() }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.close_search))
            }
        },
        title = {
            TextField(
                value = query,
                onValueChange = onQuery,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                // The list already follows every letter; the Search key just puts the keyboard away to see it.
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(requester),
            )
        },
        actions = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear_search))
                }
            }
        },
    )
}

/** One scan as a card in the grid: a large first page, then name and details. */
@Composable
fun DocumentCard(
    vm: DocumentsViewModel,
    doc: ScanDocument,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selecting: Boolean = false,
    chosen: Boolean = false,
    /** While searching, the words around the search on one of its pages, when its text was found. */
    snippet: String? = null,
    menu: @Composable RowMenuScope.() -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val base = MaterialTheme.colorScheme.surfaceContainer
    Surface(
        modifier = modifier.fillMaxWidth().clip(shape).press(selecting, chosen, onClick, onLongClick, stringResource(R.string.select)),
        shape = shape,
        color = if (chosen) chosenTint(base) else base,
        border = if (chosen) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column {
            val thumb by rememberFileBitmap(vm.store.thumbnail(doc.id), Images.THUMB_SIDE)
            Box(Modifier.fillMaxWidth().aspectRatio(0.8f).background(MaterialTheme.colorScheme.surfaceVariant)) {
                thumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            }
            Row(Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(doc.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        pluralStringResource(R.plurals.pages_and_date, doc.pageCount, doc.pageCount, Naming.day(doc.createdAt)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    if (snippet != null) {
                        Text(
                            snippet,
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (selecting) {
                    CheckMark(chosen)
                } else {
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
}

/**
 * A tap opens the scan and a long-press starts choosing scans. While choosing, the whole card or row is a tick box,
 * and TalkBack says whether it is ticked.
 */
private fun Modifier.press(
    selecting: Boolean,
    chosen: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    longClickLabel: String,
): Modifier =
    if (selecting) {
        toggleable(value = chosen, role = Role.Checkbox, onValueChange = { onClick() })
    } else {
        combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
            onLongClickLabel = if (onLongClick != null) longClickLabel else null,
        )
    }

/** A light wash of the accent colour over [base], for a chosen scan. */
@Composable
private fun chosenTint(base: Color): Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f).compositeOver(base)

/** The round tick shown in place of the menu button while choosing scans. A picture only: the row says ticked or not. */
@Composable
private fun CheckMark(chosen: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .padding(12.dp)
            .size(24.dp)
            .clip(CircleShape)
            .background(if (chosen) accent else Color.Transparent)
            .border(2.dp, if (chosen) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (chosen) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
    }
}

/** An item in a row's ⋮ menu. */
class RowMenuScope(val close: () -> Unit)

@Composable
fun RowMenuScope.RowAction(icon: ImageVector, label: String, onClick: () -> Unit) {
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
    onLongClick: (() -> Unit)? = null,
    selecting: Boolean = false,
    chosen: Boolean = false,
    /** While searching, the words around the search on one of its pages, when its text was found. */
    snippet: String? = null,
    menu: (@Composable RowMenuScope.() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val base = MaterialTheme.colorScheme.surface
    Surface(
        modifier = modifier.fillMaxWidth().clip(shape).press(selecting, chosen, onClick, onLongClick, stringResource(R.string.select)),
        shape = shape,
        color = if (chosen) chosenTint(base) else base,
    ) {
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
                if (snippet != null) {
                    Text(
                        snippet,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (footer != null) {
                    Text(footer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            if (selecting) {
                CheckMark(chosen)
            } else if (menu != null) {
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
