package com.gentlefit.jigsaw.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gentlefit.jigsaw.AppContainer
import com.gentlefit.jigsaw.data.db.DownloadEntity
import com.gentlefit.jigsaw.data.db.DownloadStatus
import com.gentlefit.jigsaw.data.db.PuzzleEntity
import com.gentlefit.jigsaw.data.db.RedeemResult
import com.gentlefit.jigsaw.data.db.isBundled
import com.gentlefit.jigsaw.data.db.isMystery
import com.gentlefit.jigsaw.engine.Difficulty
import com.gentlefit.jigsaw.engine.Rewards
import com.gentlefit.jigsaw.ui.appViewModel
import com.gentlefit.jigsaw.ui.components.CoinBadge
import com.gentlefit.jigsaw.ui.components.InfoBanner
import com.gentlefit.jigsaw.ui.components.PuzzleThumbnail
import com.gentlefit.jigsaw.ui.components.ScreenHeader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DetailViewModel(private val c: AppContainer, val puzzleId: String) : ViewModel() {
    private val scope = viewModelScope
    val puzzle = c.db.puzzles().observe(puzzleId).stateIn(scope, SharingStarted.Eagerly, null)
    val favorite = c.progress.observeIsFavorite(puzzleId).stateIn(scope, SharingStarted.Eagerly, false)
    val download = c.downloads.observe(puzzleId).stateIn(scope, SharingStarted.Eagerly, null)
    val saves = c.progress.observeSavesFor(puzzleId).stateIn(scope, SharingStarted.Eagerly, emptyList())
    val completions = c.progress.observeCompletionsFor(puzzleId).stateIn(scope, SharingStarted.Eagerly, emptyList())
    val unlocked = c.progress.observeUnlockedIds().stateIn(scope, SharingStarted.Eagerly, emptySet())
    val balance = c.progress.observeBalance().stateIn(scope, SharingStarted.Eagerly, 0)
    val settings = c.settings.settings.stateIn(scope, SharingStarted.Eagerly, null)
    val collectionCost = combine(puzzle, unlocked) { p, _ -> p?.collectionId?.let { c.db.puzzles().getCollection(it) } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun toggleFavorite() = scope.launch { c.progress.setFavorite(puzzleId, !favorite.value) }
    fun download() = scope.launch { c.downloads.enqueue(puzzleId) }
    fun removeDownload() = scope.launch { c.downloads.remove(puzzleId) }
    fun rememberPieceCount(n: Int) = scope.launch { c.settings.setLastPieceCount(n) }
    suspend fun resetSave(pieces: Int, mystery: Boolean) = c.progress.deleteSave(puzzleId, pieces, mystery)
    suspend fun unlock(collectionId: String): RedeemResult = c.progress.redeem(collectionId)

    fun isLocked(p: PuzzleEntity, unlocked: Set<String>) = c.progress.isLocked(p, unlocked)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PuzzleDetailScreen(
    puzzleId: String,
    onBack: () -> Unit,
    onPlay: (pieces: Int, mystery: Boolean) -> Unit,
    onOpenCollection: (String) -> Unit,
) {
    val vm = appViewModel(key = "detail-$puzzleId") { DetailViewModel(it, puzzleId) }
    val puzzle by vm.puzzle.collectAsStateWithLifecycle()
    val favorite by vm.favorite.collectAsStateWithLifecycle()
    val download by vm.download.collectAsStateWithLifecycle()
    val saves by vm.saves.collectAsStateWithLifecycle()
    val completions by vm.completions.collectAsStateWithLifecycle()
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    val balance by vm.balance.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val collection by vm.collectionCost.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val p = puzzle
    if (p == null) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val mystery = p.isMystery
    val locked = vm.isLocked(p, unlocked)
    var selected by remember(settings?.lastPieceCount) { mutableStateOf(settings?.lastPieceCount ?: 36) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmRestart by remember { mutableStateOf(false) }
    val completedHere = completions.any { it.pieceCount == selected && it.mystery == mystery }
    val revealed = !mystery || completions.any { it.mystery }

    val save = saves.firstOrNull { it.pieceCount == selected && it.mystery == mystery && it.completedAt == null && it.placedCount > 0 }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        ScreenHeader(
            title = if (revealed) p.title else "Mystery puzzle",
            onBack = onBack,
            trailing = {
                IconButton(onClick = { vm.toggleFavorite() }, modifier = Modifier.semantics {
                    stateDescription = if (favorite) "In favorites" else "Not in favorites"
                }) {
                    Icon(
                        if (favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
            },
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PuzzleThumbnail(
                    p,
                    Modifier.fillMaxWidth().widthIn(max = 520.dp),
                    revealMystery = revealed,
                    locked = locked,
                )
            }
            Text(
                buildString {
                    append(p.category)
                    if (mystery) append(" · Mystery mode: the picture stays hidden until you finish")
                },
                style = MaterialTheme.typography.bodyLarge,
            )

            if (locked && collection != null) {
                val col = collection!!
                InfoBanner("Part of the “${col.title}” bonus collection. Unlock it with coins you earn by finishing puzzles.")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                message = when (vm.unlock(col.id)) {
                                    RedeemResult.SUCCESS -> "Unlocked “${col.title}”. Enjoy!"
                                    RedeemResult.ALREADY_UNLOCKED -> "Already unlocked."
                                    RedeemResult.NOT_ENOUGH_COINS -> "You need ${col.cost - balance} more coins. Finish a few more puzzles to earn them."
                                    RedeemResult.UNKNOWN_COLLECTION -> "This collection isn't available."
                                }
                            }
                        },
                        enabled = balance >= col.cost,
                        modifier = Modifier.heightIn(min = 56.dp),
                    ) { Text("Unlock for ${col.cost} coins") }
                    CoinBadge(balance)
                }
                OutlinedButton(onClick = { onOpenCollection(col.id) }, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text("See the collection")
                }
            } else {
                Text("Number of pieces", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Difficulty.PIECE_COUNTS.forEach { n ->
                        val inProgress = saves.any { it.pieceCount == n && it.mystery == mystery && it.completedAt == null && it.placedCount > 0 }
                        val done = completions.any { it.pieceCount == n && it.mystery == mystery }
                        FilterChip(
                            selected = selected == n,
                            onClick = { selected = n; vm.rememberPieceCount(n) },
                            label = {
                                Text(
                                    "$n" + when {
                                        inProgress -> " · saved"
                                        done -> " · done"
                                        else -> ""
                                    }
                                )
                            },
                            modifier = Modifier.heightIn(min = 52.dp),
                        )
                    }
                }
                Text(
                    if (completedHere) "You've finished this size before — replay any time. Coins are awarded once per puzzle and size."
                    else "Finish to earn ${Rewards.coinsFor(selected, mystery)} coins.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (save != null) {
                    Button(onClick = { onPlay(selected, mystery) }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
                        Text("Continue (${save.placedCount} of $selected placed)")
                    }
                    OutlinedButton(onClick = { confirmRestart = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text("Start over")
                    }
                } else {
                    Button(onClick = { onPlay(selected, mystery) }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
                        Text(if (completedHere) "Play again" else "Start puzzle")
                    }
                }
            }

            if (!p.isBundled) DownloadRow(download, onDownload = vm::download, onRemove = vm::removeDownload)
            else Text("Included with the app — always available offline.", style = MaterialTheme.typography.bodyMedium)

            message?.let { InfoBanner(it) }

            if (revealed) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Image credit", style = MaterialTheme.typography.titleSmall)
                        Text("${p.author} · ${p.license}", style = MaterialTheme.typography.bodySmall)
                        if (p.sourceUrl.isNotBlank()) Text(p.sourceUrl, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmRestart) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text("Start over?") },
            text = { Text("Your saved progress for the $selected-piece puzzle will be replaced with a fresh board.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestart = false
                    scope.launch {
                        vm.resetSave(selected, mystery)
                        onPlay(selected, mystery)
                    }
                }) { Text("Start over") }
            },
            dismissButton = { TextButton(onClick = { confirmRestart = false }) { Text("Keep my progress") } },
        )
    }
}

@Composable
private fun DownloadRow(d: DownloadEntity?, onDownload: () -> Unit, onRemove: () -> Unit) {
    val status = d?.status
    val label = when (status) {
        null -> "Not downloaded"
        DownloadStatus.QUEUED -> "Waiting to download…"
        DownloadStatus.DOWNLOADING -> "Downloading…"
        DownloadStatus.DONE -> "Downloaded · plays offline"
        DownloadStatus.FAILED -> "Download failed. Check your connection and try again."
        else -> status
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Offline download: $label" },
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        when (status) {
            DownloadStatus.DONE -> OutlinedButton(onClick = onRemove, modifier = Modifier.heightIn(min = 56.dp)) {
                Icon(Icons.Outlined.Delete, contentDescription = null)
                Text("  Remove download")
            }
            DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 56.dp)) { Text("Cancel") }
            }
            else -> OutlinedButton(onClick = onDownload, modifier = Modifier.heightIn(min = 56.dp)) {
                Icon(Icons.Outlined.CloudDownload, contentDescription = null)
                Text("  Download for offline play")
            }
        }
        Text(
            "Removing a download keeps your saved progress.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
