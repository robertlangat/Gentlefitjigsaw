package com.gentlefit.jigsaw.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object PuzzleSource {
    /** Bundled, free, playable offline from first launch. */
    const val STARTER = "STARTER"
    /** Bundled mystery pictures; never shown as thumbnails before completion. */
    const val MYSTERY = "MYSTERY"
    /** Bundled bonus pictures inside coin-unlockable collections. */
    const val BONUS = "BONUS"
    /** From the paginated remote catalog. */
    const val REMOTE = "REMOTE"
}

@Entity(
    tableName = "puzzles",
    indices = [Index("category"), Index("source"), Index("collectionId")],
)
data class PuzzleEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val source: String,
    /** asset:///…, file://…, https://… or gen://style/seed */
    val imageUrl: String,
    val thumbnailUrl: String,
    val author: String,
    val license: String,
    val licenseUrl: String,
    val sourceUrl: String,
    val collectionId: String? = null,
    val mysteryEligible: Boolean = false,
    val sortKey: Int = 0,
    val updatedAt: Long = 0,
)

// Kept outside the entity so Room never treats them as columns.
val PuzzleEntity.isMystery: Boolean get() = source == PuzzleSource.MYSTERY || mysteryEligible
val PuzzleEntity.isBundled: Boolean get() = imageUrl.startsWith("asset://")

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val cost: Int,
    val sortKey: Int = 0,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val puzzleId: String,
    val addedAt: Long,
)

object DownloadStatus {
    const val QUEUED = "QUEUED"
    const val DOWNLOADING = "DOWNLOADING"
    const val DONE = "DONE"
    const val FAILED = "FAILED"
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val puzzleId: String,
    val status: String,
    val localPath: String? = null,
    val bytes: Long = 0,
    val updatedAt: Long,
    val error: String? = null,
)

/**
 * One saved game per puzzle + difficulty + mode, so the same picture can be in
 * progress at several sizes at once.
 */
@Entity(tableName = "game_saves", primaryKeys = ["puzzleId", "pieceCount", "mystery"])
data class GameSaveEntity(
    val puzzleId: String,
    val pieceCount: Int,
    val mystery: Boolean,
    val state: String,
    val placedCount: Int,
    val startedAt: Long,
    val updatedAt: Long,
    val completedAt: Long? = null,
)

@Entity(tableName = "completions", primaryKeys = ["puzzleId", "pieceCount", "mystery"])
data class CompletionEntity(
    val puzzleId: String,
    val pieceCount: Int,
    val mystery: Boolean,
    val firstCompletedAt: Long,
    val lastCompletedAt: Long,
    val timesCompleted: Int,
)

/**
 * Append-only coin ledger. [ledgerKey] is unique so a reward or redemption can only
 * ever be recorded once; the balance is the sum of [amount].
 */
@Entity(tableName = "coin_transactions", indices = [Index(value = ["ledgerKey"], unique = true)])
data class CoinTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerKey: String,
    val amount: Int,
    val note: String,
    val createdAt: Long,
)

@Entity(tableName = "unlocks")
data class UnlockEntity(
    @PrimaryKey val collectionId: String,
    val cost: Int,
    val unlockedAt: Long,
)

@Entity(tableName = "daily_puzzles")
data class DailyEntity(
    /** Local calendar date, ISO-8601 (yyyy-MM-dd). */
    @PrimaryKey val date: String,
    val puzzleId: String,
)

@Entity(tableName = "catalog_pages", primaryKeys = ["categoryId", "page"])
data class CatalogPageEntity(
    val categoryId: String,
    val page: Int,
    val fetchedAt: Long,
)
