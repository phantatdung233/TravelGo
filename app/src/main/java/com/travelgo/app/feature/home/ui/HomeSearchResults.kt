package com.travelgo.app.feature.home.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.domain.SearchResult

@Composable
internal fun UnifiedSearchResultsList(
    searchState: UnifiedSearchUiState,
    onRetry: () -> Unit,
    onOpenRoute: (routeId: Int) -> Unit,
    onOpenStation: (stationId: Int) -> Unit,
    onPickFavorite: (SearchResult.FavoriteResult) -> Unit,
    onFindAddress: (query: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeQuery = when (searchState) {
        UnifiedSearchUiState.Idle -> ""
        is UnifiedSearchUiState.ShortQuery -> searchState.query
        is UnifiedSearchUiState.Loading -> searchState.query
        is UnifiedSearchUiState.Error -> searchState.query
        is UnifiedSearchUiState.Empty -> searchState.query
        is UnifiedSearchUiState.Success -> searchState.query
    }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home-search-results"),
        contentPadding = PaddingValues(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        when (searchState) {
            UnifiedSearchUiState.Idle -> Unit
            is UnifiedSearchUiState.ShortQuery -> {
                item(key = "short-query-hint") {
                    Text(
                        text = "Nhập ít nhất 2 ký tự để lọc tuyến, trạm và yêu thích.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            is UnifiedSearchUiState.Loading -> {
                item(key = "search-loading") {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home-search-loading")
                    )
                }
            }
            is UnifiedSearchUiState.Error -> {
                item(key = "search-error") {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Text(
                                text = "Không tải được dữ liệu tuyến và trạm.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                            TextButton(onClick = onRetry) {
                                Text("Thử lại")
                            }
                        }
                    }
                }
            }
            is UnifiedSearchUiState.Empty -> {
                item(key = "search-empty") {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Không tìm thấy kết quả cho \"${searchState.query}\".",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(Spacing.md)
                        )
                    }
                }
            }
            is UnifiedSearchUiState.Success -> {
                val results = searchState.results
                item(key = "grouped-results-card") {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            var renderedSection = false
                            if (results.routes.isNotEmpty()) {
                                renderedSection = true
                                SearchGroupHeader("Tuyến")
                                results.routes.forEachIndexed { idx, route ->
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = Spacing.minTouchTarget)
                                            .clickable { onOpenRoute(route.routeId) }
                                            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                                            .testTag("search-route-${route.routeId}"),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RouteBadgePill(
                                            label = "Tuyến ${route.routeNo}",
                                            useTertiary = idx % 2 == 1
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = route.name,
                                                style = MaterialTheme.typography.bodyLarge,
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

                            if (results.stops.isNotEmpty()) {
                                if (renderedSection) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                renderedSection = true
                                SearchGroupHeader("Trạm")
                                results.stops.forEachIndexed { idx, stop ->
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = Spacing.minTouchTarget)
                                            .clickable { onOpenStation(stop.stationId) }
                                            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                                            .testTag("search-stop-${stop.stationId}"),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.LocationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stop.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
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
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (results.favorites.isNotEmpty()) {
                                if (renderedSection) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                SearchGroupHeader("Yêu thích")
                                results.favorites.forEachIndexed { idx, favorite ->
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    val meta = listOfNotNull(favorite.label, favorite.group)
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .distinct()
                                        .joinToString(" · ")
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = Spacing.minTouchTarget)
                                            .clickable { onPickFavorite(favorite) }
                                            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                                            .testTag("search-favorite-${favorite.placeId}"),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Bookmark,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.tertiary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = favorite.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (meta.isNotEmpty()) {
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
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

        item(key = "action-find-address") {
            Button(
                onClick = { onFindAddress(activeQuery) },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Spacing.minTouchTarget)
                    .testTag("search-find-address")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    modifier = Modifier.padding(end = Spacing.xs)
                )
                Text(
                    text = if (activeQuery.isNotBlank()) {
                        "Tìm địa chỉ \"$activeQuery\""
                    } else {
                        "Tìm địa chỉ qua OpenStreetMap"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun SearchGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.md, end = Spacing.md, top = Spacing.sm, bottom = Spacing.xxs)
            .testTag("search-group-$title")
    )
}
