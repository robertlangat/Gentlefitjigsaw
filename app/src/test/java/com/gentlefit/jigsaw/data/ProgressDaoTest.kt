package com.gentlefit.jigsaw.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gentlefit.jigsaw.data.db.AppDatabase
import com.gentlefit.jigsaw.data.db.CollectionEntity
import com.gentlefit.jigsaw.data.db.PuzzleEntity
import com.gentlefit.jigsaw.data.db.PuzzleSource
import com.gentlefit.jigsaw.data.db.RedeemResult
import com.gentlefit.jigsaw.engine.JigsawGame
import com.gentlefit.jigsaw.engine.Rewards
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// Plain Application: these tests only need Room, not the app's startup work.
@Config(sdk = [34], application = android.app.Application::class)
class ProgressDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: ProgressRepository

    private val puzzle = PuzzleEntity(
        id = "p1", title = "Test", category = "Flowers", source = PuzzleSource.STARTER,
        imageUrl = "asset:///puzzles/flowers-meadow.jpg", thumbnailUrl = "asset:///puzzles/flowers-meadow.jpg",
        author = "a", license = "CC0-1.0", licenseUrl = "", sourceUrl = "",
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = ProgressRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private fun solved(pieces: Int, seed: Long = 1L): JigsawGame {
        val g = JigsawGame.newGame(pieces, seed)
        while (!g.isComplete) g.hint()
        return g
    }

    @Test
    fun completionRewardIsGrantedOnce() = runTest {
        db.puzzles().upsertAll(listOf(puzzle))
        val first = repo.complete(puzzle, solved(36), mystery = false, startedAt = 0)
        assertEquals(Rewards.coinsFor(36, false), first.coinsEarned)

        // Reopening the finished game / retry after interruption / replaying.
        val again = repo.complete(puzzle, solved(36, seed = 2), mystery = false, startedAt = 0)
        assertEquals(0, again.coinsEarned)
        assertTrue(again.alreadyRewarded)
        assertEquals(Rewards.coinsFor(36, false), repo.observeBalance().first())

        // A different size or mystery mode is a separate reward.
        assertEquals(Rewards.coinsFor(400, false), repo.complete(puzzle, solved(400), false, 0).coinsEarned)
        assertEquals(Rewards.coinsFor(36, true), repo.complete(puzzle, solved(36), true, 0).coinsEarned)
        assertEquals(
            Rewards.coinsFor(36, false) + Rewards.coinsFor(400, false) + Rewards.coinsFor(36, true),
            repo.observeBalance().first(),
        )
        val completion = db.progress().getCompletion("p1", 36, false)
        assertNotNull(completion)
        val save = db.progress().getSave("p1", 36, false)
        assertNotNull(save?.completedAt)
    }

    @Test
    fun saveRestoresExactBoard() = runTest {
        val g = JigsawGame.newGame(100, 9L)
        g.trayPieces().take(7).forEach { g.dropAt(it, g.layout.colOf(it).toFloat(), g.layout.rowOf(it).toFloat()) }
        g.trayPieces().take(3).forEachIndexed { i, id -> g.dropAt(id, -1.5f, i.toFloat()) }
        repo.save("p1", 100, false, g.encode(), g.placedCount, startedAt = 5)

        val loaded = repo.loadSave("p1", 100, false)!!
        val restored = JigsawGame.decode(loaded.state)
        assertEquals(g.encode(), restored.encode())
        assertEquals(5, loaded.startedAt)
        // Other difficulties are separate saves.
        assertNull(repo.loadSave("p1", 36, false))
    }

    @Test
    fun redemptionIsAtomicAndPersistent() = runTest {
        db.puzzles().upsertCollections(listOf(CollectionEntity("c1", "Bonus", cost = 25)))
        db.puzzles().upsertAll(listOf(puzzle))

        assertEquals(RedeemResult.NOT_ENOUGH_COINS, repo.redeem("c1"))
        assertTrue(repo.observeUnlockedIds().first().isEmpty())
        assertEquals(0, repo.observeBalance().first())

        repo.complete(puzzle, solved(64), false, 0) // 15
        repo.complete(puzzle, solved(36), false, 0) // 10
        assertEquals(25, repo.observeBalance().first())

        assertEquals(RedeemResult.SUCCESS, repo.redeem("c1"))
        assertEquals(0, repo.observeBalance().first())
        assertEquals(setOf("c1"), repo.observeUnlockedIds().first())

        // Second attempt never charges again.
        assertEquals(RedeemResult.ALREADY_UNLOCKED, repo.redeem("c1"))
        assertEquals(0, repo.observeBalance().first())
        assertEquals(RedeemResult.UNKNOWN_COLLECTION, repo.redeem("nope"))
    }

    @Test
    fun bonusPuzzlesLockUntilUnlocked() = runTest {
        val bonus = puzzle.copy(id = "b1", source = PuzzleSource.BONUS, collectionId = "c1")
        assertTrue(repo.isLocked(bonus, emptySet()))
        assertFalse(repo.isLocked(bonus, setOf("c1")))
        assertFalse(repo.isLocked(puzzle, emptySet()))
    }
}
