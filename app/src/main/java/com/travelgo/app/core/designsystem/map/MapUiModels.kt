package com.travelgo.app.core.designsystem.map

import androidx.compose.runtime.compositionLocalOf
import com.travelgo.app.core.domain.SimulatedBusPosition
import com.travelgo.app.core.model.LatLng

enum class MapMode { Preview, Full }

data class MapViewport(
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double,
    val zoom: Double
) {
    fun padded(fraction: Double = 0.12): MapViewport {
        val latSpan = (north - south).coerceAtLeast(0.0)
        val lngSpan = (east - west).coerceAtLeast(0.0)
        val dLat = latSpan * fraction
        val dLng = lngSpan * fraction
        return MapViewport(
            north = (north + dLat).coerceAtMost(90.0),
            south = (south - dLat).coerceAtLeast(-90.0),
            east = (east + dLng).coerceAtMost(180.0),
            west = (west - dLng).coerceAtLeast(-180.0),
            zoom = zoom
        )
    }

    fun contains(point: LatLng): Boolean =
        point.latitude in south..north && point.longitude in west..east
}

enum class MapLineRole { Primary, Secondary, Walking, Outbound, Return }

data class MapPolyline(
    val points: List<LatLng>,
    val role: MapLineRole = MapLineRole.Primary,
    val dashed: Boolean = false
)

enum class MapMarkerRole { Primary, Secondary, Tertiary, Error, Neutral, Intermediate }

data class MapMarker(
    val point: LatLng,
    val role: MapMarkerRole = MapMarkerRole.Primary,
    val label: String? = null
)

enum class MapBusDirection { Outbound, Return }

data class MapBusMarker(
    val id: String,
    val point: LatLng,
    val bearingDegrees: Float,
    val direction: MapBusDirection
)

fun SimulatedBusPosition.toMapBusMarker(): MapBusMarker = MapBusMarker(
    id = id,
    point = position,
    bearingDegrees = bearingDegrees,
    direction = if (directionIndex == 0) MapBusDirection.Outbound else MapBusDirection.Return
)

fun List<SimulatedBusPosition>.toMapBusMarkers(): List<MapBusMarker> = map { it.toMapBusMarker() }

data class MapSimulatedRouteRef(
    val routeId: Int,
    val directionIndex: Int? = null
)

data class MapFocusLayer(
    val id: String,
    val label: String,
    val polylines: List<MapPolyline> = emptyList(),
    val markers: List<MapMarker> = emptyList(),
    val cameraPoints: List<LatLng> = emptyList(),
    val indicatorRole: MapLineRole? = null,
    val simulatedRoute: MapSimulatedRouteRef? = null
)

data class MapFocusOverlay(
    val title: String,
    val subtitle: String = "",
    val polylines: List<MapPolyline> = emptyList(),
    val markers: List<MapMarker> = emptyList(),
    val cameraPoints: List<LatLng> = emptyList(),
    val layers: List<MapFocusLayer> = emptyList(),
    val activeLayerIndex: Int = 0,
    val simulatedRoute: MapSimulatedRouteRef? = null
) {
    val activePolylines: List<MapPolyline>
        get() = layers.getOrNull(activeLayerIndex)?.polylines ?: polylines

    val activeMarkers: List<MapMarker>
        get() = layers.getOrNull(activeLayerIndex)?.markers ?: markers

    val activeCameraPoints: List<LatLng>
        get() = layers.getOrNull(activeLayerIndex)?.cameraPoints ?: cameraPoints

    val activeSimulatedRoute: MapSimulatedRouteRef?
        get() = if (layers.isNotEmpty()) {
            layers.getOrNull(activeLayerIndex)?.simulatedRoute
        } else {
            simulatedRoute
        }
}

/**
 * Cho biết màn hình chứa bản đồ có đang hiển thị ở tab hiện tại hay không.
 * Khi tab chuyển sang nền, `MapView` tạm dừng và ẩn (`View.INVISIBLE`, giữ nguyên kích thước đo)
 * thay vì bị huỷ và tạo lại, loại bỏ khựng UI thread mỗi lần đổi tab hoặc thoát màn hình sâu.
 */
val LocalTabActive = compositionLocalOf { true }
