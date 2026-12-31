package com.travelgo.app.feature.map.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppPillSearchField
import com.travelgo.app.core.designsystem.components.KeyboardDismissContainer
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.components.rememberKeyboardDismissController
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapPolyline
import com.travelgo.app.core.designsystem.map.MapSimulatedRouteRef
import com.travelgo.app.core.designsystem.map.MapViewport
import com.travelgo.app.core.designsystem.map.rememberSimulationClockMillis
import com.travelgo.app.core.designsystem.map.toMapBusMarkers
import com.travelgo.app.core.designsystem.theme.FavoriteYellow
import com.travelgo.app.core.designsystem.theme.RouteOutboundBlue
import com.travelgo.app.core.designsystem.theme.RouteReturnYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.SearchResult
import com.travelgo.app.core.domain.nearbyStops
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.GEOCODE_MAX_RESULTS
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.normalizeQuery

internal const val MAP_STOPS_MIN_ZOOM = 14.5
private const val MAP_FALLBACK_VISIBLE_STOPS_RADIUS_METERS = 1_200
internal const val MAX_MAP_SEARCH_ROUTES = 3
internal const val MAX_MAP_SEARCH_STOPS = 3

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
        val padded = viewport.padded(0.12)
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
    onOpenSettings: () -> Unit,
    onRetryTiles: () -> Unit,
    onTileError: (Boolean) -> Unit,
    onStation: (Int) -> Unit,
    onRetry: () -> Unit,
    onSelectStop: (Int?) -> Unit = {},
    onRoute: (Int) -> Unit = {},
    onOpenRouteSearch: ((Stop?) -> Unit)? = null,
    onSearchQueryChange: ((String) -> Unit)? = null,
    onSelectAddress: ((PlacePoint) -> Unit)? = null,
    onRequestPermission: (() -> Unit)? = null,
    onToggleSavedStop: ((Int) -> Unit)? = null,
    onClearFocusOverlay: () -> Unit = {},
    onSelectFocusOverlayLayer: (Int) -> Unit = {},
    nowMillisProvider: () -> Long = System::currentTimeMillis
) {
    val index = state.index
    var query by rememberSaveable { mutableStateOf(state.searchQuery) }
    LaunchedEffect(state.searchQuery) {
        if (onSearchQueryChange != null && state.searchQuery != query) {
            query = state.searchQuery
        }
    }
    fun updateQuery(next: String) {
        query = next
        onSearchQueryChange?.invoke(next)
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
                    index?.let { nearbyStops(it.stops.values, point, 120).firstOrNull() }
                } else {
                    null
                }
                if (hit != null) {
                    onSelectStop(hit.stop.id)
                    sheetExpanded = true
                } else if (focusedStop != null) {
                    sheetExpanded = false
                }
            },
            onRetryTiles = onRetryTiles,
            onTileError = onTileError,
            onOpenSettings = onOpenSettings,
            onMarker = { idx ->
                keyboardDismiss.dismiss()
                mapStops.getOrNull(idx)?.let {
                    onSelectStop(it.id)
                    sheetExpanded = true
                }
            },
            onViewportChanged = { nextViewport ->
                mapViewport = nextViewport
            },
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
                    onSelectLayer = onSelectFocusOverlayLayer,
                    onClose = onClearFocusOverlay
                )
            } else {
                StationBottomSheetBody(
                    state = state,
                    location = location,
                    focusedStop = focusedStop,
                    services = services,
                    busTracker = state.busTracker,
                    etaClockEnabled = !searching,
                    nowMillisProvider = nowMillisProvider,
                    isOffline = isOffline,
                    needsPermission = needsPermission,
                    isStopCollapsed = isStopCollapsed,
                    maxSheetHeight = maxSheetHeight,
                    onRetry = onRetry,
                    onRequestPermission = onRequestPermission ?: onOpenSettings,
                    onExpand = { sheetExpanded = true },
                    onOpenStopDetail = { id -> onStation(id) },
                    onRouteClick = onRoute,
                    onToggleSavedStop = onToggleSavedStop,
                    onFindRoute = onOpenRouteSearch
                )
            }
        }

        MapSearchOverlay(
            query = query,
            onQueryChange = ::updateQuery,
            searching = searching,
            routeResults = routeResults,
            stopsFound = searchResults.orEmpty(),
            addressSearchState = state.addressSearchState,
            savedStopIds = state.savedStopIds,
            focusedStop = focusedStop?.stop,
            onOpenRouteSearch = onOpenRouteSearch?.let { cb ->
                { stop ->
                    keyboardDismiss.dismiss()
                    cb(stop)
                }
            },
            onRoute = { routeId ->
                keyboardDismiss.dismiss()
                updateQuery("")
                onRoute(routeId)
            },
            onSelectStop = { stopId ->
                keyboardDismiss.dismiss()
                onSelectStop(stopId)
                updateQuery("")
                sheetExpanded = true
            },
            onSelectAddress = onSelectAddress?.let { cb ->
                { point ->
                    keyboardDismiss.dismiss()
                    updateQuery("")
                    cb(point)
                }
            },
            onToggleSavedStop = onToggleSavedStop,
            onSearchBarHeightChanged = { heightPx ->
                if (heightPx > 0 && heightPx != searchBarHeightPx) {
                    searchBarHeightPx = heightPx
                }
            },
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
    searchBarHeightDp: androidx.compose.ui.unit.Dp,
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

@Composable
private fun MapFocusOverlayCard(
    overlay: MapFocusOverlay,
    onSelectLayer: (Int) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            .testTag("map-focus-overlay-card"),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Route,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = overlay.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(
                            iterations = 3,
                            initialDelayMillis = 1200,
                            repeatDelayMillis = 1500
                        )
                )
                if (overlay.subtitle.isNotBlank()) {
                    Text(
                        text = overlay.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(
                                iterations = 3,
                                initialDelayMillis = 1200,
                                repeatDelayMillis = 1500
                            )
                    )
                }
            }
            Surface(
                onClick = onClose,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(Spacing.minTouchTarget)
                    .testTag("map-clear-focus-overlay")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Đóng xem lộ trình trên bản đồ",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (overlay.layers.size > 1) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("map-focus-layer-selector"),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.xxs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    overlay.layers.forEachIndexed { index, layer ->
                        val isSelected = overlay.activeLayerIndex == index
                        Surface(
                            onClick = { onSelectLayer(index) },
                            shape = CircleShape,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = Spacing.minTouchTarget)
                                .semantics(mergeDescendants = true) {
                                    this.selected = isSelected
                                }
                                .testTag("map-focus-layer-$index")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.xxs),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xxs, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val dotBorderColor = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                }
                                when (layer.indicatorRole) {
                                    MapLineRole.Outbound -> {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .background(RouteOutboundBlue, CircleShape)
                                                .border(1.dp, dotBorderColor, CircleShape)
                                        )
                                    }
                                    MapLineRole.Return -> {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .background(RouteReturnYellow, CircleShape)
                                                .border(1.dp, dotBorderColor, CircleShape)
                                        )
                                    }
                                    null -> {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .background(RouteOutboundBlue, CircleShape)
                                                    .border(1.dp, dotBorderColor, CircleShape)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .background(RouteReturnYellow, CircleShape)
                                                    .border(1.dp, dotBorderColor, CircleShape)
                                            )
                                        }
                                    }
                                    else -> Unit
                                }
                                Text(
                                    text = layer.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapSearchOverlay(
    query: String,
    onQueryChange: (String) -> Unit,
    searching: Boolean,
    routeResults: List<SearchResult.RouteResult>,
    stopsFound: List<Stop>,
    addressSearchState: AddressSearchState,
    savedStopIds: Set<Int>,
    focusedStop: Stop?,
    onOpenRouteSearch: ((Stop?) -> Unit)?,
    onRoute: (Int) -> Unit,
    onSelectStop: (Int) -> Unit,
    onSelectAddress: ((PlacePoint) -> Unit)?,
    onToggleSavedStop: ((Int) -> Unit)?,
    onSearchBarHeightChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val topRoutes = routeResults.take(MAX_MAP_SEARCH_ROUTES)
    val topStops = stopsFound.take(MAX_MAP_SEARCH_STOPS)
    val addresses = (addressSearchState as? AddressSearchState.Success)
        ?.items
        .orEmpty()
        .filterNot { it.outOfServiceArea }
        .take(GEOCODE_MAX_RESULTS)
    val addressLoading = addressSearchState is AddressSearchState.Loading
    val hasAnyResult = topRoutes.isNotEmpty() ||
        topStops.isNotEmpty() ||
        addresses.isNotEmpty() ||
        addressLoading
    val searchItemColors = ListItemDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        AppPillSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = "Tìm trạm, tuyến, địa chỉ...",
            modifier = Modifier.onSizeChanged { onSearchBarHeightChanged(it.height) },
            inputTag = "map-search-input",
            clearTag = "map-search-clear",
            clearContentDescription = "Xóa tìm trạm",
            trailingContent = if (onOpenRouteSearch != null && query.isEmpty()) {
                {
                    IconButton(
                        onClick = { onOpenRouteSearch(focusedStop) },
                        modifier = Modifier.testTag("map-directions-shortcut")
                    ) {
                        Surface(
                            modifier = Modifier.size(36.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Directions,
                                    contentDescription = "Chỉ đường",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                null
            }
        )
        if (searching) {
            AppCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
            ) {
                LazyColumn(modifier = Modifier.testTag("map-search-results")) {
                    if (topRoutes.isNotEmpty()) {
                        item(key = "map-routes-header") {
                            Text(
                                text = "Tuyến",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(
                                        start = Spacing.md,
                                        end = Spacing.md,
                                        top = Spacing.sm,
                                        bottom = Spacing.xxs
                                    )
                                    .testTag("map-search-group-Tuyến")
                            )
                        }
                        items(topRoutes, key = { "route-${it.routeId}" }) { route ->
                            ListItem(
                                colors = searchItemColors,
                                leadingContent = {
                                    RouteBadgePill(
                                        label = "Tuyến ${route.routeNo}",
                                        showBusIcon = false
                                    )
                                },
                                headlineContent = {
                                    Text(
                                        text = route.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .clickable { onRoute(route.routeId) }
                                    .testTag("map-search-route-${route.routeId}")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    if (topStops.isNotEmpty()) {
                        item(key = "map-stops-header") {
                            Text(
                                text = "Trạm",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(
                                        start = Spacing.md,
                                        end = Spacing.md,
                                        top = Spacing.sm,
                                        bottom = Spacing.xxs
                                    )
                                    .testTag("map-search-group-Trạm")
                            )
                        }
                        items(topStops, key = { "stop-${it.id}" }) { stop ->
                            ListItem(
                                colors = searchItemColors,
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Outlined.DirectionsBus,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                headlineContent = {
                                    Text(
                                        text = stop.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                supportingContent = if (stop.address.isNotBlank()) {
                                    {
                                        Text(
                                            text = stop.address,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    null
                                },
                                trailingContent = if (onToggleSavedStop != null) {
                                    {
                                        val isSaved = stop.id in savedStopIds
                                        IconButton(onClick = { onToggleSavedStop(stop.id) }) {
                                            Icon(
                                                imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                                contentDescription = if (isSaved) "Bỏ lưu ${stop.name}" else "Lưu ${stop.name}",
                                                tint = if (isSaved) FavoriteYellow else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .clickable { onSelectStop(stop.id) }
                                    .testTag("map-search-stop-${stop.id}")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    if (addresses.isNotEmpty() || addressLoading) {
                        item(key = "map-addresses-header") {
                            Text(
                                text = "Địa chỉ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(
                                        start = Spacing.md,
                                        end = Spacing.md,
                                        top = Spacing.sm,
                                        bottom = Spacing.xxs
                                    )
                                    .testTag("map-search-group-Địa chỉ")
                            )
                        }
                        if (addressLoading) {
                            item(key = "map-address-loading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = Spacing.minTouchTarget)
                                        .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                                        .testTag("map-search-address-loading"),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Text(
                                        text = "Đang tìm địa chỉ...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(addresses, key = { idx, place -> "addr-$idx-${place.location.latitude}-${place.location.longitude}" }) { idx, place ->
                                ListItem(
                                    colors = searchItemColors,
                                    leadingContent = {
                                        Icon(
                                            imageVector = Icons.Outlined.LocationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    headlineContent = {
                                        Text(
                                            text = place.shortName,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    supportingContent = if (place.secondaryAddress.isNotBlank()) {
                                        {
                                            Text(
                                                text = place.secondaryAddress,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier
                                        .clickable(enabled = onSelectAddress != null) {
                                            onSelectAddress?.invoke(place.toPlacePoint())
                                        }
                                        .testTag("map-search-address-$idx")
                                )
                                if (idx < addresses.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                    if (!hasAnyResult) {
                        item(key = "map-search-empty") {
                            Column(
                                modifier = Modifier.padding(Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                            ) {
                                Text(
                                    text = "Không tìm thấy kết quả phù hợp.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (addressSearchState is AddressSearchState.Error) {
                                    val hint = when (addressSearchState.kind) {
                                        GeocodeErrorKind.Network -> "Cần kết nối mạng để tìm thêm địa chỉ."
                                        GeocodeErrorKind.Server,
                                        GeocodeErrorKind.Timeout -> "Dịch vụ tìm địa chỉ tạm bận, thử lại sau ít giây."
                                    }
                                    Text(
                                        text = hint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
