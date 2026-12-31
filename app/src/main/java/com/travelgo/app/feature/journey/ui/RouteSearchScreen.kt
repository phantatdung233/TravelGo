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
import androidx.compose.foundation.lazy.LazyListScope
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

data class RouteSearchActions(
    val onOriginSelected: (PlacePoint) -> Unit = {},
    val onDestinationSelected: (PlacePoint) -> Unit = {},
    val onPickCurrentLocation: (PointSlot) -> Unit = {},
    val onSwapPoints: () -> Unit = {},
    val onMaxRoutesSelected: (Int) -> Unit = {},
    val onSelectPlan: (Int) -> Unit = {},
    val onSearch: () -> Unit = {},
    val onCancelSearch: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onClearLocationNotice: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onOpenHistory: () -> Unit = {},
    val onOpenPlanDetail: (Int) -> Unit = onSelectPlan,
    val onClosePlanDetail: () -> Unit = {},
    val onOpenPlanOnMap: ((MapFocusOverlay) -> Unit)? = null,
    val onRequestLocationPermission: (() -> Unit)? = null,
    val onOpenAddressSearch: ((PointSlot) -> Unit)? = null
)

@Composable
fun RouteSearchScreen(
    state: RouteSearchUiState,
    actions: RouteSearchActions = RouteSearchActions(),
    modifier: Modifier = Modifier,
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
        BackHandler(onBack = actions.onClosePlanDetail)
        PlanMapDetailScreen(
            timeline = state.selectedPlanTimeline,
            overlay = state.selectedPlanOverlay,
            myLocation = state.currentLocation,
            onBack = actions.onClosePlanDetail,
            onOpenOnMap = actions.onOpenPlanOnMap,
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
            onBack = actions.onBack,
            actions = {
                IconButton(
                    onClick = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        actions.onOpenHistory()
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
                        actions.onClosePlanDetail()
                        activePickerSlot = PointSlot.ORIGIN
                    },
                    onDestinationClick = {
                        actions.onClosePlanDetail()
                        activePickerSlot = PointSlot.DESTINATION
                    },
                    onSwapPoints = actions.onSwapPoints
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
                    onMaxRoutesSelected = actions.onMaxRoutesSelected
                )
            }

            item(key = "actions") {
                SearchActionRow(
                    canSearch = state.canSearch,
                    resolving = state.status is RouteSearchStatus.Resolving,
                    onSearch = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        actions.onSearch()
                    },
                    onCancelSearch = actions.onCancelSearch
                )
            }

            state.locationNotice?.let { notice ->
                item(key = "location-notice") {
                    LocationNoticeCard(
                        notice = notice,
                        onDismiss = actions.onClearLocationNotice
                    )
                }
            }

            routeSearchStatusItems(
                state = state,
                actions = actions,
                onOpenPicker = { activePickerSlot = it }
            )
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
                    PointSlot.ORIGIN -> actions.onOriginSelected(picked)
                    PointSlot.DESTINATION -> actions.onDestinationSelected(picked)
                }
                activePickerSlot = null
            },
            onDismiss = { activePickerSlot = null },
            onPickCurrentLocation = {
                activePickerSlot = null
                actions.onPickCurrentLocation(pickerSlot)
            },
            onSearchAddress = if (addressSearchContent != null || actions.onOpenAddressSearch != null) {
                {
                    val targetSlot = pickerSlot
                    activePickerSlot = null
                    actions.onOpenAddressSearch?.invoke(targetSlot)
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
                    PointSlot.ORIGIN -> actions.onOriginSelected(picked)
                    PointSlot.DESTINATION -> actions.onDestinationSelected(picked)
                }
                addressSearchSlot = null
            },
            { addressSearchSlot = null }
        )
    }
}

@Composable
private fun SearchActionRow(
    canSearch: Boolean,
    resolving: Boolean,
    onSearch: () -> Unit,
    onCancelSearch: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onSearch,
            enabled = canSearch,
            shape = CircleShape,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = Spacing.minTouchTarget)
                .testTag("route-search-submit")
        ) {
            Text("Tìm")
        }
        if (resolving) {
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

@Composable
private fun LocationNoticeCard(
    notice: String,
    onDismiss: () -> Unit
) {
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
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
            ) {
                Text("Đóng")
            }
        }
    }
}

private fun LazyListScope.routeSearchStatusItems(
    state: RouteSearchUiState,
    actions: RouteSearchActions,
    onOpenPicker: (PointSlot) -> Unit
) {
    when (val status = state.status) {
        RouteSearchStatus.Idle -> Unit

        RouteSearchStatus.Resolving -> {
            item(key = "loading") { RouteLoadingSection() }
        }

        is RouteSearchStatus.LocationPermissionDenied -> {
            item(key = "error-location") {
                val showRetryPermission =
                    status.permissionState == LocationPermissionState.Denied &&
                        actions.onRequestLocationPermission != null
                RouteStatusCard(
                    icon = Icons.Outlined.LocationOff,
                    title = "Chưa có quyền vị trí",
                    message = "Chọn điểm đi từ trạm đã lưu hoặc tìm địa chỉ.",
                    primaryActionLabel = "Mở cài đặt",
                    onPrimaryAction = actions.onOpenSettings,
                    secondaryActionLabel = if (showRetryPermission) "Cấp quyền" else null,
                    onSecondaryAction = actions.onRequestLocationPermission,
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
                    onPrimaryAction = { onOpenPicker(PointSlot.DESTINATION) },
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
                    onPrimaryAction = { onOpenPicker(PointSlot.ORIGIN) },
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
                    onPrimaryAction = { onOpenPicker(PointSlot.DESTINATION) },
                    modifier = Modifier.testTag("route-search-error-destination-too-far")
                )
            }
        }

        RouteSearchStatus.WalkUnavailable -> {
            item(key = "error-walk-unavailable") {
                WalkUnavailableCard(onRetry = actions.onSearch)
            }
        }

        RouteSearchStatus.DataUnavailable -> {
            item(key = "error-data-unavailable") {
                RouteStatusCard(
                    icon = Icons.Outlined.CloudOff,
                    title = "Không tải được dữ liệu",
                    message = "Không tải được dữ liệu tuyến và trạm.",
                    primaryActionLabel = "Thử lại",
                    onPrimaryAction = actions.onSearch,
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
                        actions.onSelectPlan(index)
                        actions.onOpenPlanDetail(index)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan-card-$index")
                )
            }
        }
    }
}
