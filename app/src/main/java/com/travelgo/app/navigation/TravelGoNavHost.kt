package com.travelgo.app.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.travelgo.app.core.designsystem.map.LocalTabActive
import com.travelgo.app.core.model.ThemeMode
import com.travelgo.app.feature.dataupdate.ui.DataVersionScreen
import com.travelgo.app.feature.dataupdate.ui.DataVersionViewModel
import com.travelgo.app.feature.dataupdate.ui.toSummary
import com.travelgo.app.feature.fareguide.ui.FareGuideScreen
import com.travelgo.app.feature.fareguide.ui.FareGuideViewModel
import com.travelgo.app.feature.favorites.ui.FavoritesScreen
import com.travelgo.app.feature.favorites.ui.FavoritesViewModel
import com.travelgo.app.feature.history.ui.SearchHistoryScreen
import com.travelgo.app.feature.history.ui.SearchHistoryViewModel
import com.travelgo.app.feature.home.ui.HomeRoute
import com.travelgo.app.feature.home.ui.HomeViewModel
import com.travelgo.app.feature.journey.ui.RouteSearchRoute
import com.travelgo.app.feature.map.ui.MapRoute
import com.travelgo.app.feature.map.ui.MapViewModel
import com.travelgo.app.feature.map.ui.StationDetailScreen
import com.travelgo.app.feature.placesearch.ui.PlaceSearchSheet
import com.travelgo.app.feature.placesearch.ui.PlaceSearchViewModel
import com.travelgo.app.feature.routes.ui.RouteDetailScreen
import com.travelgo.app.feature.routes.ui.RouteDetailViewModel
import com.travelgo.app.feature.routes.ui.RoutesScreen
import com.travelgo.app.feature.routes.ui.RoutesViewModel
import com.travelgo.app.feature.settings.ui.SettingsScreen

@Composable
fun TravelGoNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    currentRoute: String? = null,
    activeTab: TopLevelDestination = TopLevelDestination.HOME,
    tabSwitchSignal: Int = 0,
    onSelectTab: (TopLevelDestination) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {}
) {
    val sharedOwner = checkNotNull(LocalViewModelStoreOwner.current)

    val homeModel: HomeViewModel = hiltViewModel(sharedOwner)
    val mapModel: MapViewModel = hiltViewModel(sharedOwner)
    val mapState by mapModel.state.collectAsState()
    val routesModel: RoutesViewModel = hiltViewModel(sharedOwner)
    val dataVersionModel: DataVersionViewModel = hiltViewModel(sharedOwner)
    val dataVersionState by dataVersionModel.state.collectAsState()
    val serverEndpointState by dataVersionModel.serverEndpointState.collectAsState()
    val favoritesModel: FavoritesViewModel = hiltViewModel(sharedOwner)
    val favoritesState by favoritesModel.state.collectAsState()
    val placeSearchModel: PlaceSearchViewModel = hiltViewModel(sharedOwner)
    val placeSearchState by placeSearchModel.state.collectAsState()

    val mountedTabs = remember { mutableStateListOf(activeTab) }
    if (activeTab !in mountedTabs) {
        mountedTabs.add(activeTab)
    }

    var showHomePlaceSearch by rememberSaveable { mutableStateOf(false) }
    val favoriteOverlayState = rememberFavoriteSaveOverlayState(tabSwitchSignal)

    LaunchedEffect(tabSwitchSignal) {
        if (tabSwitchSignal > 0) {
            showHomePlaceSearch = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = NavRoutes.MAIN_TABS,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
            modifier = Modifier.fillMaxSize()
        ) {
            composable(NavRoutes.MAIN_TABS) {
                BackHandler(enabled = activeTab != TopLevelDestination.HOME) {
                    onSelectTab(TopLevelDestination.HOME)
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    mountedTabs.forEach { destination ->
                        val isActive = destination == activeTab
                        val tabModifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (isActive) 1f else 0f)
                            .graphicsLayer {
                                alpha = if (isActive) 1f else 0f
                                translationX = if (isActive) 0f else size.width * 2f
                            }
                            .then(if (isActive) Modifier else Modifier.clearAndSetSemantics {})
                        Box(modifier = tabModifier) {
                            CompositionLocalProvider(LocalTabActive provides isActive) {
                                when (destination) {
                                    TopLevelDestination.HOME -> HomeRoute(
                                        model = homeModel,
                                        onOpenMapTab = { onSelectTab(TopLevelDestination.MAP) },
                                        onOpenRouteSearch = { navController.navigate(NavRoutes.routeSearch()) },
                                        onOpenFavorites = { navController.navigate(NavRoutes.FAVORITES) },
                                        onOpenRoutesTab = { onSelectTab(TopLevelDestination.ROUTES) },
                                        onOpenCommute = { fromId, toId ->
                                            navController.navigate(NavRoutes.routeSearch(fromId = fromId, toId = toId))
                                        },
                                        onOpenRoute = { routeId ->
                                            navController.navigate(NavRoutes.routeDetail(routeId))
                                        },
                                        onOpenStation = { stationId ->
                                            navController.navigate(NavRoutes.stationDetail(stationId))
                                        },
                                        onUseFavoriteAsOrigin = { placeId ->
                                            navController.navigate(NavRoutes.routeSearch(fromId = placeId))
                                        },
                                        onUseFavoriteAsDestination = { placeId ->
                                            navController.navigate(NavRoutes.routeSearch(toId = placeId))
                                        },
                                        onFindAddress = { query ->
                                            placeSearchModel.reset(initialQuery = query)
                                            showHomePlaceSearch = true
                                        }
                                    )

                                    TopLevelDestination.SETTINGS -> SettingsScreen(
                                        onDataVersion = { navController.navigate(NavRoutes.DATA_VERSION) },
                                        onFavorites = { navController.navigate(NavRoutes.FAVORITES) },
                                        onSearchHistory = { navController.navigate(NavRoutes.SEARCH_HISTORY) },
                                        onFareGuide = { navController.navigate(NavRoutes.FARE_GUIDE) },
                                        themeMode = themeMode,
                                        onThemeModeChange = onThemeModeChange,
                                        dataVersionSummary = dataVersionState.toSummary()
                                    )

                                    TopLevelDestination.MAP -> MapRoute(
                                        model = mapModel,
                                        onStation = { navController.navigate(NavRoutes.stationDetail(it)) },
                                        onRoute = { navController.navigate(NavRoutes.routeDetail(it)) },
                                        onOpenRouteSearch = { stop ->
                                            navController.navigate(NavRoutes.routeSearch(destStop = stop))
                                        },
                                        onFindAddress = { query ->
                                            placeSearchModel.reset(initialQuery = query)
                                            showHomePlaceSearch = true
                                        },
                                        onSaveStop = favoriteOverlayState::openSaveStop
                                    )

                                    TopLevelDestination.ROUTES -> {
                                        val state by routesModel.state.collectAsState()
                                        RoutesScreen(
                                            state = state,
                                            onQuery = routesModel::setQuery,
                                            onRetry = routesModel::retry,
                                            onFilter = routesModel::setFilter,
                                            onClearFilters = routesModel::clearFilters,
                                            onToggleSaved = routesModel::toggleSaved,
                                            onOpenMap = { onSelectTab(TopLevelDestination.MAP) },
                                            onRoute = { route -> navController.navigate(NavRoutes.routeDetail(route.id)) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            composable(NavRoutes.ROUTE_DETAIL_PATTERN) {
                val model: RouteDetailViewModel = hiltViewModel()
                val state by model.state.collectAsState()
                RouteDetailScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSelect = model::select,
                    onStation = { id -> navController.navigate(NavRoutes.stationDetail(id)) },
                    onRetry = { model.load() },
                    onToggleSaved = model::toggleSaved
                )
            }

            composable(NavRoutes.STATION_DETAIL_PATTERN) { entry ->
                StationDetailScreen(
                    id = entry.arguments?.getString(NavRoutes.ARG_STATION_ID)?.toIntOrNull(),
                    onBack = { navController.popBackStack() },
                    onRoute = { navController.navigate(NavRoutes.routeDetail(it)) },
                    model = mapModel,
                    onSaveStop = favoriteOverlayState::openSaveStop,
                    onFindRouteToStop = { stop ->
                        navController.navigate(NavRoutes.routeSearch(destStop = stop))
                    }
                )
            }

            composable(NavRoutes.FAVORITES) {
                FavoritesScreen(
                    state = favoritesState,
                    onBack = { navController.popBackStack() },
                    onRetry = favoritesModel::retry,
                    onSaveEdit = { place, name, label, group ->
                        favoritesModel.updateFavorite(
                            place = place.copy(name = name, label = label, group = group),
                            defaultName = place.name
                        )
                    },
                    onMoveToGroup = favoritesModel::moveToGroup,
                    onDelete = favoritesModel::deleteFavorite,
                    onConfirmConflict = favoritesModel::confirmPendingConflict,
                    onDismissConflict = favoritesModel::dismissPendingConflict,
                    onClearActionError = favoritesModel::clearActionError,
                    onAddPlace = favoriteOverlayState::openAddPlace,
                    onOpenRoute = { routeId -> navController.navigate(NavRoutes.routeDetail(routeId)) },
                    onToggleSavedRoute = favoritesModel::toggleSavedRoute
                )
            }

            composable(
                route = NavRoutes.ROUTE_SEARCH_PATTERN,
                arguments = NavRoutes.routeSearchArguments
            ) {
                RouteSearchRoute(
                    onBack = { navController.popBackStack() },
                    onOpenAddressSearch = { placeSearchModel.reset() },
                    addressSearchContent = { _, near, onSelect, onDismiss ->
                        PlaceSearchSheet(
                            state = placeSearchState,
                            onQueryChange = placeSearchModel::updateQuery,
                            onSearch = { placeSearchModel.submitSearch(near) },
                            onCancel = placeSearchModel::cancelSearch,
                            onSelect = onSelect,
                            onDismiss = onDismiss
                        )
                    }
                )
            }

            composable(NavRoutes.DATA_VERSION) {
                LaunchedEffect(Unit) {
                    dataVersionModel.refresh()
                }
                DataVersionScreen(
                    state = dataVersionState,
                    onRetry = dataVersionModel::retry,
                    onBack = { navController.popBackStack() },
                    onCheckForUpdates = dataVersionModel::checkForUpdates,
                    onCancelUpdateCheck = dataVersionModel::cancelUpdateCheck,
                    onDismissUpdateFeedback = dataVersionModel::dismissUpdateFeedback,
                    serverEndpointState = serverEndpointState,
                    onSaveServerUrl = dataVersionModel::updateServerUrl,
                    onResetServerUrl = dataVersionModel::resetServerUrl
                )
            }

            composable(NavRoutes.SEARCH_HISTORY) {
                val model: SearchHistoryViewModel = hiltViewModel()
                val state by model.state.collectAsState()
                SearchHistoryScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSelectEntry = { entry ->
                        navController.navigate(
                            NavRoutes.routeSearch(
                                origin = entry.toOriginPoint(),
                                destination = entry.toDestinationPoint()
                            )
                        )
                    },
                    onDeleteEntry = model::delete,
                    onClearAll = model::clearAll,
                    onRetry = model::retry
                )
            }

            composable(NavRoutes.FARE_GUIDE) {
                val model: FareGuideViewModel = hiltViewModel()
                val state by model.state.collectAsState()
                FareGuideScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onRetry = model::retry
                )
            }
        }

        FavoriteMapPinOverlay(overlayState = favoriteOverlayState)
    }

    FavoriteSaveOverlaySheets(
        overlayState = favoriteOverlayState,
        favoritesState = favoritesState,
        favoritesModel = favoritesModel,
        stations = mapState.index?.stops?.values?.toList().orEmpty(),
        placeSearchState = placeSearchState,
        placeSearchModel = placeSearchModel,
        snackbarHostState = snackbarHostState,
        suppressConflictDialog = currentRoute == NavRoutes.FAVORITES || showHomePlaceSearch
    )

    if (showHomePlaceSearch && !favoriteOverlayState.hasActiveSheet) {
        PlaceSearchSheet(
            state = placeSearchState,
            onQueryChange = placeSearchModel::updateQuery,
            onSearch = { placeSearchModel.submitSearch() },
            onCancel = placeSearchModel::cancelSearch,
            onSelect = { point ->
                showHomePlaceSearch = false
                navController.navigate(NavRoutes.routeSearch(destination = point))
            },
            onDismiss = { showHomePlaceSearch = false }
        )
    }
}
