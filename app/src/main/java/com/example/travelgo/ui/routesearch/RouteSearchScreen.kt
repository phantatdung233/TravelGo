package com.example.travelgo.ui.routesearch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TripOrigin
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.LocationPermissionState
import com.example.travelgo.domain.OverlayLineKind
import com.example.travelgo.domain.OverlayMarkerKind
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.PlanOverlay
import com.example.travelgo.domain.PlanTimelineMapper
import com.example.travelgo.domain.RankingMode
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.components.MapLineRole
import com.example.travelgo.ui.components.MapMarker
import com.example.travelgo.ui.components.MapMarkerRole
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.MapPolyline
import com.example.travelgo.ui.components.PlacePickerSheet
import com.example.travelgo.ui.components.PlanCard
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.placesearch.PlaceSearchSheet
import com.example.travelgo.ui.placesearch.PlaceSearchUiState
import com.example.travelgo.ui.theme.Spacing
import kotlinx.coroutines.launch

private val DEFAULT_HCMC_CENTER = LatLng(10.7769, 106.7009)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteSearchScreen(
    state: RouteSearchUiState,
    onOriginSelected: (PlacePoint) -> Unit,
    onDestinationSelected: (PlacePoint) -> Unit,
    onPickCurrentLocation: (PointSlot) -> Unit,
    onSwapPoints: () -> Unit,
    onRankingModeSelected: (RankingMode) -> Unit,
    onSelectPlan: (Int) -> Unit,
    onSearch: () -> Unit,
    onCancelSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearLocationNotice: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPlanDetail: (Int) -> Unit = {},
    onClosePlanDetail: () -> Unit = {},
    onRequestLocationPermission: (() -> Unit)? = null,
    placeSearchState: PlaceSearchUiState = PlaceSearchUiState(),
    onPlaceSearchQueryChange: (String) -> Unit = {},
    onPlaceSearchSubmit: () -> Unit = {},
    onPlaceSearchCancel: () -> Unit = {},
    onPlaceSearchReset: () -> Unit = {},
    planMapContent: (@Composable (PlanOverlay, Modifier) -> Unit)? = null,
    mapPinContent: @Composable (
        center: LatLng,
        onCenterChanged: (LatLng) -> Unit,
        modifier: Modifier
    ) -> Unit = { center, onChanged, mapModifier ->
        TravelGoMap(
            myLocation = state.currentLocation,
            mode = MapMode.Full,
            initialCenter = center,
            initialZoom = 15.0,
            onCenterChanged = onChanged,
            modifier = mapModifier
        )
    }
) {
    var activePickerSlot by rememberSaveable { mutableStateOf<PointSlot?>(null) }
    var addressSearchSlot by rememberSaveable { mutableStateOf<PointSlot?>(null) }
    var mapPinSlot by rememberSaveable { mutableStateOf<PointSlot?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val showPlanMap = state.origin != null ||
        state.destination != null ||
        state.status is RouteSearchStatus.Ready
    val headerKeys = buildList {
        add("endpoints")
        add("actions")
        if (state.status is RouteSearchStatus.Resolving) add("loading")
        if (state.locationNotice != null) add("location-notice")
        add("ranking")
        if (showPlanMap) add("plan-map")
    }
    val planMapItemIndex = headerKeys.indexOf("plan-map")

    val currentMapPinSlot = mapPinSlot
    if (currentMapPinSlot != null) {
        val currentPoint = when (currentMapPinSlot) {
            PointSlot.ORIGIN -> state.origin
            PointSlot.DESTINATION -> state.destination
        }
        val initialCenter = currentPoint?.let { LatLng(it.lat, it.lng) }
            ?: state.currentLocation
            ?: DEFAULT_HCMC_CENTER
        MapPinPickerScreen(
            title = if (currentMapPinSlot == PointSlot.ORIGIN) {
                "Chọn điểm đi trên bản đồ"
            } else {
                "Chọn điểm đến trên bản đồ"
            },
            initialCenter = initialCenter,
            myLocation = state.currentLocation,
            onConfirm = { picked ->
                when (currentMapPinSlot) {
                    PointSlot.ORIGIN -> onOriginSelected(picked)
                    PointSlot.DESTINATION -> onDestinationSelected(picked)
                }
                mapPinSlot = null
            },
            onBack = { mapPinSlot = null },
            mapContent = mapPinContent
        )
        return
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text("Tìm đường", style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại"
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .testTag("route-search-list"),
            contentPadding = PaddingValues(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            item(key = "endpoints") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        PlacePointField(
                            label = "Điểm đi",
                            placeholder = "Chọn điểm đi",
                            point = state.origin,
                            onClick = {
                                onClosePlanDetail()
                                activePickerSlot = PointSlot.ORIGIN
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("route-search-origin-field")
                        )
                        PlacePointField(
                            label = "Điểm đến",
                            placeholder = "Chọn điểm đến",
                            point = state.destination,
                            onClick = {
                                onClosePlanDetail()
                                activePickerSlot = PointSlot.DESTINATION
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("route-search-destination-field")
                        )
                    }
                    IconButton(
                        onClick = onSwapPoints,
                        modifier = Modifier
                            .sizeIn(
                                minWidth = Spacing.minTouchTarget,
                                minHeight = Spacing.minTouchTarget
                            )
                            .testTag("route-search-swap")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapVert,
                            contentDescription = "Đảo điểm",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            onSearch()
                        },
                        enabled = state.canSearch,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = Spacing.minTouchTarget)
                            .testTag("route-search-submit")
                    ) {
                        Text("Tìm")
                    }
                    if (state.status is RouteSearchStatus.Resolving) {
                        TextButton(
                            onClick = onCancelSearch,
                            modifier = Modifier
                                .heightIn(min = Spacing.minTouchTarget)
                                .testTag("route-search-cancel")
                        ) {
                            Text("Huỷ")
                        }
                    }
                }
            }

            if (state.status is RouteSearchStatus.Resolving) {
                item(key = "loading") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(Spacing.xxs)
                                .testTag("route-search-loading")
                        )
                        Text(
                            text = "Đang tìm phương án...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            state.locationNotice?.let { notice ->
                item(key = "location-notice") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(
                                onClick = onClearLocationNotice,
                                modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                            ) {
                                Text("Đóng")
                            }
                        }
                    }
                }
            }

            item(key = "ranking") {
                val options = listOf(
                    RankingMode.FEWEST_TRANSFERS to "Ưu tiên ít chuyển tuyến",
                    RankingMode.FASTEST to "Ưu tiên nhanh"
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("route-search-ranking")
                ) {
                    options.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = state.rankingMode == mode,
                            onClick = { onRankingModeSelected(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = options.size
                            ),
                            modifier = Modifier
                                .heightIn(min = Spacing.minTouchTarget)
                                .testTag(
                                    if (mode == RankingMode.FEWEST_TRANSFERS) {
                                        "ranking-fewest-transfers"
                                    } else {
                                        "ranking-fastest"
                                    }
                                )
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            if (showPlanMap) {
                item(key = "plan-map") {
                    PlanOverlayCard(
                        overlay = state.selectedPlanOverlay,
                        myLocation = state.currentLocation,
                        isLoading = state.status is RouteSearchStatus.Resolving,
                        planMapContent = planMapContent
                    )
                }
            }

            when (val status = state.status) {
                RouteSearchStatus.Idle -> {
                    item(key = "idle-hint") {
                        Text(
                            text = if (state.origin == null || state.destination == null) {
                                "Chọn điểm đi và điểm đến để xem tối đa 3 phương án xe buýt."
                            } else {
                                "Chạm \"Tìm\" để tính phương án trên mạng tuyến nền."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = Spacing.xs)
                        )
                    }
                }

                RouteSearchStatus.Resolving -> Unit

                is RouteSearchStatus.LocationPermissionDenied -> {
                    item(key = "error-location") {
                        val showRetryPermission =
                            status.permissionState == LocationPermissionState.Denied &&
                                onRequestLocationPermission != null
                        StatusMessageCard(
                            message = "Chưa có quyền vị trí. Chọn điểm đi bằng cách chạm bản đồ, chọn trạm, hoặc chọn địa điểm yêu thích.",
                            isError = true,
                            actionLabel = "Mở cài đặt",
                            onAction = onOpenSettings,
                            secondaryActionLabel = if (showRetryPermission) "Cấp quyền" else null,
                            onSecondaryAction = onRequestLocationPermission,
                            modifier = Modifier.testTag("route-search-error-location")
                        )
                    }
                }

                RouteSearchStatus.NoRoute -> {
                    item(key = "empty-no-route") {
                        StatusMessageCard(
                            message = "Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến.",
                            isError = false,
                            modifier = Modifier.testTag("route-search-empty-no-route")
                        )
                    }
                }

                RouteSearchStatus.OriginTooFar -> {
                    item(key = "error-origin-too-far") {
                        StatusMessageCard(
                            message = "Điểm đi cách trạm gần nhất hơn 800 m trên mạng tuyến nền.",
                            isError = true,
                            actionLabel = "Chọn lại",
                            onAction = { activePickerSlot = PointSlot.ORIGIN },
                            modifier = Modifier.testTag("route-search-error-origin-too-far")
                        )
                    }
                }

                RouteSearchStatus.DestinationTooFar -> {
                    item(key = "error-destination-too-far") {
                        StatusMessageCard(
                            message = "Điểm đến cách trạm gần nhất hơn 800 m trên mạng tuyến nền.",
                            isError = true,
                            actionLabel = "Chọn lại",
                            onAction = { activePickerSlot = PointSlot.DESTINATION },
                            modifier = Modifier.testTag("route-search-error-destination-too-far")
                        )
                    }
                }

                RouteSearchStatus.WalkUnavailable -> {
                    item(key = "error-walk-unavailable") {
                        StatusMessageCard(
                            message = "Chưa tính được đường đi bộ. Kiểm tra kết nối rồi thử lại.",
                            isError = true,
                            actionLabel = "Thử lại",
                            onAction = onSearch,
                            modifier = Modifier.testTag("route-search-error-walk-unavailable")
                        )
                    }
                }

                RouteSearchStatus.DataUnavailable -> {
                    item(key = "error-data-unavailable") {
                        StatusMessageCard(
                            message = "Không tải được dữ liệu tuyến và trạm.",
                            isError = true,
                            actionLabel = "Thử lại",
                            onAction = onSearch,
                            modifier = Modifier.testTag("route-search-error-data-unavailable")
                        )
                    }
                }

                is RouteSearchStatus.Ready -> {
                    itemsIndexed(status.plans) { index, plan ->
                        PlanCard(
                            plan = plan,
                            routeNumbersById = state.routeNumbersById,
                            selected = index == status.selectedIndex,
                            onClick = { onSelectPlan(index) },
                            onViewDetail = {
                                activePickerSlot = null
                                onOpenPlanDetail(index)
                            },
                            detailButtonTag = "plan-card-detail-$index",
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("plan-card-$index")
                        )
                    }
                }
            }
        }
    }

    val pickerSlot = activePickerSlot
    if (pickerSlot != null) {
        PlacePickerSheet(
            title = if (pickerSlot == PointSlot.ORIGIN) "Chọn điểm đi" else "Chọn điểm đến",
            favorites = state.favorites,
            stations = state.stations,
            currentLocation = state.currentLocation,
            onPick = { picked ->
                when (pickerSlot) {
                    PointSlot.ORIGIN -> onOriginSelected(picked)
                    PointSlot.DESTINATION -> onDestinationSelected(picked)
                }
                activePickerSlot = null
            },
            onDismiss = { activePickerSlot = null },
            onPickOnMap = {
                activePickerSlot = null
                mapPinSlot = pickerSlot
            },
            onPickCurrentLocation = {
                activePickerSlot = null
                onPickCurrentLocation(pickerSlot)
            },
            onSearchAddress = {
                activePickerSlot = null
                onPlaceSearchReset()
                addressSearchSlot = pickerSlot
            }
        )
    } else if (addressSearchSlot != null) {
        val targetSlot = addressSearchSlot!!
        PlaceSearchSheet(
            state = placeSearchState,
            onQueryChange = onPlaceSearchQueryChange,
            onSearch = onPlaceSearchSubmit,
            onCancel = onPlaceSearchCancel,
            onSelect = { picked ->
                when (targetSlot) {
                    PointSlot.ORIGIN -> onOriginSelected(picked)
                    PointSlot.DESTINATION -> onDestinationSelected(picked)
                }
                addressSearchSlot = null
            },
            onDismiss = { addressSearchSlot = null }
        )
    } else if (state.isPlanDetailOpen && state.selectedPlanTimeline != null) {
        PlanDetailSheet(
            timeline = state.selectedPlanTimeline,
            onDismiss = onClosePlanDetail,
            onShowOnMap = {
                onClosePlanDetail()
                if (planMapItemIndex >= 0) {
                    scope.launch {
                        listState.animateScrollToItem(planMapItemIndex)
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanOverlayCard(
    overlay: PlanOverlay,
    myLocation: LatLng?,
    isLoading: Boolean,
    planMapContent: (@Composable (PlanOverlay, Modifier) -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("route-search-plan-map"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val mapModifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
            if (isLoading) {
                Box(
                    modifier = mapModifier
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .testTag("route-search-plan-map-loading"),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Spacing.xxs)
                    )
                }
            } else if (planMapContent != null) {
                planMapContent(overlay, mapModifier)
            } else {
                val mapPolylines = overlay.polylines.map { line ->
                    when (line.kind) {
                        OverlayLineKind.WALK -> MapPolyline(
                            points = line.points,
                            role = MapLineRole.Walking,
                            dashed = true
                        )
                        OverlayLineKind.BUS_SOLID -> MapPolyline(
                            points = line.points,
                            role = MapLineRole.Primary,
                            dashed = false
                        )
                        OverlayLineKind.BUS_ILLUSTRATIVE -> MapPolyline(
                            points = line.points,
                            role = MapLineRole.Illustrative,
                            dashed = true
                        )
                    }
                }
                val mapMarkers = overlay.markers.map { marker ->
                    MapMarker(
                        point = marker.point,
                        role = when (marker.kind) {
                            OverlayMarkerKind.ORIGIN -> MapMarkerRole.Secondary
                            OverlayMarkerKind.BOARD -> MapMarkerRole.Primary
                            OverlayMarkerKind.TRANSFER -> MapMarkerRole.Tertiary
                            OverlayMarkerKind.ALIGHT -> MapMarkerRole.Error
                            OverlayMarkerKind.DESTINATION -> MapMarkerRole.Neutral
                        },
                        label = marker.label
                    )
                }
                TravelGoMap(
                    polylines = mapPolylines,
                    styledMarkers = mapMarkers,
                    cameraPoints = overlay.cameraPoints,
                    myLocation = myLocation,
                    mode = MapMode.Preview,
                    modifier = mapModifier
                )
            }
            if (overlay.polylines.isNotEmpty() && !isLoading) {
                val hasTransfer = overlay.markers.any { it.kind == OverlayMarkerKind.TRANSFER }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    MapLegendItem(MaterialTheme.colorScheme.secondary, "Điểm đi")
                    MapLegendItem(MaterialTheme.colorScheme.primary, "Xe buýt / Trạm lên")
                    MapLegendItem(MaterialTheme.colorScheme.tertiary, "Đi bộ (nét đứt)")
                    if (hasTransfer) {
                        MapLegendItem(MaterialTheme.colorScheme.tertiary, "Chuyển tuyến")
                    }
                    MapLegendItem(MaterialTheme.colorScheme.error, "Trạm xuống")
                    MapLegendItem(MaterialTheme.colorScheme.onSurface, "Điểm đến")
                }
            }
            if (overlay.hasIllustrativeSegments) {
                Text(
                    text = PlanTimelineMapper.ILLUSTRATIVE_CAPTION,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                        .testTag("route-search-map-illustrative-caption")
                )
            }
        }
    }
}

@Composable
private fun MapLegendItem(color: Color, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(Spacing.xs),
            shape = CircleShape,
            color = color
        ) {}
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PlacePointField(
    label: String,
    placeholder: String,
    point: PlacePoint?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon: ImageVector = when (point?.source) {
        PlaceSource.CurrentLocation -> Icons.Outlined.MyLocation
        PlaceSource.MapPin -> Icons.Outlined.LocationOn
        PlaceSource.Station -> Icons.Outlined.DirectionsBus
        PlaceSource.Favorite -> Icons.Outlined.Bookmark
        PlaceSource.Address -> Icons.Outlined.Search
        null -> Icons.Outlined.TripOrigin
    }
    OutlinedTextField(
        value = point?.name.orEmpty(),
        onValueChange = {},
        readOnly = true,
        enabled = false,
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(imageVector = icon, contentDescription = null) },
        colors = OutlinedTextFieldDefaults.colors(
            disabledTextColor = MaterialTheme.colorScheme.onSurface,
            disabledBorderColor = MaterialTheme.colorScheme.outline,
            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledLeadingIconColor = MaterialTheme.colorScheme.primary,
            disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = modifier
            .heightIn(min = Spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusMessageCard(
    message: String,
    isError: Boolean,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val textColor = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = textColor
            )
            if (actionLabel != null || secondaryActionLabel != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    if (secondaryActionLabel != null && onSecondaryAction != null) {
                        OutlinedButton(
                            onClick = onSecondaryAction,
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                        ) {
                            Text(secondaryActionLabel)
                        }
                    }
                    if (actionLabel != null && onAction != null) {
                        OutlinedButton(
                            onClick = onAction,
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                        ) {
                            Text(actionLabel)
                        }
                    }
                }
            }
        }
    }
}
