package com.travelgo.app.core.designsystem.map

import android.view.MotionEvent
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.travelgo.app.core.designsystem.components.rememberKeyboardDismissController
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.HCMC_CENTER
import com.travelgo.app.core.model.LatLng
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

@Composable
fun TravelGoMap(
    content: TravelGoMapContent = TravelGoMapContent(),
    camera: TravelGoMapCamera = TravelGoMapCamera(),
    network: TravelGoMapNetwork = TravelGoMapNetwork(),
    callbacks: TravelGoMapCallbacks = TravelGoMapCallbacks(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val isTabActive = LocalTabActive.current
    val colors = MaterialTheme.colorScheme
    val keyboardDismiss = rememberKeyboardDismissController()

    val latestKeyboardDismiss by rememberUpdatedState(keyboardDismiss)
    val latestPointClick by rememberUpdatedState(callbacks.onPointClick)
    val latestTap by rememberUpdatedState(callbacks.onTap)
    val latestTileError by rememberUpdatedState(callbacks.onTileError)
    val latestCenterChanged by rememberUpdatedState(callbacks.onCenterChanged)
    val latestViewportChanged by rememberUpdatedState(callbacks.onViewportChanged)
    val latestOffline by rememberUpdatedState(network.offline)
    val latestBusMarkers by rememberUpdatedState(content.busMarkers)

    val viewportDispatcher = remember { MapViewportDispatcher { latestViewportChanged } }
    var latitude by rememberSaveable { mutableDoubleStateOf(camera.initialCenter?.latitude ?: HCMC_CENTER.latitude) }
    var longitude by rememberSaveable { mutableDoubleStateOf(camera.initialCenter?.longitude ?: HCMC_CENTER.longitude) }
    var zoom by rememberSaveable { mutableDoubleStateOf(camera.initialZoom) }
    var userInteracted by rememberSaveable { mutableStateOf(false) }

    val map = remember(context) {
        ensureOsmdroidConfigured(context)
        MapView(context).apply {
            setTileSource(TRAVELGO_OSM_TILE_SOURCE)
            isTilesScaledToDpi = true
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            minZoomLevel = MAP_MIN_ZOOM
            maxZoomLevel = MAP_MAX_ZOOM
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(zoom)
            controller.setCenter(GeoPoint(latitude, longitude))
            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    val center = mapCenter
                    latitude = center.latitude
                    longitude = center.longitude
                    latestCenterChanged?.invoke(LatLng(center.latitude, center.longitude))
                    viewportDispatcher.scheduleEmit(this@apply)
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean {
                    zoom = zoomLevelDouble
                    val center = mapCenter
                    latestCenterChanged?.invoke(LatLng(center.latitude, center.longitude))
                    viewportDispatcher.scheduleEmit(this@apply)
                    return false
                }
            })
            doOnLayout { viewportDispatcher.emitNow(this) }
        }
    }

    BindMapLifecycleAndTiles(
        map = map,
        lifecycle = lifecycle,
        isTabActive = isTabActive,
        network = network,
        colors = colors,
        latestOfflineProvider = { latestOffline },
        latestTileErrorProvider = { latestTileError },
        viewportDispatcher = viewportDispatcher
    )

    LaunchedEffect(map, camera.mode) {
        map.setMultiTouchControls(camera.mode == MapMode.Full)
        map.setOnTouchListener { view, event ->
            if (camera.mode == MapMode.Full) {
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
            camera.mode == MapMode.Preview
        }
    }

    val locationMarker = remember(map) {
        Marker(map).apply {
            infoWindow = null
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            isEnabled = false
        }
    }
    val busMarkerPool = remember(map) { MovingBusMarkerPool(map) }
    DisposableEffect(map) {
        onDispose {
            busMarkerPool.detachAll()
            locationMarker.onDetach(map)
        }
    }

    val icons = rememberMapIconSet(colors)
    BindMapOverlays(
        map = map,
        content = content,
        colors = colors,
        icons = icons,
        locationMarker = locationMarker,
        busMarkerPool = busMarkerPool,
        hasPointClick = callbacks.onPointClick != null,
        onPointClickProvider = { latestPointClick },
        onTapProvider = { latestTap },
        latestBusMarkersProvider = { latestBusMarkers }
    )

    BindMapCameraEffects(
        map = map,
        content = content,
        camera = camera,
        effectiveCameraPoints = camera.cameraPoints ?: content.points,
        userInteracted = userInteracted,
        viewportDispatcher = viewportDispatcher
    )

    Box(modifier) {
        AndroidView(factory = { map }, modifier = Modifier.fillMaxSize())
        network.tileErrorMessage?.let { message ->
            Box(
                Modifier
                    .matchParentSize()
                    .background(colors.surfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = message,
                    modifier = Modifier.padding(Spacing.md),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        }
        if (camera.mode == MapMode.Preview) {
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(map) {
                        detectTapGestures { offset ->
                            userInteracted = true
                            val point = map.projection.fromPixels(offset.x.toInt(), offset.y.toInt())
                            latestTap(LatLng(point.latitude, point.longitude))
                        }
                    }
            )
        }
    }
}
