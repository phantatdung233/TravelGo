package com.travelgo.app.core.designsystem.map

import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.travelgo.app.core.designsystem.theme.Spacing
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

@Composable
fun TravelGoMap(
    points: List<LatLng> = emptyList(),
    polylines: List<MapPolyline> = emptyList(),
    styledMarkers: List<MapMarker> = emptyList(),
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
    attributionAlignment: Alignment = Alignment.BottomStart,
    attributionBottomPadding: Dp = Spacing.xs
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val isTabActive = LocalTabActive.current
    val colors = MaterialTheme.colorScheme
    val latestPointClick by rememberUpdatedState(onPointClick)
    val latestTap by rememberUpdatedState(onTap)
    val latestTileError by rememberUpdatedState(onTileError)
    val latestCenterChanged by rememberUpdatedState(onCenterChanged)
    val latestOffline by rememberUpdatedState(offline)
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
                    return false
                }
                override fun onZoom(event: ZoomEvent?): Boolean {
                    zoom = zoomLevelDouble
                    val center = mapCenter
                    latestCenterChanged?.invoke(LatLng(center.latitude, center.longitude))
                    return false
                }
            })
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
            map.onPause()
            map.onDetach()
        }
    }

    LaunchedEffect(map, isTabActive) {
        map.visibility = if (isTabActive) View.VISIBLE else View.GONE
        if (isTabActive) {
            map.onResume()
            map.invalidate()
        } else {
            map.onPause()
        }
    }

    LaunchedEffect(map, mode) {
        map.setMultiTouchControls(mode == MapMode.Full)
        map.setOnTouchListener { _, event ->
            if (mode == MapMode.Full && event.actionMasked == MotionEvent.ACTION_DOWN) {
                userInteracted = true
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
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            isEnabled = false
        }
    }

    val stopPinWidthPx = (28 * density).roundToInt().coerceAtLeast(1)
    val stopPinHeightPx = (35 * density).roundToInt().coerceAtLeast(1)
    val selectedPinWidthPx = (38 * density).roundToInt().coerceAtLeast(1)
    val selectedPinHeightPx = (48 * density).roundToInt().coerceAtLeast(1)
    val routePinWidthPx = (30 * density).roundToInt().coerceAtLeast(1)
    val routePinHeightPx = (38 * density).roundToInt().coerceAtLeast(1)
    val gpsPuckSizePx = (42 * density).roundToInt().coerceAtLeast(1)

    val borderArgb = colors.surfaceContainerLowest.toArgb()
    val shadowArgb = colors.onSurface.copy(alpha = 0.24f).toArgb()

    val roleIcons = remember(resources, routePinWidthPx, routePinHeightPx, colors) {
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
                haloColor = colors.primary.copy(alpha = 0.22f).toArgb(),
                haloStrokeColor = colors.primary.copy(alpha = 0.45f).toArgb(),
                ringColor = borderArgb,
                coreColor = colors.primary.toArgb(),
                sizePx = gpsPuckSizePx
            )
        )
    }
    val icon = busStopIcon
    val clickable = onPointClick != null
    val markers = remember(map, points, icon, clickable) {
        points.mapIndexed { index, point ->
            Marker(map).apply {
                position = GeoPoint(point.latitude, point.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                this.icon = icon
                if (clickable) setOnMarkerClickListener { _, _ ->
                    latestPointClick?.invoke(index)
                    true
                }
            }
        }
    }
    val styledMarkerOverlays = remember(map, styledMarkers, roleIcons) {
        styledMarkers.map { item ->
            Marker(map).apply {
                position = GeoPoint(item.point.latitude, item.point.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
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
                setPoints(line.points.map { GeoPoint(it.latitude, it.longitude) })
                outlinePaint.color = when (line.role) {
                    MapLineRole.Primary -> colors.primary
                    MapLineRole.Secondary -> colors.secondary
                    MapLineRole.Walking -> colors.tertiary
                }.toArgb()
                outlinePaint.strokeWidth = 4 * density
                if (line.dashed) outlinePaint.pathEffect = android.graphics.DashPathEffect(
                    floatArrayOf(10 * density, 6 * density), 0f
                )
            })
        }
        map.overlays.addAll(markers)
        map.overlays.addAll(styledMarkerOverlays)
        locationMarker.icon = gpsLocationIcon
        locationMarker.setOnMarkerClickListener { _, _ -> false }
        map.overlays.add(locationMarker)
        map.invalidate()
        onDispose { map.overlays.clear() }
    }

    // Keep the selected marker above overlapping stops without rebuilding overlays.
    DisposableEffect(map, markers, polylines, highlightedIndex, selectedStopIcon) {
        val selected = markers.getOrNull(highlightedIndex)
        val original = selected?.let { map.overlays.indexOf(it) } ?: -1
        if (selected != null && original >= 0) {
            selected.icon = selectedStopIcon
            map.overlays.removeAt(original)
            map.overlays.add(selected)
            map.invalidate()
        }
        onDispose {
            if (selected != null && original >= 0 && map.overlays.remove(selected)) {
                selected.icon = icon
                map.overlays.add(original, selected)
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
                }
            }
        }
    }

    LaunchedEffect(map, highlightedIndex, points.getOrNull(highlightedIndex)) {
        points.getOrNull(highlightedIndex)?.let {
            map.controller.setZoom(16.5)
            map.controller.setCenter(GeoPoint(it.latitude, it.longitude))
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
        }
    }

    LaunchedEffect(map, mode, previewCenter) {
        if (mode == MapMode.Preview && previewCenter != null) {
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
        Surface(
            modifier = Modifier
                .align(attributionAlignment)
                .padding(horizontal = Spacing.sm, vertical = attributionBottomPadding),
            shape = MaterialTheme.shapes.medium,
            color = colors.surfaceContainerLowest,
            border = BorderStroke(1.dp, colors.outlineVariant)
        ) {
            Text(
                "© OpenStreetMap contributors",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = Spacing.xs, vertical = Spacing.xxs)
                    .clickable {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright")))
                    }
            )
        }
    }
}
