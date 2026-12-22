package com.example.travelgo.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.theme.Spacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onTileError: (Boolean) -> Unit,
    onOpenCommute: (fromId: Long, toId: Long) -> Unit = { _, _ -> }
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        item {
            Text("TravelGo", style = MaterialTheme.typography.headlineSmall)
            if (state.initializing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs)
                )
            }
        }
        item {
            Box {
                OutlinedTextField(
                    value = "",
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text("Tìm đường") },
                    modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}
                )
                Box(
                    Modifier.matchParentSize()
                        .clickable(onClick = onOpenRouteSearch)
                        .semantics { contentDescription = "Tìm đường" }
                )
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth().height(200.dp).testTag("home-map-preview")
                    .semantics {
                        onClick(label = "Mở bản đồ") {
                            onOpenMapTab()
                            true
                        }
                    },
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                TravelGoMap(
                    modifier = Modifier.fillMaxSize(),
                    mode = MapMode.Preview,
                    previewCenter = state.previewCenter,
                    tileErrorMessage = if (state.tileError) "Không tải được bản đồ." else null,
                    onTap = { onOpenMapTab() },
                    onTileError = onTileError
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("Lối tắt", style = MaterialTheme.typography.titleMedium)
                val commute = state.commutePair
                if (commute != null) {
                    val (home, work) = commute
                    val chipColors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        labelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        AssistChip(
                            onClick = { onOpenCommute(home.id, work.id) },
                            label = { Text("Nhà → Nơi làm việc") },
                            colors = chipColors,
                            modifier = Modifier.testTag("commute-home-to-work")
                        )
                        AssistChip(
                            onClick = { onOpenCommute(work.id, home.id) },
                            label = { Text("Nơi làm việc → Nhà") },
                            colors = chipColors,
                            modifier = Modifier.testTag("commute-work-to-home")
                        )
                    }
                    TextButton(onClick = onOpenFavorites) {
                        Text("Quản lý địa điểm yêu thích")
                    }
                } else {
                    Text(
                        "Gán Nhà và Nơi làm việc để dùng lộ trình quen thuộc.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TextButton(onClick = onOpenFavorites) { Text("Địa điểm yêu thích") }
                }
                AssistChip(onClick = onOpenMapTab, label = { Text("Trạm gần tôi") })
            }
        }
    }
}
