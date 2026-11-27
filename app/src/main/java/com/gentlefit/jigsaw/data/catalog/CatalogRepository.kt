package com.gentlefit.jigsaw.data.catalog

import android.content.Context
import com.gentlefit.jigsaw.data.db.AppDatabase
import com.gentlefit.jigsaw.data.db.CatalogPageEntity
import com.gentlefit.jigsaw.data.db.CollectionEntity
import com.gentlefit.jigsaw.data.db.DailyEntity
import com.gentlefit.jigsaw.data.db.PuzzleEntity
import com.gentlefit.jigsaw.data.db.PuzzleSource
import com.gentlefit.jigsaw.data.settings.CatalogMeta
import com.gentlefit.jigsaw.data.settings.CatalogMetaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class DailyPuzzle(
    val date: LocalDate,
    val puzzle: PuzzleEntity,
    /** False when today's scheduled puzzle couldn't be fetched and an offline pick is shown. */
    val fresh: Boolean,
)

class CatalogRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val source: CatalogSource,
    private val metaStore: CatalogMetaStore,
) {
    private val mutex = Mutex()
    val meta: Flow<CatalogMeta> = metaStore.meta
    val sourceDescription: String get() = source.description
    val isSampleCatalog: Boolean get() = source.isSample

    /** Loads the bundled manifest into the database. Safe to call on every launch. */
    suspend fun seedBundled() = withContext(Dispatchers.IO) {
        val json = context.assets.open("puzzles/manifest.json").bufferedReader().use { it.readText() }
        val manifest = CatalogJson.decodeFromString(BundledManifest.serializer(), json)
        val now = System.currentTimeMillis()
        val puzzles = manifest.puzzles.mapIndexed { i, p ->
            PuzzleEntity(
                id = p.id,
                title = p.title,
                category = p.category,
                source = when (p.kind) {
                    "mystery" -> PuzzleSource.MYSTERY
                    "bonus" -> PuzzleSource.BONUS
                    else -> PuzzleSource.STARTER
                },
                imageUrl = "asset:///${p.asset}",
                thumbnailUrl = "asset:///${p.asset}",
                author = p.author,
                license = p.license,
                licenseUrl = p.licenseUrl,
                sourceUrl = p.source + (p.sourceDetail?.let { " — $it" } ?: ""),
                collectionId = p.collectionId,
                mysteryEligible = false,
                sortKey = i,
                updatedAt = now,
            )
        }
        db.puzzles().upsertAll(puzzles)
        db.puzzles().upsertCollections(
            manifest.collections.mapIndexed { i, c -> CollectionEntity(c.id, c.title, c.cost, i) }
        )
    }

    /**
     * Fetches the catalog index, today's schedule and the first page of every
     * category. On failure the last good data stays in place and the error is
     * recorded so the UI can say content may be out of date.
     */
    suspend fun refresh(): Result<Unit> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            runCatching {
                val indexJson = source.fetch("index.json")
                val index = CatalogJson.decodeFromString(CatalogIndex.serializer(), indexJson)
                require(index.format.startsWith("gentlefit-catalog/1")) { "Unsupported catalog format ${index.format}" }
                val previous = metaStore.meta.first().catalogVersion
                if (previous != index.catalogVersion) db.library().clearPages()

                if (index.collections.isNotEmpty()) {
                    db.puzzles().upsertCollections(
                        index.collections.mapIndexed { i, c -> CollectionEntity(c.id, c.title, c.cost, 100 + i) }
                    )
                }
                index.daily?.let { path ->
                    val schedule = CatalogJson.decodeFromString(DailySchedule.serializer(), source.fetch(path))
                    // Only insert records we don't have yet, so gallery ordering from pages is kept.
                    val missing = schedule.items.filter { db.puzzles().get(it.id) == null }
                    db.puzzles().upsertAll(missing.map { toEntity(it, fallbackCategory = it.category, sortKey = Int.MAX_VALUE, now = now) })
                    db.library().upsertDaily(schedule.days.map { (d, id) -> DailyEntity(d, id) })
                }
                for (cat in index.categories) {
                    if (cat.pageCount > 0 && db.library().highestPage(cat.id) == 0) loadPage(index, cat, 1)
                }
                metaStore.recordSuccess(index.catalogVersion, index.totalCount, indexJson, now)
                Unit
            }.onFailure {
                metaStore.recordFailure(it.message ?: it.javaClass.simpleName, now)
            }
        }
    }

    /**
     * Loads the next page for [categoryName] (or for every category when null).
     * Returns true if anything new was added.
     */
    suspend fun loadMore(categoryName: String?): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            val index = cachedIndex() ?: return@withContext false
            var loaded = false
            for (cat in index.categories) {
                if (categoryName != null && cat.name != categoryName) continue
                val next = db.library().highestPage(cat.id) + 1
                if (next > cat.pageCount) continue
                runCatching { loadPage(index, cat, next) }
                    .onSuccess { loaded = true }
                    .onFailure { metaStore.recordFailure(it.message ?: "Could not load more puzzles", System.currentTimeMillis()) }
            }
            loaded
        }
    }

    suspend fun hasMore(categoryName: String?): Boolean = withContext(Dispatchers.IO) {
        val index = cachedIndex() ?: return@withContext false
        index.categories.any { cat ->
            (categoryName == null || cat.name == categoryName) && db.library().highestPage(cat.id) < cat.pageCount
        }
    }

    private suspend fun cachedIndex(): CatalogIndex? {
        val json = metaStore.meta.first().indexJson ?: return null
        return runCatching { CatalogJson.decodeFromString(CatalogIndex.serializer(), json) }.getOrNull()
    }

    private suspend fun loadPage(index: CatalogIndex, cat: CatalogCategory, page: Int) {
        val path = cat.pagePath.replace("{page}", page.toString())
        val p = CatalogJson.decodeFromString(CatalogPage.serializer(), source.fetch(path))
        val now = System.currentTimeMillis()
        val entities = p.items.mapIndexed { i, item ->
            toEntity(item, fallbackCategory = cat.name, sortKey = (page - 1) * index.pageSize + i, now = now)
        }
        db.puzzles().upsertAll(entities)
        db.library().markPage(CatalogPageEntity(cat.id, page, now))
    }

    private fun toEntity(item: CatalogItem, fallbackCategory: String, sortKey: Int, now: Long) = PuzzleEntity(
        id = item.id,
        title = item.title,
        category = GALLERY_CATEGORIES.firstOrNull { it.equals(item.category, ignoreCase = true) } ?: fallbackCategory,
        source = PuzzleSource.REMOTE,
        imageUrl = resolveImage(item.imageUrl),
        thumbnailUrl = resolveImage(item.thumbnailUrl ?: item.imageUrl),
        author = item.author,
        license = item.license,
        licenseUrl = item.licenseUrl.orEmpty(),
        sourceUrl = item.sourceUrl.orEmpty(),
        collectionId = item.collectionId,
        mysteryEligible = item.mysteryEligible,
        sortKey = sortKey,
        updatedAt = now,
    )

    private fun resolveImage(url: String): String =
        if (url.contains("://")) url else source.resolve(url)

    /** Today's free daily puzzle, based on the device's local calendar date. */
    suspend fun dailyFor(date: LocalDate): DailyPuzzle? = withContext(Dispatchers.IO) {
        val scheduled = db.library().daily(date.toString())?.let { db.puzzles().get(it.puzzleId) }
        if (scheduled != null) return@withContext DailyPuzzle(date, scheduled, fresh = true)
        val starters = db.puzzles().starterPuzzles()
        if (starters.isEmpty()) return@withContext null
        val pick = starters[Math.floorMod(date.toEpochDay(), starters.size.toLong()).toInt()]
        DailyPuzzle(date, pick, fresh = false)
    }
}
