package com.travelgo.app.feature.favorites.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppEmptyCard
import com.travelgo.app.core.designsystem.components.AppHeader
import com.travelgo.app.core.designsystem.components.AppPillSearchField
import com.travelgo.app.core.designsystem.components.AppRetryCard
import com.travelgo.app.core.designsystem.components.FarePill
import com.travelgo.app.core.designsystem.components.KeyboardDismissContainer
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.components.rememberKeyboardDismissController
import com.travelgo.app.core.designsystem.theme.FavoriteYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.formatFare
import com.travelgo.app.core.model.formatHours

private enum class FavoritesTab(
    val label: String,
    val tag: String,
    val icon: ImageVector
) {
    STOPS("Trạm", "favorites-tab-stops", Icons.Outlined.DirectionsBus),
    ROUTES("Tuyến", "favorites-tab-routes", Icons.AutoMirrored.Outlined.AltRoute)
}

@Composable
fun FavoritesScreen(
    state: FavoritesScreenState,
    onRetry: () -> Unit,
    onQueryChange: (String) -> Unit = {},
    onOpenStation: (stationId: Int) -> Unit = {},
    onToggleSavedStop: (stationId: Int) -> Unit = {},
    onOpenRoute: (routeId: Int) -> Unit = {},
    onToggleSavedRoute: (routeId: Int) -> Unit = {},
    onClearActionError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(FavoritesTab.STOPS) }

    KeyboardDismissContainer(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        val keyboardDismiss = rememberKeyboardDismissController()

        Column(modifier = Modifier.fillMaxSize()) {
            FavoritesSearchHeader(
                query = state.query,
                activeTab = activeTab,
                onQueryChange = onQueryChange
            )

            if (!state.actionError.isNullOrBlank()) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = state.actionError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    trailingContent = {
                        TextButton(onClick = onClearActionError) {
                            Text("Đóng")
                        }
                    }
                )
            }

            FavoritesTabSelector(
                activeTab = activeTab,
                onSelectTab = { tab ->
                    keyboardDismiss.dismiss()
                    activeTab = tab
                }
            )

            when {
                state.loading -> {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Spacing.xxs)
                            .testTag("favorites-loading")
                    )
                }

                state.errorMessage != null -> {
                    AppRetryCard(
                        message = state.errorMessage,
                        onRetry = onRetry,
                        inCard = false
                    )
                }

                activeTab == FavoritesTab.STOPS -> {
                    FavoriteStopsList(
                        savedStops = state.savedStops,
                        filteredStops = state.filteredStops,
                        onClearQuery = { onQueryChange("") },
                        onOpenStation = { id ->
                            keyboardDismiss.dismiss()
                            onOpenStation(id)
                        },
                        onToggleSavedStop = onToggleSavedStop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }

                else -> {
                    FavoriteRoutesList(
                        savedRoutes = state.savedRoutes,
                        filteredRoutes = state.filteredRoutes,
                        onClearQuery = { onQueryChange("") },
                        onOpenRoute = { id ->
                            keyboardDismiss.dismiss()
                            onOpenRoute(id)
                        },
                        onToggleSavedRoute = onToggleSavedRoute,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoritesSearchHeader(
    query: String,
    activeTab: FavoritesTab,
    onQueryChange: (String) -> Unit
) {
    AppHeader {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Yêu thích",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Surface(
                modifier = Modifier
                    .size(44.dp)
                    .testTag("favorites-header-icon"),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Bookmarks,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        AppPillSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = if (activeTab == FavoritesTab.STOPS) {
                "Tìm trạm yêu thích..."
            } else {
                "Tìm tuyến yêu thích..."
            },
            inputTag = "favorites-search-input",
            clearTag = "favorites-search-clear",
            clearContentDescription = "Xoá từ khoá"
        )
    }
}

@Composable
private fun FavoritesTabSelector(
    activeTab: FavoritesTab,
    onSelectTab: (FavoritesTab) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            FavoritesTab.entries.forEach { tab ->
                val isSelected = activeTab == tab
                Surface(
                    onClick = { onSelectTab(tab) },
                    shape = CircleShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Spacing.minTouchTarget)
                        .semantics(mergeDescendants = true) {
                            this.selected = isSelected
                        }
                        .testTag(tab.tag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.sm),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = Spacing.xxs)
                                .size(18.dp)
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteStopsList(
    savedStops: List<SavedStopSummary>,
    filteredStops: List<SavedStopSummary>,
    onClearQuery: () -> Unit,
    onOpenStation: (Int) -> Unit,
    onToggleSavedStop: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        savedStops.isEmpty() -> {
            Box(
                modifier = modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
            ) {
                AppEmptyCard(
                    icon = Icons.Outlined.DirectionsBus,
                    title = "Chưa có trạm yêu thích",
                    subtitle = "Chạm biểu tượng lưu trên trạm ở Bản đồ hoặc Chi tiết trạm để thêm.",
                    modifier = Modifier.testTag("favorites-stops-empty")
                )
            }
        }

        filteredStops.isEmpty() -> {
            Box(
                modifier = modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
            ) {
                AppEmptyCard(
                    icon = Icons.Outlined.SearchOff,
                    title = "Không tìm thấy trạm yêu thích",
                    subtitle = "Thử tên trạm, địa chỉ hoặc số tuyến khác.",
                    actionLabel = "Xoá từ khoá",
                    onAction = onClearQuery,
                    modifier = Modifier.testTag("favorites-stops-search-empty")
                )
            }
        }

        else -> {
            LazyColumn(
                modifier = modifier.testTag("favorites-stops-list"),
                contentPadding = PaddingValues(
                    start = Spacing.md,
                    end = Spacing.md,
                    bottom = Spacing.lg
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                itemsIndexed(filteredStops, key = { _, stop -> stop.stationId }) { _, stop ->
                    FavoriteStopCard(
                        stop = stop,
                        onOpen = { onOpenStation(stop.stationId) },
                        onToggleSaved = { onToggleSavedStop(stop.stationId) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FavoriteStopCard(
    stop: SavedStopSummary,
    onOpen: () -> Unit,
    onToggleSaved: () -> Unit
) {
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved-stop-${stop.stationId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(
                    start = Spacing.md,
                    top = Spacing.sm,
                    end = Spacing.xs,
                    bottom = Spacing.sm
                ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.DirectionsBus,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (stop.address.isNotBlank()) {
                    Text(
                        text = stop.address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (stop.routeNumbers.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        stop.routeNumbers.take(4).forEach { no ->
                            RouteBadgePill(
                                label = no,
                                showBusIcon = false
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = onToggleSaved,
                modifier = Modifier.testTag("saved-stop-toggle-${stop.stationId}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = "Bỏ lưu trạm ${stop.name}",
                    tint = FavoriteYellow
                )
            }
        }
    }
}

@Composable
private fun FavoriteRoutesList(
    savedRoutes: List<SavedRouteSummary>,
    filteredRoutes: List<SavedRouteSummary>,
    onClearQuery: () -> Unit,
    onOpenRoute: (Int) -> Unit,
    onToggleSavedRoute: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        savedRoutes.isEmpty() -> {
            Box(
                modifier = modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
            ) {
                AppEmptyCard(
                    icon = Icons.AutoMirrored.Outlined.AltRoute,
                    title = "Chưa có tuyến yêu thích",
                    subtitle = "Chạm biểu tượng lưu trên thẻ tuyến để thêm.",
                    modifier = Modifier.testTag("favorites-routes-empty")
                )
            }
        }

        filteredRoutes.isEmpty() -> {
            Box(
                modifier = modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
            ) {
                AppEmptyCard(
                    icon = Icons.Outlined.SearchOff,
                    title = "Không tìm thấy tuyến yêu thích",
                    subtitle = "Thử số hiệu hoặc tên tuyến khác.",
                    actionLabel = "Xoá từ khoá",
                    onAction = onClearQuery,
                    modifier = Modifier.testTag("favorites-routes-search-empty")
                )
            }
        }

        else -> {
            LazyColumn(
                modifier = modifier.testTag("favorites-routes-list"),
                contentPadding = PaddingValues(
                    start = Spacing.md,
                    end = Spacing.md,
                    bottom = Spacing.lg
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                itemsIndexed(filteredRoutes, key = { _, route -> route.routeId }) { _, route ->
                    FavoriteRouteCard(
                        route = route,
                        onOpen = { onOpenRoute(route.routeId) },
                        onToggleSaved = { onToggleSavedRoute(route.routeId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteRouteCard(
    route: SavedRouteSummary,
    onOpen: () -> Unit,
    onToggleSaved: () -> Unit
) {
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved-route-${route.routeId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(
                    start = Spacing.md,
                    top = Spacing.sm,
                    end = Spacing.xs,
                    bottom = Spacing.sm
                ),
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
                    RouteBadgePill(label = "Tuyến ${route.routeNo}")
                    FarePill(text = formatFare(route.fareVnd))
                }
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatHours(route.operatingHours),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onToggleSaved,
                modifier = Modifier.testTag("saved-route-toggle-${route.routeId}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = "Bỏ lưu tuyến ${route.routeNo}",
                    tint = FavoriteYellow
                )
            }
        }
    }
}
