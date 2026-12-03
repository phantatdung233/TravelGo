package com.example.travelgo.ui.map

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.example.travelgo.domain.LocationPermissionState
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.theme.Spacing

const val LOCATION_PERMISSION_MESSAGE =
    "Chưa có quyền vị trí — chọn điểm bằng cách chạm bản đồ hoặc tìm theo tên"

@Composable
fun MapScreen(
    state: MapUiState,
    onTap: (LatLng) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRetryTiles: () -> Unit = {},
    onTileError: (Boolean) -> Unit = {},
    mapContent: @Composable (Modifier, Int) -> Unit = { modifier, request ->
        TravelGoMap(
            points = listOfNotNull(state.selectedPoint),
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
    Box(Modifier.fillMaxSize().testTag("map-screen").semantics { stateDescription = description }) {
        mapContent(Modifier.fillMaxSize(), locationRequest)
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
            if (state.locating) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(Spacing.xxs).testTag("map-gps-loading")
                )
            }
            if (state.permission != LocationPermissionState.Granted) {
                Card(
                    modifier = Modifier.padding(Spacing.md).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(LOCATION_PERMISSION_MESSAGE, style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) {
                            Text("Mở cài đặt")
                        }
                    }
                }
            }
            if (!state.online || state.tileError) {
                Card(
                    modifier = Modifier.padding(Spacing.md).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(Modifier.padding(Spacing.md)) {
                        Text("Không tải được bản đồ. Kiểm tra kết nối mạng.", style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onClick = onRetryTiles, modifier = Modifier.align(Alignment.End)) {
                            Text("Thử lại")
                        }
                    }
                }
            }
            if (state.locationUnavailable) {
                Surface(Modifier.padding(Spacing.md), color = MaterialTheme.colorScheme.surfaceContainerLow) {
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
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = Spacing.md, bottom = Spacing.minTouchTarget)
                .alpha(if (state.myLocation == null) 0.5f else 1f)
                .semantics { if (state.myLocation == null) disabled() }
        ) {
            Icon(Icons.Default.MyLocation, contentDescription = "Về vị trí của tôi")
        }
    }
}
