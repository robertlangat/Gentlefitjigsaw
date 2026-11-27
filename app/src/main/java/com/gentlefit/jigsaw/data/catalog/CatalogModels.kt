package com.gentlefit.jigsaw.data.catalog

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Wire format documented in docs/CATALOG_FORMAT.md ("gentlefit-catalog/1"). */
@Serializable
data class CatalogIndex(
    val format: String,
    val catalogVersion: String,
    val generatedAt: String? = null,
    val totalCount: Int,
    val pageSize: Int = 24,
    val categories: List<CatalogCategory>,
    val daily: String? = null,
    val collections: List<CatalogCollection> = emptyList(),
    val note: String? = null,
)

@Serializable
data class CatalogCategory(
    val id: String,
    val name: String,
    val count: Int,
    val pageCount: Int,
    /** Relative path with a {page} placeholder, 1-based. */
    val pagePath: String,
)

@Serializable
data class CatalogCollection(
    val id: String,
    val title: String,
    val cost: Int,
)

@Serializable
data class CatalogPage(
    val category: String,
    val page: Int,
    val pageCount: Int,
    val items: List<CatalogItem>,
)

@Serializable
data class CatalogItem(
    val id: String,
    val title: String,
    val category: String,
    val imageUrl: String,
    val thumbnailUrl: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val author: String,
    val license: String,
    val licenseUrl: String? = null,
    val sourceUrl: String? = null,
    val mysteryEligible: Boolean = false,
    val collectionId: String? = null,
)

@Serializable
data class DailySchedule(
    /** yyyy-MM-dd (player's local calendar date) -> puzzle id */
    val days: Map<String, String>,
    /** Full records for the scheduled puzzles, so today's puzzle works before its gallery page is loaded. */
    val items: List<CatalogItem> = emptyList(),
)

@Serializable
data class BundledManifest(
    val version: Int,
    val puzzles: List<BundledPuzzle>,
    val collections: List<BundledCollection>,
)

@Serializable
data class BundledPuzzle(
    val id: String,
    val title: String,
    val category: String,
    val asset: String,
    val kind: String,
    val author: String,
    val license: String,
    val licenseUrl: String,
    val source: String,
    val sourceDetail: String? = null,
    val collectionId: String? = null,
)

@Serializable
data class BundledCollection(
    val id: String,
    val title: String,
    val cost: Int,
    val puzzleIds: List<String>,
)

val CatalogJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/** The seven gallery categories, in display order. */
val GALLERY_CATEGORIES = listOf(
    "Flowers", "Nature", "Animals", "Art", "Landmarks", "Colors", "Challenging Images",
)
