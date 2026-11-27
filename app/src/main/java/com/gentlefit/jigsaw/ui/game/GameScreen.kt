package com.gentlefit.jigsaw.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gentlefit.jigsaw.data.CompletionReward
import com.gentlefit.jigsaw.data.settings.BoardBackground
import com.gentlefit.jigsaw.ui.appViewModel
import kotlinx.coroutines.delay

@Composable
fun GameScreen(
    puzzleId: String,
    pieceCount: Int,
    mystery: Boolean,
    onExit: () -> Unit,
    onPlayAgain: (String, Int, Boolean) -> Unit,
) {
    val vm = appViewModel(key = "game-$puzzleId-$pieceCount-$mystery") { GameViewModel(it, puzzleId, pieceCount, mystery) }
    val load by vm.load.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.saveNow() }

    when (val l = load) {
        GameLoad.Loading -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Laying out the pieces…", style = MaterialTheme.typography.bodyLarge)
            }
        }
        is GameLoad.Failed -> Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(l.message, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onExit, modifier = Modifier.heightIn(min = 56.dp)) { Text("Go back") }
        }
        is GameLoad.Ready -> GameContent(vm, l, onExit, onPlayAgain)
    }
}

@Composable
private fun GameContent(
    vm: GameViewModel,
    ready: GameLoad.Ready,
    onExit: () -> Unit,
    onPlayAgain: (String, Int, Boolean) -> Unit,
) {
    val game = ready.game
    val revision by vm.revision.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val edgesOnly by vm.edgesOnly.collectAsStateWithLifecycle()
    val showPreview by vm.showPreview.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val completion by vm.completion.collectAsStateWithLifecycle()

    val transform = remember { BoardTransform() }
    val dragState = remember { DragState() }
    val trayBounds = remember { arrayOf(Rect.Zero) }
    var showBackgrounds by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val liftPx = with(density) { 40.dp.toPx() }
    val minCellPx = with(density) { 72.dp.toPx() }

    fun endDrag() {
        val id = dragState.pieceId ?: return
        val cell = transform.cellPx
        val topLeft = dragState.pieceTopLeft(cell)
        val center = topLeft + Offset(cell / 2f, cell / 2f)
        val board = Rect(transform.rootOffset, transform.size.toSize())
        when {
            trayBounds[0].contains(dragState.pointer) -> if (!dragState.fromTray) vm.returnToTray(id)
            board.contains(center) -> {
                val b = transform.toBoard(topLeft - transform.rootOffset)
                vm.drop(id, b.x, b.y)
            }
            else -> Unit // released outside the board: the piece stays where it was
        }
        dragState.clear()
    }

    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        delay(3500)
        vm.clearMessage(m)
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val landscape = maxWidth > maxHeight
            val trayItem = if (landscape) 84.dp else 76.dp
            Column(Modifier.fillMaxSize()) {
                GameTopBar(
                    title = if (vm.mystery) "Mystery puzzle" else ready.puzzle.title,
                    placed = game.placedCount,
                    total = game.pieceCount,
                    onBack = onExit,
                    onZoomIn = { transform.zoomBy(1.4f, transform.maxZoom(minCellPx)) },
                    onZoomOut = { transform.zoomBy(1f / 1.4f, transform.maxZoom(minCellPx)) },
                )
                val board: @Composable (Modifier) -> Unit = { m ->
                    BoardView(
                        game = game,
                        graphics = ready.graphics,
                        image = ready.image,
                        revision = revision,
                        background = settings.background,
                        tapMode = settings.tapToPlace,
                        selected = selected,
                        complete = game.isComplete,
                        transform = transform,
                        dragState = dragState,
                        minCellPx = minCellPx,
                        onTapCell = vm::tapCell,
                        onTapLoose = { id ->
                            vm.bringToFront(id)
                            vm.select(id)
                        },
                        onDragEnd = ::endDrag,
                        modifier = m.clip(RoundedCornerShape(0.dp)),
                    )
                }
                val tray: @Composable (Modifier) -> Unit = { m ->
                    PieceTray(
                        game = game,
                        graphics = ready.graphics,
                        image = ready.image,
                        revision = revision,
                        edgesOnly = edgesOnly,
                        selected = selected,
                        dragState = dragState,
                        vertical = landscape,
                        itemSize = trayItem,
                        liftPx = liftPx,
                        onSelect = vm::select,
                        onDragEnd = ::endDrag,
                        onToggleEdges = vm::toggleEdges,
                        modifier = m.onGloballyPositioned { trayBounds[0] = it.boundsInRoot() },
                    )
                }
                if (landscape) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        board(Modifier.weight(1f).fillMaxHeight())
                        tray(Modifier.width(trayItem + 64.dp).fillMaxHeight())
                    }
                } else {
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        board(Modifier.weight(1f).fillMaxWidth())
                        tray(Modifier.fillMaxWidth().height(trayItem + 72.dp))
                    }
                }
                ActionBar(
                    mystery = vm.mystery,
                    canUndo = revision >= 0 && game.canUndo,
                    onHint = vm::hint,
                    onUndo = vm::undo,
                    onPreview = { vm.setPreview(true) },
                    onBackground = { showBackgrounds = true },
                    onMore = { showMore = true },
                )
            }
        }

        // The carried piece, drawn above everything at the board's scale.
        val draggingId = dragState.pieceId
        if (draggingId != null) {
            val overlayRoot = remember { FloatArray(2) }
            Canvas(
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { val p = it.positionInRoot(); overlayRoot[0] = p.x; overlayRoot[1] = p.y }
            ) {
                val cell = transform.cellPx
                val tl = dragState.pieceTopLeft(cell) - Offset(overlayRoot[0], overlayRoot[1])
                drawPiece(ready.graphics, ready.image, draggingId, tl, cell, highlight = Highlight)
            }
        }

        message?.let { m ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 72.dp, start = 16.dp, end = 16.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    m.text,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }

        completion?.let { reward ->
            CompletionOverlay(
                image = ready.image,
                title = ready.puzzle.title,
                pieces = game.pieceCount,
                reward = reward,
                onDone = onExit,
                onPlayAgain = { onPlayAgain(ready.puzzle.id, game.pieceCount, vm.mystery) },
            )
        }
    }

    if (showPreview && !vm.mystery) {
        Dialog(onDismissRequest = { vm.setPreview(false) }) {
            Surface(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Reference picture", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    Image(
                        ready.image,
                        contentDescription = "The finished picture: ${ready.puzzle.title}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { vm.setPreview(false) }, modifier = Modifier.heightIn(min = 56.dp)) { Text("Close") }
                }
            }
        }
    }

    if (showBackgrounds) {
        AlertDialog(
            onDismissRequest = { showBackgrounds = false },
            title = { Text("Board background") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    BoardBackground.entries.forEach { b ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .selectable(selected = settings.background == b, role = Role.RadioButton) {
                                    vm.setBackground(b)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.background == b, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(b.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBackgrounds = false }) { Text("Done") } },
        )
    }

    if (showMore) {
        AlertDialog(
            onDismissRequest = { showMore = false },
            title = { Text("More options") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = { vm.gatherLoose(); showMore = false },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) { Text("Return board pieces to the tray") }
                    OutlinedButton(
                        onClick = { transform.reset(); showMore = false },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) { Text("Fit the whole board on screen") }
                    Text(
                        if (settings.tapToPlace) "Tap-to-place is on: tap a piece, then tap where it goes. You can change this in Settings."
                        else "Tip: you can also tap a piece in the tray, then tap where it goes on the board. Turn on Tap-to-place in Settings to make board pieces easier to pick up by tapping.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showMore = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun GameTopBar(
    title: String,
    placed: Int,
    total: Int,
    onBack: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 56.dp)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Gallery")
        }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.semantics { heading() })
            Text(
                "$placed of $total placed",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onZoomOut, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out", modifier = Modifier.size(28.dp))
        }
        IconButton(onClick = onZoomIn, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in", modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun ActionBar(
    mystery: Boolean,
    canUndo: Boolean,
    onHint: () -> Unit,
    onUndo: () -> Unit,
    onPreview: () -> Unit,
    onBackground: () -> Unit,
    onMore: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        ActionButton("Hint", Icons.Outlined.Lightbulb, onHint)
        ActionButton("Undo", Icons.AutoMirrored.Outlined.Undo, onUndo, enabled = canUndo)
        if (!mystery) ActionButton("Picture", Icons.Outlined.Image, onPreview)
        ActionButton("Background", Icons.Outlined.Palette, onBackground)
        ActionButton("More", Icons.Outlined.MoreHoriz, onMore)
    }
}

@Composable
private fun ActionButton(label: String, icon: ImageVector, onClick: () -> Unit, enabled: Boolean = true) {
    val color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .widthIn(min = 64.dp)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}

@Composable
private fun CompletionOverlay(
    image: ImageBitmap,
    title: String,
    pieces: Int,
    reward: CompletionReward,
    onDone: () -> Unit,
    onPlayAgain: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f))
            // Swallow touches so the finished board underneath can't be moved.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(24.dp).widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Puzzle complete!", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Image(
                image,
                contentDescription = "The finished picture: $title",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)),
            )
            Text("$title · $pieces pieces", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                when {
                    reward.coinsEarned > 0 -> "You earned ${reward.coinsEarned} coins."
                    reward.alreadyRewarded -> "You've already collected the coins for this puzzle at this size. Thanks for playing again!"
                    else -> "Well done!"
                },
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onPlayAgain, modifier = Modifier.heightIn(min = 56.dp)) { Text("Play again") }
                Button(onClick = onDone, modifier = Modifier.heightIn(min = 56.dp)) { Text("Done") }
            }
        }
    }
}
