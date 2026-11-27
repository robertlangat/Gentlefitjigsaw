package com.gentlefit.jigsaw.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gentlefit.jigsaw.AppContainer
import com.gentlefit.jigsaw.data.db.DownloadStatus
import com.gentlefit.jigsaw.data.db.PuzzleEntity
import com.gentlefit.jigsaw.data.db.isMystery
import com.gentlefit.jigsaw.ui.appViewModel
import com.gentlefit.jigsaw.ui.components.PuzzleThumbnail
import com.gentlefit.jigsaw.ui.components.ScreenHeader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class LibraryRow(
    val puzzle: PuzzleEntity,
    val detail: String,
    val progress: Float? = null,
    val resume: Triple<String, Int, Boolean>? = null,
    val reveal: Boolean = false,
)

class MyPuzzlesViewModel(c: AppContainer) : ViewModel() {
    private val completions = c.progress.observeCompletions()

    val inProgress = c.progress.observeInProgress().combine(completions) { saves, done ->
        val puzzles = c.db.puzzles().getAll(saves.map { it.puzzleId }.distinct()).associateBy { it.id }
        saves.mapNotNull { s ->
            val p = puzzles[s.puzzleId] ?: return@mapNotNull null
            LibraryRow(
                puzzle = p,
                detail = "${s.placedCount} of ${s.pieceCount} pieces" + if (s.mystery) " · mystery" else "",
                progress = s.placedCount / s.pieceCount.toFloat(),
                resume = Triple(s.puzzleId, s.pieceCount, s.mystery),
                reveal = done.any { it.puzzleId == p.id && it.mystery },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites = c.progress.observeFavorites().combine(completions) { list, done ->
        list.map { p -> LibraryRow(p, p.category, reveal = done.any { it.puzzleId == p.id && it.mystery }) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads = c.downloads.observeAll().combine(completions) { list, done ->
        val puzzles = c.db.puzzles().getAll(list.map { it.puzzleId }).associateBy { it.id }
        list.mapNotNull { d ->
            val p = puzzles[d.puzzleId] ?: return@mapNotNull null
            val status = when (d.status) {
                DownloadStatus.DONE -> "Downloaded · plays offline"
                DownloadStatus.QUEUED -> "Waiting to download"
                DownloadStatus.DOWNLOADING -> "Downloading…"
                else -> "Download failed — open to retry"
            }
            LibraryRow(p, status, reveal = done.any { it.puzzleId == p.id && it.mystery })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val completed = completions.combine(c.db.puzzles().observeCollections()) { done, _ ->
        val puzzles = c.db.puzzles().getAll(done.map { it.puzzleId }.distinct()).associateBy { it.id }
        done.mapNotNull { d ->
            val p = puzzles[d.puzzleId] ?: return@mapNotNull null
            LibraryRow(
                p,
                "${d.pieceCount} pieces" + (if (d.mystery) " · mystery" else "") +
                    if (d.timesCompleted > 1) " · finished ${d.timesCompleted} times" else "",
                reveal = true,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
fun MyPuzzlesScreen(
    onOpenPuzzle: (String) -> Unit,
    onResume: (String, Int, Boolean) -> Unit,
) {
    val vm = appViewModel { MyPuzzlesViewModel(it) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val inProgress by vm.inProgress.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val completed by vm.completed.collectAsStateWithLifecycle()

    val sections = listOf(
        "In Progress" to inProgress,
        "Favorites" to favorites,
        "Downloads" to downloads,
        "Completed" to completed,
    )
    val empty = listOf(
        "Puzzles you've started will appear here, ready to continue.",
        "Tap the heart on any puzzle to keep it here.",
        "Download online puzzles to play them without a connection.",
        "Finished puzzles will be collected here.",
    )

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("My Puzzles")
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp) {
            sections.forEachIndexed { i, (name, rows) ->
                Tab(
                    selected = tab == i,
                    onClick = { tab = i },
                    text = { Text("$name (${rows.size})") },
                    modifier = Modifier.heightIn(min = 56.dp),
                )
            }
        }
        val rows = sections[tab].second
        if (rows.isEmpty()) {
            Text(empty[tab], style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(24.dp))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(rows, key = { row -> row.puzzle.id + row.detail }) { row ->
                    LibraryItem(row, onClick = {
                        val r = row.resume
                        if (r != null) onResume(r.first, r.second, r.third) else onOpenPuzzle(row.puzzle.id)
                    })
                }
            }
        }
    }
}

@Composable
private fun LibraryItem(row: LibraryRow, onClick: () -> Unit) {
    val name = if (row.puzzle.isMystery && !row.reveal) "Mystery puzzle" else row.puzzle.title
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "$name, ${row.detail}" + if (row.resume != null) ". Tap to continue." else ""
        },
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PuzzleThumbnail(row.puzzle, Modifier.size(84.dp), revealMystery = row.reveal)
            Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(row.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                row.progress?.let {
                    LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
        }
    }
}
