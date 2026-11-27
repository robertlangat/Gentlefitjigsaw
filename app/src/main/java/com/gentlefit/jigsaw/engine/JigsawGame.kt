package com.gentlefit.jigsaw.engine

import kotlin.math.hypot
import kotlin.random.Random

enum class PieceLocation { TRAY, BOARD, PLACED }

sealed interface DropResult {
    data object Placed : DropResult
    data object Loose : DropResult
    data object Ignored : DropResult
}

/**
 * Mutable game model for one saved game. All coordinates are in cell units;
 * a loose piece's (x, y) is the top-left of its cell box on the board.
 *
 * Invariants (checked by [validate]):
 *  - every piece is in exactly one of: the tray list, the loose list, placed.
 *  - loose pieces stay inside [boardMinX, boardMaxX] x [boardMinY, boardMaxY]
 *    so nothing can be lost off-screen.
 */
class JigsawGame private constructor(
    val layout: PuzzleLayout,
    private val location: Array<PieceLocation>,
    private val xs: FloatArray,
    private val ys: FloatArray,
    private val tray: MutableList<Int>,
    private val loose: MutableList<Int>,
    hintsUsed: Int,
    moves: Int,
) {
    var hintsUsed: Int = hintsUsed
        private set
    var moves: Int = moves
        private set

    /** Bumped on every change so observers can redraw cheaply. */
    var revision: Long = 0
        private set

    private val undoStack = ArrayDeque<UndoEntry>()

    private data class UndoEntry(
        val id: Int,
        val prevLocation: PieceLocation,
        val prevX: Float,
        val prevY: Float,
        val prevTrayIndex: Int,
        val prevLooseIndex: Int,
    )

    val rows get() = layout.rows
    val cols get() = layout.cols
    val pieceCount get() = layout.pieceCount

    /** Extra board space around the picture where loose pieces may rest. */
    val margin: Float = maxOf(1.5f, layout.cols * 0.2f)
    val boardMinX get() = -margin
    val boardMinY get() = -margin
    val boardMaxX get() = cols + margin - 1f
    val boardMaxY get() = rows + margin - 1f

    var placedCount: Int = location.count { it == PieceLocation.PLACED }
        private set

    val isComplete: Boolean get() = placedCount == pieceCount
    val canUndo: Boolean get() = undoStack.isNotEmpty()

    fun locationOf(id: Int) = location[id]
    fun xOf(id: Int) = xs[id]
    fun yOf(id: Int) = ys[id]
    fun isPlaced(id: Int) = location[id] == PieceLocation.PLACED

    /** Tray in display order. */
    fun trayPieces(edgesOnly: Boolean = false): List<Int> =
        if (edgesOnly) tray.filter { layout.isEdgePiece(it) } else tray.toList()

    /** Loose board pieces in draw order (last = on top). */
    fun loosePieces(): List<Int> = loose.toList()

    fun placedPieces(): List<Int> = (0 until pieceCount).filter { location[it] == PieceLocation.PLACED }

    val unplacedCount: Int get() = pieceCount - placedCount

    /** Distance (cell units) within which a dropped piece snaps home. */
    var snapTolerance: Float = DEFAULT_SNAP_TOLERANCE

    /**
     * Drop piece [id] with its cell's top-left at board position (x, y).
     * Snaps and locks it when it is close enough to home; otherwise it rests
     * loose on the board (clamped so it stays reachable).
     */
    fun dropAt(id: Int, x: Float, y: Float): DropResult {
        if (location[id] == PieceLocation.PLACED) return DropResult.Ignored
        val homeX = layout.colOf(id).toFloat()
        val homeY = layout.rowOf(id).toFloat()
        moves++
        return if (hypot(x - homeX, y - homeY) <= snapTolerance) {
            place(id)
            DropResult.Placed
        } else {
            detach(id)
            location[id] = PieceLocation.BOARD
            xs[id] = x.coerceIn(boardMinX, boardMaxX)
            ys[id] = y.coerceIn(boardMinY, boardMaxY)
            loose.add(id)
            changed()
            DropResult.Loose
        }
    }

    /** Tap-to-place: put [id] on cell (row, col). Only the correct cell accepts it. */
    fun tryPlaceAtCell(id: Int, row: Int, col: Int): Boolean {
        if (location[id] == PieceLocation.PLACED) return false
        moves++
        if (layout.rowOf(id) == row && layout.colOf(id) == col) {
            place(id)
            return true
        }
        changed()
        return false
    }

    /** Move a loose piece back into the tray (front of the list). */
    fun returnToTray(id: Int) {
        if (location[id] != PieceLocation.BOARD) return
        detach(id)
        location[id] = PieceLocation.TRAY
        tray.add(0, id)
        changed()
    }

    /** Gather every loose piece back into the tray. Returns how many moved. */
    fun returnAllLooseToTray(): Int {
        val ids = loose.toList()
        ids.asReversed().forEach { returnToTray(it) }
        return ids.size
    }

    /** Bring a loose piece to the top of the draw order. */
    fun bringToFront(id: Int) {
        if (location[id] != PieceLocation.BOARD) return
        if (loose.lastOrNull() == id) return
        loose.remove(id)
        loose.add(id)
        changed()
    }

    /** Undo the most recent placement. Returns the piece id, or null. */
    fun undo(): Int? {
        val e = undoStack.removeLastOrNull() ?: return null
        if (location[e.id] != PieceLocation.PLACED) return null
        location[e.id] = e.prevLocation
        placedCount--
        when (e.prevLocation) {
            PieceLocation.TRAY -> tray.add(e.prevTrayIndex.coerceIn(0, tray.size), e.id)
            PieceLocation.BOARD -> {
                xs[e.id] = e.prevX
                ys[e.id] = e.prevY
                loose.add(e.prevLooseIndex.coerceIn(0, loose.size), e.id)
            }
            PieceLocation.PLACED -> Unit
        }
        changed()
        return e.id
    }

    /**
     * Pick a sensible unsolved piece and place it. Preference: the [preferred]
     * piece (e.g. the one the player is holding), then pieces next to already
     * placed ones, then border pieces, then anything. Works fully offline.
     */
    fun hint(preferred: Int? = null): Int? {
        if (isComplete) return null
        val pick = chooseHintPiece(preferred) ?: return null
        hintsUsed++
        place(pick)
        return pick
    }

    fun chooseHintPiece(preferred: Int? = null): Int? {
        if (preferred != null && preferred in 0 until pieceCount && !isPlaced(preferred)) return preferred
        val candidates = (0 until pieceCount).filter { !isPlaced(it) }
        if (candidates.isEmpty()) return null
        candidates.firstOrNull { hasPlacedNeighbour(it) }?.let { return it }
        candidates.firstOrNull { layout.isEdgePiece(it) }?.let { return it }
        return candidates.first()
    }

    private fun hasPlacedNeighbour(id: Int): Boolean {
        val r = layout.rowOf(id)
        val c = layout.colOf(id)
        return (r > 0 && isPlaced(layout.idOf(r - 1, c))) ||
            (r < rows - 1 && isPlaced(layout.idOf(r + 1, c))) ||
            (c > 0 && isPlaced(layout.idOf(r, c - 1))) ||
            (c < cols - 1 && isPlaced(layout.idOf(r, c + 1)))
    }

    /** Topmost loose piece under a board point, generous for big fingers. */
    fun hitTestLoose(bx: Float, by: Float, slop: Float = 0.15f): Int? {
        for (i in loose.indices.reversed()) {
            val id = loose[i]
            if (bx >= xs[id] - slop && bx <= xs[id] + 1f + slop &&
                by >= ys[id] - slop && by <= ys[id] + 1f + slop
            ) return id
        }
        return null
    }

    private fun place(id: Int) {
        val prev = location[id]
        val trayIndex = tray.indexOf(id)
        val looseIndex = loose.indexOf(id)
        undoStack.addLast(UndoEntry(id, prev, xs[id], ys[id], trayIndex, looseIndex))
        while (undoStack.size > MAX_UNDO) undoStack.removeFirst()
        detach(id)
        location[id] = PieceLocation.PLACED
        xs[id] = layout.colOf(id).toFloat()
        ys[id] = layout.rowOf(id).toFloat()
        placedCount++
        changed()
    }

    private fun detach(id: Int) {
        when (location[id]) {
            PieceLocation.TRAY -> tray.remove(id)
            PieceLocation.BOARD -> loose.remove(id)
            PieceLocation.PLACED -> Unit
        }
    }

    private fun changed() {
        revision++
    }

    /** Throws if an invariant is broken; used by tests and after restoring saves. */
    fun validate() {
        val seen = IntArray(pieceCount)
        tray.forEach { check(location[it] == PieceLocation.TRAY) { "tray/$it" }; seen[it]++ }
        loose.forEach { check(location[it] == PieceLocation.BOARD) { "loose/$it" }; seen[it]++ }
        for (id in 0 until pieceCount) {
            if (location[id] == PieceLocation.PLACED) seen[id]++
            check(seen[id] == 1) { "piece $id appears ${seen[id]} times" }
            if (location[id] == PieceLocation.BOARD) {
                check(xs[id] in boardMinX..boardMaxX && ys[id] in boardMinY..boardMaxY) { "piece $id off board" }
            }
        }
        check(placedCount == location.count { it == PieceLocation.PLACED })
    }

    /** Compact, versioned text form for saving in the database. */
    fun encode(): String = buildString {
        append(FORMAT).append('|')
        append(rows).append('|').append(cols).append('|').append(layout.seed).append('|')
        append(hintsUsed).append('|').append(moves).append('|')
        append(tray.joinToString(",")).append('|')
        append(loose.joinToString(",") { "$it:${xs[it]}:${ys[it]}" }).append('|')
        append((0 until pieceCount).filter { location[it] == PieceLocation.PLACED }.joinToString(","))
    }

    companion object {
        const val FORMAT = "GFJ1"
        const val MAX_UNDO = 30
        const val DEFAULT_SNAP_TOLERANCE = 0.42f

        /** Start a new game. The cut and the tray shuffle both come from [seed]. */
        fun newGame(pieceCount: Int, seed: Long): JigsawGame {
            val n = Difficulty.gridFor(pieceCount)
            val layout = PuzzleLayout(n, n, seed)
            val order = (0 until layout.pieceCount).toMutableList()
            order.shuffle(Random(seed xor SHUFFLE_SALT))
            return JigsawGame(
                layout = layout,
                location = Array(layout.pieceCount) { PieceLocation.TRAY },
                xs = FloatArray(layout.pieceCount),
                ys = FloatArray(layout.pieceCount),
                tray = order,
                loose = mutableListOf(),
                hintsUsed = 0,
                moves = 0,
            )
        }

        /** The original tray order for a seed (what a new game starts with). */
        fun initialShuffle(pieceCount: Int, seed: Long): List<Int> = newGame(pieceCount, seed).trayPieces()

        /**
         * Restore a saved game. Any piece missing from the save (corruption,
         * older format) is put back in the tray so it is never lost.
         */
        fun decode(text: String): JigsawGame {
            val p = text.split('|')
            require(p.size == 9 && p[0] == FORMAT) { "Unknown save format" }
            val rows = p[1].toInt()
            val cols = p[2].toInt()
            val seed = p[3].toLong()
            val layout = PuzzleLayout(rows, cols, seed)
            val n = layout.pieceCount
            val location = Array(n) { PieceLocation.TRAY }
            val assigned = BooleanArray(n)
            val xs = FloatArray(n)
            val ys = FloatArray(n)
            val tray = mutableListOf<Int>()
            val loose = mutableListOf<Int>()

            fun ints(s: String) = if (s.isEmpty()) emptyList() else s.split(',').map { it.toInt() }

            ints(p[8]).filter { it in 0 until n && !assigned[it] }.forEach {
                assigned[it] = true
                location[it] = PieceLocation.PLACED
                xs[it] = layout.colOf(it).toFloat()
                ys[it] = layout.rowOf(it).toFloat()
            }
            val tmpMargin = maxOf(1.5f, cols * 0.2f)
            if (p[7].isNotEmpty()) {
                p[7].split(',').forEach { entry ->
                    val f = entry.split(':')
                    val id = f[0].toInt()
                    if (id in 0 until n && !assigned[id]) {
                        assigned[id] = true
                        location[id] = PieceLocation.BOARD
                        xs[id] = f[1].toFloat().coerceIn(-tmpMargin, cols + tmpMargin - 1f)
                        ys[id] = f[2].toFloat().coerceIn(-tmpMargin, rows + tmpMargin - 1f)
                        loose.add(id)
                    }
                }
            }
            ints(p[6]).filter { it in 0 until n && !assigned[it] }.forEach {
                assigned[it] = true
                tray.add(it)
            }
            // Recover anything missing.
            for (id in 0 until n) if (!assigned[id]) tray.add(id)

            return JigsawGame(layout, location, xs, ys, tray, loose, p[4].toInt(), p[5].toInt())
        }

        private const val SHUFFLE_SALT = 0x5DEECE66DL
    }
}
