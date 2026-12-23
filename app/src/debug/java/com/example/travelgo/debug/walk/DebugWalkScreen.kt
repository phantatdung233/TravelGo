package com.example.travelgo.debug.walk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.WalkResult
import com.example.travelgo.domain.WalkSource
import com.example.travelgo.domain.WarmReport
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.components.MapLineRole
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.MapPolyline
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.theme.Spacing
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DebugWalkScreen(
    state: DebugWalkScreenState,
    onFromLatChange: (String) -> Unit,
    onFromLngChange: (String) -> Unit,
    onToLatChange: (String) -> Unit,
    onToLngChange: (String) -> Unit,
    onMeasure: () -> Unit,
    onWarm: () -> Unit,
    onPresetSelect: (LatLng, LatLng) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    mapContent: @Composable (points: List<LatLng>, polyline: MapPolyline, modifier: Modifier) -> Unit =
        { points, polyline, mapModifier ->
            TravelGoMap(
                points = points,
                polylines = listOf(polyline),
                mode = MapMode.Full,
                cameraPoints = polyline.points,
                modifier = mapModifier
            )
        }
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text("Kiểm thử đường đi bộ") },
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
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        text = "Cặp mẫu quanh Bến Thành",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        AssistChip(
                            onClick = {
                                onPresetSelect(
                                    DebugWalkViewModel.PRESET_BEN_THANH_PARK.first,
                                    DebugWalkViewModel.PRESET_BEN_THANH_PARK.second
                                )
                            },
                            label = { Text("Bến Thành → CV 23/9") }
                        )
                        AssistChip(
                            onClick = {
                                onPresetSelect(
                                    DebugWalkViewModel.PRESET_BEN_THANH_MUSEUM.first,
                                    DebugWalkViewModel.PRESET_BEN_THANH_MUSEUM.second
                                )
                            },
                            label = { Text("Bến Thành → Bảo tàng") }
                        )
                    }
                }
            }

            item {
                CoordinateInputsCard(
                    state = state,
                    onFromLatChange = onFromLatChange,
                    onFromLngChange = onFromLngChange,
                    onToLatChange = onToLatChange,
                    onToLngChange = onToLngChange
                )
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Button(
                        onClick = onMeasure,
                        enabled = state.canMeasure,
                        modifier = Modifier.testTag("debug_walk_measure_button")
                    ) {
                        Text("Đo")
                    }
                    OutlinedButton(
                        onClick = onWarm,
                        enabled = !state.isLoading,
                        modifier = Modifier.testTag("debug_walk_warm_button")
                    ) {
                        Text("Warm 10 cặp")
                    }
                }
            }

            item {
                when (val routeState = state.routeState) {
                    DebugWalkUiState.Empty -> EmptyStateCard()
                    is DebugWalkUiState.Loading -> LoadingStateCard(routeState.label)
                    is DebugWalkUiState.Error -> ErrorStateCard(routeState)
                    is DebugWalkUiState.Success -> SuccessStateCard(
                        state = routeState,
                        mapContent = mapContent
                    )
                }
            }

            state.warmReport?.let { report ->
                item {
                    WarmReportCard(
                        report = report,
                        latencyMs = state.warmLatencyMs
                    )
                }
            }
        }
    }
}

@Composable
private fun CoordinateInputsCard(
    state: DebugWalkScreenState,
    onFromLatChange: (String) -> Unit,
    onFromLngChange: (String) -> Unit,
    onToLatChange: (String) -> Unit,
    onToLngChange: (String) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text("Điểm đi", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                OutlinedTextField(
                    value = state.fromLat,
                    onValueChange = onFromLatChange,
                    label = { Text("Vĩ độ đi") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = state.fromLng,
                    onValueChange = onFromLngChange,
                    label = { Text("Kinh độ đi") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                )
            }
            Text("Điểm đến", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                OutlinedTextField(
                    value = state.toLat,
                    onValueChange = onToLatChange,
                    label = { Text("Vĩ độ đến") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = state.toLng,
                    onValueChange = onToLngChange,
                    label = { Text("Kinh độ đến") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun EmptyStateCard() {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text("Chưa đủ toạ độ", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Nhập đủ vĩ độ và kinh độ hợp lệ cho điểm đi và điểm đến để bật nút Đo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LoadingStateCard(label: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("debug_walk_loading")
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ErrorStateCard(state: DebugWalkUiState.Error) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(
                text = "Lỗi: ${state.kind.name}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = "Độ trễ: ${state.latencyMs} ms",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun SuccessStateCard(
    state: DebugWalkUiState.Success,
    mapContent: @Composable (points: List<LatLng>, polyline: MapPolyline, modifier: Modifier) -> Unit
) {
    val result: WalkResult.Ok = state.result
    val sourceText = when (result.source) {
        WalkSource.Network -> "Network"
        WalkSource.Cache -> "Cache"
    }
    val markers = listOf(result.geometry.first(), result.geometry.last()).distinct()
    val walkPolyline = MapPolyline(
        points = result.geometry,
        role = MapLineRole.Walking,
        dashed = true
    )

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text("Kết quả đường đi bộ", style = MaterialTheme.typography.titleMedium)
                HorizontalDivider()
                Text(
                    text = "Khoảng cách: ${result.distanceMeters.roundToInt()} m",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "Thời gian: ${result.durationSeconds} giây",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "Nguồn: $sourceText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = "Độ trễ: ${state.latencyMs} ms",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Số điểm hình dạng: ${result.geometry.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        mapContent(
            markers,
            walkPolyline,
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(MaterialTheme.shapes.large)
        )
    }
}

@Composable
private fun WarmReportCard(
    report: WarmReport,
    latencyMs: Long?
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text("Báo cáo WarmReport", style = MaterialTheme.typography.titleMedium)
            HorizontalDivider()
            Text(
                text = "Thành công: ${report.succeeded} cặp",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Thất bại: ${report.failed.size} cặp",
                style = MaterialTheme.typography.bodyMedium
            )
            latencyMs?.let {
                Text(
                    text = "Tổng thời gian: $it ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            report.failed.forEach { failure ->
                Text(
                    text = "• (${failure.to.latitude}, ${failure.to.longitude}): ${failure.error.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
