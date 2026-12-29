package com.example.travelgo.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.LocationPermissionState
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.StitchCard
import com.example.travelgo.ui.components.StitchErrorBanner
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.theme.Spacing

const val LOCATION_PERMISSION_MESSAGE = "Chưa bật vị trí"

@Composable
fun MapScreen(
    state: MapUiState,
    onTap: (LatLng) -> Unit = {},
    onRetryTiles: () -> Unit = {},
    onTileError: (Boolean) -> Unit = {},
    onOpenSettings: (() -> Unit)? = null,
    stationPoints: List<LatLng> = emptyList(),
    selectedStation: Int = -1,
    onMarker: (Int) -> Unit = {},
    topOverlay: (@Composable () -> Unit)? = null,
    mapContent: @Composable (Modifier, Int) -> Unit = { modifier, request ->
        TravelGoMap(
            points = stationPoints + listOfNotNull(state.selectedPoint),
            cameraPoints = listOfNotNull(state.selectedPoint),
            highlightedIndex = selectedStation,
            onPointClick = { if (it in stationPoints.indices) onMarker(it) },
            myLocation = state.myLocation,
            mode = MapMode.Full,
            onTap = onTap,
            modifier = modifier,
            offline = !state.online || state.tileError,
            locationRequest = request,
            onTileError = onTileError
        )
    }
) {
    var locationRequest by rememberSaveable { mutableIntStateOf(0) }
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
        mapContent(Modifier.fillMaxSize(), locationRequest)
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
                StitchErrorBanner(
                    icon = Icons.Outlined.LocationOff,
                    message = LOCATION_PERMISSION_MESSAGE,
                    actionLabel = "Mở cài đặt",
                    onAction = onOpenSettings,
                    modifier = Modifier.testTag("map-permission-banner")
                )
            }
            if (!state.online || state.tileError) {
                StitchCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map-offline-banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            text = "Không tải được nền bản đồ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = onRetryTiles,
                            shape = CircleShape,
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                        ) {
                            Text("Thử lại")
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
                        "Chưa lấy được vị trí. Bật dịch vụ vị trí hoặc chạm bản đồ để chọn điểm.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(Spacing.sm)
                    )
                }
            }
        }
        FloatingActionButton(
            onClick = { if (state.myLocation != null) locationRequest++ },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = Spacing.md, bottom = Spacing.md)
                .alpha(if (state.myLocation == null) 0.5f else 1f)
                .semantics { if (state.myLocation == null) disabled() }
        ) {
            Icon(Icons.Default.MyLocation, contentDescription = "Về vị trí của tôi")
        }
    }
}
