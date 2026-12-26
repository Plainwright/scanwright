package app.plainwright.scan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plainwright.scan.R
import app.plainwright.scan.model.PageFilter
import app.plainwright.scan.model.Quad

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
    val saved by vm.saved.collectAsStateWithLifecycle()
    val saveFailed by vm.saveFailed.collectAsStateWithLifecycle()
    val current by vm.current.collectAsStateWithLifecycle()
    val target by vm.target.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableStateOf(Step.CORNERS) }
    var askDiscard by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pages.size, pending) {
        if (pages.isEmpty() && pending == 0) onDiscarded()
    }
    LaunchedEffect(saved) {
        saved?.let {
            onSaved(it)
            vm.discard()
        }
    }
    // Registered before the first page is ready too, so Back while it is still being prepared doesn't close the app.
    BackHandler {
        when {
            pages.isEmpty() -> Unit
            step == Step.FINISH -> step = Step.CORNERS
            else -> askDiscard = true
        }
    }
    if (pages.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val index = current.coerceIn(pages.indices)
    val page = pages[index]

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
                        Button(
                            enabled = !saving && pending == 0,
                            onClick = { vm.save() },
                            modifier = Modifier.padding(end = 8.dp),
                        ) { Text(stringResource(if (target != null) R.string.add_to_scan else R.string.save)) }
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
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (!page.found && page.quad == Quad.Full) NoPageFound(Modifier.align(Alignment.BottomCenter))
                    }
                }
            } else {
                val pager = rememberPagerState(initialPage = index) { pages.size }
                LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { vm.select(it) } }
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
                onSelect = { vm.select(it) },
                onAdd = if (step == Step.CORNERS) onAddPage else null,
            )

            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                if (step == Step.CORNERS) {
                    // Whole photo, or back to where the corners started (on the page if it was found).
                    val whole = page.quad == Quad.Full
                    val reset = if (page.start != Quad.Full) page.start else Quad.inset()
                    // Each button gets an equal share, so on a narrow phone or with large text none is squeezed out.
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp)) {
                        val share = Modifier.weight(1f)
                        ToolButton(Icons.Outlined.Rotate90DegreesCw, stringResource(R.string.rotate), { vm.rotate(index) }, share)
                        ToolButton(
                            if (whole) Icons.Outlined.Crop else Icons.Outlined.CropFree,
                            stringResource(if (whole) R.string.reset_corners else R.string.whole_photo),
                            { vm.setQuad(index, if (whole) reset else Quad.Full) },
                            share,
                        )
                        ToolButton(Icons.Outlined.CameraAlt, stringResource(R.string.retake), { onRetake(index) }, share)
                        ToolButton(
                            Icons.Outlined.Delete,
                            stringResource(R.string.delete),
                            { vm.delete(index) },
                            share,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp)) {
                        // The last one peeks in on a narrow phone, so it is plain that the row scrolls.
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 8.dp)) {
                            PageFilter.entries.forEach { f ->
                                FilterTile(
                                    vm,
                                    page,
                                    f,
                                    chosen = page.filter == f,
                                    onClick = { vm.setFilter(index, f) },
                                    modifier = Modifier.width(84.dp),
                                )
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

    if (saving) BusyDialog(stringResource(R.string.saving))

    if (saveFailed) {
        AlertDialog(
            onDismissRequest = vm::saveFailedShown,
            title = { Text(stringResource(R.string.save_failed_title)) },
            text = { Text(stringResource(R.string.save_failed_body)) },
            confirmButton = { TextButton(onClick = vm::saveFailedShown) { Text(stringResource(R.string.ok)) } },
        )
    }
}

fun filterName(filter: PageFilter): Int = when (filter) {
    PageFilter.ORIGINAL -> R.string.filter_original
    PageFilter.ENHANCED -> R.string.filter_enhanced
    PageFilter.GRAYSCALE -> R.string.filter_grayscale
    PageFilter.BLACK_AND_WHITE -> R.string.filter_black_and_white
    PageFilter.WHITEBOARD -> R.string.filter_whiteboard
}

/**
 * Says no page was found, over the bottom of the photo, until a corner is moved. Plain text with a background
 * rather than a Surface, so a corner under it can still be dragged.
 */
@Composable
private fun NoPageFound(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.no_page_found),
        modifier = modifier
            .padding(start = 48.dp, end = 48.dp, bottom = 8.dp)
            .widthIn(max = 360.dp)
            .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.inverseOnSurface,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
    )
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
            val label = stringResource(R.string.page_n_of_m, i + 1, pages.size)
            Surface(
                modifier = Modifier
                    .width(60.dp)
                    .height(80.dp)
                    .selectable(selected = chosen, onClick = { onSelect(i) })
                    // Read as "Page 2 of 5, selected" rather than just "2".
                    .clearAndSetSemantics {
                        contentDescription = label
                        this.selected = chosen
                    },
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
private fun FilterTile(
    vm: ScanViewModel,
    page: DraftPage,
    filter: PageFilter,
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val picture by produceState<ImageBitmap?>(null, page.id, page.version, page.quad, filter) {
        value = vm.filterPreview(page, filter)?.asImageBitmap()
    }
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The preview shrinks on narrow screens instead of pushing the last filter off the edge.
        Surface(
            modifier = Modifier.widthIn(max = 60.dp).fillMaxWidth(0.85f).aspectRatio(60f / 76f),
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
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}
