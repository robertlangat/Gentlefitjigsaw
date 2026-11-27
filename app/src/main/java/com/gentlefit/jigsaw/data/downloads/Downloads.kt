package com.gentlefit.jigsaw.data.downloads

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gentlefit.jigsaw.GentleFitApp
import com.gentlefit.jigsaw.data.db.AppDatabase
import com.gentlefit.jigsaw.data.db.DownloadEntity
import com.gentlefit.jigsaw.data.db.DownloadStatus
import com.gentlefit.jigsaw.data.images.ImageRepository
import com.gentlefit.jigsaw.data.images.ProceduralImages
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Offline downloads. Removing a download deletes only the picture file; saved
 * games are keyed by puzzle id and stay intact, so progress returns as soon as
 * the picture is downloaded again.
 */
class DownloadRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val images: ImageRepository,
) {
    fun observe(puzzleId: String): Flow<DownloadEntity?> = db.library().observeDownload(puzzleId)
    fun observeAll(): Flow<List<DownloadEntity>> = db.library().observeDownloads()

    suspend fun enqueue(puzzleId: String) {
        val p = db.puzzles().get(puzzleId) ?: return
        if (p.imageUrl.startsWith("asset://")) return // already on the device
        db.library().upsertDownload(
            DownloadEntity(puzzleId, DownloadStatus.QUEUED, updatedAt = System.currentTimeMillis())
        )
        val needsNetwork = !ProceduralImages.isProcedural(p.imageUrl)
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(DownloadWorker.KEY_ID to puzzleId))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (needsNetwork) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED)
                    .build()
            )
            .addTag(TAG)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(puzzleId), ExistingWorkPolicy.KEEP, request)
    }

    suspend fun remove(puzzleId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(puzzleId))
        images.downloadFile(puzzleId).delete()
        db.library().deleteDownload(puzzleId)
    }

    /** Called by the worker. */
    suspend fun performDownload(puzzleId: String): Boolean {
        val p = db.puzzles().get(puzzleId) ?: return false
        val now = System.currentTimeMillis()
        db.library().upsertDownload(DownloadEntity(puzzleId, DownloadStatus.DOWNLOADING, updatedAt = now))
        return try {
            val bytes = images.bytesForDownload(p)
            // Make sure it decodes before we keep it.
            ImageRepository.decodeSquare(bytes, 256).recycle()
            val target = images.downloadFile(puzzleId)
            val tmp = File(target.parentFile, target.name + ".part")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.delete()
                check(tmp.renameTo(target)) { "Could not save the picture" }
            }
            db.library().upsertDownload(
                DownloadEntity(puzzleId, DownloadStatus.DONE, target.absolutePath, bytes.size.toLong(), System.currentTimeMillis())
            )
            true
        } catch (e: Exception) {
            db.library().upsertDownload(
                DownloadEntity(puzzleId, DownloadStatus.FAILED, updatedAt = System.currentTimeMillis(), error = e.message)
            )
            false
        }
    }

    companion object {
        const val TAG = "puzzle-download"
        fun workName(id: String) = "download-$id"
    }
}

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_ID) ?: return Result.failure()
        val container = (applicationContext as GentleFitApp).container
        return if (container.downloads.performDownload(id)) Result.success()
        else if (runAttemptCount < 2) Result.retry() else Result.failure()
    }

    companion object {
        const val KEY_ID = "puzzle_id"
    }
}

/** Daily refresh of the catalog and daily schedule when a network is available. */
class CatalogRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as GentleFitApp).container
        return if (container.catalog.refresh().isSuccess) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "catalog-refresh"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CatalogRefreshWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
