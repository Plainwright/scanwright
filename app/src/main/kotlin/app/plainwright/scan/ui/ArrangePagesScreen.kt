package app.plainwright.scan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.plainwright.scan.R
import app.plainwright.scan.model.pageNumbers
import kotlinx.coroutines.launch
import java.io.File

/**
 * Every page of a saved scan as a small picture: touch and hold one, then drag it, to move it; × takes it out. Nothing
 * changes until Save, and Undo steps back through every change before that.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArrangePagesScreen(id: String, vm: DocumentsViewModel, onDone: () -> Unit) {
    /** The page numbers as they were when this opened, "" until known; kept, with the changes, when the phone turns. */
    var start by rememberSaveable { mutableStateOf("") }
    var now by rememberSaveable { mutableStateOf("") }
    var past by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var askLeave by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val res = LocalResources.current

    LaunchedEffect(id) {
        if (start.isEmpty()) {
            val doc = vm.get(id)
            if (doc == null) onDone() else {
                start = doc.pageNumbers.joinToString(",")
                now = start
            }
        }
    }
    fun List<Int>.text() = joinToString(",")
    fun numbers(text: String) = text.split(',').mapNotNull { it.toIntOrNull() }
    val order = numbers(now)
    val changed = now != start

    fun change(next: List<Int>) {
        if (next.text() == now) return
        past = (past + now).takeLast(100)
        now = next.text()
    }

    fun move(from: Int, to: Int) {
        if (to in order.indices) change(order.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun leave() {
        if (saving) return
        if (changed) askLeave = true else onDone()
    }
    BackHandler { leave() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = ::leave) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close)) }
                },
                title = { Text(stringResource(R.string.arrange_pages), fontWeight = FontWeight.Bold, maxLines = 1) },
                actions = {
                    IconButton(
                        onClick = {
                            now = past.last()
                            past = past.dropLast(1)
                        },
                        enabled = past.isNotEmpty() && !saving,
                    ) { Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = stringResource(R.string.undo)) }
                    Button(
                        enabled = changed && !saving,
                        onClick = {
                            saving = true
                            scope.launch {
                                val ok = vm.savePages(id, numbers(start), numbers(now))
                                saving = false
                                if (ok) onDone() else snackbar.showSnackbar(res.getString(R.string.arrange_failed))
                            }
                        },
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(stringResource(R.string.save)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                stringResource(R.string.arrange_hint),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (order.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            PageGrid(
                order = order,
                picture = { number -> vm.store.page(id, number) },
                onArranged = ::change,
                onMove = ::move,
                // A scan needs at least one page; to be rid of the last one, delete the scan.
                onRemove = if (order.size > 1) { number -> change(order - number) } else null,
            )
        }
    }

    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text(stringResource(R.string.leave_pages_title)) },
            text = { Text(stringResource(R.string.leave_pages_body)) },
            confirmButton = {
                TextButton(onClick = {
                    askLeave = false
                    onDone()
                }) { Text(stringResource(R.string.discard)) }
            },
            dismissButton = { TextButton(onClick = { askLeave = false }) { Text(stringResource(R.string.keep_arranging)) } },
        )
    }
}

@Composable
private fun PageGrid(
    order: List<Int>,
    picture: (Int) -> File,
    onArranged: (List<Int>) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onRemove: ((Int) -> Unit)?,
) {
    val grid = rememberLazyGridState()
    val drag = remember(grid) { PageDrag(grid) }
    val haptics = LocalHapticFeedback.current
    val stored by rememberUpdatedState(order)
    val arranged by rememberUpdatedState(onArranged)
    LaunchedEffect(drag.page) { if (drag.page != null) drag.follow() }
    val shown = drag.order ?: order

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 108.dp),
        state = grid,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(drag) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { if (drag.start(it, stored)) haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onDrag = { change, amount ->
                        change.consume()
                        drag.drag(amount)
                    },
                    onDragEnd = { drag.stop()?.let(arranged) },
                    onDragCancel = { drag.stop()?.let(arranged) },
                )
            },
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(shown, key = { _, number -> number }) { i, number ->
            val held = drag.page == number
            val label = stringResource(R.string.page_n_of_m, i + 1, shown.size)
            val earlier = stringResource(R.string.move_earlier)
            val later = stringResource(R.string.move_later)
            Column(
                modifier = (
                    if (held) {
                        Modifier.zIndex(1f).graphicsLayer {
                            translationX = drag.offset.x
                            translationY = drag.offset.y
                            scaleX = 1.05f
                            scaleY = 1.05f
                        }
                    } else {
                        Modifier.animateItem()
                    }
                    ).semantics {
                    contentDescription = label
                    customActions = buildList {
                        if (i > 0) add(CustomAccessibilityAction(earlier) { onMove(i, i - 1); true })
                        if (i < shown.lastIndex) add(CustomAccessibilityAction(later) { onMove(i, i + 1); true })
                    }
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    val bitmap by rememberFileBitmap(picture(number), 480)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        shadowElevation = if (held) 8.dp else 2.dp,
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.75f),
                    ) {
                        bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                    }
                    if (onRemove != null) {
                        IconButton(onClick = { onRemove(number) }, modifier = Modifier.align(Alignment.TopEnd)) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface, modifier = Modifier.size(26.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.take_page_out, i + 1),
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.inverseOnSurface,
                                    )
                                }
                            }
                        }
                    }
                }
                Text("${i + 1}", modifier = Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * Dragging a page around the grid. It follows the finger; once its middle is over another page, it takes that place and
 * the ones between move up. Near the top or bottom edge, the grid scrolls.
 */
private class PageDrag(private val grid: LazyGridState) {
    var page by mutableStateOf<Int?>(null)
        private set

    /** The order while a page is held, or null. */
    var order by mutableStateOf<List<Int>?>(null)
        private set

    private var start = Offset.Zero
    private var moved by mutableStateOf(Offset.Zero)

    private val item: LazyGridItemInfo? get() = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == page }

    /** How far the page is drawn from where the grid has put it now. */
    val offset: Offset get() = item?.let { start + moved - it.at() } ?: Offset.Zero

    fun start(at: Offset, order: List<Int>): Boolean {
        // The grid's own padding isn't part of where its items are.
        val point = at - Offset(0f, grid.layoutInfo.beforeContentPadding.toFloat())
        val hit = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.holds(point) } ?: return false
        page = hit.key as Int
        this.order = order
        start = hit.at()
        moved = Offset.Zero
        return true
    }

    fun drag(amount: Offset) {
        moved += amount
    }

    /** Runs while a page is held. One swap a frame at most, as the grid must lay the last one out first. */
    suspend fun follow() {
        while (page != null) {
            swap()
            val mine = item
            if (mine != null) {
                val top = start.y + moved.y
                val over = when {
                    top + mine.size.height > grid.layoutInfo.viewportEndOffset -> top + mine.size.height - grid.layoutInfo.viewportEndOffset
                    top < grid.layoutInfo.viewportStartOffset -> top - grid.layoutInfo.viewportStartOffset
                    else -> 0f
                }
                if (over != 0f) grid.scrollBy(over.coerceIn(-240f, 240f) * 0.12f)
            }
            withFrameNanos {}
        }
    }

    private fun swap() {
        val now = order ?: return
        val mine = item ?: return
        val middle = start + moved + Offset(mine.size.width / 2f, mine.size.height / 2f)
        val other = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key != page && it.holds(middle) } ?: return
        val from = now.indexOf(page)
        val to = now.indexOf(other.key)
        if (from < 0 || to < 0) return
        // The grid keeps its first page in place when pages move; hold the position instead, or it would run along.
        if (minOf(mine.index, other.index) <= grid.firstVisibleItemIndex) {
            grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
        }
        order = now.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Lets go, and returns the order it ended in. */
    fun stop(): List<Int>? {
        val result = order
        page = null
        order = null
        moved = Offset.Zero
        return result
    }

    private fun LazyGridItemInfo.at() = Offset(offset.x.toFloat(), offset.y.toFloat())

    private fun LazyGridItemInfo.holds(point: Offset): Boolean =
        point.x >= offset.x && point.x <= offset.x + size.width && point.y >= offset.y && point.y <= offset.y + size.height
}
