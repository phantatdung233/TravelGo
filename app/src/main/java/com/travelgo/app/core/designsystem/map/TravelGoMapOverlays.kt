package com.travelgo.app.core.designsystem.map

import android.content.res.Resources
import android.graphics.DashPathEffect
import android.graphics.drawable.BitmapDrawable
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import com.travelgo.app.core.designsystem.theme.MapBadgeShadow
import com.travelgo.app.core.designsystem.theme.MapBusBadgeBorder
import com.travelgo.app.core.designsystem.theme.MapBusOutboundGlyph
import com.travelgo.app.core.designsystem.theme.MapBusReturnGlyph
import com.travelgo.app.core.designsystem.theme.RouteOutboundBlue
import com.travelgo.app.core.designsystem.theme.RouteReturnYellow
import com.travelgo.app.core.designsystem.theme.UserLocationBlue
import com.travelgo.app.core.model.LatLng
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import kotlin.math.roundToInt

internal class MapIconSet(
    val roleIcons: Map<MapMarkerRole, BitmapDrawable>,
    val busStopIcon: BitmapDrawable,
    val selectedStopIcon: BitmapDrawable,
    val gpsLocationIcon: BitmapDrawable,
    val movingBusSizePx: Int
)

internal class MovingBusMarkerPool(private val map: MapView) {
    private val markers = LinkedHashMap<String, Marker>()

    fun reattachActive(activeIds: Set<String>) {
        val iterator = markers.entries.iterator()
        while (iterator.hasNext()) {
            val (id, marker) = iterator.next()
            if (id in activeIds) {
                map.overlays.add(marker)
            } else {
                marker.onDetach(map)
                iterator.remove()
            }
        }
    }

    fun sync(
        busMarkers: List<MapBusMarker>,
        resources: Resources,
        movingBusSizePx: Int,
        locationMarker: Marker
    ) {
        val activeIds = busMarkers.mapTo(HashSet(busMarkers.size)) { it.id }
        val iterator = markers.entries.iterator()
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
            val marker = markers.getOrPut(bus.id) {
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

    fun raiseAllToTop() {
        markers.values.forEach { busMarker ->
            if (map.overlays.remove(busMarker)) {
                map.overlays.add(busMarker)
            }
        }
    }

    fun detachAll() {
        markers.values.forEach { it.onDetach(map) }
        markers.clear()
    }
}

@Composable
internal fun rememberMapIconSet(colors: ColorScheme): MapIconSet {
    val resources = LocalResources.current
    val density = LocalDensity.current.density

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

    return remember(roleIcons, busStopIcon, selectedStopIcon, gpsLocationIcon, movingBusSizePx) {
        MapIconSet(
            roleIcons = roleIcons,
            busStopIcon = busStopIcon,
            selectedStopIcon = selectedStopIcon,
            gpsLocationIcon = gpsLocationIcon,
            movingBusSizePx = movingBusSizePx
        )
    }
}

@Composable
internal fun BindMapOverlays(
    map: MapView,
    content: TravelGoMapContent,
    colors: ColorScheme,
    icons: MapIconSet,
    locationMarker: Marker,
    busMarkerPool: MovingBusMarkerPool,
    hasPointClick: Boolean,
    onPointClickProvider: () -> ((Int) -> Unit)?,
    onTapProvider: () -> (LatLng) -> Unit,
    latestBusMarkersProvider: () -> List<MapBusMarker>
) {
    val resources = LocalResources.current
    val density = LocalDensity.current.density

    val markers = remember(map, content.points, icons.busStopIcon, hasPointClick) {
        content.points.mapIndexed { index, point ->
            Marker(map).apply {
                infoWindow = null
                position = GeoPoint(point.latitude, point.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = icons.busStopIcon
                if (hasPointClick) {
                    setOnMarkerClickListener { _, _ ->
                        onPointClickProvider()?.invoke(index)
                        true
                    }
                } else {
                    setOnMarkerClickListener { _, _ -> false }
                }
            }
        }
    }

    val styledMarkerOverlays = remember(map, content.styledMarkers, icons.roleIcons) {
        content.styledMarkers.map { item ->
            Marker(map).apply {
                infoWindow = null
                position = GeoPoint(item.point.latitude, item.point.longitude)
                if (item.role == MapMarkerRole.Intermediate) {
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                } else {
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                icon = icons.roleIcons[item.role]
                title = item.label
                setOnMarkerClickListener { _, _ -> false }
            }
        }
    }

    DisposableEffect(map, markers) {
        onDispose { markers.forEach { it.onDetach(map) } }
    }

    DisposableEffect(map, styledMarkerOverlays) {
        onDispose { styledMarkerOverlays.forEach { it.onDetach(map) } }
    }

    DisposableEffect(map, markers, styledMarkerOverlays, content.polylines, colors, icons.gpsLocationIcon) {
        val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                onTapProvider()(LatLng(point.latitude, point.longitude))
                return true
            }

            override fun longPressHelper(point: GeoPoint): Boolean = false
        })
        val polylineOverlays = content.polylines.map { line ->
            buildPolylineOverlay(map, line, colors, density)
        }
        map.overlays.add(eventsOverlay)
        map.overlays.addAll(polylineOverlays)
        map.overlays.addAll(markers)
        map.overlays.addAll(styledMarkerOverlays)
        val activeBusIds = latestBusMarkersProvider().mapTo(HashSet()) { it.id }
        busMarkerPool.reattachActive(activeBusIds)
        locationMarker.icon = icons.gpsLocationIcon
        locationMarker.setOnMarkerClickListener { _, _ -> false }
        map.overlays.add(locationMarker)
        map.invalidate()
        onDispose {
            polylineOverlays.forEach { it.onDetach(map) }
            map.overlays.clear()
        }
    }

    LaunchedEffect(map, content.busMarkers, resources, icons.movingBusSizePx) {
        busMarkerPool.sync(
            busMarkers = content.busMarkers,
            resources = resources,
            movingBusSizePx = icons.movingBusSizePx,
            locationMarker = locationMarker
        )
    }

    DisposableEffect(
        map,
        markers,
        styledMarkerOverlays,
        content.polylines,
        colors,
        icons.gpsLocationIcon,
        content.highlightedIndex,
        icons.selectedStopIcon
    ) {
        val selected = markers.getOrNull(content.highlightedIndex)
        val original = selected?.let { map.overlays.indexOf(it) } ?: -1
        if (selected != null && original >= 0) {
            selected.icon = icons.selectedStopIcon
            map.overlays.removeAt(original)
            map.overlays.add(selected)
            busMarkerPool.raiseAllToTop()
            if (map.overlays.remove(locationMarker)) {
                map.overlays.add(locationMarker)
            }
            map.invalidate()
        }
        onDispose {
            if (selected != null) {
                selected.icon = icons.busStopIcon
                if (original >= 0 && map.overlays.remove(selected)) {
                    map.overlays.add(original.coerceAtMost(map.overlays.size), selected)
                    map.invalidate()
                }
            }
        }
    }

    LaunchedEffect(map, content.myLocation) {
        val myLocation = content.myLocation
        locationMarker.isEnabled = myLocation != null
        if (myLocation != null) {
            locationMarker.position = GeoPoint(myLocation.latitude, myLocation.longitude)
        } else {
            locationMarker.closeInfoWindow()
        }
        map.invalidate()
    }
}

private fun buildPolylineOverlay(
    map: MapView,
    line: MapPolyline,
    colors: ColorScheme,
    density: Float
): Polyline = Polyline(map).apply {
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
    if (line.dashed) {
        outlinePaint.pathEffect = DashPathEffect(floatArrayOf(10 * density, 6 * density), 0f)
    }
}
