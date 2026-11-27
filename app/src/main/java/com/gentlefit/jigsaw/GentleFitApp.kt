package com.gentlefit.jigsaw

import android.app.Application
import android.content.Context
import com.gentlefit.jigsaw.data.ProgressRepository
import com.gentlefit.jigsaw.data.catalog.AssetCatalogSource
import com.gentlefit.jigsaw.data.catalog.CatalogRepository
import com.gentlefit.jigsaw.data.catalog.HttpCatalogSource
import com.gentlefit.jigsaw.data.db.AppDatabase
import com.gentlefit.jigsaw.data.downloads.CatalogRefreshWorker
import com.gentlefit.jigsaw.data.downloads.DownloadRepository
import com.gentlefit.jigsaw.data.images.ImageRepository
import com.gentlefit.jigsaw.data.settings.CatalogMetaStore
import com.gentlefit.jigsaw.data.settings.SettingsRepository
import com.gentlefit.jigsaw.ui.feedback.Feedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Simple manual dependency container — no DI framework needed for an app this size. */
class AppContainer(context: Context) {
    val db = AppDatabase.build(context)
    val settings = SettingsRepository(context)
    val images = ImageRepository(context, db)
    val progress = ProgressRepository(db)
    val catalog = CatalogRepository(
        context = context,
        db = db,
        source = if (BuildConfig.CATALOG_BASE_URL.isBlank()) AssetCatalogSource(context)
        else HttpCatalogSource(BuildConfig.CATALOG_BASE_URL),
        metaStore = CatalogMetaStore(context),
    )
    val downloads = DownloadRepository(context, db, images)
    val feedback = Feedback(context)

    /** Outlives screens; used for last-moment saves when a game screen closes. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

class GentleFitApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.appScope.launch {
            // Bundled puzzles first so the gallery is playable offline immediately,
            // then try for fresh catalog content in the background.
            runCatching { container.catalog.seedBundled() }
            container.catalog.refresh()
        }
        runCatching { CatalogRefreshWorker.schedule(this) }
    }
}
