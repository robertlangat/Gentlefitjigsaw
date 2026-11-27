package com.gentlefit.jigsaw.data

import com.gentlefit.jigsaw.data.catalog.BundledManifest
import com.gentlefit.jigsaw.data.catalog.CatalogIndex
import com.gentlefit.jigsaw.data.catalog.CatalogJson
import com.gentlefit.jigsaw.data.catalog.CatalogPage
import com.gentlefit.jigsaw.data.catalog.DailySchedule
import com.gentlefit.jigsaw.data.catalog.GALLERY_CATEGORIES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Validates the bundled manifest and the sample catalog against the documented format. */
class CatalogFormatTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.exists() }

    @Test
    fun bundledManifestIsCompleteAndLicensed() {
        val m = CatalogJson.decodeFromString(BundledManifest.serializer(), File(assets, "puzzles/manifest.json").readText())
        val starters = m.puzzles.filter { it.kind == "starter" }
        // Every gallery category has offline starter puzzles.
        GALLERY_CATEGORIES.forEach { cat -> assertTrue(cat, starters.any { it.category == cat }) }
        m.puzzles.forEach { p ->
            assertTrue(p.id, File(assets, p.asset).exists())
            assertTrue(p.license.isNotBlank() && p.author.isNotBlank() && p.source.isNotBlank())
        }
        assertTrue(m.puzzles.any { it.kind == "mystery" })
        m.collections.forEach { c -> c.puzzleIds.forEach { id -> assertTrue(m.puzzles.any { it.id == id && it.collectionId == c.id }) } }
    }

    @Test
    fun sampleCatalogMatchesIndex() {
        val dir = File(assets, "sample-catalog")
        val index = CatalogJson.decodeFromString(CatalogIndex.serializer(), File(dir, "index.json").readText())
        assertEquals("gentlefit-catalog/1", index.format)
        var total = 0
        val ids = mutableSetOf<String>()
        for (cat in index.categories) {
            assertTrue(cat.name in GALLERY_CATEGORIES)
            for (page in 1..cat.pageCount) {
                val p = CatalogJson.decodeFromString(CatalogPage.serializer(), File(dir, cat.pagePath.replace("{page}", "$page")).readText())
                p.items.forEach {
                    assertTrue(ids.add(it.id))
                    assertTrue(it.license.isNotBlank())
                }
                total += p.items.size
            }
        }
        assertEquals(index.totalCount, total)
        val daily = CatalogJson.decodeFromString(DailySchedule.serializer(), File(dir, index.daily!!).readText())
        daily.days.values.forEach { assertTrue(it in ids) }
    }
}
