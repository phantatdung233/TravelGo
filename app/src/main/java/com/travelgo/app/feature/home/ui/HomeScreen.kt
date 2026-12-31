package com.travelgo.app.feature.home.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelgo.app.R
import com.travelgo.app.core.designsystem.components.AppPillSearchField
import com.travelgo.app.core.designsystem.components.KeyboardDismissContainer
import com.travelgo.app.core.designsystem.components.rememberKeyboardDismissController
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

private val HomeSearchHeaderShape = RoundedCornerShape(
    topStart = 0.dp,
    topEnd = 0.dp,
    bottomStart = 28.dp,
    bottomEnd = 28.dp
)

@OptIn(ExperimentalFoundationApi::class)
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
    val listState = rememberLazyListState()
    val searchBarAtTop by remember(isIdle, listState) {
        derivedStateOf { !isIdle || listState.firstVisibleItemIndex >= 1 }
    }

    LaunchedEffect(isIdle) {
        if (!isIdle && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.scrollToItem(0)
        }
    }

    KeyboardDismissContainer(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        val keyboardDismiss = rememberKeyboardDismissController()

        BackHandler(enabled = !isIdle) {
            keyboardDismiss.dismiss()
            onClearSearch()
        }

        // Dùng một LazyColumn duy nhất với stickyHeader(key = "home-search-bar") cố định:
        // - Khi Idle: HomeHeroBanner cuộn tự nhiên; thanh tìm kiếm ghim gọn trên đỉnh khi cuộn xuống.
        // - Khi đang nhập (!Idle): HomeHeroBanner ẩn đi, thanh tìm kiếm luôn ghim ở đỉnh kể cả khi
        //   cuộn danh sách kết quả và giữ nguyên slot nên không bao giờ mất focus hay tụt bàn phím.
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag(if (isIdle) "home-overview-list" else "home-search-results"),
            contentPadding = PaddingValues(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (isIdle) {
                item(key = "hero-banner") {
                    HomeHeroBanner()
                }
            }

            stickyHeader(key = "home-search-bar") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = if (isIdle) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary,
                    contentColor = if (isIdle) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary,
                    shape = if (isIdle) RectangleShape else HomeSearchHeaderShape
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (searchBarAtTop) Modifier.statusBarsPadding() else Modifier)
                            .padding(
                                start = Spacing.md,
                                end = Spacing.md,
                                top = if (isIdle) Spacing.xxs else Spacing.xs,
                                bottom = if (isIdle) Spacing.xxs else Spacing.md
                            )
                    ) {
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
            }

            if (isIdle) {
                homeOverviewItems(
                    state = state,
                    online = online,
                    onOpenMapTab = {
                        keyboardDismiss.dismiss()
                        onOpenMapTab()
                    },
                    onOpenRouteSearch = {
                        keyboardDismiss.dismiss()
                        onOpenRouteSearch()
                    },
                    onOpenFareGuide = {
                        keyboardDismiss.dismiss()
                        onOpenFareGuide()
                    },
                    onOpenFavorites = {
                        keyboardDismiss.dismiss()
                        onOpenFavorites()
                    },
                    onTileError = onTileError,
                    onOpenRecentSearch = { entry ->
                        keyboardDismiss.dismiss()
                        onOpenRecentSearch(entry)
                    },
                    onOpenRoute = { routeId ->
                        keyboardDismiss.dismiss()
                        onOpenRoute(routeId)
                    },
                    onOpenStation = { stationId ->
                        keyboardDismiss.dismiss()
                        onOpenStation(stationId)
                    }
                )
            } else {
                unifiedSearchResultItems(
                    searchState = searchState,
                    addressSearchState = state.addressSearchState,
                    onRetry = onRetrySearch,
                    onOpenRoute = { routeId ->
                        keyboardDismiss.dismiss()
                        onOpenRoute(routeId)
                    },
                    onOpenStation = { stationId ->
                        keyboardDismiss.dismiss()
                        onOpenStation(stationId)
                    },
                    onPickFavorite = { favorite ->
                        keyboardDismiss.dismiss()
                        pendingFavorite = favorite
                    },
                    onSelectAddress = { point ->
                        keyboardDismiss.dismiss()
                        onSelectAddress(point)
                    }
                )
            }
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
