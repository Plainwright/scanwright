package app.plainwright.scan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plainwright.scan.R
import app.plainwright.scan.model.PageFilter
import app.plainwright.scan.model.Quad
import kotlinx.coroutines.launch

/** Step one: put the corners on each page. Step two: pick a filter and save. */
private enum class Step { CORNERS, FINISH }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    vm: ScanViewModel,
    onAddPage: () -> Unit,
    onRetake: (Int) -> Unit,
    onSaved: (String) -> Unit,
    onDiscarded: () -> Unit,
) {
    val pages by vm.pages.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableStateOf(Step.CORNERS) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    var saveFailed by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(pages.size, pending) {
        if (pages.isEmpty() && pending == 0) onDiscarded()
        if (index > pages.lastIndex) index = pages.lastIndex.coerceAtLeast(0)
    }
    if (pages.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val page = pages[index.coerceIn(pages.indices)]

    BackHandler {
        if (step == Step.FINISH) step = Step.CORNERS else askDiscard = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (step == Step.FINISH) {
                        IconButton(onClick = { step = Step.CORNERS }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    } else {
                        IconButton(onClick = { askDiscard = true }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.discard))
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            stringResource(if (step == Step.CORNERS) R.string.adjust_corners else R.string.choose_filter),
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            stringResource(R.string.page_n_of_m, index + 1, pages.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (step == Step.CORNERS) {
                        Button(onClick = {
                            pages.forEachIndexed { i, p -> vm.setQuad(i, p.quad.ordered()) }
                            step = Step.FINISH
                        }, modifier = Modifier.padding(end = 8.dp)) { Text(stringResource(R.string.next)) }
                    } else {
                        Button(enabled = !saving && pending == 0, onClick = {
                            scope.launch {
                                val id = vm.save()
                                if (id != null) {
                                    onSaved(id)
                                    vm.discard()
                                } else {
                                    saveFailed = true
                                }
                            }
                        }, modifier = Modifier.padding(end = 8.dp)) { Text(stringResource(R.string.save)) }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (step == Step.CORNERS) {
                val photo by produceState<ImageBitmap?>(null, page.id, page.version) {
                    value = vm.photo(page)?.asImageBitmap()
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val bmp = photo
                    if (bmp == null) {
                        CircularProgressIndicator()
                    } else {
                        key(page.id, page.version) {
                            CropEditor(
                                photo = bmp,
                                quad = page.quad,
                                description = stringResource(R.string.crop_description),
                                onChange = { vm.setQuad(index, it) },
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                            )
                        }
                    }
                }
            } else {
                val pager = rememberPagerState(initialPage = index) { pages.size }
                LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { index = it } }
                LaunchedEffect(index) { if (pager.currentPage != index) pager.animateScrollToPage(index) }
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                    pageSpacing = 16.dp,
                ) { i ->
                    val p = pages.getOrNull(i)
                    if (p != null) ResultPicture(vm, p, Modifier.fillMaxSize())
                }
            }

            Thumbnails(
                vm = vm,
                pages = pages,
                pending = pending,
                selected = index,
                onSelect = { index = it },
                onAdd = if (step == Step.CORNERS) onAddPage else null,
            )

            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                if (step == Step.CORNERS) {
                    val whole = page.quad == Quad.Full
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ToolButton(Icons.Outlined.Rotate90DegreesCw, stringResource(R.string.rotate), { vm.rotate(index) })
                        ToolButton(
                            if (whole) Icons.Outlined.Crop else Icons.Outlined.CropFree,
                            stringResource(if (whole) R.string.reset_corners else R.string.whole_photo),
                            { vm.setQuad(index, if (whole) Quad.inset() else Quad.Full) },
                        )
                        ToolButton(Icons.Outlined.CameraAlt, stringResource(R.string.retake), { onRetake(index) })
                        ToolButton(
                            Icons.Outlined.Delete,
                            stringResource(R.string.delete),
                            { vm.delete(index) },
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            PageFilter.entries.forEach { f ->
                                FilterTile(vm, page, f, chosen = page.filter == f, onClick = { vm.setFilter(index, f) })
                            }
                        }
                        if (pages.size > 1) {
                            TextButton(
                                onClick = { vm.setFilterForAll(page.filter) },
                                modifier = Modifier.padding(start = 8.dp),
                            ) { Text(stringResource(R.string.apply_to_all, stringResource(filterName(page.filter)))) }
                        }
                    }
                }
            }
        }
    }

    if (askDiscard) {
        DiscardDialog(
            pages = pages.size,
            onDiscard = {
                askDiscard = false
                vm.discard()
                onDiscarded()
            },
            onKeep = { askDiscard = false },
        )
    }

    if (saving) {
        Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
            Surface(shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Text(stringResource(R.string.saving), modifier = Modifier.padding(start = 16.dp))
                }
            }
        }
    }

    if (saveFailed) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { saveFailed = false },
            title = { Text(stringResource(R.string.save_failed_title)) },
            text = { Text(stringResource(R.string.save_failed_body)) },
            confirmButton = { TextButton(onClick = { saveFailed = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

fun filterName(filter: PageFilter): Int = when (filter) {
    PageFilter.ORIGINAL -> R.string.filter_original
    PageFilter.ENHANCED -> R.string.filter_enhanced
    PageFilter.GRAYSCALE -> R.string.filter_grayscale
    PageFilter.BLACK_AND_WHITE -> R.string.filter_black_and_white
}

/** A page straightened and filtered, as it will be saved. */
@Composable
private fun ResultPicture(vm: ScanViewModel, page: DraftPage, modifier: Modifier = Modifier) {
    val picture by produceState<ImageBitmap?>(null, page) { value = vm.result(page)?.asImageBitmap() }
    Box(modifier, contentAlignment = Alignment.Center) {
        val bmp = picture
        if (bmp == null) {
            CircularProgressIndicator()
        } else {
            Image(bmp, contentDescription = stringResource(R.string.page_preview), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Thumbnails(
    vm: ScanViewModel,
    pages: List<DraftPage>,
    pending: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    onAdd: (() -> Unit)?,
) {
    val state = rememberLazyListState()
    LaunchedEffect(selected) { state.animateScrollToItem(selected) }
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().height(96.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(pages, key = { _, p -> p.id }) { i, p ->
            val picture by produceState<ImageBitmap?>(null, p) { value = vm.result(p)?.asImageBitmap() }
            val chosen = i == selected
            Surface(
                modifier = Modifier.width(60.dp).height(80.dp).clickable { onSelect(i) },
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(if (chosen) 3.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
            ) {
                Box(contentAlignment = Alignment.BottomCenter) {
                    picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)) {
                        Text("${i + 1}", modifier = Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (pending > 0) {
            item(key = "pending") {
                Box(Modifier.width(60.dp).height(80.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                }
            }
        }
        if (onAdd != null) {
            item(key = "add") {
                Surface(
                    modifier = Modifier.width(60.dp).height(80.dp).clickable(onClick = onAdd),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_page))
                    }
                }
            }
        }
    }
}

/** One filter: a small picture of this page with that filter, and its name under it. */
@Composable
private fun FilterTile(vm: ScanViewModel, page: DraftPage, filter: PageFilter, chosen: Boolean, onClick: () -> Unit) {
    val picture by produceState<ImageBitmap?>(null, page.id, page.version, page.quad, filter) {
        value = vm.filterPreview(page, filter)?.asImageBitmap()
    }
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.width(76.dp).clickable(onClick = onClick).semantics { selected = chosen },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.width(60.dp).height(76.dp),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(if (chosen) 3.dp else 1.dp, if (chosen) accent else MaterialTheme.colorScheme.outlineVariant),
        ) {
            picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Text(
            stringResource(filterName(filter)),
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (chosen) accent else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
        )
    }
}
