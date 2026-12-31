package com.travelgo.app.feature.map.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AddressSearchLoadingRow
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppPillSearchField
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
import com.travelgo.app.core.model.Stop

internal const val MAX_MAP_SEARCH_ROUTES = 3
internal const val MAX_MAP_SEARCH_STOPS = 3

internal data class MapSearchOverlayState(
    val query: String,
    val searching: Boolean,
    val routeResults: List<SearchResult.RouteResult>,
    val stopsFound: List<Stop>,
    val addressSearchState: AddressSearchState,
    val savedStopIds: Set<Int>,
    val focusedStop: Stop?
)

internal data class MapSearchOverlayActions(
    val onQueryChange: (String) -> Unit,
    val onOpenRouteSearch: ((Stop?) -> Unit)?,
    val onRoute: (Int) -> Unit,
    val onSelectStop: (Int) -> Unit,
    val onSelectAddress: ((PlacePoint) -> Unit)?,
    val onToggleSavedStop: ((Int) -> Unit)?,
    val onSearchBarHeightChanged: (Int) -> Unit
)

@Composable
internal fun MapSearchOverlay(
    overlayState: MapSearchOverlayState,
    actions: MapSearchOverlayActions,
    modifier: Modifier = Modifier
) {
    val topRoutes = overlayState.routeResults.take(MAX_MAP_SEARCH_ROUTES)
    val topStops = overlayState.stopsFound.take(MAX_MAP_SEARCH_STOPS)
    val addresses = (overlayState.addressSearchState as? AddressSearchState.Success)
        ?.items
        .orEmpty()
        .filterNot { it.outOfServiceArea }
        .take(GEOCODE_MAX_RESULTS)
    val addressLoading = overlayState.addressSearchState is AddressSearchState.Loading
    val hasAnyResult = topRoutes.isNotEmpty() ||
        topStops.isNotEmpty() ||
        addresses.isNotEmpty() ||
        addressLoading
    val searchItemColors = ListItemDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        AppPillSearchField(
            value = overlayState.query,
            onValueChange = actions.onQueryChange,
            placeholder = "Tìm trạm, tuyến, địa chỉ...",
            modifier = Modifier.onSizeChanged { actions.onSearchBarHeightChanged(it.height) },
            inputTag = "map-search-input",
            clearTag = "map-search-clear",
            clearContentDescription = "Xóa tìm trạm",
            trailingContent = if (actions.onOpenRouteSearch != null && overlayState.query.isEmpty()) {
                {
                    IconButton(
                        onClick = { actions.onOpenRouteSearch.invoke(overlayState.focusedStop) },
                        modifier = Modifier.testTag("map-directions-shortcut")
                    ) {
                        Surface(
                            modifier = Modifier.size(36.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Directions,
                                    contentDescription = "Chỉ đường",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                null
            }
        )
        if (overlayState.searching) {
            AppCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
            ) {
                LazyColumn(modifier = Modifier.testTag("map-search-results")) {
                    mapSearchRouteItems(
                        routes = topRoutes,
                        itemColors = searchItemColors,
                        onRoute = actions.onRoute
                    )
                    mapSearchStopItems(
                        stops = topStops,
                        savedStopIds = overlayState.savedStopIds,
                        itemColors = searchItemColors,
                        onSelectStop = actions.onSelectStop,
                        onToggleSavedStop = actions.onToggleSavedStop
                    )
                    mapSearchAddressItems(
                        addresses = addresses,
                        loading = addressLoading,
                        itemColors = searchItemColors,
                        onSelectAddress = actions.onSelectAddress
                    )
                    if (!hasAnyResult) {
                        item(key = "map-search-empty") {
                            SearchEmptyWithAddressHint(
                                emptyMessage = "Không tìm thấy kết quả phù hợp.",
                                addressSearchState = overlayState.addressSearchState
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.mapSearchRouteItems(
    routes: List<SearchResult.RouteResult>,
    itemColors: ListItemColors,
    onRoute: (Int) -> Unit
) {
    if (routes.isEmpty()) return
    item(key = "map-routes-header") {
        SearchSectionHeader(title = "Tuyến", tagPrefix = "map-search-group")
    }
    items(routes, key = { "route-${it.routeId}" }) { route ->
        ListItem(
            colors = itemColors,
            leadingContent = {
                RouteBadgePill(
                    label = "Tuyến ${route.routeNo}",
                    showBusIcon = false
                )
            },
            headlineContent = {
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            modifier = Modifier
                .clickable { onRoute(route.routeId) }
                .testTag("map-search-route-${route.routeId}")
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun LazyListScope.mapSearchStopItems(
    stops: List<Stop>,
    savedStopIds: Set<Int>,
    itemColors: ListItemColors,
    onSelectStop: (Int) -> Unit,
    onToggleSavedStop: ((Int) -> Unit)?
) {
    if (stops.isEmpty()) return
    item(key = "map-stops-header") {
        SearchSectionHeader(title = "Trạm", tagPrefix = "map-search-group")
    }
    items(stops, key = { "stop-${it.id}" }) { stop ->
        ListItem(
            colors = itemColors,
            leadingContent = {
                Icon(
                    imageVector = Icons.Outlined.DirectionsBus,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            headlineContent = {
                Text(
                    text = stop.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            supportingContent = if (stop.address.isNotBlank()) {
                {
                    Text(
                        text = stop.address,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                null
            },
            trailingContent = if (onToggleSavedStop != null) {
                {
                    val isSaved = stop.id in savedStopIds
                    IconButton(onClick = { onToggleSavedStop(stop.id) }) {
                        Icon(
                            imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (isSaved) "Bỏ lưu ${stop.name}" else "Lưu ${stop.name}",
                            tint = if (isSaved) FavoriteYellow else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                null
            },
            modifier = Modifier
                .clickable { onSelectStop(stop.id) }
                .testTag("map-search-stop-${stop.id}")
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun LazyListScope.mapSearchAddressItems(
    addresses: List<GeocodePlace>,
    loading: Boolean,
    itemColors: ListItemColors,
    onSelectAddress: ((PlacePoint) -> Unit)?
) {
    if (addresses.isEmpty() && !loading) return
    item(key = "map-addresses-header") {
        SearchSectionHeader(title = "Địa chỉ", tagPrefix = "map-search-group")
    }
    if (loading) {
        item(key = "map-address-loading") {
            AddressSearchLoadingRow(testTag = "map-search-address-loading")
        }
    } else {
        itemsIndexed(
            items = addresses,
            key = { idx, place -> "addr-$idx-${place.location.latitude}-${place.location.longitude}" }
        ) { idx, place ->
            ListItem(
                colors = itemColors,
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                },
                headlineContent = {
                    Text(
                        text = place.shortName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                supportingContent = if (place.secondaryAddress.isNotBlank()) {
                    {
                        Text(
                            text = place.secondaryAddress,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .clickable(enabled = onSelectAddress != null) {
                        onSelectAddress?.invoke(place.toPlacePoint())
                    }
                    .testTag("map-search-address-$idx")
            )
            if (idx < addresses.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}
