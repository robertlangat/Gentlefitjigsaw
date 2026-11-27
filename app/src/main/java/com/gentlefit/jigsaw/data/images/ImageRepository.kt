package com.gentlefit.jigsaw.data.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.gentlefit.jigsaw.data.db.AppDatabase
import com.gentlefit.jigsaw.data.db.DownloadStatus
import com.gentlefit.jigsaw.data.db.PuzzleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class ImageUnavailableException(message: String) : IOException(message)

/**
 * Loads puzzle pictures from bundled assets, downloaded files, on-device
 * generators (gen://) or HTTPS. Every picture is centre-cropped to a square
 * and decoded once at a bounded size — pieces never get their own bitmaps.
 */
class ImageRepository(private val context: Context, private val db: AppDatabase) {

    private val thumbCache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 10).coerceAtMost(48L * 1024 * 1024).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun downloadFile(puzzleId: String): File =
        File(File(context.filesDir, "downloads").apply { mkdirs() }, "${safeName(puzzleId)}.jpg")

    fun cachedThumbnail(puzzleId: String): Bitmap? = thumbCache.get(puzzleId)

    suspend fun thumbnail(p: PuzzleEntity, sizePx: Int = 360): Bitmap? = withContext(Dispatchers.IO) {
        thumbCache.get(p.id)?.let { return@withContext it }
        val bmp = runCatching {
            val downloaded = downloadedFile(p.id)
            when {
                downloaded != null -> decodeSquare(downloaded.readBytes(), sizePx)
                ProceduralImages.isProcedural(p.thumbnailUrl) -> ProceduralImages.render(p.thumbnailUrl, sizePx)
                else -> decodeSquare(readBytes(p.thumbnailUrl, cacheFolder = "thumbs"), sizePx)
            }
        }.getOrNull()
        if (bmp != null) thumbCache.put(p.id, bmp)
        bmp
    }

    /** The full puzzle picture for the board, at most [maxPx] square. */
    suspend fun puzzleBitmap(p: PuzzleEntity, maxPx: Int = 2048): Bitmap = withContext(Dispatchers.IO) {
        val downloaded = downloadedFile(p.id)
        when {
            downloaded != null -> decodeSquare(downloaded.readBytes(), maxPx)
            ProceduralImages.isProcedural(p.imageUrl) -> ProceduralImages.render(p.imageUrl, 1600.coerceAtMost(maxPx))
            else -> decodeSquare(readBytes(p.imageUrl, cacheFolder = "remote"), maxPx)
        }
    }

    /** True when the picture can be opened with no network at all. */
    suspend fun isAvailableOffline(p: PuzzleEntity): Boolean = withContext(Dispatchers.IO) {
        p.imageUrl.startsWith("asset://") || ProceduralImages.isProcedural(p.imageUrl) || downloadedFile(p.id) != null
    }

    /** Produces the bytes saved for an offline download. */
    suspend fun bytesForDownload(p: PuzzleEntity): ByteArray = withContext(Dispatchers.IO) {
        if (ProceduralImages.isProcedural(p.imageUrl)) {
            val bmp = ProceduralImages.render(p.imageUrl, 1600)
            ByteArrayOutputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                bmp.recycle()
                out.toByteArray()
            }
        } else {
            readBytes(p.imageUrl, cacheFolder = null)
        }
    }

    private suspend fun downloadedFile(id: String): File? {
        val d = db.library().getDownload(id) ?: return null
        if (d.status != DownloadStatus.DONE) return null
        val f = d.localPath?.let { File(it) } ?: return null
        return if (f.exists() && f.length() > 0) f else null
    }

    private fun readBytes(url: String, cacheFolder: String?): ByteArray {
        if (url.startsWith("asset:///")) {
            return context.assets.open(url.removePrefix("asset:///")).use { it.readBytes() }
        }
        if (url.startsWith("file://")) return File(url.removePrefix("file://")).readBytes()
        if (!(url.startsWith("https://") || url.startsWith("http://"))) {
            throw ImageUnavailableException("Unsupported image address")
        }
        val cached = cacheFolder?.let { File(File(context.cacheDir, it).apply { mkdirs() }, sha1(url)) }
        if (cached != null && cached.exists() && cached.length() > 0) return cached.readBytes()
        val bytes = try {
            httpGet(url)
        } catch (e: IOException) {
            throw ImageUnavailableException("This picture needs an internet connection. Download it to play offline.")
        }
        cached?.writeBytes(bytes)
        return bytes
    }

    private fun httpGet(url: String): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "GentleFitJigsaw/1 (Android)")
        try {
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun safeName(id: String) = id.replace(Regex("[^A-Za-z0-9._-]"), "_")

        fun sha1(s: String): String =
            MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

        /** Decode with subsampling, centre-crop to square, scale to <= maxPx. */
        fun decodeSquare(bytes: ByteArray, maxPx: Int): Bitmap {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw ImageUnavailableException("Picture could not be read")
            val side = minOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (side / (sample * 2) >= maxPx) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                ?: throw ImageUnavailableException("Picture could not be read")
            val s = minOf(decoded.width, decoded.height)
            val cropped = if (decoded.width != decoded.height) {
                Bitmap.createBitmap(decoded, (decoded.width - s) / 2, (decoded.height - s) / 2, s, s).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else decoded
            return if (s > maxPx) {
                Bitmap.createScaledBitmap(cropped, maxPx, maxPx, true).also { if (it !== cropped) cropped.recycle() }
            } else cropped
        }
    }
}
