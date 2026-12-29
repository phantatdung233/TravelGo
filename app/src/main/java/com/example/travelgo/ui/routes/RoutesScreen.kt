package com.example.travelgo.ui.routes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.RouteFilter
import com.example.travelgo.domain.formatFareCompact
import com.example.travelgo.domain.formatHours
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.ui.components.FarePill
import com.example.travelgo.ui.components.RouteBadgePill
import com.example.travelgo.ui.components.StitchCard
import com.example.travelgo.ui.components.StitchEmptyCard
import com.example.travelgo.ui.components.StitchHeader
import com.example.travelgo.ui.components.StitchPillSearchField
import com.example.travelgo.ui.theme.Spacing

private fun RouteFilter.label(): String = when (this) {
    RouteFilter.ALL -> "Tất cả"
    RouteFilter.SAVED -> "Đã lưu"
    RouteFilter.SUBSIDIZED -> "Trợ giá"
    RouteFilter.VINBUS -> "VinBus"
    RouteFilter.SPECIAL -> "Đặc biệt"
}

@Composable
fun RoutesScreen(
    state: RoutesUiState,
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
    onFilter: (RouteFilter) -> Unit = {},
    onClearFilters: () -> Unit = {
        onQuery("")
        onFilter(RouteFilter.ALL)
    },
    onToggleSaved: (Int) -> Unit = {},
    onOpenMap: () -> Unit = {},
    onRoute: (RouteRow) -> Unit
) {
    val isFiltered = state.query.isNotBlank() || state.filter != RouteFilter.ALL
    val subtitle = when {
        state.loading -> "Đang tải danh sách tuyến..."
        isFiltered -> "${state.rows.size} tuyến phù hợp"
        else -> "${state.totalCount.takeIf { it > 0 } ?: state.rows.size} tuyến tại TP.HCM"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        StitchHeader {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tuyến xe buýt",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Surface(
                    onClick = onOpenMap,
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.NearMe,
                            contentDescription = "Mở bản đồ"
                        )
                    }
                }
            }
            StitchPillSearchField(
                value = state.query,
                onValueChange = onQuery,
                placeholder = "Tìm tuyến...",
                inputTag = "routes-search-input",
                clearTag = "routes-search-clear",
                clearContentDescription = "Xóa từ khóa"
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RouteFilter.entries.forEach { filter ->
                    val selected = state.filter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { onFilter(filter) },
                        label = {
                            Text(
                                text = filter.label(),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1
                            )
                        },
                        shape = CircleShape,
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .heightIn(min = Spacing.minTouchTarget)
                            .testTag("routes-filter-${filter.name.lowercase()}")
                    )
                }
            }
        }

        when {
            state.loading -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            state.error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        text = "Không tải được danh sách tuyến.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry) { Text("Thử lại") }
                }
            }
            state.rows.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                ) {
                    StitchEmptyCard(
                        icon = Icons.Outlined.SearchOff,
                        title = "Không có tuyến phù hợp",
                        subtitle = if (state.filter == RouteFilter.SAVED) {
                            "Chưa có tuyến nào được lưu. Chạm biểu tượng lưu trên thẻ tuyến để thêm."
                        } else {
                            "Thử số hiệu hoặc tên trạm khác."
                        },
                        actionLabel = "Xoá bộ lọc",
                        onAction = onClearFilters,
                        modifier = Modifier.testTag("routes-empty")
                    )
                }
            }
            else -> key(state.query, state.filter) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("routes-list"),
                    contentPadding = PaddingValues(
                        start = Spacing.md,
                        end = Spacing.md,
                        bottom = Spacing.lg
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    itemsIndexed(state.rows, key = { _, row -> row.id }) { index, route ->
                        RouteListCard(
                            route = route,
                            useTertiaryBadge = route.special || index % 3 == 1,
                            onClick = { onRoute(route) },
                            onToggleSaved = { onToggleSaved(route.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteListCard(
    route: RouteRow,
    useTertiaryBadge: Boolean,
    onClick: () -> Unit,
    onToggleSaved: () -> Unit
) {
    val hoursText = formatHours(route.operatingHours)
    StitchCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("route-card-${route.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    RouteBadgePill(
                        label = "Tuyến ${route.number}",
                        useTertiary = useTertiaryBadge
                    )
                    FarePill(
                        text = formatFareCompact(route.fare),
                        isConflict = route.fare is FareStatus.FareConflict
                    )
                }
                IconButton(
                    onClick = onToggleSaved,
                    modifier = Modifier.testTag("route-bookmark-${route.id}")
                ) {
                    Icon(
                        imageVector = if (route.saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (route.saved) {
                            "Bỏ lưu tuyến ${route.number}"
                        } else {
                            "Lưu tuyến ${route.number}"
                        },
                        tint = if (route.saved) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    Text(
                        text = route.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hoursText.isNotBlank()) {
                            Text(
                                text = hoursText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (route.special) {
                            Text(
                                text = "· Đặc biệt",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
