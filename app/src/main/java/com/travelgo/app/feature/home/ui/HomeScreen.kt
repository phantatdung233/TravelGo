package com.travelgo.app.feature.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppHeader
import com.travelgo.app.core.designsystem.components.AppPillSearchField
import com.travelgo.app.core.domain.SearchResult

@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onTileError: (Boolean) -> Unit,
    online: Boolean = true,
    onOpenRoutesTab: () -> Unit = {},
    onOpenCommute: (fromId: Long, toId: Long) -> Unit = { _, _ -> },
    onSearchQueryChange: (String) -> Unit = {},
    onClearSearch: () -> Unit = {},
    onRetrySearch: () -> Unit = {},
    onOpenRoute: (routeId: Int) -> Unit = { _ -> onOpenRouteSearch() },
    onOpenStation: (stationId: Int) -> Unit = {},
    onUseFavoriteAsOrigin: (placeId: Long) -> Unit = {},
    onUseFavoriteAsDestination: (placeId: Long) -> Unit = {},
    onFindAddress: (query: String) -> Unit = {}
) {
    var pendingFavorite by remember { mutableStateOf<SearchResult.FavoriteResult?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        AppHeader {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Hôm nay bạn đi đâu?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.DirectionsBus,
                            contentDescription = "TravelGo"
                        )
                    }
                }
            }
            AppPillSearchField(
                value = state.searchQuery,
                onValueChange = { next ->
                    if (next.isEmpty() && state.searchQuery.isNotEmpty()) {
                        onClearSearch()
                    } else {
                        onSearchQueryChange(next)
                    }
                },
                placeholder = "Tìm tuyến, trạm, địa chỉ...",
                inputTag = "home-search-input",
                clearTag = "home-search-clear"
            )
        }

        val searchState = state.searchState
        if (searchState is UnifiedSearchUiState.Idle) {
            HomeOverviewContent(
                state = state,
                online = online,
                onOpenMapTab = onOpenMapTab,
                onOpenRouteSearch = onOpenRouteSearch,
                onOpenRoutesTab = onOpenRoutesTab,
                onOpenFavorites = onOpenFavorites,
                onTileError = onTileError,
                onOpenCommute = onOpenCommute,
                onOpenStation = onOpenStation,
                modifier = Modifier.weight(1f)
            )
        } else {
            UnifiedSearchResultsList(
                searchState = searchState,
                onRetry = onRetrySearch,
                onOpenRoute = onOpenRoute,
                onOpenStation = onOpenStation,
                onPickFavorite = { pendingFavorite = it },
                onFindAddress = onFindAddress,
                modifier = Modifier.weight(1f)
            )
        }
    }

    pendingFavorite?.let { favorite ->
        FavoriteRoleSheet(
            favorite = favorite,
            onDismiss = { pendingFavorite = null },
            onUseAsOrigin = {
                pendingFavorite = null
                onUseFavoriteAsOrigin(favorite.placeId)
            },
            onUseAsDestination = {
                pendingFavorite = null
                onUseFavoriteAsDestination(favorite.placeId)
            }
        )
    }
}
