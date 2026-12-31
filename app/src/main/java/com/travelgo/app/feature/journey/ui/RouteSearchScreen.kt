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
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.History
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
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.feature.journey.domain.PlanOverlay

@Composable
fun RouteSearchScreen(
    state: RouteSearchUiState,
    onOriginSelected: (PlacePoint) -> Unit,
    onDestinationSelected: (PlacePoint) -> Unit,
    onPickCurrentLocation: (PointSlot) -> Unit,
    onSwapPoints: () -> Unit,
    onMaxRoutesSelected: (Int) -> Unit = {},
    onSelectPlan: (Int) -> Unit,
    onSearch: () -> Unit,
    onCancelSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearLocationNotice: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenHistory: () -> Unit = {},
    onOpenPlanDetail: (Int) -> Unit = onSelectPlan,
    onClosePlanDetail: () -> Unit = {},
    onOpenPlanOnMap: ((MapFocusOverlay) -> Unit)? = null,
    onRequestLocationPermission: (() -> Unit)? = null,
    onOpenAddressSearch: ((PointSlot) -> Unit)? = null,
    addressSearchContent: (@Composable (
        slot: PointSlot,
        near: LatLng?,
        onSelect: (PlacePoint) -> Unit,
        onDismiss: () -> Unit
    ) -> Unit)? = null,
    planMapContent: (@Composable (PlanOverlay, Modifier) -> Unit)? = null
) {
    var activePickerSlot by rememberSaveable { mutableStateOf<PointSlot?>(null) }
    var addressSearchSlot by rememberSaveable { mutableStateOf<PointSlot?>(null) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    if (state.isPlanDetailOpen && state.selectedPlanTimeline != null) {
        BackHandler(onBack = onClosePlanDetail)
        PlanMapDetailScreen(
            timeline = state.selectedPlanTimeline,
            overlay = state.selectedPlanOverlay,
            myLocation = state.currentLocation,
            onBack = onClosePlanDetail,
            onOpenOnMap = onOpenPlanOnMap,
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
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        onOpenHistory()
                    },
                    modifier = Modifier.testTag("route-search-history")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = "Lịch sử tìm đường",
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
            item(key = "max-routes") {
                MaxRoutesSelector(
                    maxRoutes = state.maxRoutes,
                    onMaxRoutesSelected = onMaxRoutesSelected
                )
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

            when (val status = state.status) {
                RouteSearchStatus.Idle -> Unit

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
                            message = "Chọn điểm đi từ trạm đã lưu hoặc tìm địa chỉ.",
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
            savedStops = state.savedStops,
            currentLocation = state.currentLocation,
            onPick = { picked ->
                when (pickerSlot) {
                    PointSlot.ORIGIN -> onOriginSelected(picked)
                    PointSlot.DESTINATION -> onDestinationSelected(picked)
                }
                activePickerSlot = null
            },
            onDismiss = { activePickerSlot = null },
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
