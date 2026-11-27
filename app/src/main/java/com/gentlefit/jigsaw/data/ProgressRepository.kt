package com.gentlefit.jigsaw.data

import com.gentlefit.jigsaw.data.db.AppDatabase
import com.gentlefit.jigsaw.data.db.CoinTransactionEntity
import com.gentlefit.jigsaw.data.db.CollectionEntity
import com.gentlefit.jigsaw.data.db.CompletionEntity
import com.gentlefit.jigsaw.data.db.FavoriteEntity
import com.gentlefit.jigsaw.data.db.GameSaveEntity
import com.gentlefit.jigsaw.data.db.PuzzleEntity
import com.gentlefit.jigsaw.data.db.PuzzleSource
import com.gentlefit.jigsaw.data.db.RedeemResult
import com.gentlefit.jigsaw.data.db.UnlockEntity
import com.gentlefit.jigsaw.engine.JigsawGame
import com.gentlefit.jigsaw.engine.Rewards
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class CompletionReward(val coinsEarned: Int, val coinsPossible: Int) {
    val alreadyRewarded: Boolean get() = coinsEarned == 0 && coinsPossible > 0
}

data class CollectionWithState(
    val collection: CollectionEntity,
    val unlocked: Boolean,
)

class ProgressRepository(private val db: AppDatabase) {
    private val progress get() = db.progress()

    // ---------------------------------------------------------------- saves
    suspend fun loadSave(puzzleId: String, pieceCount: Int, mystery: Boolean): GameSaveEntity? =
        withContext(Dispatchers.IO) { progress.getSave(puzzleId, pieceCount, mystery) }

    suspend fun save(puzzleId: String, pieceCount: Int, mystery: Boolean, state: String, placed: Int, startedAt: Long) =
        withContext(Dispatchers.IO) {
            progress.upsertSave(
                GameSaveEntity(
                    puzzleId = puzzleId,
                    pieceCount = pieceCount,
                    mystery = mystery,
                    state = state,
                    placedCount = placed,
                    startedAt = startedAt,
                    updatedAt = System.currentTimeMillis(),
                    completedAt = null,
                )
            )
        }

    suspend fun deleteSave(puzzleId: String, pieceCount: Int, mystery: Boolean) =
        withContext(Dispatchers.IO) { progress.deleteSave(puzzleId, pieceCount, mystery) }

    fun observeSavesFor(puzzleId: String): Flow<List<GameSaveEntity>> = progress.observeSavesFor(puzzleId)
    fun observeInProgress(): Flow<List<GameSaveEntity>> = progress.observeInProgress()
    fun observeCompletions(): Flow<List<CompletionEntity>> = progress.observeCompletions()
    fun observeCompletionsFor(puzzleId: String): Flow<List<CompletionEntity>> = progress.observeCompletionsFor(puzzleId)

    /**
     * Records a finished game and its coin reward in one transaction. Calling
     * this again for the same puzzle, size and mode never adds more coins.
     */
    suspend fun complete(puzzle: PuzzleEntity, game: JigsawGame, mystery: Boolean, startedAt: Long): CompletionReward =
        withContext(Dispatchers.IO) {
            val coins = Rewards.coinsFor(game.pieceCount, mystery)
            val now = System.currentTimeMillis()
            val earned = progress.recordCompletion(
                save = GameSaveEntity(
                    puzzleId = puzzle.id,
                    pieceCount = game.pieceCount,
                    mystery = mystery,
                    state = game.encode(),
                    placedCount = game.placedCount,
                    startedAt = startedAt,
                    updatedAt = now,
                    completedAt = null,
                ),
                rewardKey = Rewards.completionKey(puzzle.id, game.pieceCount, mystery),
                coins = coins,
                note = "Finished ${puzzle.title} (${game.pieceCount} pieces${if (mystery) ", mystery" else ""})",
                now = now,
            )
            CompletionReward(earned, coins)
        }

    // ---------------------------------------------------------------- coins
    fun observeBalance(): Flow<Int> = progress.observeBalance()
    fun observeTransactions(): Flow<List<CoinTransactionEntity>> = progress.observeTransactions()

    fun observeCollections(): Flow<List<CollectionWithState>> =
        db.puzzles().observeCollections().combine(progress.observeUnlocks()) { cols, unlocks ->
            val ids = unlocks.map(UnlockEntity::collectionId).toSet()
            cols.map { CollectionWithState(it, it.id in ids) }
        }

    fun observeUnlockedIds(): Flow<Set<String>> = progress.observeUnlocks().map { list -> list.map { it.collectionId }.toSet() }

    suspend fun redeem(collectionId: String): RedeemResult = withContext(Dispatchers.IO) {
        try {
            progress.redeem(collectionId, Rewards.unlockKey(collectionId), System.currentTimeMillis())
        } catch (e: IllegalStateException) {
            RedeemResult.ALREADY_UNLOCKED
        }
    }

    /** Free puzzles are always playable; bonus ones need their collection unlocked. */
    fun isLocked(p: PuzzleEntity, unlocked: Set<String>): Boolean =
        p.collectionId != null && p.collectionId !in unlocked &&
            (p.source == PuzzleSource.BONUS || p.source == PuzzleSource.REMOTE)

    // ---------------------------------------------------------------- favourites
    fun observeIsFavorite(id: String) = db.library().observeIsFavorite(id)
    fun observeFavorites() = db.library().observeFavorites()
    suspend fun setFavorite(id: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        if (favorite) db.library().addFavorite(FavoriteEntity(id, System.currentTimeMillis()))
        else db.library().removeFavorite(id)
    }
}
