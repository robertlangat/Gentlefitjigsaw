package com.gentlefit.jigsaw.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gentlefit.jigsaw.engine.JigsawGame
import com.gentlefit.jigsaw.engine.PuzzleLayout

@Composable
fun PieceTray(
    game: JigsawGame,
    graphics: PieceGraphics,
    image: ImageBitmap,
    revision: Long,
    edgesOnly: Boolean,
    selected: Int?,
    dragState: DragState,
    vertical: Boolean,
    itemSize: Dp,
    liftPx: Float,
    onSelect: (Int) -> Unit,
    onDragEnd: () -> Unit,
    onToggleEdges: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pieces = remember(game, revision, edgesOnly) { game.trayPieces(edgesOnly) }
    val total = remember(game, revision) { game.trayPieces().size }
    val loose = remember(game, revision) { game.loosePieces().size }

    Column(
        modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(vertical = 6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (loose > 0) "Tray: $total · on board: $loose" else "Tray: $total pieces",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
                maxLines = 2,
            )
            FilterChip(
                selected = edgesOnly,
                onClick = onToggleEdges,
                label = { Text("Edges") },
                modifier = Modifier.heightIn(min = 48.dp).semantics {
                    contentDescription = if (edgesOnly) "Showing edge pieces only. Tap to show all pieces." else "Show edge pieces only"
                },
            )
        }
        if (pieces.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        total == 0 -> "All pieces are out of the tray."
                        edgesOnly -> "No edge pieces left in the tray. Turn off “Edges” to see the rest."
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        } else if (vertical) {
            LazyColumn(
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize(),
            ) {
                items(pieces, key = { it }) { id ->
                    TrayPiece(id, game, graphics, image, id == selected, dragState, horizontalTray = false, itemSize, liftPx, onSelect, onDragEnd)
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(pieces, key = { it }) { id ->
                    TrayPiece(id, game, graphics, image, id == selected, dragState, horizontalTray = true, itemSize, liftPx, onSelect, onDragEnd)
                }
            }
        }
    }
}

@Composable
private fun TrayPiece(
    id: Int,
    game: JigsawGame,
    graphics: PieceGraphics,
    image: ImageBitmap,
    isSelected: Boolean,
    dragState: DragState,
    horizontalTray: Boolean,
    itemSize: Dp,
    liftPx: Float,
    onSelect: (Int) -> Unit,
    onDragEnd: () -> Unit,
) {
    val pos = remember { FloatArray(2) }
    val isEdge = game.layout.isEdgePiece(id)
    val beingDragged = dragState.pieceId == id
    val shape = RoundedCornerShape(10.dp)
    Canvas(
        Modifier
            .size(itemSize)
            .clip(shape)
            .then(
                if (isSelected) Modifier.border(3.dp, Highlight, shape) else Modifier
            )
            .onGloballyPositioned { val p = it.positionInRoot(); pos[0] = p.x; pos[1] = p.y }
            .semantics {
                contentDescription = (if (isEdge) "Edge piece" else "Piece") +
                    if (isSelected) ", selected. Tap the board where it belongs, or drag it there." else ". Tap to select, or drag it onto the board."
                selected = isSelected
            }
            .clickable(role = Role.Button, onClickLabel = "Select piece") { onSelect(id) }
            .pointerInput(id, horizontalTray) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Dragging across the tray scrolls it; dragging out of the tray picks the piece up.
                    val start = if (horizontalTray) {
                        awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    } else {
                        awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    }
                    if (start != null) {
                        val origin = Offset(pos[0], pos[1])
                        dragState.start(id, origin + start.position, Offset(0.5f, 0.5f), liftPx, fromTray = true)
                        drag(start.id) { change ->
                            dragState.pointer = origin + change.position
                            change.consume()
                        }
                        onDragEnd()
                    }
                }
            },
    ) {
        val reach = PuzzleLayout.TAB_REACH
        val cell = size.minDimension / (1f + 2f * reach)
        val left = (size.width - cell) / 2f
        val top = (size.height - cell) / 2f
        drawPiece(graphics, image, id, Offset(left, top), cell, alpha = if (beingDragged) 0.3f else 1f)
    }
}
