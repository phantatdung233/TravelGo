package com.travelgo.app.core.designsystem.map

import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.travelgo.app.core.designsystem.components.rememberKeyboardDismissController
import com.travelgo.app.core.designsystem.theme.MapBadgeShadow
import com.travelgo.app.core.designsystem.theme.MapBusBadgeBorder
import com.travelgo.app.core.designsystem.theme.MapBusOutboundGlyph
import com.travelgo.app.core.designsystem.theme.MapBusReturnGlyph
import com.travelgo.app.core.designsystem.theme.RouteOutboundBlue
import com.travelgo.app.core.designsystem.theme.RouteReturnYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.designsystem.theme.UserLocationBlue
import com.travelgo.app.core.model.HCMC_CENTER
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.computeCameraBounds
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import kotlin.math.roundToInt

private const val TILE_FAILURE_THRESHOLD = 6
private const val VIEWPORT_DEBOUNCE_MS = 120L
private const val VIEWPORT_HIDE_STOPS_ZOOM_THRESHOLD = 14.5
private const val VIEWPORT_IMMEDIATE_PAN_FRACTION = 0.25

private fun readMapViewport(mapView: MapView): MapViewport? {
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

private fun shouldEmitViewportImmediately(previous: MapViewport?, current: MapViewport): Boolean {
    if (previous == null) return true
    val prevVisible = previous.zoom >= VIEWPORT_HIDE_STOPS_ZOOM_THRESHOLD
    val currVisible = current.zoom >= VIEWPORT_HIDE_STOPS_ZOOM_THRESHOLD
    if (prevVisible != currVisible) return true
    if (!currVisible) return false
    val prevLatSpan = (previous.north - previous.south).coerceAtLeast(1e-6)
    val prevLngSpan = (previous.east - previous.west).coerceAtLeast(1e-6)
    val prevCenterLat = (previous.north + previous.south) / 2.0
    val prevCenterLng = (previous.east + previous.west) / 2.0
    val currCenterLat = (current.north + current.south) / 2.0
    val currCenterLng = (current.east + current.west) / 2.0
    val latShift = kotlin.math.abs(currCenterLat - prevCenterLat) / prevLatSpan
    val lngShift = kotlin.math.abs(currCenterLng - prevCenterLng) / prevLngSpan
    return latShift >= VIEWPORT_IMMEDIATE_PAN_FRACTION || lngShift >= VIEWPORT_IMMEDIATE_PAN_FRACTION
}

@Composable
fun TravelGoMap(
    points: List<LatLng> = emptyList(),
    polylines: List<MapPolyline> = emptyList(),
    styledMarkers: List<MapMarker> = emptyList(),
    busMarkers: List<MapBusMarker> = emptyList(),
    myLocation: LatLng? = null,
    mode: MapMode = MapMode.Full,
    onTap: (LatLng) -> Unit = {},
    modifier: Modifier = Modifier,
    offline: Boolean = false,
    locationRequest: Int = 0,
    retryTrigger: Int = 0,
    onTileError: (Boolean) -> Unit = {},
    previewCenter: LatLng? = null,
    tileErrorMessage: String? = null,
    cameraPoints: List<LatLng> = points,
    highlightedIndex: Int = -1,
    onPointClick: ((Int) -> Unit)? = null,
    initialCenter: LatLng? = null,
    initialZoom: Double = 12.0,
    onCenterChanged: ((LatLng) -> Unit)? = null,
    onViewportChanged: ((MapViewport) -> Unit)? = null
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val isTabActive = LocalTabActive.current
    val colors = MaterialTheme.colorScheme
    val keyboardDismiss = rememberKeyboardDismissController()
    val latestKeyboardDismiss by rememberUpdatedState(keyboardDismiss)
    val latestPointClick by rememberUpdatedState(onPointClick)
    val latestTap by rememberUpdatedState(onTap)
    val latestTileError by rememberUpdatedState(onTileError)
    val latestCenterChanged by rememberUpdatedState(onCenterChanged)
    val latestViewportChanged by rememberUpdatedState(onViewportChanged)
    val latestOffline by rememberUpdatedState(offline)
    val latestBusMarkers by rememberUpdatedState(busMarkers)
    val viewportHandler = remember { Handler(Looper.getMainLooper()) }
    var lastEmittedViewport by remember { mutableStateOf<MapViewport?>(null) }
    var pendingViewportRunnable by remember { mutableStateOf<Runnable?>(null) }

    fun emitViewportNow(mapView: MapView) {
        pendingViewportRunnable?.let { viewportHandler.removeCallbacks(it) }
        pendingViewportRunnable = null
        val current = readMapViewport(mapView) ?: return
        lastEmittedViewport = current
        latestViewportChanged?.invoke(current)
    }

    fun scheduleViewportEmit(mapView: MapView) {
        if (latestViewportChanged == null) return
        val current = readMapViewport(mapView) ?: return
        if (shouldEmitViewportImmediately(lastEmittedViewport, current)) {
            emitViewportNow(mapView)
            return
        }
        pendingViewportRunnable?.let { viewportHandler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingViewportRunnable = null
            val settled = readMapViewport(mapView) ?: return@Runnable
            lastEmittedViewport = settled
            latestViewportChanged?.invoke(settled)
        }
        pendingViewportRunnable = runnable
        viewportHandler.postDelayed(runnable, VIEWPORT_DEBOUNCE_MS)
    }
    var latitude by rememberSaveable { mutableDoubleStateOf(initialCenter?.latitude ?: HCMC_CENTER.latitude) }
    var longitude by rememberSaveable { mutableDoubleStateOf(initialCenter?.longitude ?: HCMC_CENTER.longitude) }
    var zoom by rememberSaveable { mutableDoubleStateOf(initialZoom) }
    var fittedPoints by rememberSaveable { mutableStateOf("") }
    var locatedOnce by rememberSaveable { mutableStateOf(false) }
    var userInteracted by rememberSaveable { mutableStateOf(false) }
    var handledLocationRequest by rememberSaveable { mutableIntStateOf(0) }
    var handledRetryTrigger by rememberSaveable { mutableIntStateOf(0) }
    var previousOffline by remember { mutableStateOf(offline) }
    val map = remember(context) {
        ensureOsmdroidConfigured(context)
        MapView(context).apply {
            setTileSource(TRAVELGO_OSM_TILE_SOURCE)
            isTilesScaledToDpi = true
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            minZoomLevel = 10.0
            maxZoomLevel = 19.0
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(zoom)
            controller.setCenter(GeoPoint(latitude, longitude))
            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    val center = mapCenter
                    latitude = center.latitude
                    longitude = center.longitude
                    latestCenterChanged?.invoke(LatLng(center.latitude, center.longitude))
                    scheduleViewportEmit(this@apply)
                    return false
                }
                override fun onZoom(event: ZoomEvent?): Boolean {
                    zoom = zoomLevelDouble
                    val center = mapCenter
                    latestCenterChanged?.invoke(LatLng(center.latitude, center.longitude))
                    scheduleViewportEmit(this@apply)
                    return false
                }
            })
            doOnLayout { emitViewportNow(this) }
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
                    latestTileError(false)
                }
                MapTileProviderBase.MAPTILE_FAIL_ID -> {
                    if (latestOffline) {
                        latestTileError(true)
                    } else {
                        consecutiveFailures++
                        if (!anySucceeded && consecutiveFailures >= TILE_FAILURE_THRESHOLD) {
                            latestTileError(true)
                        }
                    }
                }
            }
            false
        }
        map.tileProvider.tileRequestCompleteHandlers.add(handler)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            map.tileProvider.tileRequestCompleteHandlers.remove(handler)
            handler.removeCallbacksAndMessages(null)
            viewportHandler.removeCallbacksAndMessages(null)
            map.visibility = View.INVISIBLE
            map.onPause()
            // Trì hoãn onDetach() sang lượt looper tiếp theo sau khi khung hình chuyển tab hoàn tất
            // để việc đóng SqlTileWriter / thread pool của osmdroid không làm khựng khung hình thoát màn sâu.
            Handler(Looper.getMainLooper()).post { map.onDetach() }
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

    LaunchedEffect(map, mode) {
        map.setMultiTouchControls(mode == MapMode.Full)
        map.setOnTouchListener { view, event ->
            if (mode == MapMode.Full) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        userInteracted = true
                        latestKeyboardDismiss.dismiss()
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
            }
            mode == MapMode.Preview
        }
    }

    LaunchedEffect(map, offline, colors) {
        map.setBackgroundColor(colors.surfaceContainerLow.toArgb())
        map.overlayManager.tilesOverlay.apply {
            loadingBackgroundColor = colors.surfaceContainerLow.toArgb()
            loadingLineColor = colors.surfaceContainer.toArgb()
            isEnabled = true
        }
        map.setUseDataConnection(!offline)
        if (previousOffline && !offline) {
            map.tileProvider.clearTileCache()
        }
        previousOffline = offline
        map.invalidate()
    }

    LaunchedEffect(map, retryTrigger, offline) {
        if (retryTrigger > handledRetryTrigger) {
            handledRetryTrigger = retryTrigger
            if (!offline) {
                map.overlayManager.tilesOverlay.isEnabled = true
                map.setUseDataConnection(true)
                map.tileProvider.clearTileCache()
                map.invalidate()
            }
        }
    }

    val locationMarker = remember(map) {
        Marker(map).apply {
            infoWindow = null
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            isEnabled = false
        }
    }
    val busMarkerPool = remember(map) { LinkedHashMap<String, Marker>() }
    DisposableEffect(map) {
        onDispose {
            busMarkerPool.values.forEach { it.onDetach(map) }
            busMarkerPool.clear()
        }
    }

    val stopPinWidthPx = (28 * density).roundToInt().coerceAtLeast(1)
    val stopPinHeightPx = (35 * density).roundToInt().coerceAtLeast(1)
    val selectedPinWidthPx = (38 * density).roundToInt().coerceAtLeast(1)
    val selectedPinHeightPx = (48 * density).roundToInt().coerceAtLeast(1)
    val routePinWidthPx = (30 * density).roundToInt().coerceAtLeast(1)
    val routePinHeightPx = (38 * density).roundToInt().coerceAtLeast(1)
    val intermediateDotSizePx = (9.5f * density).roundToInt().coerceAtLeast(1)
    val movingBusSizePx = (36 * density).roundToInt().coerceAtLeast(1)
    val gpsPuckSizePx = (48 * density).roundToInt().coerceAtLeast(1)

    val borderArgb = colors.surfaceContainerLowest.toArgb()
    val shadowArgb = colors.onSurface.copy(alpha = 0.24f).toArgb()

    val roleIcons = remember(resources, routePinWidthPx, routePinHeightPx, intermediateDotSizePx, colors) {
        mapOf(
            MapMarkerRole.Primary to BitmapDrawable(
                resources,
                cachedPinBitmap(
                    pinColor = colors.primary.toArgb(),
                    borderColor = borderArgb,
                    glyphColor = colors.onPrimary.toArgb(),
                    shadowColor = shadowArgb,
                    widthPx = routePinWidthPx,
                    heightPx = routePinHeightPx,
                    glyph = PinGlyph.BUS,
                    showGroundShadow = false
                )
            ),
            MapMarkerRole.Secondary to BitmapDrawable(
                resources,
                cachedPinBitmap(
                    pinColor = colors.secondary.toArgb(),
                    borderColor = borderArgb,
                    glyphColor = colors.onSecondary.toArgb(),
                    shadowColor = shadowArgb,
                    widthPx = routePinWidthPx,
                    heightPx = routePinHeightPx,
                    glyph = PinGlyph.ORIGIN,
                    showGroundShadow = false
                )
            ),
            MapMarkerRole.Tertiary to BitmapDrawable(
                resources,
                cachedPinBitmap(
                    pinColor = colors.tertiary.toArgb(),
                    borderColor = borderArgb,
                    glyphColor = colors.onTertiary.toArgb(),
                    shadowColor = shadowArgb,
                    widthPx = routePinWidthPx,
                    heightPx = routePinHeightPx,
                    glyph = PinGlyph.TRANSFER,
                    showGroundShadow = false
                )
            ),
            MapMarkerRole.Error to BitmapDrawable(
                resources,
                cachedPinBitmap(
                    pinColor = colors.error.toArgb(),
                    borderColor = borderArgb,
                    glyphColor = colors.onError.toArgb(),
                    shadowColor = shadowArgb,
                    widthPx = routePinWidthPx,
                    heightPx = routePinHeightPx,
                    glyph = PinGlyph.ALIGHT,
                    showGroundShadow = false
                )
            ),
            MapMarkerRole.Neutral to BitmapDrawable(
                resources,
                cachedPinBitmap(
                    pinColor = colors.onSurface.toArgb(),
                    borderColor = borderArgb,
                    glyphColor = colors.surface.toArgb(),
                    shadowColor = shadowArgb,
                    widthPx = routePinWidthPx,
                    heightPx = routePinHeightPx,
                    glyph = PinGlyph.DESTINATION,
                    showGroundShadow = false
                )
            ),
            MapMarkerRole.Intermediate to BitmapDrawable(
                resources,
                cachedIntermediateStopBitmap(
                    fillColor = borderArgb,
                    borderColor = colors.primary.toArgb(),
                    sizePx = intermediateDotSizePx
                )
            )
        )
    }
    val busStopIcon = remember(resources, stopPinWidthPx, stopPinHeightPx, colors) {
        BitmapDrawable(
            resources,
            cachedPinBitmap(
                pinColor = colors.primary.toArgb(),
                borderColor = borderArgb,
                glyphColor = colors.onPrimary.toArgb(),
                shadowColor = shadowArgb,
                widthPx = stopPinWidthPx,
                heightPx = stopPinHeightPx,
                glyph = PinGlyph.BUS,
                showGroundShadow = false
            )
        )
    }
    val selectedStopIcon = remember(resources, selectedPinWidthPx, selectedPinHeightPx, colors) {
        BitmapDrawable(
            resources,
            cachedPinBitmap(
                pinColor = colors.tertiary.toArgb(),
                borderColor = borderArgb,
                glyphColor = colors.onTertiary.toArgb(),
                shadowColor = shadowArgb,
                widthPx = selectedPinWidthPx,
                heightPx = selectedPinHeightPx,
                glyph = PinGlyph.BUS,
                showGroundShadow = true
            )
        )
    }
    val gpsLocationIcon = remember(resources, gpsPuckSizePx, colors) {
        BitmapDrawable(
            resources,
            cachedGpsLocationBitmap(
                haloColor = UserLocationBlue.copy(alpha = 0.20f).toArgb(),
                haloStrokeColor = UserLocationBlue.copy(alpha = 0.42f).toArgb(),
                ringColor = borderArgb,
                coreColor = UserLocationBlue.toArgb(),
                shadowColor = shadowArgb,
                sizePx = gpsPuckSizePx
            )
        )
    }
    val icon = busStopIcon
    val clickable = onPointClick != null
    val markers = remember(map, points, icon, clickable) {
        points.mapIndexed { index, point ->
            Marker(map).apply {
                infoWindow = null
                position = GeoPoint(point.latitude, point.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                this.icon = icon
                if (clickable) {
                    setOnMarkerClickListener { _, _ ->
                        latestPointClick?.invoke(index)
                        true
                    }
                } else {
                    setOnMarkerClickListener { _, _ -> false }
                }
            }
        }
    }
    val styledMarkerOverlays = remember(map, styledMarkers, roleIcons) {
        styledMarkers.map { item ->
            Marker(map).apply {
                infoWindow = null
                position = GeoPoint(item.point.latitude, item.point.longitude)
                if (item.role == MapMarkerRole.Intermediate) {
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                } else {
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                this.icon = roleIcons[item.role]
                title = item.label
                setOnMarkerClickListener { _, _ -> false }
            }
        }
    }

    DisposableEffect(map, markers, styledMarkerOverlays, polylines, colors, gpsLocationIcon) {
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                latestTap(LatLng(point.latitude, point.longitude))
                return true
            }
            override fun longPressHelper(point: GeoPoint): Boolean = false
        }))
        polylines.forEach { line ->
            map.overlays.add(Polyline(map).apply {
                infoWindow = null
                setOnClickListener { _, _, _ -> false }
                setPoints(line.points.map { GeoPoint(it.latitude, it.longitude) })
                outlinePaint.color = when (line.role) {
                    MapLineRole.Primary -> colors.primary
                    MapLineRole.Secondary -> colors.secondary
                    MapLineRole.Walking -> colors.tertiary
                    MapLineRole.Outbound -> RouteOutboundBlue
                    MapLineRole.Return -> RouteReturnYellow
                }.toArgb()
                outlinePaint.strokeWidth = when (line.role) {
                    MapLineRole.Outbound, MapLineRole.Return -> 5f * density
                    else -> 4f * density
                }
                if (line.dashed) outlinePaint.pathEffect = android.graphics.DashPathEffect(
                    floatArrayOf(10 * density, 6 * density), 0f
                )
            })
        }
        map.overlays.addAll(markers)
        map.overlays.addAll(styledMarkerOverlays)
        val activeBusIds = latestBusMarkers.mapTo(HashSet(latestBusMarkers.size)) { it.id }
        val poolIterator = busMarkerPool.entries.iterator()
        while (poolIterator.hasNext()) {
            val (id, marker) = poolIterator.next()
            if (id in activeBusIds) {
                map.overlays.add(marker)
            } else {
                marker.onDetach(map)
                poolIterator.remove()
            }
        }
        locationMarker.icon = gpsLocationIcon
        locationMarker.setOnMarkerClickListener { _, _ -> false }
        map.overlays.add(locationMarker)
        map.invalidate()
        onDispose { map.overlays.clear() }
    }

    // Cập nhật marker xe buýt tại chỗ trong pool riêng mỗi giây mà không dựng lại toàn bộ polyline/marker trạm.
    LaunchedEffect(map, busMarkers, resources, movingBusSizePx) {
        val activeIds = busMarkers.mapTo(HashSet(busMarkers.size)) { it.id }
        val iterator = busMarkerPool.entries.iterator()
        while (iterator.hasNext()) {
            val (id, marker) = iterator.next()
            if (id !in activeIds) {
                map.overlays.remove(marker)
                marker.onDetach(map)
                iterator.remove()
            }
        }
        val busBadgeBorderArgb = MapBusBadgeBorder.toArgb()
        val busBadgeShadowArgb = MapBadgeShadow.toArgb()
        for (bus in busMarkers) {
            val (fillArgb, glyphArgb) = when (bus.direction) {
                MapBusDirection.Outbound -> RouteOutboundBlue.toArgb() to MapBusOutboundGlyph.toArgb()
                MapBusDirection.Return -> RouteReturnYellow.toArgb() to MapBusReturnGlyph.toArgb()
            }
            val bitmap = cachedMovingBusBitmap(
                fillColor = fillArgb,
                borderColor = busBadgeBorderArgb,
                glyphColor = glyphArgb,
                shadowColor = busBadgeShadowArgb,
                bearingDegrees = bus.bearingDegrees,
                sizePx = movingBusSizePx
            )
            val marker = busMarkerPool.getOrPut(bus.id) {
                Marker(map).apply {
                    id = bus.id
                    infoWindow = null
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    setOnMarkerClickListener { _, _ -> false }
                }
            }
            marker.position = GeoPoint(bus.point.latitude, bus.point.longitude)
            val currentBitmap = (marker.icon as? BitmapDrawable)?.bitmap
            if (currentBitmap !== bitmap) {
                marker.icon = BitmapDrawable(resources, bitmap)
            }
            if (!map.overlays.contains(marker)) {
                val locationIndex = map.overlays.indexOf(locationMarker)
                if (locationIndex >= 0) {
                    map.overlays.add(locationIndex, marker)
                } else {
                    map.overlays.add(marker)
                }
            }
        }
        map.invalidate()
    }

    // Keep the selected marker above overlapping stops, while always keeping
    // the user's own location avatar visible on top of nearby stop pins.
    DisposableEffect(map, markers, polylines, highlightedIndex, selectedStopIcon) {
        val selected = markers.getOrNull(highlightedIndex)
        val original = selected?.let { map.overlays.indexOf(it) } ?: -1
        if (selected != null && original >= 0) {
            selected.icon = selectedStopIcon
            map.overlays.removeAt(original)
            map.overlays.add(selected)
            busMarkerPool.values.forEach { busMarker ->
                if (map.overlays.remove(busMarker)) {
                    map.overlays.add(busMarker)
                }
            }
            if (map.overlays.remove(locationMarker)) {
                map.overlays.add(locationMarker)
            }
            map.invalidate()
        }
        onDispose {
            if (selected != null && original >= 0 && map.overlays.remove(selected)) {
                selected.icon = icon
                map.overlays.add(original.coerceAtMost(map.overlays.size), selected)
                map.invalidate()
            }
        }
    }

    LaunchedEffect(map, myLocation) {
        locationMarker.isEnabled = myLocation != null
        if (myLocation != null) {
            locationMarker.position = GeoPoint(myLocation.latitude, myLocation.longitude)
        } else {
            locationMarker.closeInfoWindow()
        }
        map.invalidate()
    }

    LaunchedEffect(map, cameraPoints) {
        val signature = cameraPoints.joinToString { it.latitude.toString() + "," + it.longitude }
        if (signature != fittedPoints) {
            fittedPoints = signature
            computeCameraBounds(cameraPoints)?.let { bounds ->
                map.doOnLayout {
                    if (bounds.fixedZoom != null) {
                        map.controller.setZoom(bounds.fixedZoom)
                        map.controller.setCenter(GeoPoint(bounds.center.latitude, bounds.center.longitude))
                    } else {
                        map.zoomToBoundingBox(
                            BoundingBox(
                                (bounds.north + 0.000001).coerceAtMost(90.0), bounds.east,
                                (bounds.south - 0.000001).coerceAtLeast(-90.0), bounds.west
                            ), false, (32 * density).roundToInt(), 18.0, null
                        )
                    }
                    map.post { emitViewportNow(map) }
                }
            }
        }
    }

    val highlightedPoint = points.getOrNull(highlightedIndex)
    LaunchedEffect(map, highlightedPoint) {
        if (highlightedPoint != null) {
            map.controller.setZoom(16.5)
            map.controller.setCenter(GeoPoint(highlightedPoint.latitude, highlightedPoint.longitude))
            map.post { emitViewportNow(map) }
        }
    }

    LaunchedEffect(map, myLocation, locationRequest) {
        val point = myLocation
        if (point != null && ((!locatedOnce && !userInteracted && cameraPoints.isEmpty() && initialCenter == null) ||
                locationRequest > handledLocationRequest)) {
            locatedOnce = true
            handledLocationRequest = locationRequest
            map.controller.setZoom(16.0)
            map.controller.setCenter(GeoPoint(point.latitude, point.longitude))
            map.post { emitViewportNow(map) }
        }
    }

    LaunchedEffect(map, mode, previewCenter) {
        if (mode == MapMode.Preview && previewCenter != null) {
            map.controller.setZoom(initialZoom)
            map.controller.setCenter(GeoPoint(previewCenter.latitude, previewCenter.longitude))
        }
    }

    Box(modifier) {
        AndroidView(factory = { map }, modifier = Modifier.fillMaxSize())
        if (tileErrorMessage != null) {
            Box(
                Modifier.matchParentSize().background(colors.surfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    tileErrorMessage,
                    Modifier.padding(Spacing.md),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        }
        if (mode == MapMode.Preview) {
            Box(Modifier.matchParentSize().pointerInput(map) {
                detectTapGestures { offset ->
                    userInteracted = true
                    val point = map.projection.fromPixels(offset.x.toInt(), offset.y.toInt())
                    latestTap(LatLng(point.latitude, point.longitude))
                }
            })
        }
    }
}
