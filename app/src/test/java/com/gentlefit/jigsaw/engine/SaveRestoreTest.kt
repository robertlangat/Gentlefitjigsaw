package com.gentlefit.jigsaw.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveRestoreTest {

    private fun play(game: JigsawGame) {
        val ids = game.trayPieces()
        ids.take(ids.size / 3).forEach { game.dropAt(it, game.layout.colOf(it).toFloat(), game.layout.rowOf(it).toFloat()) }
        ids.drop(ids.size / 3).take(5).forEachIndexed { i, id -> game.dropAt(id, -1.2f, i * 1.1f) }
        game.hint()
    }

    private fun assertSameState(a: JigsawGame, b: JigsawGame) {
        assertEquals(a.rows, b.rows)
        assertEquals(a.layout.seed, b.layout.seed)
        assertEquals(a.trayPieces(), b.trayPieces())
        assertEquals(a.loosePieces(), b.loosePieces())
        assertEquals(a.placedPieces(), b.placedPieces())
        a.loosePieces().forEach {
            assertEquals(a.xOf(it), b.xOf(it), 1e-6f)
            assertEquals(a.yOf(it), b.yOf(it), 1e-6f)
        }
        assertEquals(a.hintsUsed, b.hintsUsed)
        assertEquals(a.moves, b.moves)
        for (id in 0 until a.pieceCount) assertEquals(a.layout.outline(id), b.layout.outline(id))
    }

    @Test fun roundTrip36() {
        val g = JigsawGame.newGame(36, 77L)
        play(g)
        val restored = JigsawGame.decode(g.encode())
        restored.validate()
        assertSameState(g, restored)
        assertEquals(g.encode(), restored.encode())
    }

    @Test fun roundTrip400() {
        val g = JigsawGame.newGame(400, 78L)
        play(g)
        val restored = JigsawGame.decode(g.encode())
        restored.validate()
        assertSameState(g, restored)
    }

    @Test fun freshGameRestoresOriginalShuffle() {
        val g = JigsawGame.newGame(144, 5L)
        val restored = JigsawGame.decode(g.encode())
        assertEquals(JigsawGame.initialShuffle(144, 5L), restored.trayPieces())
    }

    @Test fun damagedSaveNeverLosesPieces() {
        val g = JigsawGame.newGame(36, 6L)
        play(g)
        val parts = g.encode().split('|').toMutableList()
        parts[6] = parts[6].split(',').drop(4).joinToString(",") // drop some tray pieces
        parts[7] = "" + parts[7].split(',').first().let { "$it,9999:1:1" } // bad id
        val restored = JigsawGame.decode(parts.joinToString("|"))
        restored.validate()
        assertEquals(36, restored.trayPieces().size + restored.loosePieces().size + restored.placedCount)
    }

    @Test fun differentDifficultiesAreSeparateGames() {
        val a = JigsawGame.newGame(36, 100L)
        val b = JigsawGame.newGame(64, 100L)
        assertNotEquals(a.encode(), b.encode())
        assertTrue(JigsawGame.decode(b.encode()).pieceCount == 64)
    }

    @Test fun rewardKeysAreStable() {
        assertEquals(Rewards.completionKey("p1", 36, false), Rewards.completionKey("p1", 36, false))
        assertNotEquals(Rewards.completionKey("p1", 36, false), Rewards.completionKey("p1", 64, false))
        assertNotEquals(Rewards.completionKey("p1", 36, false), Rewards.completionKey("p1", 36, true))
        assertTrue(Rewards.coinsFor(400, false) > Rewards.coinsFor(36, false))
        assertTrue(Rewards.coinsFor(36, true) > Rewards.coinsFor(36, false))
    }
}
