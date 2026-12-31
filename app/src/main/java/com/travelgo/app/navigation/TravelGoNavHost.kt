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
import androidx.compose.runtime.remember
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
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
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
    val routesModel: RoutesViewModel = hiltViewModel(sharedOwner)
    val dataVersionModel: DataVersionViewModel = hiltViewModel(sharedOwner)
    val favoritesModel: FavoritesViewModel = hiltViewModel(sharedOwner)
    val placeSearchModel: PlaceSearchViewModel = hiltViewModel(sharedOwner)

    val mountedTabs = remember { mutableStateListOf(activeTab) }
    if (activeTab !in mountedTabs) {
        mountedTabs.add(activeTab)
    }

    fun popSubScreen() {
        val current = navController.currentDestination?.route
        if (current != null &&
            current != NavRoutes.MAIN_TABS &&
            navController.previousBackStackEntry != null
        ) {
            navController.popBackStack()
        }
    }

    fun openOverlayOnMainMap(overlay: MapFocusOverlay) {
        mapModel.showFocusOverlay(overlay)
        onSelectTab(TopLevelDestination.MAP)
    }

    val isOnMainTabs = currentRoute == null || currentRoute == NavRoutes.MAIN_TABS

    Box(modifier = modifier.fillMaxSize()) {
        // Giữ tầng 5 tab chính bền vững ngoài NavHost để khi mở/thoát màn hình sâu
        // (Chi tiết tuyến, Chi tiết trạm, Tìm đường...) không huỷ và dựng lại MapView hay 5 tab.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (isOnMainTabs) 1f else 0f)
        ) {
            mountedTabs.forEach { destination ->
                val isActive = isOnMainTabs && destination == activeTab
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
                                onOpenFavorites = { onSelectTab(TopLevelDestination.FAVORITES) },
                                onOpenFareGuide = { navController.navigate(NavRoutes.FARE_GUIDE) },
                                onOpenRecentSearch = { entry ->
                                    navController.navigate(
                                        NavRoutes.routeSearch(
                                            origin = entry.toOriginPoint(),
                                            destination = entry.toDestinationPoint()
                                        )
                                    )
                                },
                                onOpenRoute = { routeId ->
                                    navController.navigate(NavRoutes.routeDetail(routeId))
                                },
                                onOpenStation = { stationId ->
                                    navController.navigate(NavRoutes.stationDetail(stationId))
                                },
                                onUseFavoriteAsOrigin = { point ->
                                    navController.navigate(NavRoutes.routeSearch(origin = point))
                                },
                                onUseFavoriteAsDestination = { point ->
                                    navController.navigate(NavRoutes.routeSearch(destination = point))
                                },
                                onSelectAddress = { point ->
                                    navController.navigate(NavRoutes.routeSearch(destination = point))
                                }
                            )

                            TopLevelDestination.MAP -> MapRoute(
                                model = mapModel,
                                onStation = { navController.navigate(NavRoutes.stationDetail(it)) },
                                onRoute = { navController.navigate(NavRoutes.routeDetail(it)) },
                                onOpenRouteSearch = { stop ->
                                    navController.navigate(NavRoutes.routeSearch(destStop = stop))
                                },
                                onSelectAddress = { point ->
                                    navController.navigate(NavRoutes.routeSearch(destination = point))
                                }
                            )

                            TopLevelDestination.ROUTES -> RoutesTabContent(
                                model = routesModel,
                                onOpenMap = { onSelectTab(TopLevelDestination.MAP) },
                                onRoute = { routeId -> navController.navigate(NavRoutes.routeDetail(routeId)) }
                            )

                            TopLevelDestination.FAVORITES -> FavoritesTabContent(
                                model = favoritesModel,
                                onOpenStation = { stationId ->
                                    navController.navigate(NavRoutes.stationDetail(stationId))
                                },
                                onOpenRoute = { routeId ->
                                    navController.navigate(NavRoutes.routeDetail(routeId))
                                }
                            )

                            TopLevelDestination.SETTINGS -> SettingsTabContent(
                                dataVersionModel = dataVersionModel,
                                onDataVersion = { navController.navigate(NavRoutes.DATA_VERSION) },
                                onSearchHistory = { navController.navigate(NavRoutes.SEARCH_HISTORY) },
                                onFareGuide = { navController.navigate(NavRoutes.FARE_GUIDE) },
                                themeMode = themeMode,
                                onThemeModeChange = onThemeModeChange
                            )
                        }
                    }
                }
            }
        }

        NavHost(
            navController = navController,
            startDestination = NavRoutes.MAIN_TABS,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (isOnMainTabs) 0f else 2f)
        ) {
            composable(NavRoutes.MAIN_TABS) {
                BackHandler(enabled = activeTab != TopLevelDestination.HOME) {
                    onSelectTab(TopLevelDestination.HOME)
                }
            }

            composable(NavRoutes.ROUTE_DETAIL_PATTERN) {
                val model: RouteDetailViewModel = hiltViewModel()
                val state by model.state.collectAsState()
                RouteDetailScreen(
                    state = state,
                    onBack = ::popSubScreen,
                    onSelect = model::select,
                    onStation = { id -> navController.navigate(NavRoutes.stationDetail(id)) },
                    onRetry = { model.load() },
                    onToggleSaved = model::toggleSaved,
                    onOpenOnMap = ::openOverlayOnMainMap
                )
            }

            composable(NavRoutes.STATION_DETAIL_PATTERN) { entry ->
                StationDetailScreen(
                    id = entry.arguments?.getString(NavRoutes.ARG_STATION_ID)?.toIntOrNull(),
                    onBack = ::popSubScreen,
                    onRoute = { navController.navigate(NavRoutes.routeDetail(it)) },
                    model = mapModel,
                    onFindRouteToStop = { stop ->
                        navController.navigate(NavRoutes.routeSearch(destStop = stop))
                    }
                )
            }

            composable(
                route = NavRoutes.ROUTE_SEARCH_PATTERN,
                arguments = NavRoutes.routeSearchArguments
            ) {
                RouteSearchRoute(
                    onBack = ::popSubScreen,
                    onOpenHistory = { navController.navigate(NavRoutes.SEARCH_HISTORY) },
                    onOpenPlanOnMap = ::openOverlayOnMainMap,
                    onOpenAddressSearch = { placeSearchModel.reset() },
                    addressSearchContent = { _, near, onSelect, onDismiss ->
                        val placeSearchState by placeSearchModel.state.collectAsState()
                        PlaceSearchSheet(
                            state = placeSearchState,
                            onQueryChange = { placeSearchModel.updateQuery(it, near) },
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
                val dataVersionState by dataVersionModel.state.collectAsState()
                val serverEndpointState by dataVersionModel.serverEndpointState.collectAsState()
                DataVersionScreen(
                    state = dataVersionState,
                    onRetry = dataVersionModel::retry,
                    onBack = ::popSubScreen,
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
                    onBack = ::popSubScreen,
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
                    onBack = ::popSubScreen,
                    onRetry = model::retry
                )
            }
        }
    }
}

@Composable
private fun RoutesTabContent(
    model: RoutesViewModel,
    onOpenMap: () -> Unit,
    onRoute: (Int) -> Unit
) {
    val state by model.state.collectAsState()
    RoutesScreen(
        state = state,
        onQuery = model::setQuery,
        onRetry = model::retry,
        onToggleSaved = model::toggleSaved,
        onOpenMap = onOpenMap,
        onRoute = { route -> onRoute(route.id) }
    )
}

@Composable
private fun FavoritesTabContent(
    model: FavoritesViewModel,
    onOpenStation: (Int) -> Unit,
    onOpenRoute: (Int) -> Unit
) {
    val state by model.state.collectAsState()
    FavoritesScreen(
        state = state,
        onRetry = model::retry,
        onQueryChange = model::setQuery,
        onOpenStation = onOpenStation,
        onToggleSavedStop = model::toggleSavedStop,
        onOpenRoute = onOpenRoute,
        onToggleSavedRoute = model::toggleSavedRoute,
        onClearActionError = model::clearActionError
    )
}

@Composable
private fun SettingsTabContent(
    dataVersionModel: DataVersionViewModel,
    onDataVersion: () -> Unit,
    onSearchHistory: () -> Unit,
    onFareGuide: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    val dataVersionState by dataVersionModel.state.collectAsState()
    SettingsScreen(
        onDataVersion = onDataVersion,
        onSearchHistory = onSearchHistory,
        onFareGuide = onFareGuide,
        themeMode = themeMode,
        onThemeModeChange = onThemeModeChange,
        dataVersionSummary = dataVersionState.toSummary()
    )
}
