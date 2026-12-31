package com.travelgo.app.core.designsystem.map

import com.travelgo.app.core.model.LatLng

data class TravelGoMapContent(
    val points: List<LatLng> = emptyList(),
    val polylines: List<MapPolyline> = emptyList(),
    val styledMarkers: List<MapMarker> = emptyList(),
    val busMarkers: List<MapBusMarker> = emptyList(),
    val myLocation: LatLng? = null,
    val highlightedIndex: Int = -1
)

data class TravelGoMapCamera(
    val mode: MapMode = MapMode.Full,
    val cameraPoints: List<LatLng>? = null,
    val previewCenter: LatLng? = null,
    val initialCenter: LatLng? = null,
    val initialZoom: Double = MAP_DEFAULT_ZOOM,
    val locationRequest: Int = 0
)

data class TravelGoMapNetwork(
    val offline: Boolean = false,
    val retryTrigger: Int = 0,
    val tileErrorMessage: String? = null
)

data class TravelGoMapCallbacks(
    val onTap: (LatLng) -> Unit = {},
    val onTileError: (Boolean) -> Unit = {},
    val onPointClick: ((Int) -> Unit)? = null,
    val onCenterChanged: ((LatLng) -> Unit)? = null,
    val onViewportChanged: ((MapViewport) -> Unit)? = null
)
