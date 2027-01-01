package com.travelgo.app.feature.map.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.KeyboardDismissContainer
import com.travelgo.app.core.designsystem.components.rememberKeyboardDismissController
import com.travelgo.app.core.designsystem.map.MAP_FALLBACK_VISIBLE_STOPS_RADIUS_METERS
import com.travelgo.app.core.designsystem.map.MAP_STOPS_MIN_ZOOM
import com.travelgo.app.core.designsystem.map.MAP_STOP_TAP_HIT_RADIUS_METERS
import com.travelgo.app.core.designsystem.map.MAP_VIEWPORT_PADDING_FRACTION
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapPolyline
import com.travelgo.app.core.designsystem.map.MapSimulatedRouteRef
import com.travelgo.app.core.designsystem.map.MapViewport
import com.travelgo.app.core.designsystem.map.rememberSimulationClockMillis
import com.travelgo.app.core.designsystem.map.toMapBusMarkers
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.nearbyStops
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.normalizeQuery

data class StationMapActions(
    val onOpenSettings: () -> Unit = {},
    val onRetryTiles: () -> Unit = {},
    val onTileError: (Boolean) -> Unit = {},
    val onStation: (Int) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSelectStop: (Int?) -> Unit = {},
    val onRoute: (Int) -> Unit = {},
    val onOpenRouteSearch: ((Stop?) -> Unit)? = null,
    val onSearchQueryChange: ((String) -> Unit)? = null,
    val onSelectAddress: ((PlacePoint) -> Unit)? = null,
    val onRequestPermission: (() -> Unit)? = null,
    val onToggleSavedStop: ((Int) -> Unit)? = null,
    val onClearFocusOverlay: () -> Unit = {},
    val onSelectFocusOverlayLayer: (Int) -> Unit = {}
)

internal fun resolveVisibleMapStops(
    stops: Collection<Stop>,
    viewport: MapViewport?,
    fallbackAnchor: LatLng?,
    focusedStop: Stop?
): List<Stop> {
    if (viewport != null) {
        if (viewport.zoom < MAP_STOPS_MIN_ZOOM) {
            return listOfNotNull(focusedStop)
        }
        val padded = viewport.padded(MAP_VIEWPORT_PADDING_FRACTION)
        val inBounds = stops.filter { padded.contains(it.location) }
        return if (focusedStop != null && inBounds.none { it.id == focusedStop.id }) {
            listOf(focusedStop) + inBounds
        } else {
            inBounds
        }
    }
    if (fallbackAnchor == null) {
        return listOfNotNull(focusedStop)
    }
    val around = nearbyStops(stops, fallbackAnchor, MAP_FALLBACK_VISIBLE_STOPS_RADIUS_METERS)
        .map { it.stop }
    return if (focusedStop != null && around.none { it.id == focusedStop.id }) {
        listOf(focusedStop) + around
    } else {
        around
    }
}

@Composable
fun StationMap(
    state: MapUiState,
    actions: StationMapActions = StationMapActions(),
    nowMillisProvider: () -> Long = System::currentTimeMillis
) {
    val index = state.index
    var query by rememberSaveable { mutableStateOf(state.searchQuery) }
    LaunchedEffect(state.searchQuery) {
        if (actions.onSearchQueryChange != null && state.searchQuery != query) {
            query = state.searchQuery
        }
    }
    fun updateQuery(next: String) {
        query = next
        actions.onSearchQueryChange?.invoke(next)
    }

    val normalizedQuery = remember(query) { normalizeQuery(query) }
    val searching = normalizedQuery.length >= SearchIndex.MIN_QUERY_LENGTH
    val searchResults = remember(index, query, searching) {
        if (searching) index?.search(query).orEmpty() else null
    }
    val routeResults = remember(state.searchIndex, query, searching) {
        if (searching) state.searchIndex?.search(query)?.routes.orEmpty() else emptyList()
    }

    val location = state.myLocation.takeIf { state.permission == LocationPermissionState.Granted }
    val focusedStop = remember(state.index, state.selectedStopId, location) {
        state.resolveFocusedStop(location)
    }
    var mapViewport by remember { mutableStateOf<MapViewport?>(null) }
    val fallbackAnchor = focusedStop?.stop?.location ?: location
    val mapStops = remember(index, mapViewport, fallbackAnchor, focusedStop?.stop?.id) {
        if (index == null) {
            listOfNotNull(focusedStop?.stop)
        } else {
            resolveVisibleMapStops(
                stops = index.stops.values,
                viewport = mapViewport,
                fallbackAnchor = fallbackAnchor,
                focusedStop = focusedStop?.stop
            )
        }
    }
    val activeMarkerIndex = focusedStop?.stop?.id?.let { id ->
        mapStops.indexOfFirst { it.id == id }
    } ?: -1
    val mapPoints = remember(mapStops) { mapStops.map { it.location } }
    val services = remember(index, focusedStop) {
        if (index != null && focusedStop != null) index.services(focusedStop.stop.id) else emptyList()
    }
    val dashedLineToStop = remember(location, focusedStop, searching) {
        if (!searching && location != null && focusedStop != null) {
            listOf(
                MapPolyline(
                    points = listOf(location, focusedStop.stop.location),
                    role = MapLineRole.Walking,
                    dashed = true
                )
            )
        } else {
            emptyList()
        }
    }
    val isOffline = !state.online || state.tileError
    val needsPermission = focusedStop == null && state.permission != LocationPermissionState.Granted

    var sheetExpanded by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(focusedStop?.stop?.id) {
        if (focusedStop != null) {
            sheetExpanded = true
        }
    }

    val density = LocalDensity.current
    var searchBarHeightPx by remember { mutableIntStateOf(0) }
    val searchBarHeightDp = if (searchBarHeightPx > 0) {
        with(density) { searchBarHeightPx.toDp() }
    } else {
        56.dp
    }
    val isStopCollapsed = focusedStop != null && !sheetExpanded

    KeyboardDismissContainer(modifier = Modifier.fillMaxSize()) {
        val keyboardDismiss = rememberKeyboardDismissController()

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val maxSheetHeight = (maxHeight * 0.72f).coerceAtLeast(240.dp)
            val focusOverlay = state.focusOverlay
            val activeSimRoute = if (!searching) focusOverlay?.activeSimulatedRoute else null

            StationMapCanvas(
                state = state,
                searching = searching,
                focusOverlay = focusOverlay,
                activeSimRoute = activeSimRoute,
                mapPoints = mapPoints,
                dashedLineToStop = dashedLineToStop,
                activeMarkerIndex = activeMarkerIndex,
                searchBarHeightDp = searchBarHeightDp,
                nowMillisProvider = nowMillisProvider,
                onTap = { point ->
                    keyboardDismiss.dismiss()
                    if (focusOverlay != null) return@StationMapCanvas
                    val stopsVisible = mapViewport == null || mapViewport!!.zoom >= MAP_STOPS_MIN_ZOOM
                    val hit = if (stopsVisible) {
                        index?.let { nearbyStops(it.stops.values, point, MAP_STOP_TAP_HIT_RADIUS_METERS).firstOrNull() }
                    } else {
                        null
                    }
                    if (hit != null) {
                        actions.onSelectStop(hit.stop.id)
                        sheetExpanded = true
                    } else if (focusedStop != null) {
                        sheetExpanded = false
                    }
                },
                onRetryTiles = actions.onRetryTiles,
                onTileError = actions.onTileError,
                onOpenSettings = actions.onOpenSettings,
                onMarker = { idx ->
                    keyboardDismiss.dismiss()
                    mapStops.getOrNull(idx)?.let {
                        actions.onSelectStop(it.id)
                        sheetExpanded = true
                    }
                },
                onViewportChanged = { mapViewport = it },
                onLocateClick = {
                    keyboardDismiss.dismiss()
                    if (focusedStop != null) {
                        sheetExpanded = false
                    }
                }
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = Spacing.sm,
                        top = Spacing.sm,
                        end = Spacing.sm,
                        bottom = Spacing.md
                    )
                    .animateContentSize()
                    .testTag("map-station-floating-card"),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
                tonalElevation = 0.dp
            ) {
                if (focusOverlay != null) {
                    MapFocusOverlayCard(
                        overlay = focusOverlay,
                        onSelectLayer = actions.onSelectFocusOverlayLayer,
                        onClose = actions.onClearFocusOverlay
                    )
                } else {
                    StationBottomSheetBody(
                        sheetState = StationBottomSheetState(
                            mapState = state,
                            location = location,
                            focusedStop = focusedStop,
                            services = services,
                            etaClockEnabled = !searching,
                            isOffline = isOffline,
                            needsPermission = needsPermission,
                            isStopCollapsed = isStopCollapsed
                        ),
                        actions = StationBottomSheetActions(
                            onRetry = actions.onRetry,
                            onRequestPermission = actions.onRequestPermission ?: actions.onOpenSettings,
                            onExpand = { sheetExpanded = true },
                            onOpenStopDetail = actions.onStation,
                            onRouteClick = actions.onRoute,
                            onToggleSavedStop = actions.onToggleSavedStop,
                            onFindRoute = actions.onOpenRouteSearch
                        ),
                        maxSheetHeight = maxSheetHeight,
                        nowMillisProvider = nowMillisProvider
                    )
                }
            }

            MapSearchOverlay(
                overlayState = MapSearchOverlayState(
                    query = query,
                    searching = searching,
                    routeResults = routeResults,
                    stopsFound = searchResults.orEmpty(),
                    addressSearchState = state.addressSearchState,
                    savedStopIds = state.savedStopIds,
                    focusedStop = focusedStop?.stop
                ),
                actions = MapSearchOverlayActions(
                    onQueryChange = ::updateQuery,
                    onOpenRouteSearch = actions.onOpenRouteSearch?.let { cb ->
                        { stop ->
                            keyboardDismiss.dismiss()
                            cb(stop)
                        }
                    },
                    onRoute = { routeId ->
                        keyboardDismiss.dismiss()
                        updateQuery("")
                        actions.onRoute(routeId)
                    },
                    onSelectStop = { stopId ->
                        keyboardDismiss.dismiss()
                        actions.onSelectStop(stopId)
                        updateQuery("")
                        sheetExpanded = true
                    },
                    onSelectAddress = actions.onSelectAddress?.let { cb ->
                        { point ->
                            keyboardDismiss.dismiss()
                            updateQuery("")
                            cb(point)
                        }
                    },
                    onToggleSavedStop = actions.onToggleSavedStop,
                    onSearchBarHeightChanged = { heightPx ->
                        if (heightPx > 0 && heightPx != searchBarHeightPx) {
                            searchBarHeightPx = heightPx
                        }
                    }
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            )
        }
    }
}

@Composable
private fun StationMapCanvas(
    state: MapUiState,
    searching: Boolean,
    focusOverlay: MapFocusOverlay?,
    activeSimRoute: MapSimulatedRouteRef?,
    mapPoints: List<LatLng>,
    dashedLineToStop: List<MapPolyline>,
    activeMarkerIndex: Int,
    searchBarHeightDp: Dp,
    nowMillisProvider: () -> Long,
    onTap: (LatLng) -> Unit,
    onRetryTiles: () -> Unit,
    onTileError: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onMarker: (Int) -> Unit,
    onViewportChanged: (MapViewport) -> Unit,
    onLocateClick: () -> Unit
) {
    val busTracker = state.busTracker
    val busSimulationNowMillis = rememberSimulationClockMillis(
        enabled = activeSimRoute != null && busTracker != null,
        nowMillisProvider = nowMillisProvider
    )
    val overlayBusMarkers = remember(activeSimRoute, busTracker, busSimulationNowMillis) {
        if (activeSimRoute != null && busTracker != null) {
            busTracker.busesForRoute(
                routeId = activeSimRoute.routeId,
                directionIndex = activeSimRoute.directionIndex,
                nowMillis = busSimulationNowMillis
            ).toMapBusMarkers()
        } else {
            emptyList()
        }
    }

    MapScreen(
        state = state,
        onTap = onTap,
        onRetryTiles = onRetryTiles,
        onTileError = onTileError,
        onOpenSettings = onOpenSettings,
        stationPoints = if (searching || focusOverlay != null) emptyList() else mapPoints,
        polylines = when {
            searching -> emptyList()
            focusOverlay != null -> focusOverlay.activePolylines
            else -> dashedLineToStop
        },
        styledMarkers = if (searching || focusOverlay == null) emptyList() else focusOverlay.activeMarkers,
        busMarkers = overlayBusMarkers,
        cameraPoints = if (searching || focusOverlay == null) emptyList() else focusOverlay.activeCameraPoints,
        selectedStation = if (searching || focusOverlay != null) -1 else activeMarkerIndex,
        onMarker = onMarker,
        onViewportChanged = onViewportChanged,
        onLocateClick = onLocateClick,
        topOverlay = {
            Spacer(modifier = Modifier.height(searchBarHeightDp))
        }
    )
}
