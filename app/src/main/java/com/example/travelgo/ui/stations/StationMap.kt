package com.example.travelgo.ui.stations

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.LocationPermissionState
import com.example.travelgo.domain.SearchIndex
import com.example.travelgo.domain.StationRoute
import com.example.travelgo.domain.formatFareCompact
import com.example.travelgo.domain.isVinBus
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.domain.nearbyStops
import com.example.travelgo.domain.normalizeQuery
import com.example.travelgo.ui.components.MapLineRole
import com.example.travelgo.ui.components.MapPolyline
import com.example.travelgo.ui.components.RouteBadgePill
import com.example.travelgo.ui.components.StitchCard
import com.example.travelgo.ui.components.StitchPillSearchField
import com.example.travelgo.ui.components.StitchSheetTopShape
import com.example.travelgo.ui.map.MapScreen
import com.example.travelgo.ui.map.MapUiState
import com.example.travelgo.ui.theme.Spacing
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val MAP_VISIBLE_STOPS_RADIUS_METERS = 1_500

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationMap(
    state: MapUiState,
    onTap: (LatLng) -> Unit,
    onOpenSettings: () -> Unit,
    onRetryTiles: () -> Unit,
    onTileError: (Boolean) -> Unit,
    onStation: (Int) -> Unit,
    data: StationsState,
    onRetry: () -> Unit,
    onSelectStop: (Int?) -> Unit = {},
    onRoute: (Int) -> Unit = {},
    onOpenRouteSearch: ((Stop?) -> Unit)? = null,
    onFindAddress: ((String) -> Unit)? = null,
    onRequestPermission: (() -> Unit)? = null,
    onSaveStop: ((Stop) -> Unit)? = null
) {
    val index = data.index
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    val normalizedQuery = remember(query) { normalizeQuery(query) }
    val searching = normalizedQuery.length >= SearchIndex.MIN_QUERY_LENGTH
    val searchResults = remember(index, query, searching) {
        if (searching) index?.search(query).orEmpty() else null
    }
    val routeResults = remember(data.searchIndex, query, searching) {
        if (searching) data.searchIndex?.search(query)?.routes.orEmpty() else emptyList()
    }

    val location = state.myLocation.takeIf { state.permission == LocationPermissionState.Granted }
    val focusedStop = remember(data, location) { data.resolveFocusedStop(location) }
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
    var collapsedContentHeightPx by remember { mutableStateOf(0) }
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
            sheetShape = StitchSheetTopShape,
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxSheetHeight)
                        .imePadding()
                        .testTag("stations")
                ) {
                    when {
                        data.failed -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Text(
                                    text = "Không tải được dữ liệu trạm.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.error
                                )
                                TextButton(onClick = onRetry) { Text("Thử lại") }
                            }
                        }

                        needsPermission -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Surface(
                                    modifier = Modifier.size(52.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.GpsFixed,
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Bật vị trí để xem trạm gần",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Hoặc tìm tên trạm ở ô phía trên.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = onRequestPermission ?: onOpenSettings,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = Spacing.xxs, bottom = Spacing.sm)
                                        .heightIn(min = Spacing.minTouchTarget)
                                        .testTag("map-grant-location")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LocationOn,
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = Spacing.xs)
                                    )
                                    Text("Cấp quyền vị trí")
                                }
                            }
                        }

                        index == null -> {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = Spacing.md)
                            )
                        }

                        focusedStop == null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                if (state.locationUnavailable) {
                                    Text(
                                        text = "Chưa lấy được vị trí hiện tại. Hãy tìm tên trạm ở ô phía trên.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else if (location == null) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(
                                        text = "Đang xác định vị trí...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text(
                                        text = "Không có trạm gần vị trí này. Hãy tìm tên trạm ở ô phía trên.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        isStopCollapsed -> {
                            FocusedStopCollapsedBar(
                                stop = focusedStop.stop,
                                distanceMeters = if (location != null) focusedStop.meters else null,
                                routeCount = services.size,
                                isOffline = isOffline,
                                onExpand = { scope.launch { bottomSheetState.expand() } },
                                onSaveStop = onSaveStop?.let { cb -> { cb(focusedStop.stop) } },
                                modifier = Modifier.onSizeChanged { size ->
                                    if (size.height > 0 && size.height != collapsedContentHeightPx) {
                                        collapsedContentHeightPx = size.height
                                    }
                                }
                            )
                        }

                        else -> {
                            FocusedStopSheetContent(
                                stop = focusedStop.stop,
                                distanceMeters = if (location != null) focusedStop.meters else null,
                                services = services,
                                isOffline = isOffline,
                                maxRoutesListHeight = (maxSheetHeight - 172.dp).coerceAtLeast(160.dp),
                                onOpenStopDetail = { onStation(focusedStop.stop.id) },
                                onRouteClick = onRoute,
                                onSaveStop = onSaveStop?.let { cb -> { cb(focusedStop.stop) } },
                                onFindRoute = onOpenRouteSearch?.let { cb -> { cb(focusedStop.stop) } }
                            )
                        }
                    }
                }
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

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = Spacing.md, vertical = Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            StitchPillSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Tìm trạm, tuyến, địa chỉ...",
                inputTag = "map-search-input",
                clearTag = "map-search-clear",
                clearContentDescription = "Xóa tìm trạm",
                trailingContent = if (onOpenRouteSearch != null && query.isEmpty()) {
                    {
                        IconButton(
                            onClick = { onOpenRouteSearch(focusedStop?.stop) },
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
                } else null
            )
            if (searching) {
                val stopsFound = searchResults.orEmpty()
                StitchCard(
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
                                        .clickable {
                                            query = ""
                                            onRoute(route.routeId)
                                        }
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
                                    } else null,
                                    trailingContent = if (onSaveStop != null) {
                                        {
                                            IconButton(onClick = { onSaveStop(stop) }) {
                                                Icon(
                                                    imageVector = Icons.Outlined.BookmarkAdd,
                                                    contentDescription = "Lưu ${stop.name}"
                                                )
                                            }
                                        }
                                    } else null,
                                    modifier = Modifier.clickable {
                                        onSelectStop(stop.id)
                                        query = ""
                                        scope.launch { bottomSheetState.expand() }
                                    }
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
                                        .clickable {
                                            val trimmed = query.trim()
                                            query = ""
                                            onFindAddress(trimmed)
                                        }
                                        .testTag("map-search-find-address")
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
private fun FocusedStopCollapsedBar(
    stop: Stop,
    distanceMeters: Double?,
    routeCount: Int,
    isOffline: Boolean,
    onExpand: () -> Unit,
    onSaveStop: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val summaryParts = buildList {
        if (distanceMeters != null) {
            add("Cách bạn ${distanceMeters.roundToInt()} m")
        } else if (stop.address.isNotBlank()) {
            add(stop.address)
        }
        if (routeCount > 0) {
            add("$routeCount tuyến")
        }
    }
    val summaryText = summaryParts.joinToString(" · ").ifBlank { "Trạm xe buýt" }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .padding(start = Spacing.md, end = Spacing.md, top = Spacing.xxs, bottom = Spacing.sm)
            .testTag("map-stop-collapsed-bar"),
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
                    imageVector = Icons.Outlined.DirectionsBus,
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
                text = stop.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isOffline) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Text(
                            text = "Offline",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = 2.dp)
                        )
                    }
                }
            }
        }
        if (onSaveStop != null) {
            Surface(
                onClick = onSaveStop,
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkBorder,
                        contentDescription = "Lưu ${stop.name}",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Icon(
            imageVector = Icons.Default.KeyboardArrowUp,
            contentDescription = "Mở rộng thẻ trạm đang chọn",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun FocusedStopSheetContent(
    stop: Stop,
    distanceMeters: Double?,
    services: List<StationRoute>,
    isOffline: Boolean,
    maxRoutesListHeight: Dp,
    onOpenStopDetail: () -> Unit,
    onRouteClick: (Int) -> Unit,
    onSaveStop: (() -> Unit)?,
    onFindRoute: (() -> Unit)?
) {
    val density = LocalDensity.current
    val fontScale = density.fontScale.coerceIn(1f, 1.35f)
    val routesListState = rememberLazyListState()
    var maxScrolledPx by remember(stop.id) { mutableIntStateOf(0) }

    LaunchedEffect(stop.id) {
        routesListState.scrollToItem(0)
    }

    val approxItemHeightPx = with(density) { (52f * fontScale).dp.roundToPx() }
    val currentScrolledPx = routesListState.firstVisibleItemIndex * approxItemHeightPx +
        routesListState.firstVisibleItemScrollOffset
    LaunchedEffect(stop.id, currentScrolledPx) {
        if (currentScrolledPx > maxScrolledPx) {
            maxScrolledPx = currentScrolledPx
        }
    }

    val expandRangePx = with(density) { 140.dp.toPx() }.coerceAtLeast(1f)
    val expansionFraction = (maxScrolledPx / expandRangePx).coerceIn(0f, 1f)
    val defaultTwoRoutesHeight = (104f * fontScale).dp
    val targetListMaxHeight = minOf(
        defaultTwoRoutesHeight +
            (maxRoutesListHeight - defaultTwoRoutesHeight).coerceAtLeast(0.dp) * expansionFraction,
        maxRoutesListHeight
    )
    val animatedListMaxHeight by animateDpAsState(
        targetValue = targetListMaxHeight,
        label = "stop-routes-list-height"
    )
    val scrollbarColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = Spacing.minTouchTarget)
                    .clickable(onClick = onOpenStopDetail),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stop.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (distanceMeters != null) {
                    Text(
                        text = "Cách bạn ${distanceMeters.roundToInt()} m",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (stop.address.isNotBlank()) {
                    Text(
                        text = stop.address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isOffline) {
                    Text(
                        text = "Dữ liệu ngoại tuyến",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isOffline) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Text(
                            text = "Offline",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(
                                horizontal = Spacing.sm,
                                vertical = Spacing.xxs
                            )
                        )
                    }
                }
                if (onSaveStop != null) {
                    Surface(
                        onClick = onSaveStop,
                        modifier = Modifier.size(44.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.BookmarkBorder,
                                contentDescription = "Lưu ${stop.name}",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        if (services.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tuyến đi qua (${services.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (services.size > 2 && expansionFraction < 0.05f) {
                    Text(
                        text = "Cuộn xem thêm",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                state = routesListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = animatedListMaxHeight)
                    .drawWithContent {
                        drawContent()
                        val layoutInfo = routesListState.layoutInfo
                        val total = layoutInfo.totalItemsCount
                        val visible = layoutInfo.visibleItemsInfo.size
                        if (total > visible && visible > 0) {
                            val thumbWidth = 3.dp.toPx()
                            val thumbHeight = (size.height * (visible.toFloat() / total)).coerceAtLeast(24.dp.toPx())
                            val maxOffset = (total - visible).coerceAtLeast(1)
                            val fraction = (routesListState.firstVisibleItemIndex.toFloat() / maxOffset).coerceIn(0f, 1f)
                            val top = (size.height - thumbHeight) * fraction
                            drawRoundRect(
                                color = scrollbarColor,
                                topLeft = Offset(size.width - thumbWidth, top),
                                size = Size(thumbWidth, thumbHeight),
                                cornerRadius = CornerRadius(thumbWidth, thumbWidth)
                            )
                        }
                    }
                    .testTag("map-stop-sheet-list"),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                itemsIndexed(services, key = { _, service -> service.route.id }) { idx, service ->
                    val route = service.route
                    val isVinBus = route.isVinBus()
                    Surface(
                        onClick = { onRouteClick(route.id) },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Spacing.minTouchTarget)
                            .testTag("map-stop-route-${route.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RouteBadgePill(
                                label = route.routeNo,
                                showBusIcon = false,
                                usePrimaryContainer = isVinBus,
                                useTertiary = !isVinBus && idx % 3 == 1,
                                useSecondary = !isVinBus && idx % 3 == 2
                            )
                            Text(
                                text = route.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatFareCompact(route.fareVnd),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        if (onFindRoute != null) {
            Button(
                onClick = onFindRoute,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Spacing.minTouchTarget)
                    .testTag("map-find-route-cta")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Directions,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = Spacing.xs)
                        .size(20.dp)
                )
                Text("Chỉ đường")
            }
        }
    }
}
