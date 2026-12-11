package app.plainwright.scan.ui

import androidx.compose.foundation.Image
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.platform.LocalResources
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
    onOpen: (ScanDocument) -> Unit,
    onTrash: () -> Unit,
    onAbout: () -> Unit,
) {
    val all by vm.documents.collectAsStateWithLifecycle()
    val shown by vm.shown.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(query.isNotEmpty()) }
    // Only a tap on Search brings up the keyboard; coming back from a scan to the search results doesn't.
    var focusSearch by remember { mutableStateOf(false) }
    var preparingShare by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var showSort by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var sharing by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current

    fun announceTrash(id: String) {
        scope.launch {
            val result = snackbar.showSnackbar(
                resources.getString(R.string.moved_to_trash),
                resources.getString(R.string.undo),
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

    BackHandler(enabled = searching) {
        searching = false
        vm.setQuery("")
    }

    Scaffold(
        topBar = {
            if (searching) {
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
            }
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
        val total = all
        val list = shown
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (total == null || list == null) return@Column
            if (total.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(stringResource(R.string.empty_title), stringResource(R.string.empty_body))
                }
                return@Column
            }
            ListHeader(
                label = if (query.isBlank()) {
                    stringResource(R.string.all_count, total.size)
                } else {
                    stringResource(R.string.found_count, list.size)
                },
                view = view,
                onSort = { showSort = true },
                onToggleView = { vm.setView(if (view == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST) },
            )
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(stringResource(R.string.no_results, query.trim()), null)
                }
                return@Column
            }
            val menu: @Composable RowMenuScope.(ScanDocument) -> Unit = { doc ->
                RowAction(Icons.Outlined.Share, stringResource(R.string.share)) { sharing = doc.id }
                RowAction(Icons.Outlined.DriveFileRenameOutline, stringResource(R.string.rename)) { renaming = doc.id }
                RowAction(Icons.Outlined.Delete, stringResource(R.string.move_to_trash)) {
                    vm.moveToTrash(doc.id)
                    announceTrash(doc.id)
                }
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
                        DocumentCard(vm, doc, onClick = { onOpen(doc) }, modifier = Modifier.animateItem()) { menu(doc) }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(list, key = { it.id }) { doc ->
                        DocumentRow(vm = vm, doc = doc, onClick = { onOpen(doc) }, modifier = Modifier.animateItem()) { menu(doc) }
                    }
                }
            }
        }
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
                    val ok = shareScan(context, vm, shareDoc, how)
                    preparingShare = false
                    if (!ok) snackbar.showSnackbar(resources.getString(R.string.share_failed))
                }
            },
            onDismiss = { sharing = null },
        )
    }

    // Making a PDF of many pages takes a moment; without this, it looks as if the tap did nothing.
    if (preparingShare) BusyDialog(stringResource(R.string.preparing_share))
}

/** "All (3)", or "Found (1)" while searching, on the left; sort and list-or-grid on the right. */
@Composable
private fun ListHeader(label: String, view: ViewMode, onSort: () -> Unit, onToggleView: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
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
    menu: @Composable RowMenuScope.() -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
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
                }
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
