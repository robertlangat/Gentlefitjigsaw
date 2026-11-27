package com.gentlefit.jigsaw.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gentlefit.jigsaw.AppContainer
import com.gentlefit.jigsaw.data.CollectionWithState
import com.gentlefit.jigsaw.data.catalog.DailyPuzzle
import com.gentlefit.jigsaw.data.catalog.GALLERY_CATEGORIES
import com.gentlefit.jigsaw.data.db.PuzzleEntity
import com.gentlefit.jigsaw.data.settings.CatalogMeta
import com.gentlefit.jigsaw.ui.appViewModel
import com.gentlefit.jigsaw.ui.components.CoinBadge
import com.gentlefit.jigsaw.ui.components.InfoBanner
import com.gentlefit.jigsaw.ui.components.PuzzleCard
import com.gentlefit.jigsaw.ui.components.PuzzleThumbnail
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

private const val PAGE = 24

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryViewModel(private val c: AppContainer) : ViewModel() {
    val category = MutableStateFlow<String?>(null)
    private val limit = MutableStateFlow(PAGE)
    val loadingMore = MutableStateFlow(false)
    val refreshing = MutableStateFlow(false)

    val puzzles: StateFlow<List<PuzzleEntity>> = combine(category, limit) { cat, l -> cat to l }
        .flatMapLatest { (cat, l) -> c.db.puzzles().observeGallery(cat, l) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cachedCount: StateFlow<Int> = category.flatMapLatest { c.db.puzzles().observeGalleryCount(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val bundledCount = c.db.puzzles().observeBundledCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val meta: StateFlow<CatalogMeta> = c.catalog.meta
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogMeta())

    val mystery = c.db.puzzles().observeMystery()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val collections: StateFlow<List<CollectionWithState>> = c.progress.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val balance = c.progress.observeBalance()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Re-evaluated each minute so the daily puzzle rolls over at local midnight. */
    private val today = flow {
        while (true) {
            emit(LocalDate.now())
            delay(60_000)
        }
    }.distinctUntilChanged()

    val daily: StateFlow<DailyPuzzle?> = combine(today, meta, bundledCount) { d, _, _ -> d }
        .mapLatest { c.catalog.dailyFor(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isSample get() = c.catalog.isSampleCatalog

    fun selectCategory(cat: String?) {
        category.value = cat
        limit.value = PAGE
    }

    /** Show more cached rows, fetching the next catalog page when we run out. */
    fun loadMore() {
        if (loadingMore.value) return
        viewModelScope.launch {
            loadingMore.value = true
            try {
                if (puzzles.value.size >= cachedCount.value) c.catalog.loadMore(category.value)
                limit.value = limit.value + PAGE
            } finally {
                loadingMore.value = false
            }
        }
    }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                c.catalog.refresh()
            } finally {
                refreshing.value = false
            }
        }
    }
}

@Composable
fun GalleryScreen(onOpenPuzzle: (String) -> Unit, onOpenCollection: (String) -> Unit) {
    val vm = appViewModel { GalleryViewModel(it) }
    val puzzles by vm.puzzles.collectAsStateWithLifecycle()
    val cat by vm.category.collectAsStateWithLifecycle()
    val cached by vm.cachedCount.collectAsStateWithLifecycle()
    val bundled by vm.bundledCount.collectAsStateWithLifecycle()
    val meta by vm.meta.collectAsStateWithLifecycle()
    val daily by vm.daily.collectAsStateWithLifecycle()
    val mystery by vm.mystery.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val balance by vm.balance.collectAsStateWithLifecycle()
    val loadingMore by vm.loadingMore.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()

    val gridState = rememberLazyGridState()
    val nearEnd by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 6
        }
    }
    LaunchedEffect(nearEnd, puzzles.size, cat) {
        if (nearEnd) vm.loadMore()
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "GentleFit Jigsaw",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                CoinBadge(balance)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            daily?.let { DailyCard(it, onClick = { onOpenPuzzle(it.puzzle.id) }) }
        }
        if (mystery.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    SectionTitle("Mystery puzzles")
                    Text(
                        "The picture stays hidden until you finish — watch it appear as pieces fit together.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(mystery, key = { it.id }) { p ->
                            PuzzleCard(
                                puzzle = p,
                                subtitle = p.category,
                                onClick = { onOpenPuzzle(p.id) },
                                modifier = Modifier.width(150.dp),
                            )
                        }
                    }
                }
            }
        }
        if (collections.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    SectionTitle("Bonus collections")
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        collections.forEach { cws ->
                            OutlinedButton(
                                onClick = { onOpenCollection(cws.collection.id) },
                                modifier = Modifier.heightIn(min = 56.dp),
                            ) {
                                Text(
                                    if (cws.unlocked) cws.collection.title
                                    else "${cws.collection.title} · ${cws.collection.cost} coins",
                                )
                            }
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                SectionTitle("Gallery")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = cat == null,
                            onClick = { vm.selectCategory(null) },
                            label = { Text("All") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                    items(GALLERY_CATEGORIES) { name ->
                        FilterChip(
                            selected = cat == name,
                            onClick = { vm.selectCategory(name) },
                            label = { Text(name) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                CatalogStatus(meta, cached, bundled, vm.isSample, refreshing, onRetry = vm::refresh)
            }
        }
        items(puzzles, key = { it.id }) { p ->
            PuzzleCard(puzzle = p, subtitle = p.category, onClick = { onOpenPuzzle(p.id) })
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                when {
                    loadingMore -> CircularProgressIndicator()
                    puzzles.isEmpty() -> Text("No puzzles here yet.", style = MaterialTheme.typography.bodyLarge)
                    else -> Text(
                        "Showing ${puzzles.size} of ${maxOf(cached, puzzles.size)} puzzles loaded",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun DailyCard(daily: DailyPuzzle, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "Today's free daily puzzle: ${if (daily.puzzle.mysteryEligible) "mystery" else daily.puzzle.title}"
        },
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PuzzleThumbnail(daily.puzzle, Modifier.size(120.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Daily puzzle · free", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(
                        if (daily.puzzle.mysteryEligible) "Mystery picture" else daily.puzzle.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        DateFormat.getDateInstance(DateFormat.FULL).format(
                            Date.from(daily.date.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant())
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            if (!daily.fresh) {
                Spacer(Modifier.height(12.dp))
                InfoBanner("Today's new daily puzzle isn't available right now, so here is a picture from your offline collection.")
            }
        }
    }
}

@Composable
private fun CatalogStatus(
    meta: CatalogMeta,
    cached: Int,
    bundled: Int,
    sample: Boolean,
    refreshing: Boolean,
    onRetry: () -> Unit,
) {
    val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            buildString {
                append("Catalog: ${bundled} puzzles built in")
                if (meta.remoteTotal > 0) append(" + ${"%,d".format(meta.remoteTotal)} online")
                if (sample) append(" (sample catalog)")
                append(".")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val failedSinceSuccess = meta.lastError != null && meta.lastAttemptAt > meta.lastSuccessAt
        if (failedSinceSuccess) {
            InfoBanner(
                if (meta.lastSuccessAt > 0) "Couldn't check for new puzzles. Showing the gallery saved on ${fmt.format(Date(meta.lastSuccessAt))}."
                else "Couldn't reach the online gallery. Your built-in puzzles are ready to play offline."
            )
            OutlinedButton(onClick = onRetry, enabled = !refreshing, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (refreshing) "Checking…" else "Try again")
            }
        } else if (meta.lastSuccessAt > 0) {
            Text(
                "Gallery updated ${fmt.format(Date(meta.lastSuccessAt))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
