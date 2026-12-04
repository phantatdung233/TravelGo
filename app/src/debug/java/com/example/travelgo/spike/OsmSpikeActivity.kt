package com.example.travelgo.spike

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.travelgo.ui.theme.TravelGoTheme
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File

/** Throwaway TASK-03A measurements. Timings describe UI-thread draw work. */
class OsmSpikeActivity : ComponentActivity() {
    private lateinit var map: MapView
    private var started = 0L
    private var firstTile = false
    private var firstDraw = true
    private var zoomStart = 0L
    private val frames = mutableListOf<Long>()
    private val polylineDraws = mutableListOf<Double>()
    private var zoom: ValueAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().apply {
            userAgentValue = "TravelGo/1.0 (github.com/phantatdung233/TravelGo)"
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }
        started = SystemClock.elapsedRealtime()
        map = object : MapView(this) {
            override fun dispatchDraw(canvas: Canvas) {
                val beforeDraw = SystemClock.elapsedRealtime()
                super.dispatchDraw(canvas)
                if (firstDraw) {
                    firstDraw = false
                    Log.i(TAG, "first_dispatch_begin_ms=" + (beforeDraw - started) +
                        " duration_ms=" + (SystemClock.elapsedRealtime() - beforeDraw))
                }
                val now = SystemClock.elapsedRealtime()
                if (!firstTile && overlayManager.tilesOverlay.tileStates.upToDate > 0) {
                    firstTile = true
                    Log.i(TAG, "first_valid_tile_draw_ms=" + (now - started))
                }
                if (zoomStart > 0 && now - zoomStart <= 3000) frames.add(now)
            }
        }
        Log.i(TAG, "map_constructed_ms=" + (SystemClock.elapsedRealtime() - started))
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.controller.setZoom(12.0)
        map.controller.setCenter(GeoPoint(10.7769, 106.7009))
        val points = (0 until 100).map {
            GeoPoint(10.765 + it * 0.00024, 106.685 + it * 0.0003)
        }
        val before = System.nanoTime()
        val line = object : Polyline(map) {
            override fun draw(canvas: Canvas, projection: Projection) {
                val drawStart = System.nanoTime()
                super.draw(canvas, projection)
                val elapsed = (System.nanoTime() - drawStart) / 1e6
                polylineDraws.add(elapsed)
                if (polylineDraws.size == 1) Log.i(TAG, "polyline_first_draw_ms=" + elapsed)
            }
        }
        line.setPoints(points)
        map.overlays.add(line)
        Log.i(TAG, "polyline_submit_ms=" + (System.nanoTime() - before) / 1e6)
        for (point in listOf(points.first(), points[49], points.last())) {
            map.overlays.add(Marker(map).apply { position = point })
        }
        map.postDelayed({
            frames.clear()
            zoomStart = SystemClock.elapsedRealtime()
            zoom = ValueAnimator.ofFloat(12f, 13f).apply {
                duration = 3000
                addUpdateListener { map.controller.setZoom((it.animatedValue as Float).toDouble()) }
                start()
            }
            map.postDelayed({
                val gaps = frames.zipWithNext { a, b -> b - a }.sorted()
                val draws = polylineDraws.sorted()
                Log.i(TAG, "zoom_frames=" + frames.size + " window_ms=3000 p95_gap_ms=" +
                    gaps.getOrNull((gaps.size * 0.95).toInt()) + " max_gap_ms=" + gaps.lastOrNull())
                Log.i(TAG, "polyline_draw_p95_ms=" + draws.getOrNull((draws.size * 0.95).toInt()) +
                    " max_ms=" + draws.lastOrNull())
                if (!firstTile) Log.i(TAG, "first_valid_tile_not_observed_by_ms=" +
                    (SystemClock.elapsedRealtime() - started))
            }, 3200)
        }, 10000)
        Log.i(TAG, "before_setContent_ms=" + (SystemClock.elapsedRealtime() - started))
        setContent {
            Log.i(TAG, "compose_enter_ms=" + (SystemClock.elapsedRealtime() - started))
            TravelGoTheme {
                Log.i(TAG, "theme_ready_ms=" + (SystemClock.elapsedRealtime() - started))
                Box(Modifier.fillMaxSize()) {
                    AndroidView(factory = { map }, modifier = Modifier.fillMaxSize())
                    Surface(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
                        Text("© OpenStreetMap contributors")
                    }
                }
            }
        }
    }

    override fun onResume() { super.onResume(); map.onResume() }
    override fun onPause() { zoom?.cancel(); map.onPause(); super.onPause() }
    override fun onDestroy() { map.onDetach(); super.onDestroy() }

    companion object {
        private const val TAG = "OsmSpike"
    }
}
