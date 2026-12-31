package com.travelgo.app.feature.home.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.Commute
import androidx.compose.material.icons.outlined.DepartureBoard
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsTransit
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelgo.app.R
import com.travelgo.app.core.designsystem.components.AppHeader
import com.travelgo.app.core.designsystem.components.AppPillSearchField
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.designsystem.theme.TravelGoLightColorScheme
import com.travelgo.app.core.domain.SearchResult
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.SearchHistoryEntry

private val HomeHeroBannerShape = RoundedCornerShape(
    topStart = 0.dp,
    topEnd = 0.dp,
    bottomStart = 24.dp,
    bottomEnd = 24.dp
)

@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onTileError: (Boolean) -> Unit,
    online: Boolean = true,
    onOpenFareGuide: () -> Unit = {},
    onOpenRecentSearch: (SearchHistoryEntry) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onClearSearch: () -> Unit = {},
    onRetrySearch: () -> Unit = {},
    onOpenRoute: (routeId: Int) -> Unit = { _ -> onOpenRouteSearch() },
    onOpenStation: (stationId: Int) -> Unit = {},
    onUseFavoriteAsOrigin: (PlacePoint) -> Unit = {},
    onUseFavoriteAsDestination: (PlacePoint) -> Unit = {},
    onSelectAddress: (PlacePoint) -> Unit = {}
) {
    var pendingFavorite by remember { mutableStateOf<SearchResult.FavoriteResult?>(null) }
    val searchState = state.searchState
    val isIdle = searchState is UnifiedSearchUiState.Idle

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        if (!isIdle) {
            AppHeader {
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
        }

        if (isIdle) {
            HomeOverviewContent(
                state = state,
                online = online,
                searchQuery = state.searchQuery,
                onSearchQueryChange = { next ->
                    if (next.isEmpty() && state.searchQuery.isNotEmpty()) {
                        onClearSearch()
                    } else {
                        onSearchQueryChange(next)
                    }
                },
                onOpenMapTab = onOpenMapTab,
                onOpenRouteSearch = onOpenRouteSearch,
                onOpenFareGuide = onOpenFareGuide,
                onOpenFavorites = onOpenFavorites,
                onTileError = onTileError,
                onOpenRecentSearch = onOpenRecentSearch,
                onOpenRoute = onOpenRoute,
                onOpenStation = onOpenStation,
                modifier = Modifier.weight(1f)
            )
        } else {
            UnifiedSearchResultsList(
                searchState = searchState,
                addressSearchState = state.addressSearchState,
                onRetry = onRetrySearch,
                onOpenRoute = onOpenRoute,
                onOpenStation = onOpenStation,
                onPickFavorite = { pendingFavorite = it },
                onSelectAddress = onSelectAddress,
                modifier = Modifier.weight(1f)
            )
        }
    }

    pendingFavorite?.let { favorite ->
        val point = PlacePoint(
            name = favorite.name,
            lat = favorite.lat,
            lng = favorite.lng,
            source = PlaceSource.Favorite
        )
        FavoriteRoleSheet(
            favorite = favorite,
            onDismiss = { pendingFavorite = null },
            onUseAsOrigin = {
                pendingFavorite = null
                onUseFavoriteAsOrigin(point)
            },
            onUseAsDestination = {
                pendingFavorite = null
                onUseFavoriteAsDestination(point)
            }
        )
    }
}

@Composable
internal fun HomeHeroBanner(modifier: Modifier = Modifier) {
    val iconStrip = remember {
        listOf(
            Icons.Outlined.DirectionsBus to -12f,
            Icons.Outlined.Commute to 8f,
            Icons.Outlined.DirectionsTransit to -6f,
            Icons.AutoMirrored.Outlined.AltRoute to 10f,
            Icons.Outlined.DepartureBoard to -8f,
            Icons.Outlined.DirectionsBus to 12f
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(HomeHeroBannerShape)
            .testTag("home-hero-banner")
    ) {
        Image(
            painter = painterResource(R.drawable.bg_home_hero_banner),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize()
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(
                    start = Spacing.md,
                    end = Spacing.md,
                    top = Spacing.xs,
                    bottom = Spacing.xs
                ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = RoundedCornerShape(11.dp),
                    color = Color.White.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(R.drawable.ic_travelgo_splash_logo),
                            contentDescription = "TravelGo",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = Spacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "TRAVELGO",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "XE BUÝT THÔNG MINH TP.HCM",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
                        ),
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
                Surface(
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("home-header-icon"),
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.20f),
                    contentColor = Color.White
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.DirectionsBus,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.testTag("home-hero-slogan"),
                shape = CircleShape,
                color = Color.White,
                shadowElevation = 2.dp
            ) {
                Text(
                    text = "Hôm nay bạn đi đâu?",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TravelGoLightColorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = 6.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                iconStrip.forEach { (icon, angle) ->
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.42f),
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(angle)
                    )
                }
            }
        }
    }
}
