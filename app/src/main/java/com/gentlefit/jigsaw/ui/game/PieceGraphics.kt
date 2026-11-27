package com.gentlefit.jigsaw.ui.game

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.gentlefit.jigsaw.engine.PathOp
import com.gentlefit.jigsaw.engine.PuzzleLayout
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Piece outlines converted once into Compose paths, in "base units" where one
 * cell is [BASE] wide. Drawing scales the canvas instead of rebuilding paths,
 * and every piece is cut from the one shared picture — no per-piece bitmaps.
 */
class PieceGraphics(val layout: PuzzleLayout) {
    private val paths: Array<Path> = Array(layout.pieceCount) { id -> toPath(layout.outline(id)) }

    fun path(id: Int): Path = paths[id]

    /** One compound path of every placed piece at its home position. */
    fun placedPath(placed: List<Int>): Path {
        val p = Path()
        for (id in placed) {
            p.addPath(paths[id], Offset(layout.colOf(id) * BASE, layout.rowOf(id) * BASE))
        }
        return p
    }

    private fun toPath(ops: List<PathOp>): Path {
        val p = Path()
        for (op in ops) when (op) {
            is PathOp.MoveTo -> p.moveTo(op.x * BASE, op.y * BASE)
            is PathOp.LineTo -> p.lineTo(op.x * BASE, op.y * BASE)
            is PathOp.CubicTo -> p.cubicTo(op.x1 * BASE, op.y1 * BASE, op.x2 * BASE, op.y2 * BASE, op.x * BASE, op.y * BASE)
            PathOp.Close -> p.close()
        }
        return p
    }

    companion object {
        const val BASE = 100f
    }
}

private val OutlineDark = Color(0x8C000000)
private val OutlineLight = Color(0x59FFFFFF)

/**
 * Draws piece [id] with its home-cell top-left at [topLeft] (current canvas
 * pixels) and a cell size of [cellPx].
 */
fun DrawScope.drawPiece(
    g: PieceGraphics,
    image: ImageBitmap,
    id: Int,
    topLeft: Offset,
    cellPx: Float,
    alpha: Float = 1f,
    highlight: Color? = null,
) {
    val layout = g.layout
    val col = layout.colOf(id)
    val row = layout.rowOf(id)
    val r = PuzzleLayout.TAB_REACH
    // Region of the picture this piece covers, clamped at the picture's border.
    val u0 = max(col - r, 0f)
    val u1 = min(col + 1 + r, layout.cols.toFloat())
    val v0 = max(row - r, 0f)
    val v1 = min(row + 1 + r, layout.rows.toFloat())
    val srcCellW = image.width.toFloat() / layout.cols
    val srcCellH = image.height.toFloat() / layout.rows
    val sx = (u0 * srcCellW).roundToInt().coerceIn(0, image.width - 1)
    val sy = (v0 * srcCellH).roundToInt().coerceIn(0, image.height - 1)
    val sw = ((u1 - u0) * srcCellW).roundToInt().coerceIn(1, image.width - sx)
    val sh = ((v1 - v0) * srcCellH).roundToInt().coerceIn(1, image.height - sy)
    val base = PieceGraphics.BASE
    val k = cellPx / base
    withTransform({
        translate(topLeft.x, topLeft.y)
        scale(k, k, pivot = Offset.Zero)
    }) {
        val path = g.path(id)
        clipPath(path) {
            drawImage(
                image = image,
                srcOffset = IntOffset(sx, sy),
                srcSize = IntSize(sw, sh),
                dstOffset = IntOffset(((u0 - col) * base).roundToInt(), ((v0 - row) * base).roundToInt()),
                dstSize = IntSize(((u1 - u0) * base).roundToInt(), ((v1 - v0) * base).roundToInt()),
                alpha = alpha,
                filterQuality = FilterQuality.Medium,
            )
        }
        val w = 1.6f / k
        drawPath(path, OutlineDark, style = Stroke(width = w), alpha = alpha)
        drawPath(path, OutlineLight, style = Stroke(width = w * 0.5f), alpha = alpha)
        if (highlight != null) drawPath(path, highlight, style = Stroke(width = 4f / k))
    }
}

/** Placed pieces as one clipped draw of the picture. */
fun DrawScope.drawPlaced(
    g: PieceGraphics,
    image: ImageBitmap,
    placedPath: Path,
    boardTopLeft: Offset,
    cellPx: Float,
    showSeams: Boolean,
) {
    val base = PieceGraphics.BASE
    val k = cellPx / base
    withTransform({
        translate(boardTopLeft.x, boardTopLeft.y)
        scale(k, k, pivot = Offset.Zero)
    }) {
        clipPath(placedPath) {
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(image.width, image.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize((g.layout.cols * base).roundToInt(), (g.layout.rows * base).roundToInt()),
                filterQuality = FilterQuality.Medium,
            )
        }
        if (showSeams) drawPath(placedPath, Color(0x33000000), style = Stroke(width = 1f / k))
    }
}
