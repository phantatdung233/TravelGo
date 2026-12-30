package com.travelgo.app.feature.map.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppPillSearchField
import com.travelgo.app.core.designsystem.components.AppSheetTopShape
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapPolyline
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.SearchResult
import com.travelgo.app.core.domain.nearbyStops
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.normalizeQuery
import kotlinx.coroutines.launch

private const val MAP_VISIBLE_STOPS_RADIUS_METERS = 1_500

@OptIn(ExperimentalMaterial3Api::class)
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
    onFindAddress: ((String) -> Unit)? = null,
    onRequestPermission: (() -> Unit)? = null,
    onSaveStop: ((Stop) -> Unit)? = null
) {
    val index = state.index
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    val normalizedQuery = remember(query) { normalizeQuery(query) }
    val searching = normalizedQuery.length >= SearchIndex.MIN_QUERY_LENGTH
    val searchResults = remember(index, query, searching) {
        if (searching) index?.search(query).orEmpty() else null
    }
    val routeResults = remember(state.searchIndex, query, searching) {
        if (searching) state.searchIndex?.search(query)?.routes.orEmpty() else emptyList()
    }

    val location = state.myLocation.takeIf { state.permission == LocationPermissionState.Granted }
    val focusedStop = remember(state, location) { state.resolveFocusedStop(location) }
    val markerAnchor = focusedStop?.stop?.location ?: location
    val mapStops = remember(index, markerAnchor, focusedStop) {
        if (index == null || markerAnchor == null) {
            listOfNotNull(focusedStop?.stop)
        } else {
            val around = nearbyStops(index.stops.values, markerAnchor, MAP_VISIBLE_STOPS_RADIUS_METERS)
                .take(25)
                .map { it.stop }
            val focused = focusedStop?.stop
            if (focused != null && around.none { it.id == focused.id }) {
                listOf(focused) + around
            } else {
                around
            }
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

    val bottomSheetState = rememberStandardBottomSheetState(
        initialValue = SheetValue.Expanded,
        skipHiddenState = true
    )
    val sheetState = rememberBottomSheetScaffoldState(bottomSheetState = bottomSheetState)

    LaunchedEffect(focusedStop?.stop?.id) {
        if (focusedStop != null) {
            bottomSheetState.expand()
        }
    }

    val density = LocalDensity.current
    var collapsedContentHeightPx by remember { mutableIntStateOf(0) }
    val isStopCollapsed = focusedStop != null &&
        bottomSheetState.targetValue == SheetValue.PartiallyExpanded

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val measuredCollapsedPeek = if (collapsedContentHeightPx > 0) {
            with(density) { collapsedContentHeightPx.toDp() } + 24.dp
        } else {
            100.dp
        }
        val peek = when {
            needsPermission -> minOf(256.dp, maxHeight * 0.46f)
            focusedStop != null -> minOf(measuredCollapsedPeek, maxHeight * 0.28f)
            else -> minOf(96.dp, maxHeight * 0.22f)
        }
        val maxSheetHeight = maxHeight * 0.78f

        BottomSheetScaffold(
            scaffoldState = sheetState,
            sheetPeekHeight = peek,
            sheetSwipeEnabled = true,
            sheetShape = AppSheetTopShape,
            sheetContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            sheetShadowElevation = 0.dp,
            sheetTonalElevation = 0.dp,
            sheetDragHandle = {
                val isExpanded = bottomSheetState.currentValue == SheetValue.Expanded
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            role = Role.Button,
                            onClick = {
                                scope.launch {
                                    if (isExpanded) {
                                        bottomSheetState.partialExpand()
                                    } else {
                                        bottomSheetState.expand()
                                    }
                                }
                            }
                        )
                        .padding(top = Spacing.sm, bottom = Spacing.xs)
                        .testTag("map-sheet-drag-handle")
                        .semantics {
                            contentDescription = if (isExpanded) {
                                "Thu nhỏ thẻ trạm đang chọn"
                            } else {
                                "Mở rộng thẻ trạm đang chọn"
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }
            },
            sheetContent = {
                StationBottomSheetBody(
                    state = state,
                    location = location,
                    focusedStop = focusedStop,
                    services = services,
                    isOffline = isOffline,
                    needsPermission = needsPermission,
                    isStopCollapsed = isStopCollapsed,
                    maxSheetHeight = maxSheetHeight,
                    onRetry = onRetry,
                    onRequestPermission = onRequestPermission ?: onOpenSettings,
                    onExpand = { scope.launch { bottomSheetState.expand() } },
                    onCollapsedHeightChanged = { heightPx ->
                        if (heightPx > 0 && heightPx != collapsedContentHeightPx) {
                            collapsedContentHeightPx = heightPx
                        }
                    },
                    onOpenStopDetail = { id -> onStation(id) },
                    onRouteClick = onRoute,
                    onSaveStop = onSaveStop,
                    onFindRoute = onOpenRouteSearch
                )
            }
        ) {
            MapScreen(
                state = state,
                onTap = { point ->
                    val hit = index?.let { nearbyStops(it.stops.values, point, 120).firstOrNull() }
                    if (hit != null) {
                        onSelectStop(hit.stop.id)
                        scope.launch { bottomSheetState.expand() }
                    } else if (focusedStop != null) {
                        scope.launch { bottomSheetState.partialExpand() }
                    }
                },
                onRetryTiles = onRetryTiles,
                onTileError = onTileError,
                onOpenSettings = onOpenSettings,
                stationPoints = if (searching) emptyList() else mapPoints,
                polylines = dashedLineToStop,
                selectedStation = if (searching) -1 else activeMarkerIndex,
                onMarker = { idx ->
                    mapStops.getOrNull(idx)?.let {
                        onSelectStop(it.id)
                        scope.launch { bottomSheetState.expand() }
                    }
                },
                topOverlay = {
                    Spacer(modifier = Modifier.height(56.dp))
                },
                bottomControlsPadding = peek + Spacing.xs
            )
        }

        MapSearchOverlay(
            query = query,
            onQueryChange = { query = it },
            searching = searching,
            routeResults = routeResults,
            stopsFound = searchResults.orEmpty(),
            focusedStop = focusedStop?.stop,
            onOpenRouteSearch = onOpenRouteSearch,
            onRoute = { routeId ->
                query = ""
                onRoute(routeId)
            },
            onSelectStop = { stopId ->
                onSelectStop(stopId)
                query = ""
                scope.launch { bottomSheetState.expand() }
            },
            onSaveStop = onSaveStop,
            onFindAddress = onFindAddress?.let { cb ->
                {
                    val trimmed = query.trim()
                    query = ""
                    cb(trimmed)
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

@Composable
private fun MapSearchOverlay(
    query: String,
    onQueryChange: (String) -> Unit,
    searching: Boolean,
    routeResults: List<SearchResult.RouteResult>,
    stopsFound: List<Stop>,
    focusedStop: Stop?,
    onOpenRouteSearch: ((Stop?) -> Unit)?,
    onRoute: (Int) -> Unit,
    onSelectStop: (Int) -> Unit,
    onSaveStop: ((Stop) -> Unit)?,
    onFindAddress: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        AppPillSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = "Tìm trạm, tuyến, địa chỉ...",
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
                    .heightIn(max = 300.dp)
            ) {
                LazyColumn(modifier = Modifier.testTag("map-search-results")) {
                    if (routeResults.isNotEmpty()) {
                        item(key = "map-routes-header") {
                            Text(
                                text = "Tuyến",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    start = Spacing.md,
                                    end = Spacing.md,
                                    top = Spacing.sm,
                                    bottom = Spacing.xxs
                                )
                            )
                        }
                        items(routeResults.take(5), key = { "route-${it.routeId}" }) { route ->
                            ListItem(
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
                    if (stopsFound.isNotEmpty()) {
                        item(key = "map-stops-header") {
                            Text(
                                text = "Trạm",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    start = Spacing.md,
                                    end = Spacing.md,
                                    top = Spacing.sm,
                                    bottom = Spacing.xxs
                                )
                            )
                        }
                        items(stopsFound.take(15), key = { "stop-${it.id}" }) { stop ->
                            ListItem(
                                headlineContent = {
                                    Text(stop.name, style = MaterialTheme.typography.titleMedium)
                                },
                                supportingContent = if (stop.address.isNotBlank()) {
                                    { Text(stop.address, style = MaterialTheme.typography.bodyMedium) }
                                } else {
                                    null
                                },
                                trailingContent = if (onSaveStop != null) {
                                    {
                                        IconButton(onClick = { onSaveStop(stop) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.BookmarkAdd,
                                                contentDescription = "Lưu ${stop.name}"
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                                modifier = Modifier.clickable { onSelectStop(stop.id) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    if (routeResults.isEmpty() && stopsFound.isEmpty()) {
                        item(key = "map-search-empty") {
                            Text(
                                text = "Không tìm thấy trạm hoặc tuyến phù hợp.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(Spacing.md)
                            )
                        }
                    }
                    if (onFindAddress != null) {
                        item(key = "map-search-address") {
                            ListItem(
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                headlineContent = {
                                    Text(
                                        text = "Tìm địa chỉ \"${query.trim()}\"",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                },
                                modifier = Modifier
                                    .clickable(onClick = onFindAddress)
                                    .testTag("map-search-find-address")
                            )
                        }
                    }
                }
            }
        }
    }
}
