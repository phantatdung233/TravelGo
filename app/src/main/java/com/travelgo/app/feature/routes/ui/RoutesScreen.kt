package com.travelgo.app.feature.routes.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppEmptyCard
import com.travelgo.app.core.designsystem.components.AppHeader
import com.travelgo.app.core.designsystem.components.AppPillSearchField
import com.travelgo.app.core.designsystem.components.FarePill
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.formatFareCompact
import com.travelgo.app.core.model.formatHours
import com.travelgo.app.feature.routes.domain.RouteFilter

private fun RouteFilter.label(): String = when (this) {
    RouteFilter.ALL -> "Tất cả tuyến"
    RouteFilter.SUBSIDIZED -> "Có trợ giá"
    RouteFilter.NON_SUBSIDIZED -> "Không trợ giá"
    RouteFilter.VINBUS -> "VinBus"
    RouteFilter.SAVED -> "Đã lưu"
}

private fun RouteFilter.icon(): ImageVector = when (this) {
    RouteFilter.ALL -> Icons.Outlined.DirectionsBus
    RouteFilter.SUBSIDIZED -> Icons.Outlined.Verified
    RouteFilter.NON_SUBSIDIZED -> Icons.Outlined.Payments
    RouteFilter.VINBUS -> Icons.Outlined.ElectricBolt
    RouteFilter.SAVED -> Icons.Outlined.BookmarkBorder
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
        AppHeader {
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
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                    )
                }
                Surface(
                    onClick = onOpenMap,
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.NearMe,
                            contentDescription = "Mở bản đồ",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            AppPillSearchField(
                value = state.query,
                onValueChange = onQuery,
                placeholder = "Tìm tuyến...",
                inputTag = "routes-search-input",
                clearTag = "routes-search-clear",
                clearContentDescription = "Xóa từ khóa"
            )
        }

        var filterMenuExpanded by remember { mutableStateOf(false) }
        val activeFilterCount = state.filterCounts[state.filter]
        val isActiveFilter = state.filter != RouteFilter.ALL

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f, fill = false)) {
                Surface(
                    onClick = { filterMenuExpanded = true },
                    shape = CircleShape,
                    color = if (isActiveFilter) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    contentColor = if (isActiveFilter) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    border = BorderStroke(
                        width = if (isActiveFilter) 1.5.dp else 1.dp,
                        color = if (isActiveFilter) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .heightIn(min = Spacing.minTouchTarget)
                        .testTag("routes-filter-dropdown")
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = Spacing.sm,
                            end = Spacing.xs,
                            top = Spacing.xs,
                            bottom = Spacing.xs
                        ),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isActiveFilter) state.filter.icon() else Icons.Outlined.FilterList,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (activeFilterCount != null) {
                                "${state.filter.label()} ($activeFilterCount)"
                            } else {
                                state.filter.label()
                            },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = if (filterMenuExpanded) {
                                Icons.Default.KeyboardArrowUp
                            } else {
                                Icons.Default.KeyboardArrowDown
                            },
                            contentDescription = "Chọn bộ lọc tuyến",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = filterMenuExpanded,
                    onDismissRequest = { filterMenuExpanded = false },
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    RouteFilter.entries.forEach { filter ->
                        val isSelected = state.filter == filter
                        val count = state.filterCounts[filter]
                        DropdownMenuItem(
                            modifier = Modifier.testTag("routes-filter-${filter.name.lowercase()}"),
                            leadingIcon = {
                                Icon(
                                    imageVector = filter.icon(),
                                    contentDescription = null,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            },
                            text = {
                                Text(
                                    text = filter.label(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            },
                            trailingIcon = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (count != null) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainer
                                            },
                                            contentColor = if (isSelected) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        ) {
                                            Text(
                                                text = count.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(
                                                    horizontal = Spacing.xs,
                                                    vertical = 2.dp
                                                )
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier.size(18.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            onClick = {
                                filterMenuExpanded = false
                                onFilter(filter)
                            }
                        )
                    }
                }
            }

            if (isActiveFilter) {
                TextButton(
                    onClick = { onFilter(RouteFilter.ALL) },
                    modifier = Modifier.testTag("routes-filter-reset")
                ) {
                    Text("Xoá lọc")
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
                    AppEmptyCard(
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
                            index = index,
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
    index: Int,
    onClick: () -> Unit,
    onToggleSaved: () -> Unit
) {
    val hoursText = formatHours(route.operatingHours)
    val isVinBus = route.isVinBus
    AppCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("route-card-${route.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(
                    start = Spacing.md,
                    top = Spacing.sm,
                    end = Spacing.sm,
                    bottom = Spacing.sm
                ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RouteBadgePill(
                        label = "Tuyến ${route.number}",
                        usePrimaryContainer = isVinBus,
                        useTertiary = !isVinBus && index % 3 == 1,
                        useSecondary = !isVinBus && index % 3 == 2
                    )
                    FarePill(text = formatFareCompact(route.fareVnd))
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = route.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = hoursText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Column(
                modifier = Modifier
                    .width(40.dp)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onToggleSaved,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("route-bookmark-${route.id}")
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
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 28.dp)
                        .testTag("route-chevron-${route.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
