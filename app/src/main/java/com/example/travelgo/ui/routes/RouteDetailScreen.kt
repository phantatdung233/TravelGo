package com.example.travelgo.ui.routes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.*
import com.example.travelgo.domain.model.*
import com.example.travelgo.ui.components.*
import com.example.travelgo.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteDetailScreen(
    state: RouteDetailState,
    onBack: () -> Unit,
    onSelect: (Int) -> Unit,
    onIllustrations: (Boolean) -> Unit,
    onStation: (Int) -> Unit,
    onRetry: () -> Unit
) {
    val title = if (state is RouteDetailState.Ready) "Tuyến ${state.route.routeNo}" else "Chi tiết tuyến"
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                }
            }
        )
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when (state) {
                RouteDetailState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                RouteDetailState.Empty -> Text(
                    "Không tìm thấy thông tin tuyến trên bộ dữ liệu nền", Modifier.padding(Spacing.md)
                )
                RouteDetailState.Error -> {
                    Text("Không tải được thông tin tuyến.", Modifier.padding(Spacing.md))
                    TextButton(onClick = onRetry) { Text("Thử lại") }
                }
                is RouteDetailState.Ready -> DirectionContent(state, onSelect, onIllustrations, onStation)
            }
        }
    }
}

@Composable
private fun DirectionContent(
    state: RouteDetailState.Ready,
    onSelect: (Int) -> Unit,
    onIllustrations: (Boolean) -> Unit,
    onStation: (Int) -> Unit
) {
    val direction = state.directions[state.selected]
    LazyColumn(Modifier.fillMaxSize().testTag("route-detail")) {
        item {
            PrimaryTabRow(selectedTabIndex = state.selected) {
                state.directions.forEachIndexed { index, item ->
                    Tab(selected = state.selected == index, onClick = { onSelect(index) }) {
                        Text(item.title, Modifier.padding(Spacing.sm), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item { OperatingInfo(state.route) }
        item {
            val lines = remember(direction, state.showIllustrativeSegments) {
                direction.segments.mapNotNull { segment ->
                    when {
                        !segment.illustrative -> MapPolyline(segment.points)
                        state.showIllustrativeSegments ->
                            MapPolyline(segment.points, MapLineRole.Illustrative, dashed = true)
                        else -> null
                    }
                }
            }
            val stops = remember(direction) { direction.visits.map { it.stop.location } }
            val frame = remember(direction) {
                val bounds = computeCameraBounds(stops + direction.segments.flatMap { it.points })
                if (bounds == null) stops else listOf(
                    LatLng(bounds.south, bounds.west), LatLng(bounds.north, bounds.east)
                )
            }
            TravelGoMap(
                points = listOf(stops.first(), stops.last()).distinct(),
                cameraPoints = frame,
                polylines = lines,
                mode = MapMode.Preview,
                modifier = Modifier.fillMaxWidth().height(220.dp)
            )
        }
        if (direction.hasIllustrations) {
            item {
                ListItem(
                    headlineContent = { Text("Hiện đoạn minh hoạ") },
                    supportingContent = {
                        Text("Đoạn minh hoạ — chưa có hình dạng đường", style = MaterialTheme.typography.labelSmall)
                    },
                    trailingContent = {
                        Switch(
                            checked = state.showIllustrativeSegments,
                            onCheckedChange = onIllustrations,
                            modifier = Modifier.testTag("illustrations").semantics { contentDescription = "Hiện đoạn minh hoạ" }
                        )
                    }
                )
            }
        }
        items(direction.visits) { visit ->
            ListItem(
                headlineContent = { Text(visit.stop.name, style = MaterialTheme.typography.titleMedium) },
                supportingContent = if (visit.synthesized) {
                    { Text("* Bổ sung từ chiều ngược", style = MaterialTheme.typography.labelSmall) }
                } else null,
                modifier = Modifier.clickable { onStation(visit.stop.id) }
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun OperatingInfo(route: Route) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(Spacing.md),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(route.name, style = MaterialTheme.typography.bodyLarge)
            if (route.group == RouteGroup.SPECIAL) {
                Text("Tuyến đặc biệt — không tham gia tìm đường", style = MaterialTheme.typography.labelSmall)
            }
            Text("Giờ hoạt động · " + formatHours(route.operatingHours))
            Text(if (route.headway == null) formatHeadway(null) else "Giãn cách · " + formatHeadway(route.headway))
            val fare = formatFare(route.fare)
            if (route.fare is FareStatus.FareConflict) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
                    Text("$fare · Dữ liệu giá vé chưa thống nhất", Modifier.padding(Spacing.xs))
                }
            } else {
                Text(if (route.fare == FareStatus.FareMissing) fare else "Giá vé · $fare")
            }
        }
    }
}
