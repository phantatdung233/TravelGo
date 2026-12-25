package com.example.travelgo.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.travelgo.domain.computeCameraBounds
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.theme.Spacing
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File
import kotlin.math.roundToInt

enum class MapMode { Preview, Full }
enum class MapLineRole { Primary, Secondary, Walking, Illustrative }
data class MapPolyline(
    val points: List<LatLng>,
    val role: MapLineRole = MapLineRole.Primary,
    val dashed: Boolean = false
)

enum class MapMarkerRole { Primary, Secondary, Tertiary, Error, Neutral }
data class MapMarker(
    val point: LatLng,
    val role: MapMarkerRole = MapMarkerRole.Primary,
    val label: String? = null
)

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
    onTileError: (Boolean) -> Unit = {},
    previewCenter: LatLng? = null,
    tileErrorMessage: String? = null,
    cameraPoints: List<LatLng> = points,
    highlightedIndex: Int = -1,
    onPointClick: ((Int) -> Unit)? = null,
    initialCenter: LatLng? = null,
    initialZoom: Double = 12.0,
    onCenterChanged: ((LatLng) -> Unit)? = null
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val colors = MaterialTheme.colorScheme
    val latestPointClick by rememberUpdatedState(onPointClick)
    val latestTap by rememberUpdatedState(onTap)
    val latestTileError by rememberUpdatedState(onTileError)
    val latestCenterChanged by rememberUpdatedState(onCenterChanged)
    var latitude by rememberSaveable { mutableDoubleStateOf(initialCenter?.latitude ?: 10.7769) }
    var longitude by rememberSaveable { mutableDoubleStateOf(initialCenter?.longitude ?: 106.7009) }
    var zoom by rememberSaveable { mutableDoubleStateOf(initialZoom) }
    var fittedPoints by rememberSaveable { mutableStateOf("") }
    var locatedOnce by rememberSaveable { mutableStateOf(false) }
    var userInteracted by rememberSaveable { mutableStateOf(false) }
    var handledLocationRequest by rememberSaveable { mutableIntStateOf(0) }
    val map = remember(context) {
        Configuration.getInstance().apply {
            userAgentValue = "TravelGo/1.0 (Android; github.com/phantatdung233/TravelGo)"
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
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
        val handler = Handler(Looper.getMainLooper()) { message ->
            when (message.what) {
                MapTileProviderBase.MAPTILE_SUCCESS_ID -> latestTileError(false)
                MapTileProviderBase.MAPTILE_FAIL_ID -> latestTileError(true)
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
        map.setBackgroundColor(colors.surfaceContainerHigh.toArgb())
        map.overlayManager.tilesOverlay.apply {
            loadingBackgroundColor = colors.surfaceContainerHigh.toArgb()
            loadingLineColor = colors.surfaceContainerHigh.toArgb()
            isEnabled = !offline
        }
        map.setUseDataConnection(!offline)
        map.invalidate()
    }

    val locationMarker = remember(map) {
        Marker(map).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            isEnabled = false
        }
    }

    fun createDotIcon(outerColor: Int, innerColor: Int): BitmapDrawable {
        val size = (24 * density).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = outerColor
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.color = innerColor
        canvas.drawCircle(size / 2f, size / 2f, size * 0.36f, paint)
        return BitmapDrawable(resources, bitmap)
    }
    val icon = remember(resources, density, colors) {
        createDotIcon(colors.onPrimary.toArgb(), colors.primary.toArgb())
    }
    val roleIcons = remember(resources, density, colors) {
        mapOf(
            MapMarkerRole.Primary to createDotIcon(colors.onPrimary.toArgb(), colors.primary.toArgb()),
            MapMarkerRole.Secondary to createDotIcon(colors.onSecondary.toArgb(), colors.secondary.toArgb()),
            MapMarkerRole.Tertiary to createDotIcon(colors.onTertiary.toArgb(), colors.tertiary.toArgb()),
            MapMarkerRole.Error to createDotIcon(colors.onError.toArgb(), colors.error.toArgb()),
            MapMarkerRole.Neutral to createDotIcon(colors.surface.toArgb(), colors.onSurface.toArgb())
        )
    }
    val clickable = onPointClick != null
    val markers = remember(map, points, icon, clickable) {
        points.mapIndexed { index, point ->
            Marker(map).apply {
                position = GeoPoint(point.latitude, point.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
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
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                this.icon = roleIcons[item.role]
                title = item.label
                setOnMarkerClickListener { _, _ -> false }
            }
        }
    }

    DisposableEffect(map, markers, styledMarkerOverlays, polylines, colors) {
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
                    MapLineRole.Illustrative -> colors.outlineVariant
                }.toArgb()
                outlinePaint.strokeWidth = 4 * density
                if (line.dashed) outlinePaint.pathEffect = android.graphics.DashPathEffect(
                    floatArrayOf(8 * density, 4 * density), 0f
                )
            })
        }
        map.overlays.addAll(markers)
        map.overlays.addAll(styledMarkerOverlays)
        locationMarker.icon = if (!clickable) icon else
            BitmapDrawable(resources, icon.bitmap).apply { setTint(colors.onSurface.toArgb()) }
        locationMarker.setOnMarkerClickListener { _, _ -> false }
        map.overlays.add(locationMarker)
        map.invalidate()
        onDispose { map.overlays.clear() }
    }

    // Keep the selected marker above overlapping stops without rebuilding overlays.
    DisposableEffect(map, markers, polylines, highlightedIndex) {
        val selected = markers.getOrNull(highlightedIndex)
        val original = selected?.let { map.overlays.indexOf(it) } ?: -1
        if (selected != null && original >= 0) {
            selected.icon = BitmapDrawable(resources, icon.bitmap).apply { setTint(colors.tertiary.toArgb()) }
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
            map.controller.setZoom(17.0)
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
                Modifier.matchParentSize().background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Text(tileErrorMessage, Modifier.padding(Spacing.md), style = MaterialTheme.typography.bodyMedium)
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
        Surface(Modifier.align(Alignment.BottomStart).padding(Spacing.xxs)) {
            Text(
                "© OpenStreetMap contributors",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(Spacing.xxs).clickable {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright")))
                }
            )
        }
    }
}
