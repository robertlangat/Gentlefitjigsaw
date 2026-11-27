package com.gentlefit.jigsaw.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PuzzleDao {
    @Upsert
    suspend fun upsertAll(items: List<PuzzleEntity>)

    @Upsert
    suspend fun upsertCollections(items: List<CollectionEntity>)

    @Query("SELECT * FROM puzzles WHERE id = :id")
    suspend fun get(id: String): PuzzleEntity?

    @Query("SELECT * FROM puzzles WHERE id = :id")
    fun observe(id: String): Flow<PuzzleEntity?>

    @Query("SELECT * FROM puzzles WHERE id IN (:ids)")
    suspend fun getAll(ids: List<String>): List<PuzzleEntity>

    /**
     * Free gallery: bundled starter pictures first, then the remote catalog.
     * Mystery-eligible pictures are left out so their thumbnails stay hidden.
     */
    @Query(
        """
        SELECT * FROM puzzles
        WHERE source IN ('STARTER', 'REMOTE') AND mysteryEligible = 0
          AND (:category IS NULL OR category = :category)
        ORDER BY CASE source WHEN 'STARTER' THEN 0 ELSE 1 END, category, sortKey
        LIMIT :limit
        """
    )
    fun observeGallery(category: String?, limit: Int): Flow<List<PuzzleEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM puzzles
        WHERE source IN ('STARTER', 'REMOTE') AND mysteryEligible = 0
          AND (:category IS NULL OR category = :category)
        """
    )
    fun observeGalleryCount(category: String?): Flow<Int>

    @Query("SELECT COUNT(*) FROM puzzles WHERE source = 'STARTER' OR source = 'MYSTERY' OR source = 'BONUS'")
    fun observeBundledCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM puzzles WHERE source = 'MYSTERY' OR (source = 'REMOTE' AND mysteryEligible = 1)
        ORDER BY CASE source WHEN 'MYSTERY' THEN 0 ELSE 1 END, sortKey
        """
    )
    fun observeMystery(): Flow<List<PuzzleEntity>>

    @Query("SELECT * FROM puzzles WHERE source = 'STARTER' ORDER BY category, sortKey")
    suspend fun starterPuzzles(): List<PuzzleEntity>

    @Query("SELECT * FROM puzzles WHERE collectionId = :collectionId ORDER BY sortKey")
    fun observeCollectionPuzzles(collectionId: String): Flow<List<PuzzleEntity>>

    @Query("SELECT * FROM collections ORDER BY sortKey")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun getCollection(id: String): CollectionEntity?
}

@Dao
interface LibraryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(f: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE puzzleId = :id")
    suspend fun removeFavorite(id: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE puzzleId = :id)")
    fun observeIsFavorite(id: String): Flow<Boolean>

    @Query("SELECT p.* FROM puzzles p JOIN favorites f ON f.puzzleId = p.id ORDER BY f.addedAt DESC")
    fun observeFavorites(): Flow<List<PuzzleEntity>>

    @Upsert
    suspend fun upsertDownload(d: DownloadEntity)

    @Query("SELECT * FROM downloads WHERE puzzleId = :id")
    suspend fun getDownload(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE puzzleId = :id")
    fun observeDownload(id: String): Flow<DownloadEntity?>

    @Query("SELECT * FROM downloads ORDER BY updatedAt DESC")
    fun observeDownloads(): Flow<List<DownloadEntity>>

    @Query("DELETE FROM downloads WHERE puzzleId = :id")
    suspend fun deleteDownload(id: String)

    @Upsert
    suspend fun upsertDaily(items: List<DailyEntity>)

    @Query("SELECT * FROM daily_puzzles WHERE date = :date")
    suspend fun daily(date: String): DailyEntity?

    @Upsert
    suspend fun markPage(p: CatalogPageEntity)

    @Query("SELECT COALESCE(MAX(page), 0) FROM catalog_pages WHERE categoryId = :categoryId")
    suspend fun highestPage(categoryId: String): Int

    @Query("DELETE FROM catalog_pages")
    suspend fun clearPages()
}

enum class RedeemResult { SUCCESS, ALREADY_UNLOCKED, NOT_ENOUGH_COINS, UNKNOWN_COLLECTION }

/**
 * Saves, completions, coins and unlocks. Rewards and redemptions run inside a
 * single transaction and are keyed in the ledger, so they can't be applied
 * twice even if the app is killed half-way or the player replays a puzzle.
 */
@Dao
abstract class ProgressDao {
    @Upsert
    abstract suspend fun upsertSave(save: GameSaveEntity)

    @Query("SELECT * FROM game_saves WHERE puzzleId = :puzzleId AND pieceCount = :pieceCount AND mystery = :mystery")
    abstract suspend fun getSave(puzzleId: String, pieceCount: Int, mystery: Boolean): GameSaveEntity?

    @Query("DELETE FROM game_saves WHERE puzzleId = :puzzleId AND pieceCount = :pieceCount AND mystery = :mystery")
    abstract suspend fun deleteSave(puzzleId: String, pieceCount: Int, mystery: Boolean)

    @Query("SELECT * FROM game_saves WHERE puzzleId = :puzzleId")
    abstract fun observeSavesFor(puzzleId: String): Flow<List<GameSaveEntity>>

    @Query("SELECT * FROM game_saves WHERE completedAt IS NULL AND placedCount > 0 ORDER BY updatedAt DESC")
    abstract fun observeInProgress(): Flow<List<GameSaveEntity>>

    @Query("SELECT * FROM completions ORDER BY lastCompletedAt DESC")
    abstract fun observeCompletions(): Flow<List<CompletionEntity>>

    @Query("SELECT * FROM completions WHERE puzzleId = :puzzleId")
    abstract fun observeCompletionsFor(puzzleId: String): Flow<List<CompletionEntity>>

    @Query("SELECT * FROM completions WHERE puzzleId = :puzzleId AND pieceCount = :pieceCount AND mystery = :mystery")
    abstract suspend fun getCompletion(puzzleId: String, pieceCount: Int, mystery: Boolean): CompletionEntity?

    @Upsert
    abstract suspend fun upsertCompletion(c: CompletionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertTransaction(t: CoinTransactionEntity): Long

    @Query("SELECT COALESCE(SUM(amount), 0) FROM coin_transactions")
    abstract suspend fun balance(): Int

    @Query("SELECT COALESCE(SUM(amount), 0) FROM coin_transactions")
    abstract fun observeBalance(): Flow<Int>

    @Query("SELECT * FROM coin_transactions ORDER BY createdAt DESC, id DESC")
    abstract fun observeTransactions(): Flow<List<CoinTransactionEntity>>

    @Query("SELECT COUNT(*) FROM coin_transactions WHERE ledgerKey = :ledgerKey")
    abstract suspend fun countKey(ledgerKey: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertUnlock(u: UnlockEntity): Long

    @Query("SELECT * FROM unlocks")
    abstract fun observeUnlocks(): Flow<List<UnlockEntity>>

    @Query("SELECT * FROM unlocks WHERE collectionId = :id")
    abstract suspend fun getUnlock(id: String): UnlockEntity?

    @Query("SELECT * FROM collections WHERE id = :id")
    abstract suspend fun collection(id: String): CollectionEntity?

    /**
     * Marks the game finished, records the completion and grants [coins] under
     * [rewardKey] — all or nothing. Returns the coins actually granted now
     * (0 if this puzzle/size/mode was already rewarded).
     */
    @Transaction
    open suspend fun recordCompletion(
        save: GameSaveEntity,
        rewardKey: String,
        coins: Int,
        note: String,
        now: Long,
    ): Int {
        upsertSave(save.copy(completedAt = save.completedAt ?: now, updatedAt = now))
        val prev = getCompletion(save.puzzleId, save.pieceCount, save.mystery)
        upsertCompletion(
            CompletionEntity(
                puzzleId = save.puzzleId,
                pieceCount = save.pieceCount,
                mystery = save.mystery,
                firstCompletedAt = prev?.firstCompletedAt ?: now,
                lastCompletedAt = now,
                timesCompleted = (prev?.timesCompleted ?: 0) + if (save.completedAt == null) 1 else 0,
            )
        )
        val row = insertTransaction(CoinTransactionEntity(ledgerKey = rewardKey, amount = coins, note = note, createdAt = now))
        return if (row == -1L) 0 else coins
    }

    /** Spend coins on a collection atomically. */
    @Transaction
    open suspend fun redeem(collectionId: String, ledgerKey: String, now: Long): RedeemResult {
        val c = collection(collectionId) ?: return RedeemResult.UNKNOWN_COLLECTION
        if (getUnlock(collectionId) != null) return RedeemResult.ALREADY_UNLOCKED
        if (balance() < c.cost) return RedeemResult.NOT_ENOUGH_COINS
        if (insertUnlock(UnlockEntity(collectionId, c.cost, now)) == -1L) return RedeemResult.ALREADY_UNLOCKED
        val row = insertTransaction(
            CoinTransactionEntity(ledgerKey = ledgerKey, amount = -c.cost, note = "Unlocked ${c.title}", createdAt = now)
        )
        // A pre-existing ledger row with this key means the spend was already
        // recorded; abort so the unlock insert rolls back with it.
        check(row != -1L) { "Duplicate redemption for $collectionId" }
        return RedeemResult.SUCCESS
    }
}
