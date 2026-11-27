package com.gentlefit.jigsaw.data.catalog

import android.content.Context
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Where catalog JSON comes from. */
interface CatalogSource {
    /** Human-readable description for Settings. */
    val description: String
    val isSample: Boolean
    @Throws(IOException::class)
    fun fetch(relativePath: String): String
    fun resolve(relativePath: String): String
}

/** The sample catalog bundled in assets/sample-catalog — works without any server. */
class AssetCatalogSource(private val context: Context) : CatalogSource {
    override val description = "Built-in sample catalog (no server configured)"
    override val isSample = true
    override fun fetch(relativePath: String): String =
        context.assets.open("sample-catalog/$relativePath").bufferedReader().use { it.readText() }
    override fun resolve(relativePath: String) = "asset:///sample-catalog/$relativePath"
}

/** A static catalog hosted over HTTPS (any CDN / object storage / GitHub Pages). */
class HttpCatalogSource(baseUrl: String) : CatalogSource {
    private val base = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
    override val description = base
    override val isSample = false

    override fun resolve(relativePath: String): String =
        if (relativePath.startsWith("http://") || relativePath.startsWith("https://")) relativePath
        else URL(URL(base), relativePath).toString()

    override fun fetch(relativePath: String): String {
        val conn = URL(resolve(relativePath)).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "GentleFitJigsaw/1 (Android)")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code for $relativePath")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
