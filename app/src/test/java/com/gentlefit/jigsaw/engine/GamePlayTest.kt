package com.gentlefit.jigsaw.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamePlayTest {

    private fun solveByDragging(pieceCount: Int) {
        val game = JigsawGame.newGame(pieceCount, seed = 2024L)
        assertEquals(pieceCount, game.trayPieces().size)
        assertFalse(game.isComplete)
        for (id in game.trayPieces()) {
            // Slightly off target but within the forgiving snap distance.
            val r = game.layout.rowOf(id)
            val c = game.layout.colOf(id)
            assertEquals(DropResult.Placed, game.dropAt(id, c + 0.2f, r - 0.25f))
            game.validate()
        }
        assertTrue(game.isComplete)
        assertEquals(pieceCount, game.placedCount)
        assertTrue(game.trayPieces().isEmpty())
        assertTrue(game.loosePieces().isEmpty())
    }

    @Test fun completes36() = solveByDragging(36)

    @Test fun completes400() = solveByDragging(400)

    @Test fun invalidDropStaysLooseAndRecoverable() {
        val game = JigsawGame.newGame(36, 1L)
        val id = game.trayPieces().first()
        val r = game.layout.rowOf(id)
        val c = game.layout.colOf(id)
        // Far from home.
        val result = game.dropAt(id, (c + 3) % 6f, (r + 3) % 6f)
        assertEquals(DropResult.Loose, result)
        assertEquals(PieceLocation.BOARD, game.locationOf(id))
        assertEquals(0, game.placedCount)
        game.validate()
        // Flung far off the board: clamped so it stays reachable.
        assertEquals(DropResult.Loose, game.dropAt(id, 999f, -999f))
        assertTrue(game.xOf(id) <= game.boardMaxX && game.yOf(id) >= game.boardMinY)
        game.validate()
        game.returnToTray(id)
        assertEquals(PieceLocation.TRAY, game.locationOf(id))
        assertEquals(id, game.trayPieces().first())
        game.validate()
    }

    @Test fun justOutsideSnapDistanceDoesNotPlace() {
        val game = JigsawGame.newGame(64, 5L)
        val id = game.trayPieces().first()
        val r = game.layout.rowOf(id).toFloat()
        val c = game.layout.colOf(id).toFloat()
        assertEquals(DropResult.Loose, game.dropAt(id, c + JigsawGame.DEFAULT_SNAP_TOLERANCE + 0.05f, r))
        assertEquals(DropResult.Placed, game.dropAt(id, c + JigsawGame.DEFAULT_SNAP_TOLERANCE - 0.05f, r))
    }

    @Test fun placedPiecesAreLocked() {
        val game = JigsawGame.newGame(36, 3L)
        val id = game.trayPieces().first()
        game.dropAt(id, game.layout.colOf(id).toFloat(), game.layout.rowOf(id).toFloat())
        assertEquals(DropResult.Ignored, game.dropAt(id, 0f, 0f))
        assertTrue(game.isPlaced(id))
        assertFalse(game.tryPlaceAtCell(id, 0, 0))
        game.returnToTray(id) // no effect on placed pieces
        assertTrue(game.isPlaced(id))
    }

    @Test fun tapToPlaceAcceptsOnlyTheCorrectCell() {
        val game = JigsawGame.newGame(36, 8L)
        val id = game.trayPieces().first()
        val r = game.layout.rowOf(id)
        val c = game.layout.colOf(id)
        assertFalse(game.tryPlaceAtCell(id, (r + 1) % 6, c))
        assertEquals(PieceLocation.TRAY, game.locationOf(id))
        assertTrue(game.tryPlaceAtCell(id, r, c))
        assertTrue(game.isPlaced(id))
    }

    @Test fun undoRestoresPreviousSpot() {
        val game = JigsawGame.newGame(36, 9L)
        val tray = game.trayPieces()
        val a = tray[3]
        game.dropAt(a, game.layout.colOf(a).toFloat(), game.layout.rowOf(a).toFloat())
        assertEquals(a, game.undo())
        assertEquals(PieceLocation.TRAY, game.locationOf(a))
        assertEquals(3, game.trayPieces().indexOf(a))

        val b = tray[0]
        game.dropAt(b, 5.9f, -1f) // loose (unless its home is there; choose another piece if so)
        if (game.locationOf(b) == PieceLocation.BOARD) {
            val bx = game.xOf(b)
            val by = game.yOf(b)
            game.dropAt(b, game.layout.colOf(b).toFloat(), game.layout.rowOf(b).toFloat())
            assertEquals(b, game.undo())
            assertEquals(PieceLocation.BOARD, game.locationOf(b))
            assertEquals(bx, game.xOf(b), 1e-6f)
            assertEquals(by, game.yOf(b), 1e-6f)
        }
        game.validate()
        assertNull(game.undo())
    }

    @Test fun hintPlacesOneUnsolvedPieceAndCanFinishThePuzzle() {
        val game = JigsawGame.newGame(36, 10L)
        val first = game.hint()!!
        assertTrue(game.isPlaced(first))
        assertEquals(1, game.placedCount)
        assertEquals(1, game.hintsUsed)
        // Next hint prefers a neighbour of a placed piece.
        val second = game.hint()!!
        val dr = kotlin.math.abs(game.layout.rowOf(first) - game.layout.rowOf(second))
        val dc = kotlin.math.abs(game.layout.colOf(first) - game.layout.colOf(second))
        assertEquals(1, dr + dc)
        while (!game.isComplete) assertTrue(game.hint() != null)
        assertNull(game.hint())
        game.validate()
    }

    @Test fun hintHonoursHeldPiece() {
        val game = JigsawGame.newGame(100, 11L)
        val held = game.trayPieces()[17]
        assertEquals(held, game.hint(preferred = held))
        assertTrue(game.isPlaced(held))
    }

    @Test fun edgeFilterReturnsOnlyBorderPieces() {
        val game = JigsawGame.newGame(400, 12L)
        val edges = game.trayPieces(edgesOnly = true)
        assertEquals(4 * 20 - 4, edges.size)
        assertTrue(edges.all { game.layout.isEdgePiece(it) })
    }

    @Test fun returnAllLooseGathersEverything() {
        val game = JigsawGame.newGame(36, 13L)
        game.trayPieces().take(10).forEachIndexed { i, id -> game.dropAt(id, -1.4f, i * 0.5f) }
        val loose = game.loosePieces().size
        assertEquals(loose, game.returnAllLooseToTray())
        assertTrue(game.loosePieces().isEmpty())
        game.validate()
    }

    @Test fun hitTestFindsTopmostLoosePiece() {
        val game = JigsawGame.newGame(36, 14L)
        val (a, b) = game.trayPieces().take(2)
        game.dropAt(a, -1.4f, -1.4f)
        game.dropAt(b, -1.3f, -1.3f)
        if (game.locationOf(a) == PieceLocation.BOARD && game.locationOf(b) == PieceLocation.BOARD) {
            assertEquals(b, game.hitTestLoose(-1f, -1f))
            game.bringToFront(a)
            assertEquals(a, game.hitTestLoose(-1f, -1f))
        }
    }
}
