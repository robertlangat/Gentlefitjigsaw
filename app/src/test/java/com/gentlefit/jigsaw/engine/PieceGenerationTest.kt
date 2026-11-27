package com.gentlefit.jigsaw.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PieceGenerationTest {

    private fun endPoints(ops: List<PathOp>): List<Pair<Float, Float>> = ops.mapNotNull {
        when (it) {
            is PathOp.MoveTo -> it.x to it.y
            is PathOp.LineTo -> it.x to it.y
            is PathOp.CubicTo -> it.x to it.y
            PathOp.Close -> null
        }
    }

    private fun checkLayout(pieceCount: Int) {
        val n = Difficulty.gridFor(pieceCount)
        val layout = PuzzleLayout(n, n, seed = 1234L)
        assertEquals(pieceCount, layout.pieceCount)

        var edgeCount = 0
        for (id in 0 until layout.pieceCount) {
            val s = layout.sides(id)
            val r = layout.rowOf(id)
            val c = layout.colOf(id)
            // Border sides are flat, inner sides are a tab or a blank.
            assertEquals(r == 0, s.top == 0)
            assertEquals(c == 0, s.left == 0)
            assertEquals(r == n - 1, s.bottom == 0)
            assertEquals(c == n - 1, s.right == 0)
            if (s.isEdge) edgeCount++
            // Neighbours interlock: a tab always meets a blank.
            if (c < n - 1) assertEquals(-s.right, layout.sides(layout.idOf(r, c + 1)).left)
            if (r < n - 1) assertEquals(-s.bottom, layout.sides(layout.idOf(r + 1, c)).top)

            // Outline is closed and returns to the origin.
            val ops = layout.outline(id)
            assertTrue(ops.first() is PathOp.MoveTo)
            assertTrue(ops.last() is PathOp.Close)
            val pts = endPoints(ops)
            val last = pts.last()
            assertTrue(abs(last.first) < 1e-5 && abs(last.second) < 1e-5)
            // Corners of the cell are visited in order.
            assertTrue(pts.any { abs(it.first - 1f) < 1e-5 && abs(it.second) < 1e-5 })
            assertTrue(pts.any { abs(it.first - 1f) < 1e-5 && abs(it.second - 1f) < 1e-5 })
            assertTrue(pts.any { abs(it.first) < 1e-5 && abs(it.second - 1f) < 1e-5 })
            // Nothing reaches outside the declared tab reach.
            pts.forEach {
                assertTrue(it.first >= -PuzzleLayout.TAB_REACH && it.first <= 1 + PuzzleLayout.TAB_REACH)
                assertTrue(it.second >= -PuzzleLayout.TAB_REACH && it.second <= 1 + PuzzleLayout.TAB_REACH)
            }
        }
        assertEquals(4 * n - 4, edgeCount)
    }

    @Test fun generates36Pieces() = checkLayout(36)

    @Test fun generates400Pieces() = checkLayout(400)

    @Test fun allDifficultiesSupported() {
        Difficulty.PIECE_COUNTS.forEach { checkLayout(it) }
    }

    @Test fun sharedEdgesAreGeometricallyIdentical() {
        val layout = PuzzleLayout(6, 6, seed = 99L)
        // Right side of (2,2) vs left side of (2,3): same points in board space.
        val a = layout.idOf(2, 2)
        val b = layout.idOf(2, 3)
        val right = endPoints(layout.outline(a)).map { (x, y) -> (x + 2f) to (y + 2f) }
            .filter { abs(it.first - 3f) < 0.31f && it.second in 2f..3f }
        val left = endPoints(layout.outline(b)).map { (x, y) -> (x + 3f) to (y + 2f) }
            .filter { abs(it.first - 3f) < 0.31f && it.second in 2f..3f }
        val setA = right.map { Math.round(it.first * 1e4) to Math.round(it.second * 1e4) }.toSet()
        val setB = left.map { Math.round(it.first * 1e4) to Math.round(it.second * 1e4) }.toSet()
        assertEquals(setA, setB)
    }

    @Test fun sameSeedGivesSameCutAndShuffle() {
        val a = PuzzleLayout(10, 10, 42L)
        val b = PuzzleLayout(10, 10, 42L)
        for (id in 0 until 100) assertEquals(a.outline(id), b.outline(id))
        assertEquals(JigsawGame.initialShuffle(100, 42L), JigsawGame.initialShuffle(100, 42L))
        assertNotEquals(JigsawGame.initialShuffle(100, 42L), JigsawGame.initialShuffle(100, 43L))
    }

    @Test fun shuffleIsAPermutationAndActuallyShuffled() {
        val order = JigsawGame.initialShuffle(400, 7L)
        assertEquals((0 until 400).toSet(), order.toSet())
        assertNotEquals((0 until 400).toList(), order)
    }
}
