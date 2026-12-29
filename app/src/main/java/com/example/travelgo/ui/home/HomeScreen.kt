package com.example.travelgo.ui.home

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.HOME_LABEL
import com.example.travelgo.domain.SearchResult
import com.example.travelgo.domain.WORK_LABEL
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.RouteBadgePill
import com.example.travelgo.ui.components.StitchCard
import com.example.travelgo.ui.components.StitchHeader
import com.example.travelgo.ui.components.StitchPillSearchField
import com.example.travelgo.ui.components.StitchSkeletonCard
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.theme.Spacing
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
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
        StitchHeader {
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
            StitchPillSearchField(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeOverviewContent(
    state: HomeUiState,
    online: Boolean,
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenRoutesTab: () -> Unit,
    onOpenFavorites: () -> Unit,
    onTileError: (Boolean) -> Unit,
    onOpenCommute: (fromId: Long, toId: Long) -> Unit,
    onOpenStation: (stationId: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home-overview-list"),
        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        item(key = "quick-actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    icon = Icons.AutoMirrored.Outlined.AltRoute,
                    label = "Tuyến xe",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = onOpenRoutesTab,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home-routes-shortcut")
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
                StitchCard(
                    modifier = Modifier
                        .fillMaxWidth()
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
                StitchCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .testTag("home-map-preview")
                        .semantics {
                            onClick(label = "Mở bản đồ") {
                                onOpenMapTab()
                                true
                            }
                        }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        TravelGoMap(
                            modifier = Modifier.fillMaxSize(),
                            mode = MapMode.Preview,
                            offline = !online,
                            previewCenter = state.previewCenter,
                            tileErrorMessage = if (state.tileError) "Không tải được bản đồ." else null,
                            onTap = { onOpenMapTab() },
                            onTileError = onTileError,
                            attributionAlignment = Alignment.BottomEnd
                        )
                        Surface(
                            onClick = onOpenMapTab,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(Spacing.sm)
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

        item(key = "commute") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lộ trình quen thuộc",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = onOpenFavorites,
                        modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                    ) {
                        Text("Sửa")
                    }
                }
                val commute = state.commutePair
                if (commute != null) {
                    val (home, work) = commute
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        CommuteCard(
                            icon = Icons.Outlined.Home,
                            iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            fromLabel = HOME_LABEL,
                            toLabel = WORK_LABEL,
                            arrowTint = MaterialTheme.colorScheme.primary,
                            onClick = { onOpenCommute(home.id, work.id) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("commute-home-to-work")
                        )
                        CommuteCard(
                            icon = Icons.Outlined.WorkOutline,
                            iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            fromLabel = WORK_LABEL,
                            toLabel = HOME_LABEL,
                            arrowTint = MaterialTheme.colorScheme.tertiary,
                            onClick = { onOpenCommute(work.id, home.id) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("commute-work-to-home")
                        )
                    }
                } else {
                    StitchCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Text(
                                text = "Gán $HOME_LABEL và $WORK_LABEL để dùng lộ trình quen thuộc.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = onOpenFavorites,
                                modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                            ) {
                                Text("Địa điểm yêu thích")
                            }
                        }
                    }
                }
            }
        }

        if (state.initializing) {
            item(key = "nearest-skeleton") {
                StitchSkeletonCard()
            }
        } else {
            state.nearestStop?.let { stop ->
                item(key = "nearest-stop") {
                    StitchCard(
                        onClick = { onOpenStation(stop.stationId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home-nearest-stop")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(Spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DirectionsBus,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stop.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${stop.distanceMeters.roundToInt()} m",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (stop.routeNumbers.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                    ) {
                                        stop.routeNumbers.take(4).forEachIndexed { idx, no ->
                                            RouteBadgePill(
                                                label = no,
                                                useTertiary = idx == 1,
                                                useSecondaryContainer = idx >= 2,
                                                showBusIcon = false
                                            )
                                        }
                                    }
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Xem chi tiết trạm",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Surface(
            modifier = Modifier.size(48.dp),
            shape = MaterialTheme.shapes.large,
            color = containerColor,
            contentColor = contentColor
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CommuteCard(
    icon: ImageVector,
    iconContainer: Color,
    iconTint: Color,
    fromLabel: String,
    toLabel: String,
    arrowTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    StitchCard(
        onClick = onClick,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = MaterialTheme.shapes.medium,
                color = iconContainer,
                contentColor = iconTint
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                Text(
                    text = fromLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = arrowTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = toLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}

@Composable
private fun UnifiedSearchResultsList(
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
                    StitchCard(modifier = Modifier.fillMaxWidth()) {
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
                    StitchCard(modifier = Modifier.fillMaxWidth()) {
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
                    StitchCard(modifier = Modifier.fillMaxWidth()) {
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
                                            if (route.special) {
                                                Text(
                                                    text = "Đặc biệt",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.tertiary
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
private fun SearchGroupHeader(title: String) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoriteRoleSheet(
    favorite: SearchResult.FavoriteResult,
    onDismiss: () -> Unit,
    onUseAsOrigin: () -> Unit,
    onUseAsDestination: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.lg)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                Text(
                    text = "Dùng làm điểm đi / điểm đến",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = favorite.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider()
            ListItem(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onUseAsOrigin)
                    .testTag("favorite-use-origin"),
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = {
                    Text("Dùng làm điểm đi", style = MaterialTheme.typography.bodyLarge)
                }
            )
            HorizontalDivider()
            ListItem(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onUseAsDestination)
                    .testTag("favorite-use-destination"),
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                },
                headlineContent = {
                    Text("Dùng làm điểm đến", style = MaterialTheme.typography.bodyLarge)
                }
            )
        }
    }
}
