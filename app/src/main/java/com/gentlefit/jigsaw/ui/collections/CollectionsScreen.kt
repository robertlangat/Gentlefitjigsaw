package com.gentlefit.jigsaw.ui.collections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gentlefit.jigsaw.AppContainer
import com.gentlefit.jigsaw.data.CollectionWithState
import com.gentlefit.jigsaw.data.db.RedeemResult
import com.gentlefit.jigsaw.ui.appViewModel
import com.gentlefit.jigsaw.ui.components.CoinBadge
import com.gentlefit.jigsaw.ui.components.InfoBanner
import com.gentlefit.jigsaw.ui.components.PuzzleCard
import com.gentlefit.jigsaw.ui.components.ScreenHeader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class CollectionsViewModel(private val c: AppContainer) : ViewModel() {
    val balance = c.progress.observeBalance().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val collections = c.progress.observeCollections().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val history = c.progress.observeTransactions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    suspend fun redeem(id: String) = c.progress.redeem(id)
}

fun redeemMessage(r: RedeemResult, cws: CollectionWithState, balance: Int) = when (r) {
    RedeemResult.SUCCESS -> "Unlocked “${cws.collection.title}”. Its puzzles are now in your gallery."
    RedeemResult.ALREADY_UNLOCKED -> "You already own this collection."
    RedeemResult.NOT_ENOUGH_COINS -> "You need ${cws.collection.cost - balance} more coins."
    RedeemResult.UNKNOWN_COLLECTION -> "This collection isn't available."
}

@Composable
fun CollectionsScreen(onOpenCollection: (String) -> Unit) {
    val vm = appViewModel { CollectionsViewModel(it) }
    val balance by vm.balance.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<CollectionWithState?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val fmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Coins & collections", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f).semantics { heading() })
                CoinBadge(balance)
            }
        }
        item {
            Text(
                "Earn coins by finishing puzzles and spend them on bonus collections. Coins can't be bought and have no cash value. The starter puzzles, the gallery and the daily puzzle are always free.",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        message?.let { m -> item { InfoBanner(m) } }
        items(collections, key = { it.collection.id }) { cws ->
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(cws.collection.title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (cws.unlocked) "Unlocked" else "${cws.collection.cost} coins",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { onOpenCollection(cws.collection.id) }, modifier = Modifier.heightIn(min = 56.dp)) {
                            Text(if (cws.unlocked) "Open" else "Preview")
                        }
                        if (!cws.unlocked) {
                            Button(
                                onClick = { confirm = cws },
                                enabled = balance >= cws.collection.cost,
                                modifier = Modifier.heightIn(min = 56.dp),
                            ) { Text("Unlock") }
                        }
                    }
                }
            }
        }
        item { Text("Coin history", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }) }
        if (history.isEmpty()) {
            item { Text("No coins yet — finish a puzzle to earn your first.", style = MaterialTheme.typography.bodyLarge) }
        }
        items(history, key = { it.id }) { t ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(t.note, style = MaterialTheme.typography.bodyLarge)
                    Text(fmt.format(Date(t.createdAt)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(if (t.amount >= 0) "+${t.amount}" else "${t.amount}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    confirm?.let { cws ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Unlock ${cws.collection.title}?") },
            text = { Text("This uses ${cws.collection.cost} of your $balance coins.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    scope.launch { message = redeemMessage(vm.redeem(cws.collection.id), cws, balance) }
                }) { Text("Unlock") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Not now") } },
        )
    }
}

class CollectionDetailViewModel(c: AppContainer, id: String) : ViewModel() {
    val collection = c.progress.observeCollections().combine(c.progress.observeBalance()) { list, bal ->
        list.firstOrNull { it.collection.id == id } to bal
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null to 0)
    val puzzles = c.db.puzzles().observeCollectionPuzzles(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val repo = c.progress
    suspend fun redeem(id: String) = repo.redeem(id)
}

@Composable
fun CollectionDetailScreen(collectionId: String, onBack: () -> Unit, onOpenPuzzle: (String) -> Unit) {
    val vm = appViewModel(key = "collection-$collectionId") { CollectionDetailViewModel(it, collectionId) }
    val state by vm.collection.collectAsStateWithLifecycle()
    val puzzles by vm.puzzles.collectAsStateWithLifecycle()
    val (cws, balance) = state
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        ScreenHeader(cws?.collection?.title ?: "Collection", onBack = onBack, trailing = { CoinBadge(balance) })
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (cws != null && !cws.unlocked) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Unlock all ${puzzles.size} puzzles for ${cws.collection.cost} coins.", style = MaterialTheme.typography.bodyLarge)
                        Button(
                            onClick = { scope.launch { message = redeemMessage(vm.redeem(collectionId), cws, balance) } },
                            enabled = balance >= cws.collection.cost,
                            modifier = Modifier.heightIn(min = 56.dp),
                        ) { Text("Unlock for ${cws.collection.cost} coins") }
                        if (balance < cws.collection.cost) {
                            Text(
                                "You have $balance coins. Finish a few more puzzles to earn the rest.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            message?.let { m -> item(span = { GridItemSpan(maxLineSpan) }) { InfoBanner(m) } }
            items(puzzles, key = { it.id }) { p ->
                PuzzleCard(p, p.category, onClick = { onOpenPuzzle(p.id) }, locked = cws?.unlocked != true)
            }
        }
    }
}
