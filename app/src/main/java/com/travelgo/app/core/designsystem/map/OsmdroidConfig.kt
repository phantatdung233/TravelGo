package com.travelgo.app.core.designsystem.map

import android.content.Context
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.tileprovider.tilesource.XYTileSource
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

private val osmdroidConfigured = AtomicBoolean(false)
private const val TILE_CACHE_SCHEMA_VERSION = 2

/**
 * Nguồn tile OpenStreetMap tuân thủ OSM Tile Usage Policy nhưng KHÔNG gắn
 * `FLAG_USER_AGENT_NORMALIZED`, tránh việc osmdroid tự ghi đè User-Agent sang
 * `<applicationId>/1.0` (bị Varnish của OSM chặn trả ảnh "Access blocked").
 */
internal val TRAVELGO_OSM_TILE_SOURCE = XYTileSource(
    "TravelGoOSM",
    0,
    19,
    256,
    ".png",
    arrayOf("https://tile.openstreetmap.org/"),
    "© OpenStreetMap contributors",
    TileSourcePolicy(
        2,
        TileSourcePolicy.FLAG_NO_BULK or
            TileSourcePolicy.FLAG_NO_PREVENTIVE or
            TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL
    )
)

fun ensureOsmdroidConfigured(context: Context) {
    if (!osmdroidConfigured.compareAndSet(false, true)) return
    val appContext = context.applicationContext ?: context
    val base = File(appContext.cacheDir, "osmdroid").apply { mkdirs() }
    val tiles = File(base, "tiles").apply { mkdirs() }
    val versionName = try {
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "1.0"
    } catch (_: Exception) {
        "1.0"
    }
    val prefs = try {
        appContext.getSharedPreferences("osmdroid-config", Context.MODE_PRIVATE)
    } catch (_: Exception) {
        null
    }
    val config = Configuration.getInstance()
    if (prefs != null) {
        try {
            config.load(appContext, prefs)
        } catch (_: Exception) {
            // An toàn cho môi trường Robolectric tối giản.
        }
        val cachedSchema = prefs.getInt("travelgo_tile_cache_version", 0)
        if (cachedSchema < TILE_CACHE_SCHEMA_VERSION) {
            // Xoá cache SQLite cũ có thể đã lưu các tile "Access blocked" từ bản trước.
            listOf("cache.db", "cache.db-journal", "cache.db-wal", "cache.db-shm").forEach { name ->
                File(tiles, name).delete()
                File(File(appContext.filesDir, "osmdroid/tiles"), name).delete()
            }
            prefs.edit().putInt("travelgo_tile_cache_version", TILE_CACHE_SCHEMA_VERSION).apply()
        }
    }
    config.userAgentValue = "TravelGo/$versionName (Android; github.com/phantatdung233/TravelGo)"
    config.osmdroidBasePath = base
    config.osmdroidTileCache = tiles
    config.tileDownloadMaxQueueSize = 64
    config.tileFileSystemMaxQueueSize = 64
    config.cacheMapTileCount = 16
    if (prefs != null) {
        try {
            config.save(appContext, prefs)
        } catch (_: Exception) {
            // An toàn cho môi trường Robolectric tối giản.
        }
    }
}
