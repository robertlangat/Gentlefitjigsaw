package com.gentlefit.jigsaw.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PuzzleEntity::class,
        CollectionEntity::class,
        FavoriteEntity::class,
        DownloadEntity::class,
        GameSaveEntity::class,
        CompletionEntity::class,
        CoinTransactionEntity::class,
        UnlockEntity::class,
        DailyEntity::class,
        CatalogPageEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun puzzles(): PuzzleDao
    abstract fun library(): LibraryDao
    abstract fun progress(): ProgressDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "gentlefit.db")
                .build()
    }
}
