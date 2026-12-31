package com.travelgo.app.feature.home.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.theme.FavoriteYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.domain.SearchResult
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.GEOCODE_MAX_RESULTS
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.PlacePoint

internal const val MAX_UNIFIED_SEARCH_ROUTES = 3
internal const val MAX_UNIFIED_SEARCH_STOPS = 3
internal const val MAX_UNIFIED_SEARCH_FAVORITES = 3

@Composable
internal fun UnifiedSearchResultsList(
    searchState: UnifiedSearchUiState,
    addressSearchState: AddressSearchState = AddressSearchState.Idle,
    onRetry: () -> Unit,
    onOpenRoute: (routeId: Int) -> Unit,
    onOpenStation: (stationId: Int) -> Unit,
    onPickFavorite: (SearchResult.FavoriteResult) -> Unit,
    onSelectAddress: (PlacePoint) -> Unit = {},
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

    val addresses = (addressSearchState as? AddressSearchState.Success)
        ?.items
        .orEmpty()
        .filterNot { it.outOfServiceArea }
        .take(GEOCODE_MAX_RESULTS)
    val addressLoading = addressSearchState is AddressSearchState.Loading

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
                        text = "Nhập ít nhất 2 ký tự để tìm tuyến, trạm hoặc địa chỉ.",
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
                if (addresses.isNotEmpty() || addressLoading) {
                    item(key = "loading-addresses-card") {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                AddressGroupSection(
                                    addresses = addresses,
                                    loading = addressLoading,
                                    onSelectAddress = onSelectAddress
                                )
                            }
                        }
                    }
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
                if (addresses.isNotEmpty() || addressLoading) {
                    item(key = "error-addresses-card") {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                AddressGroupSection(
                                    addresses = addresses,
                                    loading = addressLoading,
                                    onSelectAddress = onSelectAddress
                                )
                            }
                        }
                    }
                }
            }
            is UnifiedSearchUiState.Empty,
            is UnifiedSearchUiState.Success -> {
                val results = (searchState as? UnifiedSearchUiState.Success)?.results
                val topRoutes = results?.routes.orEmpty().take(MAX_UNIFIED_SEARCH_ROUTES)
                val topStops = results?.stops.orEmpty().take(MAX_UNIFIED_SEARCH_STOPS)
                val topFavorites = results?.favorites.orEmpty().take(MAX_UNIFIED_SEARCH_FAVORITES)
                val hasAnyResult = topRoutes.isNotEmpty() ||
                    topStops.isNotEmpty() ||
                    topFavorites.isNotEmpty() ||
                    addresses.isNotEmpty() ||
                    addressLoading

                if (!hasAnyResult) {
                    item(key = "search-empty") {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                            ) {
                                Text(
                                    text = "Không tìm thấy kết quả cho \"$activeQuery\".",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (addressSearchState is AddressSearchState.Error) {
                                    val hint = when (addressSearchState.kind) {
                                        GeocodeErrorKind.Network -> "Cần kết nối mạng để tìm thêm địa chỉ."
                                        GeocodeErrorKind.Server,
                                        GeocodeErrorKind.Timeout -> "Dịch vụ tìm địa chỉ tạm bận, thử lại sau ít giây."
                                    }
                                    Text(
                                        text = hint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item(key = "grouped-results-card") {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                var renderedSection = false
                                if (topRoutes.isNotEmpty()) {
                                    renderedSection = true
                                    SearchGroupHeader("Tuyến")
                                    topRoutes.forEachIndexed { idx, route ->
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
                                                label = "Tuyến ${route.routeNo}"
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

                                if (topStops.isNotEmpty()) {
                                    if (renderedSection) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                    renderedSection = true
                                    SearchGroupHeader("Trạm")
                                    topStops.forEachIndexed { idx, stop ->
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
                                                imageVector = Icons.Outlined.DirectionsBus,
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

                                if (topFavorites.isNotEmpty()) {
                                    if (renderedSection) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                    renderedSection = true
                                    SearchGroupHeader("Yêu thích")
                                    topFavorites.forEachIndexed { idx, favorite ->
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
                                                tint = FavoriteYellow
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

                                if (addresses.isNotEmpty() || addressLoading) {
                                    if (renderedSection) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                    AddressGroupSection(
                                        addresses = addresses,
                                        loading = addressLoading,
                                        onSelectAddress = onSelectAddress
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddressGroupSection(
    addresses: List<GeocodePlace>,
    loading: Boolean,
    onSelectAddress: (PlacePoint) -> Unit
) {
    SearchGroupHeader("Địa chỉ")
    if (loading) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Spacing.minTouchTarget)
                .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                .testTag("search-address-loading"),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp
            )
            Text(
                text = "Đang tìm địa chỉ...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        addresses.forEachIndexed { idx, place ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Spacing.minTouchTarget)
                    .clickable { onSelectAddress(place.toPlacePoint()) }
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                    .testTag("search-address-$idx"),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    Text(
                        text = place.shortName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (place.secondaryAddress.isNotBlank()) {
                        Text(
                            text = place.secondaryAddress,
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
