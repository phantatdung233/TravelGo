package com.travelgo.app.feature.home.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.travelgo.app.core.designsystem.components.AddressSearchLoadingRow
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppRetryCard
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.components.SearchEmptyWithAddressHint
import com.travelgo.app.core.designsystem.components.SearchSectionHeader
import com.travelgo.app.core.designsystem.theme.FavoriteYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.domain.SearchResult
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.GEOCODE_MAX_RESULTS
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.PlacePoint

internal const val MAX_UNIFIED_SEARCH_ROUTES = 3
internal const val MAX_UNIFIED_SEARCH_STOPS = 3
internal const val MAX_UNIFIED_SEARCH_FAVORITES = 3

internal fun LazyListScope.unifiedSearchResultItems(
    searchState: UnifiedSearchUiState,
    addressSearchState: AddressSearchState = AddressSearchState.Idle,
    onRetry: () -> Unit,
    onOpenRoute: (routeId: Int) -> Unit,
    onOpenStation: (stationId: Int) -> Unit,
    onPickFavorite: (SearchResult.SavedStopResult) -> Unit,
    onSelectAddress: (PlacePoint) -> Unit = {}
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

    when (searchState) {
        UnifiedSearchUiState.Idle,
        is UnifiedSearchUiState.ShortQuery -> Unit

        is UnifiedSearchUiState.Loading -> {
            item(key = "search-loading") {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md)
                        .testTag("home-search-loading")
                )
            }
            addressGroupCardItem(
                key = "loading-addresses-card",
                addresses = addresses,
                loading = addressLoading,
                onSelectAddress = onSelectAddress
            )
        }

        is UnifiedSearchUiState.Error -> {
            item(key = "search-error") {
                AppRetryCard(
                    message = "Không tải được dữ liệu tuyến và trạm.",
                    onRetry = onRetry,
                    modifier = Modifier.padding(horizontal = Spacing.md)
                )
            }
            addressGroupCardItem(
                key = "error-addresses-card",
                addresses = addresses,
                loading = addressLoading,
                onSelectAddress = onSelectAddress
            )
        }

        is UnifiedSearchUiState.Empty,
        is UnifiedSearchUiState.Success -> {
            val results = (searchState as? UnifiedSearchUiState.Success)?.results
            val topRoutes = results?.routes.orEmpty().take(MAX_UNIFIED_SEARCH_ROUTES)
            val topStops = results?.stops.orEmpty().take(MAX_UNIFIED_SEARCH_STOPS)
            val topFavorites = results?.savedStops.orEmpty().take(MAX_UNIFIED_SEARCH_FAVORITES)
            val hasAnyResult = topRoutes.isNotEmpty() ||
                topStops.isNotEmpty() ||
                topFavorites.isNotEmpty() ||
                addresses.isNotEmpty() ||
                addressLoading

            if (!hasAnyResult) {
                item(key = "search-empty") {
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md)
                    ) {
                        SearchEmptyWithAddressHint(
                            emptyMessage = "Không tìm thấy kết quả cho \"$activeQuery\".",
                            addressSearchState = addressSearchState,
                            messageStyle = MaterialTheme.typography.bodyLarge,
                            hintStyle = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                item(key = "grouped-results-card") {
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            var renderedSection = false
                            if (topRoutes.isNotEmpty()) {
                                renderedSection = true
                                HomeSearchRouteGroup(routes = topRoutes, onOpenRoute = onOpenRoute)
                            }
                            if (topStops.isNotEmpty()) {
                                if (renderedSection) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                renderedSection = true
                                HomeSearchStopGroup(stops = topStops, onOpenStation = onOpenStation)
                            }
                            if (topFavorites.isNotEmpty()) {
                                if (renderedSection) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                renderedSection = true
                                HomeSearchFavoriteGroup(favorites = topFavorites, onPickFavorite = onPickFavorite)
                            }
                            if (addresses.isNotEmpty() || addressLoading) {
                                if (renderedSection) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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

private fun LazyListScope.addressGroupCardItem(
    key: String,
    addresses: List<GeocodePlace>,
    loading: Boolean,
    onSelectAddress: (PlacePoint) -> Unit
) {
    if (addresses.isEmpty() && !loading) return
    item(key = key) {
        AppCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AddressGroupSection(
                    addresses = addresses,
                    loading = loading,
                    onSelectAddress = onSelectAddress
                )
            }
        }
    }
}

@Composable
private fun HomeSearchRouteGroup(
    routes: List<SearchResult.RouteResult>,
    onOpenRoute: (routeId: Int) -> Unit
) {
    SearchSectionHeader(title = "Tuyến", tagPrefix = "search-group")
    routes.forEachIndexed { idx, route ->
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
            RouteBadgePill(label = "Tuyến ${route.routeNo}")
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

@Composable
private fun HomeSearchStopGroup(
    stops: List<SearchResult.StopResult>,
    onOpenStation: (stationId: Int) -> Unit
) {
    SearchSectionHeader(title = "Trạm", tagPrefix = "search-group")
    stops.forEachIndexed { idx, stop ->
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

@Composable
private fun HomeSearchFavoriteGroup(
    favorites: List<SearchResult.SavedStopResult>,
    onPickFavorite: (SearchResult.SavedStopResult) -> Unit
) {
    SearchSectionHeader(title = "Yêu thích", tagPrefix = "search-group")
    favorites.forEachIndexed { idx, favorite ->
        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Spacing.minTouchTarget)
                .clickable { onPickFavorite(favorite) }
                .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                .testTag("search-favorite-${favorite.stationId}"),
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
                if (favorite.address.isNotBlank()) {
                    Text(
                        text = favorite.address,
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

@Composable
private fun AddressGroupSection(
    addresses: List<GeocodePlace>,
    loading: Boolean,
    onSelectAddress: (PlacePoint) -> Unit
) {
    SearchSectionHeader(title = "Địa chỉ", tagPrefix = "search-group")
    if (loading) {
        AddressSearchLoadingRow(testTag = "search-address-loading")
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
