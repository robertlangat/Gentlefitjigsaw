package com.gentlefit.jigsaw.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import com.gentlefit.jigsaw.data.settings.BoardBackground
import com.gentlefit.jigsaw.engine.JigsawGame
import kotlin.math.floor
import kotlin.math.max
import kotlin.random.Random

/** Zoom and pan of the board, plus conversions between screen and board units. */
@Stable
class BoardTransform {
    var zoom by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    var size by mutableStateOf(IntSize.Zero)
    /** Board's top-left in root coordinates (for drags that start in the tray). */
    var rootOffset by mutableStateOf(Offset.Zero)

    var minX = 0f; var minY = 0f; var spanX = 1f; var spanY = 1f

    fun configure(game: JigsawGame) {
        minX = game.boardMinX
        minY = game.boardMinY
        spanX = game.boardMaxX + 1f - game.boardMinX
        spanY = game.boardMaxY + 1f - game.boardMinY
    }

    private fun fitCell(): Float =
        if (size.width == 0 || size.height == 0) 1f else minOf(size.width / spanX, size.height / spanY)

    val cellPx: Float get() = fitCell() * zoom

    fun maxZoom(minCellPx: Float): Float = max(3f, minCellPx / fitCell())

    private fun baseOrigin(z: Float): Offset {
        val c = fitCell() * z
        return Offset((size.width - spanX * c) / 2f, (size.height - spanY * c) / 2f)
    }

    /** Screen position (board-local px) of board point (minX, minY). */
    val origin: Offset get() = baseOrigin(zoom) + pan

    fun toScreen(bx: Float, by: Float): Offset =
        Offset(origin.x + (bx - minX) * cellPx, origin.y + (by - minY) * cellPx)

    fun toBoard(local: Offset): Offset =
        Offset((local.x - origin.x) / cellPx + minX, (local.y - origin.y) / cellPx + minY)

    fun reset() {
        zoom = 1f
        pan = Offset.Zero
    }

    fun applyGesture(zoomChange: Float, panChange: Offset, focal: Offset, maxZoom: Float) {
        val oldCell = cellPx
        val oldOrigin = origin
        val newZoom = (zoom * zoomChange).coerceIn(1f, maxZoom)
        val newCell = fitCell() * newZoom
        val newOrigin = focal - (focal - oldOrigin) * (newCell / oldCell) + panChange
        zoom = newZoom
        pan = clampPan(newOrigin - baseOrigin(newZoom), newZoom)
    }

    fun zoomBy(factor: Float, maxZoom: Float) =
        applyGesture(factor, Offset.Zero, Offset(size.width / 2f, size.height / 2f), maxZoom)

    private fun clampPan(p: Offset, z: Float): Offset {
        val c = fitCell() * z
        val limX = max(0f, (spanX * c - size.width) / 2f) + size.width * 0.25f
        val limY = max(0f, (spanY * c - size.height) / 2f) + size.height * 0.25f
        return Offset(p.x.coerceIn(-limX, limX), p.y.coerceIn(-limY, limY))
    }
}

/** A piece being carried by the player's finger, drawn above everything. */
@Stable
class DragState {
    var pieceId by mutableStateOf<Int?>(null)
        private set
    /** Pointer in root coordinates. */
    var pointer by mutableStateOf(Offset.Zero)
    /** Where inside its cell the piece is held (cell units). */
    var grab = Offset(0.5f, 0.5f)
        private set
    /** Lift above the finger so the piece isn't hidden under it (px). */
    var lift = 0f
        private set
    var fromTray = false
        private set

    fun start(id: Int, pointerRoot: Offset, grab: Offset, lift: Float, fromTray: Boolean) {
        this.grab = grab
        this.lift = lift
        this.fromTray = fromTray
        pointer = pointerRoot
        pieceId = id
    }

    fun clear() {
        pieceId = null
    }

    /** Top-left of the carried piece's cell, root coordinates. */
    fun pieceTopLeft(cellPx: Float): Offset =
        Offset(pointer.x - grab.x * cellPx, pointer.y - lift - grab.y * cellPx)
}

@Composable
fun BoardView(
    game: JigsawGame,
    graphics: PieceGraphics,
    image: androidx.compose.ui.graphics.ImageBitmap,
    revision: Long,
    background: BoardBackground,
    tapMode: Boolean,
    selected: Int?,
    complete: Boolean,
    transform: BoardTransform,
    dragState: DragState,
    minCellPx: Float,
    onTapCell: (row: Int, col: Int) -> Unit,
    onTapLoose: (id: Int) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    transform.configure(game)
    // Rebuilt only when the set of placed pieces changes.
    val placedPath = remember(game, game.placedCount) { graphics.placedPath(game.placedPieces()) }
    val felt = remember { List(900) { Offset(Random.nextFloat(), Random.nextFloat()) } }
    val draggingId = dragState.pieceId

    Canvas(
        modifier
            .fillMaxSize()
            .onGloballyPositioned {
                transform.size = it.size
                transform.rootOffset = it.positionInRoot()
            }
            .semantics {
                contentDescription = "Puzzle board. ${game.placedCount} of ${game.pieceCount} pieces placed." +
                    if (selected != null) " A piece is selected: tap where it belongs." else ""
            }
            .pointerInput(game, tapMode) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = transform.toBoard(down.position)
                    val hit = game.hitTestLoose(start.x, start.y)
                    if (hit != null && !tapMode) {
                        // Pick up a loose piece and carry it.
                        down.consume()
                        dragState.start(
                            id = hit,
                            pointerRoot = transform.rootOffset + down.position,
                            grab = Offset(start.x - game.xOf(hit), start.y - game.yOf(hit)),
                            lift = 0f,
                            fromTray = false,
                        )
                        var travelled = 0f
                        drag(down.id) { change ->
                            travelled += (change.position - change.previousPosition).getDistance()
                            dragState.pointer = transform.rootOffset + change.position
                            change.consume()
                        }
                        if (travelled < slop) {
                            dragState.clear()
                            onTapLoose(hit)
                        } else {
                            onDragEnd()
                        }
                    } else {
                        // Pan / pinch-zoom, or a tap.
                        var moved = 0f
                        var transforming = false
                        do {
                            val event = awaitPointerEvent()
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (!transforming) {
                                moved += panChange.getDistance()
                                if (event.changes.size > 1 || moved > slop) transforming = true
                            }
                            if (transforming) {
                                transform.applyGesture(
                                    zoomChange, panChange, event.calculateCentroid(useCurrent = false),
                                    transform.maxZoom(minCellPx),
                                )
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (!transforming) {
                            if (hit != null) onTapLoose(hit)
                            else {
                                val col = floor(start.x).toInt()
                                val row = floor(start.y).toInt()
                                if (row in 0 until game.rows && col in 0 until game.cols) onTapCell(row, col)
                            }
                        }
                    }
                }
            },
    ) {
        if (revision == Long.MIN_VALUE) return@Canvas // captured so the board redraws on every model change
        drawBackground(background, felt)
        val cell = transform.cellPx
        val topLeft = transform.toScreen(0f, 0f)
        val frame = Rect(topLeft, Size(game.cols * cell, game.rows * cell))
        drawFrame(frame, background)
        if (selected != null) drawGrid(frame, game.rows, game.cols, background)
        drawPlaced(graphics, image, placedPath, topLeft, cell, showSeams = !complete)
        for (id in game.loosePieces()) {
            if (id == draggingId) continue
            drawPiece(
                graphics, image, id,
                transform.toScreen(game.xOf(id), game.yOf(id)), cell,
                highlight = if (id == selected) Highlight else null,
            )
        }
    }
}

val Highlight = Color(0xFFFFC94D)

fun DrawScope.drawBackground(bg: BoardBackground, felt: List<Offset>) {
    when (bg) {
        BoardBackground.LIGHT -> drawRect(Color(0xFFF3EFE6))
        BoardBackground.NEUTRAL -> drawRect(Color(0xFF8E978B))
        BoardBackground.DARK -> drawRect(Color(0xFF22252A))
        BoardBackground.HIGH_CONTRAST -> drawRect(Color.Black)
        BoardBackground.LINEN -> {
            drawRect(Color(0xFFE6DCC8))
            val step = 7f
            val c1 = Color(0x14000000)
            var x = 0f
            while (x < size.width) { drawLine(c1, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
            var y = 0f
            while (y < size.height) { drawLine(c1, Offset(0f, y), Offset(size.width, y), 1f); y += step }
        }
        BoardBackground.FELT -> {
            drawRect(Color(0xFF2F5C4A))
            val dot = Color(0x1FFFFFFF)
            for (p in felt) drawCircle(dot, radius = 1.6f, center = Offset(p.x * size.width, p.y * size.height))
        }
    }
}

private fun DrawScope.drawFrame(frame: Rect, bg: BoardBackground) {
    val (fill, line) = when (bg) {
        BoardBackground.LIGHT, BoardBackground.LINEN -> Color(0x14000000) to Color(0x66000000)
        BoardBackground.NEUTRAL -> Color(0x1F000000) to Color(0x80FFFFFF)
        BoardBackground.DARK, BoardBackground.FELT -> Color(0x1FFFFFFF) to Color(0x80FFFFFF)
        BoardBackground.HIGH_CONTRAST -> Color(0xFF1A1A1A) to Color(0xFFFFE14D)
    }
    drawRect(fill, frame.topLeft, frame.size)
    drawRect(line, frame.topLeft, frame.size, style = Stroke(width = if (bg == BoardBackground.HIGH_CONTRAST) 5f else 3f))
}

private fun DrawScope.drawGrid(frame: Rect, rows: Int, cols: Int, bg: BoardBackground) {
    val c = if (bg == BoardBackground.LIGHT || bg == BoardBackground.LINEN) Color(0x26000000) else Color(0x33FFFFFF)
    val cw = frame.width / cols
    val ch = frame.height / rows
    for (i in 1 until cols) drawLine(c, Offset(frame.left + i * cw, frame.top), Offset(frame.left + i * cw, frame.bottom), 1f)
    for (j in 1 until rows) drawLine(c, Offset(frame.left, frame.top + j * ch), Offset(frame.right, frame.top + j * ch), 1f)
}
