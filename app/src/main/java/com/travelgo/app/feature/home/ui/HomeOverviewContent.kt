package com.travelgo.app.feature.home.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppPillSearchField
import com.travelgo.app.core.designsystem.components.FarePill
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.map.MapMode
import com.travelgo.app.core.designsystem.map.TravelGoMap
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.SearchHistoryEntry
import com.travelgo.app.core.model.formatFareCompact

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeOverviewContent(
    state: HomeUiState,
    online: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenFareGuide: () -> Unit,
    onOpenFavorites: () -> Unit,
    onTileError: (Boolean) -> Unit,
    onOpenRecentSearch: (SearchHistoryEntry) -> Unit,
    onOpenRoute: (routeId: Int) -> Unit,
    onOpenStation: (stationId: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home-overview-list"),
        contentPadding = PaddingValues(bottom = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        item(key = "hero-banner") {
            HomeHeroBanner()
        }

        item(key = "search-bar") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md)
            ) {
                AppPillSearchField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = "Tìm tuyến, trạm, địa chỉ...",
                    inputTag = "home-search-input",
                    clearTag = "home-search-clear"
                )
            }
        }

        item(key = "quick-actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                QuickActionTile(
                    icon = Icons.Outlined.Directions,
                    label = "Tìm đường",
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    onClick = onOpenRouteSearch,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home-route-search-cta")
                )
                QuickActionTile(
                    icon = Icons.Outlined.NearMe,
                    label = "Trạm gần",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = onOpenMapTab,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home-nearby-shortcut")
                )
                QuickActionTile(
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    label = "Hướng dẫn",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = onOpenFareGuide,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home-guide-shortcut")
                )
                QuickActionTile(
                    icon = Icons.Outlined.Bookmarks,
                    label = "Yêu thích",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = onOpenFavorites,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home-favorites-shortcut")
                )
            }
        }

        item(key = "map-preview") {
            if (state.initializing) {
                AppCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md)
                        .testTag("home-locating-skeleton")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Đang định vị...",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(MaterialTheme.shapes.large)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                    }
                }
            } else {
                AppCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md)
                        .height(200.dp)
                        .testTag("home-map-preview")
                        .semantics {
                            onClick(label = "Mở bản đồ") {
                                onOpenMapTab()
                                true
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(MaterialTheme.shapes.large)
                    ) {
                        TravelGoMap(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(1.5.dp)
                                .clip(MaterialTheme.shapes.large),
                            points = state.previewStopPoints,
                            myLocation = state.location,
                            mode = MapMode.Preview,
                            offline = !online,
                            previewCenter = state.previewCenter,
                            initialCenter = state.previewCenter,
                            initialZoom = 15.0,
                            tileErrorMessage = if (state.tileError) "Không tải được bản đồ." else null,
                            onTap = { onOpenMapTab() },
                            onTileError = onTileError
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .border(
                                    width = 1.5.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    shape = MaterialTheme.shapes.large
                                )
                                .testTag("home-map-preview-border")
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .heightIn(min = Spacing.minTouchTarget)
                                .clickable(onClick = onOpenMapTab)
                                .padding(top = Spacing.xs, end = Spacing.xs),
                            contentAlignment = Alignment.TopEnd
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shadowElevation = 2.dp,
                                modifier = Modifier.testTag("home-map-open-button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = Spacing.sm,
                                        vertical = Spacing.xxs
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Mở bản đồ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.NorthEast,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "recent") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md)
                    .padding(top = Spacing.xs)
                    .testTag("home-recent-section"),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(
                    text = "Gần đây",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (state.recentSearches.isNotEmpty()) {
                    RecentSubHeader(
                        title = "Lịch sử",
                        tag = "home-recent-header-history"
                    )
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home-recent-searches")
                    ) {
                        state.recentSearches.forEachIndexed { idx, entry ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = Spacing.minTouchTarget)
                                    .clickable { onOpenRecentSearch(entry) }
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
                                    .testTag("home-recent-search-${entry.id}"),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.size(36.dp),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.History,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${entry.originName} → ${entry.destinationName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (state.savedRoutes.isNotEmpty()) {
                    RecentSubHeader(
                        title = "Tuyến",
                        tag = "home-recent-header-routes"
                    )
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home-recent-routes")
                    ) {
                        state.savedRoutes.forEachIndexed { idx, route ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = Spacing.minTouchTarget)
                                    .clickable { onOpenRoute(route.routeId) }
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
                                    .testTag("home-recent-route-${route.routeId}"),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RouteBadgePill(
                                            label = "Tuyến ${route.routeNo}"
                                        )
                                        FarePill(text = formatFareCompact(route.fareVnd))
                                    }
                                    Text(
                                        text = route.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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

                if (state.savedStops.isNotEmpty()) {
                    RecentSubHeader(
                        title = "Trạm",
                        tag = "home-recent-header-stops"
                    )
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home-recent-stops")
                    ) {
                        state.savedStops.forEachIndexed { idx, stop ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = Spacing.minTouchTarget)
                                    .clickable { onOpenStation(stop.stationId) }
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
                                    .testTag("home-recent-stop-${stop.stationId}"),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.size(36.dp),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.DirectionsBus,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                ) {
                                    Text(
                                        text = stop.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (stop.routeNumbers.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                        ) {
                                            stop.routeNumbers.take(3).forEach { no ->
                                                RouteBadgePill(
                                                    label = no,
                                                    showBusIcon = false
                                                )
                                            }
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
            }
        }
    }
}

@Composable
private fun RecentSubHeader(
    title: String,
    tag: String
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(top = Spacing.xxs)
            .testTag(tag)
    )
}
