package com.example.travelgo.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.SearchResult
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.theme.Spacing

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onTileError: (Boolean) -> Unit,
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

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text("TravelGo", style = MaterialTheme.typography.headlineSmall)
            if (state.initializing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home-search-input"),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                label = { Text("Tìm tuyến, trạm, địa điểm yêu thích") },
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = onClearSearch,
                            modifier = Modifier.testTag("home-search-clear")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Xoá từ khoá")
                        }
                    }
                }
            )
        }

        val searchState = state.searchState
        if (searchState is UnifiedSearchUiState.Idle) {
            HomeOverviewContent(
                state = state,
                onOpenMapTab = onOpenMapTab,
                onOpenRouteSearch = onOpenRouteSearch,
                onOpenFavorites = onOpenFavorites,
                onTileError = onTileError,
                onOpenCommute = onOpenCommute,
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
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onTileError: (Boolean) -> Unit,
    onOpenCommute: (fromId: Long, toId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .testTag("home-map-preview")
                    .semantics {
                        onClick(label = "Mở bản đồ") {
                            onOpenMapTab()
                            true
                        }
                    },
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                TravelGoMap(
                    modifier = Modifier.fillMaxSize(),
                    mode = MapMode.Preview,
                    previewCenter = state.previewCenter,
                    tileErrorMessage = if (state.tileError) "Không tải được bản đồ." else null,
                    onTap = { onOpenMapTab() },
                    onTileError = onTileError
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("Lối tắt", style = MaterialTheme.typography.titleMedium)
                val commute = state.commutePair
                if (commute != null) {
                    val (home, work) = commute
                    val chipColors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        labelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        AssistChip(
                            onClick = { onOpenCommute(home.id, work.id) },
                            label = { Text("Nhà → Nơi làm việc") },
                            colors = chipColors,
                            modifier = Modifier.testTag("commute-home-to-work")
                        )
                        AssistChip(
                            onClick = { onOpenCommute(work.id, home.id) },
                            label = { Text("Nơi làm việc → Nhà") },
                            colors = chipColors,
                            modifier = Modifier.testTag("commute-work-to-home")
                        )
                    }
                    TextButton(onClick = onOpenFavorites) {
                        Text("Quản lý địa điểm yêu thích")
                    }
                } else {
                    Text(
                        "Gán Nhà và Nơi làm việc để dùng lộ trình quen thuộc.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TextButton(onClick = onOpenFavorites) { Text("Địa điểm yêu thích") }
                }
                AssistChip(onClick = onOpenMapTab, label = { Text("Trạm gần tôi") })
                Button(
                    onClick = onOpenRouteSearch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Spacing.minTouchTarget)
                        .testTag("home-route-search-cta")
                ) {
                    Text("Tìm đường")
                }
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
        contentPadding = PaddingValues(bottom = Spacing.md)
    ) {
        when (searchState) {
            UnifiedSearchUiState.Idle -> Unit
            is UnifiedSearchUiState.ShortQuery -> {
                item(key = "short-query-hint") {
                    Text(
                        text = "Nhập ít nhất 2 ký tự để lọc tuyến, trạm và địa điểm yêu thích.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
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
            is UnifiedSearchUiState.Empty -> {
                item(key = "search-empty") {
                    Text(
                        text = "Không tìm thấy kết quả cho \"${searchState.query}\".",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.md)
                    )
                }
            }
            is UnifiedSearchUiState.Success -> {
                val results = searchState.results
                if (results.routes.isNotEmpty()) {
                    item(key = "header-routes") {
                        SearchGroupHeader("Tuyến")
                    }
                    items(results.routes, key = { "route-${it.routeId}" }) { route ->
                        ListItem(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenRoute(route.routeId) }
                                .testTag("search-route-${route.routeId}"),
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Outlined.DirectionsBus,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            headlineContent = {
                                Text(route.routeNo, style = MaterialTheme.typography.titleMedium)
                            },
                            supportingContent = {
                                Column {
                                    Text(route.name, style = MaterialTheme.typography.bodyLarge)
                                    if (route.endpoints.isNotEmpty()) {
                                        Text(
                                            route.endpoints,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (route.special) {
                                        Text(
                                            "Tuyến đặc biệt — không tham gia tìm đường",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        )
                        HorizontalDivider()
                    }
                }

                if (results.stops.isNotEmpty()) {
                    item(key = "header-stops") {
                        SearchGroupHeader("Trạm")
                    }
                    items(results.stops, key = { "stop-${it.stationId}" }) { stop ->
                        ListItem(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenStation(stop.stationId) }
                                .testTag("search-stop-${stop.stationId}"),
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            headlineContent = {
                                Text(stop.name, style = MaterialTheme.typography.titleMedium)
                            },
                            supportingContent = if (stop.address.isNotBlank()) {
                                {
                                    Text(
                                        stop.address,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                null
                            }
                        )
                        HorizontalDivider()
                    }
                }

                if (results.favorites.isNotEmpty()) {
                    item(key = "header-favorites") {
                        SearchGroupHeader("Địa điểm yêu thích")
                    }
                    items(results.favorites, key = { "favorite-${it.placeId}" }) { favorite ->
                        val meta = listOfNotNull(favorite.label, favorite.group)
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .joinToString(" · ")
                        ListItem(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPickFavorite(favorite) }
                                .testTag("search-favorite-${favorite.placeId}"),
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Outlined.Bookmark,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            headlineContent = {
                                Text(favorite.name, style = MaterialTheme.typography.titleMedium)
                            },
                            supportingContent = if (meta.isNotEmpty()) {
                                {
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                null
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }

        item(key = "action-find-address") {
            ListItem(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onFindAddress(activeQuery) }
                    .testTag("search-find-address"),
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = {
                    Text("Tìm địa chỉ", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = if (activeQuery.isNotBlank()) {
                    {
                        Text(
                            text = "Tìm \"$activeQuery\" trên OpenStreetMap",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    null
                }
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun SearchGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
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
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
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
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = {
                    Text("Dùng làm điểm đến", style = MaterialTheme.typography.bodyLarge)
                }
            )
        }
    }
}
