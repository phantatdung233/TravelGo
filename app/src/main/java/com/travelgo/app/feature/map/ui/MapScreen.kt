package com.travelgo.app.feature.map.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppErrorBanner
import com.travelgo.app.core.designsystem.map.MapBusMarker
import com.travelgo.app.core.designsystem.map.MapMarker
import com.travelgo.app.core.designsystem.map.MapMode
import com.travelgo.app.core.designsystem.map.MapPolyline
import com.travelgo.app.core.designsystem.map.MapViewport
import com.travelgo.app.core.designsystem.map.TravelGoMap
import com.travelgo.app.core.designsystem.map.TravelGoMapCallbacks
import com.travelgo.app.core.designsystem.map.TravelGoMapCamera
import com.travelgo.app.core.designsystem.map.TravelGoMapContent
import com.travelgo.app.core.designsystem.map.TravelGoMapNetwork
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState

const val LOCATION_PERMISSION_MESSAGE = "Chưa bật vị trí"

@Composable
fun MapScreen(
    state: MapUiState,
    onTap: (LatLng) -> Unit = {},
    onRetryTiles: () -> Unit = {},
    onTileError: (Boolean) -> Unit = {},
    onOpenSettings: (() -> Unit)? = null,
    stationPoints: List<LatLng> = emptyList(),
    polylines: List<MapPolyline> = emptyList(),
    styledMarkers: List<MapMarker> = emptyList(),
    busMarkers: List<MapBusMarker> = emptyList(),
    cameraPoints: List<LatLng> = emptyList(),
    selectedStation: Int = -1,
    onMarker: (Int) -> Unit = {},
    onCenterChanged: ((LatLng) -> Unit)? = null,
    onViewportChanged: ((MapViewport) -> Unit)? = null,
    onLocateClick: () -> Unit = {},
    topOverlay: (@Composable () -> Unit)? = null,
    mapContent: (@Composable (Modifier, Int) -> Unit)? = null
) {
    var locationRequest by rememberSaveable { mutableIntStateOf(0) }
    var retryRequest by rememberSaveable { mutableIntStateOf(0) }
    val description = when (state.status) {
        MapStatus.Loading -> "Đang lấy vị trí"
        MapStatus.Empty -> "Bản đồ TP.HCM"
        MapStatus.Error -> "Bản đồ cần quyền vị trí hoặc kết nối"
        MapStatus.Success -> "Bản đồ sẵn sàng"
    }
    Box(
        Modifier
            .fillMaxSize()
            .testTag("map-screen")
            .semantics { stateDescription = description }
    ) {
        if (mapContent != null) {
            mapContent(Modifier.fillMaxSize(), locationRequest)
        } else {
            TravelGoMap(
                content = TravelGoMapContent(
                    points = stationPoints,
                    polylines = polylines,
                    styledMarkers = styledMarkers,
                    busMarkers = busMarkers,
                    myLocation = state.myLocation,
                    highlightedIndex = selectedStation
                ),
                camera = TravelGoMapCamera(
                    mode = MapMode.Full,
                    cameraPoints = cameraPoints,
                    locationRequest = locationRequest
                ),
                network = TravelGoMapNetwork(
                    offline = !state.online,
                    retryTrigger = retryRequest
                ),
                callbacks = TravelGoMapCallbacks(
                    onTap = onTap,
                    onTileError = onTileError,
                    onPointClick = { if (it in stationPoints.indices) onMarker(it) },
                    onCenterChanged = onCenterChanged,
                    onViewportChanged = onViewportChanged
                ),
                modifier = Modifier.fillMaxSize()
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
            if (topOverlay != null) {
                topOverlay()
            }
            if (state.locating) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Spacing.xxs)
                        .testTag("map-gps-loading")
                )
            }
            if (state.permission != LocationPermissionState.Granted && onOpenSettings != null) {
                AppErrorBanner(
                    icon = Icons.Outlined.LocationOff,
                    message = LOCATION_PERMISSION_MESSAGE,
                    actionLabel = "Mở cài đặt",
                    onAction = onOpenSettings,
                    modifier = Modifier.testTag("map-permission-banner")
                )
            }
            if (!state.online || state.tileError) {
                AppCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map-offline-banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Không tải được nền bản đồ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                retryRequest++
                                onRetryTiles()
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = Spacing.md, vertical = 0.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Text(
                                text = "Thử lại",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            if (state.locationUnavailable) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        "Chưa lấy được vị trí. Hãy bật dịch vụ vị trí hoặc tìm tên trạm.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(Spacing.sm)
                    )
                }
            }
            Surface(
                onClick = {
                    if (state.myLocation != null) {
                        locationRequest++
                        onLocateClick()
                    }
                },
                enabled = state.myLocation != null,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.End)
                    .size(Spacing.minTouchTarget)
                    .alpha(if (state.myLocation == null) 0.5f else 1f)
                    .semantics { if (state.myLocation == null) disabled() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = "Về vị trí của tôi",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
