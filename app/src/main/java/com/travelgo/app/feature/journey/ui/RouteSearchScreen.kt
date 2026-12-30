package com.travelgo.app.feature.journey.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppSubHeader
import com.travelgo.app.core.designsystem.components.PlacePickerSheet
import com.travelgo.app.core.designsystem.map.MapMode
import com.travelgo.app.core.designsystem.map.MapPinPickerScreen
import com.travelgo.app.core.designsystem.map.TravelGoMap
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.HCMC_CENTER
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.feature.journey.domain.PlanOverlay
import com.travelgo.app.feature.journey.domain.RankingMode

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
    onOpenAddressSearch: ((PointSlot) -> Unit)? = null,
    addressSearchContent: (@Composable (
        slot: PointSlot,
        near: LatLng?,
        onSelect: (PlacePoint) -> Unit,
        onDismiss: () -> Unit
    ) -> Unit)? = null,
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
            ?: HCMC_CENTER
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
        AppSubHeader(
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
                EndpointSelectionCard(
                    origin = state.origin,
                    destination = state.destination,
                    onOriginClick = {
                        onClosePlanDetail()
                        activePickerSlot = PointSlot.ORIGIN
                    },
                    onDestinationClick = {
                        onClosePlanDetail()
                        activePickerSlot = PointSlot.DESTINATION
                    },
                    onSwapPoints = onSwapPoints
                )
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
                    AppCard(modifier = Modifier.fillMaxWidth()) {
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
                RankingModeSelector(
                    rankingMode = state.rankingMode,
                    onRankingModeSelected = onRankingModeSelected
                )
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
                        RouteLoadingSection()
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
                        WalkUnavailableCard(onRetry = onSearch)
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
            onSearchAddress = if (addressSearchContent != null || onOpenAddressSearch != null) {
                {
                    val targetSlot = pickerSlot
                    activePickerSlot = null
                    onOpenAddressSearch?.invoke(targetSlot)
                    if (addressSearchContent != null) {
                        addressSearchSlot = targetSlot
                    }
                }
            } else {
                null
            }
        )
    } else if (addressSearchSlot != null && addressSearchContent != null) {
        val targetSlot = addressSearchSlot!!
        addressSearchContent(
            targetSlot,
            state.currentLocation,
            { picked ->
                when (targetSlot) {
                    PointSlot.ORIGIN -> onOriginSelected(picked)
                    PointSlot.DESTINATION -> onDestinationSelected(picked)
                }
                addressSearchSlot = null
            },
            { addressSearchSlot = null }
        )
    }
}
