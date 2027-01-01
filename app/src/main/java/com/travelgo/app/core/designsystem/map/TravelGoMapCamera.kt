package com.travelgo.app.core.designsystem.map

import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.computeCameraBounds
import org.osmdroid.tileprovider.MapTileProviderBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import kotlin.math.abs
import kotlin.math.roundToInt

internal class MapViewportDispatcher(
    private val latestCallback: () -> ((MapViewport) -> Unit)?
) {
    private val handler = Handler(Looper.getMainLooper())
    private var lastEmitted: MapViewport? = null
    private var pendingRunnable: Runnable? = null
    private var disposed: Boolean = false

    fun activate() {
        disposed = false
    }

    fun emitNow(mapView: MapView) {
        if (disposed) return
        pendingRunnable?.let { handler.removeCallbacks(it) }
        pendingRunnable = null
        val current = readMapViewport(mapView) ?: return
        lastEmitted = current
        latestCallback()?.invoke(current)
    }

    fun scheduleEmit(mapView: MapView) {
        if (disposed) return
        if (latestCallback() == null) return
        val current = readMapViewport(mapView) ?: return
        if (shouldEmitViewportImmediately(lastEmitted, current)) {
            emitNow(mapView)
            return
        }
        pendingRunnable?.let { handler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingRunnable = null
            if (disposed) return@Runnable
            val settled = readMapViewport(mapView) ?: return@Runnable
            lastEmitted = settled
            latestCallback()?.invoke(settled)
        }
        pendingRunnable = runnable
        handler.postDelayed(runnable, MAP_VIEWPORT_DEBOUNCE_MS)
    }

    fun clear() {
        disposed = true
        handler.removeCallbacksAndMessages(null)
        pendingRunnable = null
    }
}

internal fun readMapViewport(mapView: MapView): MapViewport? {
    if (mapView.width <= 0 || mapView.height <= 0) return null
    val box = mapView.boundingBox ?: return null
    if (box.latNorth <= box.latSouth || box.lonEast <= box.lonWest) return null
    return MapViewport(
        north = box.latNorth,
        south = box.latSouth,
        east = box.lonEast,
        west = box.lonWest,
        zoom = mapView.zoomLevelDouble
    )
}

internal fun shouldEmitViewportImmediately(previous: MapViewport?, current: MapViewport): Boolean {
    if (previous == null) return true
    val prevVisible = previous.zoom >= MAP_STOPS_MIN_ZOOM
    val currVisible = current.zoom >= MAP_STOPS_MIN_ZOOM
    if (prevVisible != currVisible) return true
    if (!currVisible) return false
    val prevLatSpan = (previous.north - previous.south).coerceAtLeast(1e-6)
    val prevLngSpan = (previous.east - previous.west).coerceAtLeast(1e-6)
    val prevCenterLat = (previous.north + previous.south) / 2.0
    val prevCenterLng = (previous.east + previous.west) / 2.0
    val currCenterLat = (current.north + current.south) / 2.0
    val currCenterLng = (current.east + current.west) / 2.0
    val latShift = abs(currCenterLat - prevCenterLat) / prevLatSpan
    val lngShift = abs(currCenterLng - prevCenterLng) / prevLngSpan
    return latShift >= MAP_VIEWPORT_IMMEDIATE_PAN_FRACTION ||
        lngShift >= MAP_VIEWPORT_IMMEDIATE_PAN_FRACTION
}

@Composable
internal fun BindMapLifecycleAndTiles(
    map: MapView,
    lifecycle: Lifecycle,
    isTabActive: Boolean,
    network: TravelGoMapNetwork,
    colors: ColorScheme,
    latestOfflineProvider: () -> Boolean,
    latestTileErrorProvider: () -> (Boolean) -> Unit,
    viewportDispatcher: MapViewportDispatcher
) {
    var handledRetryTrigger by rememberSaveable { mutableIntStateOf(0) }
    var previousOffline by remember { mutableStateOf(network.offline) }
    val latestIsTabActive by rememberUpdatedState(isTabActive)

    DisposableEffect(map) {
        viewportDispatcher.activate()
        onDispose {
            viewportDispatcher.clear()
            map.visibility = View.INVISIBLE
            map.onPause()
            Handler(Looper.getMainLooper()).post { map.onDetach() }
        }
    }

    DisposableEffect(map, lifecycle) {
        var anySucceeded = false
        var consecutiveFailures = 0
        val handler = Handler(Looper.getMainLooper()) { message ->
            when (message.what) {
                MapTileProviderBase.MAPTILE_SUCCESS_ID -> {
                    anySucceeded = true
                    consecutiveFailures = 0
                    latestTileErrorProvider()(false)
                }
                MapTileProviderBase.MAPTILE_FAIL_ID -> {
                    if (latestOfflineProvider()) {
                        latestTileErrorProvider()(true)
                    } else {
                        consecutiveFailures++
                        if (!anySucceeded && consecutiveFailures >= MAP_TILE_FAILURE_THRESHOLD) {
                            latestTileErrorProvider()(true)
                        }
                    }
                }
            }
            false
        }
        map.tileProvider.tileRequestCompleteHandlers.add(handler)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (latestIsTabActive) {
                        map.onResume()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            map.tileProvider.tileRequestCompleteHandlers.remove(handler)
            handler.removeCallbacksAndMessages(null)
        }
    }

    LaunchedEffect(map, isTabActive) {
        map.visibility = if (isTabActive) View.VISIBLE else View.INVISIBLE
        if (isTabActive) {
            map.onResume()
            map.invalidate()
        } else {
            map.onPause()
        }
    }

    LaunchedEffect(map, network.offline, colors) {
        map.setBackgroundColor(colors.surfaceContainerLow.toArgb())
        map.overlayManager.tilesOverlay.apply {
            loadingBackgroundColor = colors.surfaceContainerLow.toArgb()
            loadingLineColor = colors.surfaceContainer.toArgb()
            isEnabled = true
        }
        map.setUseDataConnection(!network.offline)
        if (previousOffline && !network.offline) {
            map.tileProvider.clearTileCache()
        }
        previousOffline = network.offline
        map.invalidate()
    }

    LaunchedEffect(map, network.retryTrigger, network.offline) {
        if (network.retryTrigger > handledRetryTrigger) {
            handledRetryTrigger = network.retryTrigger
            if (!network.offline) {
                map.overlayManager.tilesOverlay.isEnabled = true
                map.setUseDataConnection(true)
                map.tileProvider.clearTileCache()
                map.invalidate()
            }
        }
    }
}

@Composable
internal fun BindMapCameraEffects(
    map: MapView,
    content: TravelGoMapContent,
    camera: TravelGoMapCamera,
    effectiveCameraPoints: List<LatLng>,
    userInteracted: Boolean,
    viewportDispatcher: MapViewportDispatcher
) {
    val density = LocalDensity.current.density
    var fittedPoints by rememberSaveable { mutableStateOf("") }
    var locatedOnce by rememberSaveable { mutableStateOf(false) }
    var handledLocationRequest by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(map, effectiveCameraPoints) {
        val signature = effectiveCameraPoints.joinToString { "${it.latitude},${it.longitude}" }
        if (signature != fittedPoints) {
            fittedPoints = signature
            computeCameraBounds(effectiveCameraPoints)?.let { bounds ->
                map.doOnLayout {
                    if (bounds.fixedZoom != null) {
                        map.controller.setZoom(bounds.fixedZoom)
                        map.controller.setCenter(GeoPoint(bounds.center.latitude, bounds.center.longitude))
                    } else {
                        map.zoomToBoundingBox(
                            BoundingBox(
                                (bounds.north + 0.000001).coerceAtMost(90.0),
                                bounds.east,
                                (bounds.south - 0.000001).coerceAtLeast(-90.0),
                                bounds.west
                            ),
                            false,
                            (32 * density).roundToInt(),
                            18.0,
                            null
                        )
                    }
                    map.post { viewportDispatcher.emitNow(map) }
                }
            }
        }
    }

    val highlightedPoint = content.points.getOrNull(content.highlightedIndex)
    LaunchedEffect(map, highlightedPoint) {
        if (highlightedPoint != null) {
            map.controller.setZoom(MAP_HIGHLIGHT_ZOOM)
            map.controller.setCenter(GeoPoint(highlightedPoint.latitude, highlightedPoint.longitude))
            map.post { viewportDispatcher.emitNow(map) }
        }
    }

    LaunchedEffect(map, content.myLocation, camera.locationRequest) {
        val point = content.myLocation
        val shouldAutoLocate = !locatedOnce &&
            !userInteracted &&
            effectiveCameraPoints.isEmpty() &&
            camera.initialCenter == null
        if (point != null && (shouldAutoLocate || camera.locationRequest > handledLocationRequest)) {
            locatedOnce = true
            handledLocationRequest = camera.locationRequest
            map.controller.setZoom(MAP_LOCATE_ZOOM)
            map.controller.setCenter(GeoPoint(point.latitude, point.longitude))
            map.post { viewportDispatcher.emitNow(map) }
        }
    }

    LaunchedEffect(map, camera.mode, camera.previewCenter) {
        val previewCenter = camera.previewCenter
        if (camera.mode == MapMode.Preview && previewCenter != null) {
            map.controller.setZoom(camera.initialZoom)
            map.controller.setCenter(GeoPoint(previewCenter.latitude, previewCenter.longitude))
        }
    }
}
