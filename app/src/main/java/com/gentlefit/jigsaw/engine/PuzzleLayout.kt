package com.gentlefit.jigsaw.engine

import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure-Kotlin description of a jigsaw cut. No Android types here so it can be
 * unit-tested on the JVM and shared by the renderer.
 *
 * Coordinates are in "cell units": every piece's home cell is 1 x 1, the
 * puzzle occupies [0, cols] x [0, rows]. Tabs reach up to [TAB_REACH] outside
 * a piece's cell.
 */
object Difficulty {
    val PIECE_COUNTS = listOf(36, 64, 100, 144, 196, 256, 400)

    fun gridFor(pieceCount: Int): Int {
        require(pieceCount in PIECE_COUNTS) { "Unsupported piece count $pieceCount" }
        return sqrt(pieceCount.toDouble()).roundToInt()
    }
}

/** One shared edge between two neighbouring pieces. */
data class EdgeSpec(
    /** +1: the bump points toward the bottom/right neighbour; -1: toward top/left. */
    val sign: Int,
    /** Shift of the tab centre along the edge, about -0.06..0.06. */
    val offset: Float,
    /** Overall tab scale, about 0.9..1.1. */
    val scale: Float,
    /** Small asymmetric wobble so pieces don't all look identical. */
    val wobble: Float,
)

sealed interface PathOp {
    data class MoveTo(val x: Float, val y: Float) : PathOp
    data class LineTo(val x: Float, val y: Float) : PathOp
    data class CubicTo(
        val x1: Float, val y1: Float,
        val x2: Float, val y2: Float,
        val x: Float, val y: Float,
    ) : PathOp
    data object Close : PathOp
}

/** Side outline: +1 tab sticks out, -1 blank cut in, 0 flat border. */
data class PieceSides(val top: Int, val right: Int, val bottom: Int, val left: Int) {
    val isEdge: Boolean get() = top == 0 || right == 0 || bottom == 0 || left == 0
}

class PuzzleLayout(val rows: Int, val cols: Int, val seed: Long) {
    init {
        require(rows >= 2 && cols >= 2)
    }

    val pieceCount: Int get() = rows * cols

    /** horizontal[r][c] is the edge between (r, c) and (r + 1, c). */
    private val horizontal: Array<Array<EdgeSpec>>
    /** vertical[r][c] is the edge between (r, c) and (r, c + 1). */
    private val vertical: Array<Array<EdgeSpec>>

    init {
        val rnd = Random(seed)
        fun edge() = EdgeSpec(
            sign = if (rnd.nextBoolean()) 1 else -1,
            offset = (rnd.nextFloat() - 0.5f) * 0.12f,
            scale = 0.9f + rnd.nextFloat() * 0.2f,
            wobble = (rnd.nextFloat() - 0.5f) * 0.06f,
        )
        horizontal = Array(rows - 1) { Array(cols) { edge() } }
        vertical = Array(rows) { Array(cols - 1) { edge() } }
    }

    fun rowOf(id: Int) = id / cols
    fun colOf(id: Int) = id % cols
    fun idOf(row: Int, col: Int) = row * cols + col

    fun sides(id: Int): PieceSides {
        val r = rowOf(id)
        val c = colOf(id)
        return PieceSides(
            top = if (r == 0) 0 else -horizontal[r - 1][c].sign,
            right = if (c == cols - 1) 0 else vertical[r][c].sign,
            bottom = if (r == rows - 1) 0 else horizontal[r][c].sign,
            left = if (c == 0) 0 else -vertical[r][c - 1].sign,
        )
    }

    fun isEdgePiece(id: Int): Boolean {
        val r = rowOf(id)
        val c = colOf(id)
        return r == 0 || c == 0 || r == rows - 1 || c == cols - 1
    }

    /**
     * Closed outline of piece [id] in coordinates local to its home cell
     * (cell top-left = 0,0), traced clockwise.
     */
    fun outline(id: Int): List<PathOp> {
        val r = rowOf(id)
        val c = colOf(id)
        val ops = ArrayList<PathOp>(26)
        ops += PathOp.MoveTo(0f, 0f)

        // Top: shared with (r-1, c); traversed left -> right. (u, w) -> (u, w)
        if (r == 0) ops += PathOp.LineTo(1f, 0f)
        else appendEdge(ops, horizontal[r - 1][c], reversed = false) { u, w -> u to w }

        // Right: shared with (r, c+1); traversed top -> bottom. (u, w) -> (1 + w, u)
        if (c == cols - 1) ops += PathOp.LineTo(1f, 1f)
        else appendEdge(ops, vertical[r][c], reversed = false) { u, w -> (1f + w) to u }

        // Bottom: shared with (r+1, c); traversed right -> left. (u, w) -> (u, 1 + w)
        if (r == rows - 1) ops += PathOp.LineTo(0f, 1f)
        else appendEdge(ops, horizontal[r][c], reversed = true) { u, w -> u to (1f + w) }

        // Left: shared with (r, c-1); traversed bottom -> top. (u, w) -> (w, u)
        if (c == 0) ops += PathOp.LineTo(0f, 0f)
        else appendEdge(ops, vertical[r][c - 1], reversed = true) { u, w -> w to u }

        ops += PathOp.Close
        return ops
    }

    /** The shared edge geometry in edge space, exposed for tests. */
    internal fun edgeCurve(e: EdgeSpec): List<FloatArray> = edgeSegments(e)

    internal fun horizontalEdge(r: Int, c: Int) = horizontal[r][c]
    internal fun verticalEdge(r: Int, c: Int) = vertical[r][c]

    private inline fun appendEdge(
        ops: MutableList<PathOp>,
        e: EdgeSpec,
        reversed: Boolean,
        map: (Float, Float) -> Pair<Float, Float>,
    ) {
        // Each segment: [x1, y1, x2, y2, x, y] in (u, w); the start is the previous end.
        val segs = edgeSegments(e)
        if (!reversed) {
            for (s in segs) {
                val (ax, ay) = map(s[0], s[1])
                val (bx, by) = map(s[2], s[3])
                val (px, py) = map(s[4], s[5])
                ops += PathOp.CubicTo(ax, ay, bx, by, px, py)
            }
        } else {
            // Walk the same curve backwards: swap control points; each segment
            // ends at the previous segment's end point (or the edge start).
            for (i in segs.indices.reversed()) {
                val s = segs[i]
                val endU = if (i == 0) 0f else segs[i - 1][4]
                val endW = if (i == 0) 0f else segs[i - 1][5]
                val (ax, ay) = map(s[2], s[3])
                val (bx, by) = map(s[0], s[1])
                val (px, py) = map(endU, endW)
                ops += PathOp.CubicTo(ax, ay, bx, by, px, py)
            }
        }
    }

    companion object {
        /** How far a tab can reach outside its cell, used for drawing bounds. */
        const val TAB_REACH = 0.3f

        /**
         * A classic tab drawn along u in [0, 1] with w perpendicular (positive
         * toward the bottom / right neighbour). Six cubic segments that begin
         * at (0, 0) and end at (1, 0).
         */
        fun edgeSegments(e: EdgeSpec): List<FloatArray> {
            val c = 0.5f + e.offset
            val s = e.scale
            val d = e.sign.toFloat()
            val wb = e.wobble
            fun u(du: Float) = c + du * s
            fun w(v: Float) = v * s * d
            return listOf(
                floatArrayOf(0.25f, 0f, u(-0.07f), w(-0.03f), u(-0.09f), w(0.02f)),
                floatArrayOf(u(-0.05f), w(0.06f), u(-0.15f + wb), w(0.10f), u(-0.12f + wb), w(0.17f)),
                floatArrayOf(u(-0.09f + wb), w(0.24f), u(-0.05f), w(0.25f), u(0f), w(0.25f)),
                floatArrayOf(u(0.05f), w(0.25f), u(0.09f - wb), w(0.24f), u(0.12f - wb), w(0.17f)),
                floatArrayOf(u(0.15f - wb), w(0.10f), u(0.05f), w(0.06f), u(0.09f), w(0.02f)),
                floatArrayOf(u(0.07f), w(-0.03f), 0.75f, 0f, 1f, 0f),
            )
        }
    }
}
