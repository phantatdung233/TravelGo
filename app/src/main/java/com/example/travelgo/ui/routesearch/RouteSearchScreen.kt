package com.example.travelgo.ui.routesearch

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TripOrigin
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.LocationPermissionState
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlanOverlay
import com.example.travelgo.domain.RankingMode
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.PlacePickerSheet
import com.example.travelgo.ui.components.PlanCard
import com.example.travelgo.ui.components.StitchCard
import com.example.travelgo.ui.components.StitchSkeletonCard
import com.example.travelgo.ui.components.StitchSubHeader
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.placesearch.PlaceSearchSheet
import com.example.travelgo.ui.placesearch.PlaceSearchUiState
import com.example.travelgo.ui.theme.Spacing

private val DEFAULT_HCMC_CENTER = LatLng(10.7769, 106.7009)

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
    onOpenPlanDetail: (Int) -> Unit = onSelectPlan,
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
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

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
                "Chọn điểm đi"
            } else {
                "Chọn điểm đến"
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

    if (state.isPlanDetailOpen && state.selectedPlanTimeline != null) {
        BackHandler(onBack = onClosePlanDetail)
        PlanMapDetailScreen(
            timeline = state.selectedPlanTimeline,
            overlay = state.selectedPlanOverlay,
            myLocation = state.currentLocation,
            onBack = onClosePlanDetail,
            planMapContent = planMapContent
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        StitchSubHeader(
            title = "Tìm đường",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        if (state.canSearch) {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            onSearch()
                        }
                    },
                    enabled = state.canSearch,
                    modifier = Modifier.testTag("route-search-refresh")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Tìm lại",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            },
            bottomContent = {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            EndpointRow(
                                icon = Icons.Outlined.TripOrigin,
                                iconTint = MaterialTheme.colorScheme.primary,
                                placeholder = "Chọn điểm đi",
                                point = state.origin,
                                onClick = {
                                    onClosePlanDetail()
                                    activePickerSlot = PointSlot.ORIGIN
                                },
                                modifier = Modifier.testTag("route-search-origin-field")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            EndpointRow(
                                icon = Icons.Outlined.LocationOn,
                                iconTint = MaterialTheme.colorScheme.tertiary,
                                placeholder = "Chọn điểm đến",
                                point = state.destination,
                                onClick = {
                                    onClosePlanDetail()
                                    activePickerSlot = PointSlot.DESTINATION
                                },
                                modifier = Modifier.testTag("route-search-destination-field")
                            )
                        }
                        Surface(
                            onClick = onSwapPoints,
                            modifier = Modifier
                                .size(Spacing.minTouchTarget)
                                .testTag("route-search-swap"),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.SwapVert,
                                    contentDescription = "Đảo điểm"
                                )
                            }
                        }
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("route-search-list"),
            contentPadding = PaddingValues(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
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
                        shape = CircleShape,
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

            state.locationNotice?.let { notice ->
                item(key = "location-notice") {
                    StitchCard(modifier = Modifier.fillMaxWidth()) {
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
                    Triple(RankingMode.FEWEST_TRANSFERS, "Ít chuyển", "ranking-fewest-transfers"),
                    Triple(RankingMode.FASTEST, "Nhanh nhất", "ranking-fastest"),
                    Triple(RankingMode.LEAST_WALKING, "Đi bộ ít", "ranking-least-walking")
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("route-search-ranking"),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.xxs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        options.forEach { (mode, label, tag) ->
                            val isSelected = state.rankingMode == mode
                            Surface(
                                onClick = { onRankingModeSelected(mode) },
                                shape = CircleShape,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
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
                                    .testTag(tag)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = Spacing.xs)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (val status = state.status) {
                RouteSearchStatus.Idle -> {
                    item(key = "idle-hint") {
                        Text(
                            text = if (state.origin == null || state.destination == null) {
                                "Chọn điểm đi và điểm đến để xem các lộ trình xe buýt phù hợp."
                            } else {
                                "Chạm \"Tìm\" để tính phương án trên mạng tuyến nền."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = Spacing.xs)
                        )
                    }
                }

                RouteSearchStatus.Resolving -> {
                    item(key = "loading") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.testTag("route-search-loading")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Đang tìm lộ trình...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                            StitchSkeletonCard(includeLargeBlock = true)
                            StitchSkeletonCard(includeLargeBlock = true)
                        }
                    }
                }

                is RouteSearchStatus.LocationPermissionDenied -> {
                    item(key = "error-location") {
                        val showRetryPermission =
                            status.permissionState == LocationPermissionState.Denied &&
                                onRequestLocationPermission != null
                        RouteStatusCard(
                            icon = Icons.Outlined.LocationOff,
                            title = "Chưa có quyền vị trí",
                            message = "Chọn điểm đi bằng cách chạm bản đồ, chọn trạm hoặc địa điểm yêu thích.",
                            primaryActionLabel = "Mở cài đặt",
                            onPrimaryAction = onOpenSettings,
                            secondaryActionLabel = if (showRetryPermission) "Cấp quyền" else null,
                            onSecondaryAction = onRequestLocationPermission,
                            modifier = Modifier.testTag("route-search-error-location")
                        )
                    }
                }

                RouteSearchStatus.NoRoute -> {
                    item(key = "empty-no-route") {
                        RouteStatusCard(
                            icon = Icons.Outlined.Route,
                            title = "Không có lộ trình",
                            message = "Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến.",
                            primaryActionLabel = "Chọn điểm khác",
                            onPrimaryAction = { activePickerSlot = PointSlot.DESTINATION },
                            modifier = Modifier.testTag("route-search-empty-no-route")
                        )
                    }
                }

                RouteSearchStatus.OriginTooFar -> {
                    item(key = "error-origin-too-far") {
                        RouteStatusCard(
                            icon = Icons.Outlined.Route,
                            title = "Không có lộ trình",
                            message = "Điểm đi cách trạm gần nhất hơn 800 m trên mạng tuyến nền.",
                            primaryActionLabel = "Chọn điểm khác",
                            onPrimaryAction = { activePickerSlot = PointSlot.ORIGIN },
                            modifier = Modifier.testTag("route-search-error-origin-too-far")
                        )
                    }
                }

                RouteSearchStatus.DestinationTooFar -> {
                    item(key = "error-destination-too-far") {
                        RouteStatusCard(
                            icon = Icons.Outlined.Route,
                            title = "Không có lộ trình",
                            message = "Điểm đến cách trạm gần nhất hơn 800 m trên mạng tuyến nền.",
                            primaryActionLabel = "Chọn điểm khác",
                            onPrimaryAction = { activePickerSlot = PointSlot.DESTINATION },
                            modifier = Modifier.testTag("route-search-error-destination-too-far")
                        )
                    }
                }

                RouteSearchStatus.WalkUnavailable -> {
                    item(key = "error-walk-unavailable") {
                        StitchCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("route-search-error-walk-unavailable")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.md),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Chưa tính được đường đi bộ",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Kiểm tra kết nối mạng rồi thử lại.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onSearch,
                                    shape = CircleShape,
                                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                                ) {
                                    Text("Thử lại")
                                }
                            }
                        }
                    }
                }

                RouteSearchStatus.DataUnavailable -> {
                    item(key = "error-data-unavailable") {
                        RouteStatusCard(
                            icon = Icons.Outlined.CloudOff,
                            title = "Không tải được dữ liệu",
                            message = "Không tải được dữ liệu tuyến và trạm.",
                            primaryActionLabel = "Thử lại",
                            onPrimaryAction = onSearch,
                            modifier = Modifier.testTag("route-search-error-data-unavailable")
                        )
                    }
                }

                is RouteSearchStatus.Ready -> {
                    item(key = "results-header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Gợi ý lộ trình",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${status.plans.size} lộ trình phù hợp",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    itemsIndexed(status.plans) { index, plan ->
                        PlanCard(
                            plan = plan,
                            routeNumbersById = state.routeNumbersById,
                            selected = index == status.selectedIndex,
                            onClick = {
                                onSelectPlan(index)
                                onOpenPlanDetail(index)
                            },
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
    }
}

@Composable
private fun EndpointRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    placeholder: String,
    point: PlacePoint?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = point?.name ?: placeholder,
            style = MaterialTheme.typography.bodyLarge,
            color = if (point != null) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RouteStatusCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    StitchCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    OutlinedButton(
                        onClick = onSecondaryAction,
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                    ) {
                        Text(secondaryActionLabel)
                    }
                }
                if (primaryActionLabel != null && onPrimaryAction != null) {
                    FilledTonalButton(
                        onClick = onPrimaryAction,
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                    ) {
                        Text(primaryActionLabel)
                    }
                }
            }
        }
    }
}
