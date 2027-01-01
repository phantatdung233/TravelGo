package com.travelgo.app.feature.home.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.travelgo.app.core.location.ObserveLocationUpdates
import com.travelgo.app.core.location.ObserveNetworkConnectivity
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.SearchHistoryEntry

@Composable
fun HomeRoute(
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenFareGuide: () -> Unit = {},
    onOpenRecentSearch: (SearchHistoryEntry) -> Unit = {},
    onOpenRoute: (routeId: Int) -> Unit = { _ -> onOpenRouteSearch() },
    onOpenStation: (stationId: Int) -> Unit = {},
    onUseFavoriteAsOrigin: (PlacePoint) -> Unit = {},
    onUseFavoriteAsDestination: (PlacePoint) -> Unit = {},
    onSelectAddress: (PlacePoint) -> Unit = {},
    model: HomeViewModel = hiltViewModel()
) {
    val state by model.state.collectAsState()
    var online by remember { mutableStateOf(true) }

    ObserveNetworkConnectivity { isOnline ->
        online = isOnline
        if (isOnline) {
            model.updateTileError(false)
        }
    }

    ObserveLocationUpdates(
        enabled = true,
        emitNullWhenUnavailable = true,
        onLocation = model::updateLocation
    )

    HomeScreen(
        state = state,
        online = online,
        onOpenMapTab = onOpenMapTab,
        onOpenRouteSearch = onOpenRouteSearch,
        onOpenFavorites = onOpenFavorites,
        onTileError = model::updateTileError,
        onOpenFareGuide = onOpenFareGuide,
        onOpenRecentSearch = onOpenRecentSearch,
        onSearchQueryChange = model::updateSearchQuery,
        onClearSearch = model::clearSearch,
        onRetrySearch = model::retryBaselineLoad,
        onOpenRoute = onOpenRoute,
        onOpenStation = onOpenStation,
        onUseFavoriteAsOrigin = onUseFavoriteAsOrigin,
        onUseFavoriteAsDestination = onUseFavoriteAsDestination,
        onSelectAddress = onSelectAddress
    )
}
