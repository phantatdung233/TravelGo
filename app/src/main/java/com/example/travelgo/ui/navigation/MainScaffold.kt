package com.example.travelgo.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.travelgo.TravelGoApplication
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.ui.favorites.FavoritesScreen
import com.example.travelgo.ui.favorites.FavoritesViewModel
import com.example.travelgo.ui.favorites.ReservedLabelConflictDialog
import com.example.travelgo.ui.favorites.SaveFavoriteRequest
import com.example.travelgo.ui.favorites.SaveFavoriteSheet
import com.example.travelgo.ui.home.HomeRoute
import com.example.travelgo.ui.map.MapRoute
import com.example.travelgo.ui.more.DataVersionScreen
import com.example.travelgo.ui.more.DataVersionViewModel
import com.example.travelgo.ui.more.MoreScreen
import com.example.travelgo.ui.placesearch.PlaceSearchSheet
import com.example.travelgo.ui.placesearch.PlaceSearchViewModel
import com.example.travelgo.ui.routes.RouteDetailScreen
import com.example.travelgo.ui.routes.RouteDetailViewModel
import com.example.travelgo.ui.routes.RoutesScreen
import com.example.travelgo.ui.routes.RoutesViewModel
import com.example.travelgo.ui.routesearch.RouteSearchRoute
import com.example.travelgo.ui.stations.StationDetailScreen
import com.example.travelgo.ui.theme.TravelGoTheme
import kotlinx.coroutines.launch

/**
 * Khung chính 4 tab cố định theo `DESIGN.md`.
 * Không có TopAppBar ở cấp khung; mỗi tab tự quản lý tiêu đề và vùng cuộn của mình.
 */
@Composable
fun MainScaffold(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    initialDestination: TopLevelDestination = TopLevelDestination.HOME
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }

    val stationTab = when (navController.previousBackStackEntry?.destination?.route) {
        TopLevelDestination.MAP.route -> TopLevelDestination.MAP
        TopLevelDestination.HOME.route -> TopLevelDestination.HOME
        else -> TopLevelDestination.ROUTES
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any {
                        it.route == destination.route ||
                            (destination == TopLevelDestination.HOME &&
                                it.route?.startsWith("routeSearch") == true) ||
                            (destination == TopLevelDestination.MORE &&
                                (it.route == "data-version" || it.route == "favorites")) ||
                            (destination == TopLevelDestination.ROUTES && it.route == "route/{routeId}") ||
                            (it.route == "station/{stationId}" && destination == stationTab)
                    } == true

                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            if (!selected) {
                                navController.openTab(destination)
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (selected) {
                                    destination.selectedIcon
                                } else {
                                    destination.unselectedIcon
                                },
                                contentDescription = destination.label
                            )
                        },
                        label = {
                            Text(text = destination.label)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        TravelGoNavHost(
            navController = navController,
            startDestination = initialDestination,
            snackbarHostState = snackbarHostState,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
fun TravelGoNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    startDestination: TopLevelDestination = TopLevelDestination.HOME,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val context = LocalContext.current.applicationContext
    val app = context as TravelGoApplication
    val scope = rememberCoroutineScope()
    // Share the station index across map and details, loading it only on first use.
    val sharedOwner = checkNotNull(LocalViewModelStoreOwner.current)
    val favoritesModel: FavoritesViewModel = viewModel(
        viewModelStoreOwner = sharedOwner,
        factory = viewModelFactory {
            initializer { FavoritesViewModel(app.favoritesRepository) }
        }
    )
    val favoritesState by favoritesModel.state.collectAsState()
    val placeSearchModel: PlaceSearchViewModel = viewModel(
        viewModelStoreOwner = sharedOwner,
        factory = viewModelFactory {
            initializer { PlaceSearchViewModel(app.geocodingProvider) }
        }
    )
    val placeSearchState by placeSearchModel.state.collectAsState()
    var showHomePlaceSearch by rememberSaveable { mutableStateOf(false) }
    var pendingSave by remember { mutableStateOf<SaveFavoriteRequest?>(null) }

    NavHost(
        navController = navController,
        startDestination = startDestination.route,
        modifier = modifier.fillMaxSize()
    ) {
        TopLevelDestination.entries.forEach { destination ->
            composable(destination.route) {
                when (destination) {
                    TopLevelDestination.HOME -> HomeRoute(
                        onOpenMapTab = { navController.openTab(TopLevelDestination.MAP) },
                        onOpenRouteSearch = { navController.navigate("routeSearch") },
                        onOpenFavorites = { navController.navigate("favorites") },
                        onOpenCommute = { fromId, toId ->
                            navController.navigate("routeSearch?from=$fromId&to=$toId")
                        },
                        onOpenRoute = { routeId ->
                            navController.navigate("route/$routeId")
                        },
                        onOpenStation = { stationId ->
                            navController.navigate("station/$stationId")
                        },
                        onUseFavoriteAsOrigin = { placeId ->
                            navController.navigate("routeSearch?from=$placeId")
                        },
                        onUseFavoriteAsDestination = { placeId ->
                            navController.navigate("routeSearch?to=$placeId")
                        },
                        onFindAddress = { query ->
                            placeSearchModel.reset(initialQuery = query)
                            showHomePlaceSearch = true
                        }
                    )
                    TopLevelDestination.MORE -> MoreScreen(
                        onDataVersion = { navController.navigate("data-version") },
                        onFavorites = { navController.navigate("favorites") }
                    )
                    TopLevelDestination.MAP -> MapRoute(
                        stations = viewModel(sharedOwner),
                        onStation = { navController.navigate("station/$it") },
                        onSaveStop = { stop ->
                            pendingSave = SaveFavoriteRequest(
                                defaultName = stop.name,
                                lat = stop.location.latitude,
                                lng = stop.location.longitude
                            )
                        },
                        onSavePoint = { point ->
                            pendingSave = SaveFavoriteRequest(
                                defaultName = "Điểm đã chọn",
                                lat = point.latitude,
                                lng = point.longitude
                            )
                        }
                    )
                    TopLevelDestination.ROUTES -> {
                        val model: RoutesViewModel = viewModel(factory = viewModelFactory {
                            initializer { RoutesViewModel(app.dataRepository) }
                        })
                        val state by model.state.collectAsState()
                        RoutesScreen(state, model::setQuery, model::retry) { route ->
                            navController.navigate("route/${route.id}")
                        }
                    }
                }
            }
        }
        composable("route/{routeId}") { entry ->
            val model: RouteDetailViewModel = viewModel(factory = viewModelFactory {
                initializer {
                    RouteDetailViewModel(
                        app.dataRepository,
                        entry.arguments?.getString("routeId")?.toIntOrNull()
                    )
                }
            })
            val state by model.state.collectAsState()
            RouteDetailScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onSelect = model::select,
                onIllustrations = model::showIllustrations,
                onStation = { id -> navController.navigate("station/$id") },
                onRetry = model::load
            )
        }
        composable("station/{stationId}") { entry ->
            StationDetailScreen(
                model = viewModel(sharedOwner),
                id = entry.arguments?.getString("stationId")?.toIntOrNull(),
                onBack = { navController.popBackStack() },
                onRoute = { navController.navigate("route/$it") },
                onSaveStop = { stop ->
                    pendingSave = SaveFavoriteRequest(
                        defaultName = stop.name,
                        lat = stop.location.latitude,
                        lng = stop.location.longitude
                    )
                }
            )
        }
        composable("favorites") {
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
                onClearActionError = favoritesModel::clearActionError
            )
        }
        composable(
            route = "routeSearch?from={from}&to={to}&destName={destName}&destLat={destLat}&destLng={destLng}",
            arguments = listOf(
                navArgument("from") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("to") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("destName") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("destLat") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("destLng") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { entry ->
            val fromId = entry.arguments?.getString("from")?.toLongOrNull()
            val toId = entry.arguments?.getString("to")?.toLongOrNull()
            val destName = entry.arguments?.getString("destName")
            val destLat = entry.arguments?.getString("destLat")?.toDoubleOrNull()
            val destLng = entry.arguments?.getString("destLng")?.toDoubleOrNull()
            val initialDestinationPoint = if (!destName.isNullOrBlank() && destLat != null && destLng != null) {
                PlacePoint(
                    name = destName,
                    lat = destLat,
                    lng = destLng,
                    source = PlaceSource.Address
                )
            } else {
                null
            }
            RouteSearchRoute(
                initialFromId = fromId,
                initialToId = toId,
                initialDestinationPoint = initialDestinationPoint,
                onBack = { navController.popBackStack() }
            )
        }
        composable("data-version") {
            val model: DataVersionViewModel = viewModel(factory = viewModelFactory {
                initializer { DataVersionViewModel(app.dataRepository, app.dataUpdater) }
            })
            val state by model.state.collectAsState()
            DataVersionScreen(
                state = state,
                onRetry = model::retry,
                onBack = { navController.popBackStack() },
                onCheckForUpdates = model::checkForUpdates,
                onCancelUpdateCheck = model::cancelUpdateCheck,
                onDismissUpdateFeedback = model::dismissUpdateFeedback
            )
        }
    }

    pendingSave?.let { request ->
        SaveFavoriteSheet(
            request = request,
            existingCustomLabels = favoritesState.customLabels,
            errorMessage = favoritesState.actionError,
            onDismiss = {
                pendingSave = null
                favoritesModel.clearActionError()
            },
            onSave = { name, label, group ->
                pendingSave = null
                favoritesModel.saveFavorite(
                    name = name,
                    defaultName = request.defaultName,
                    label = label,
                    group = group,
                    lat = request.lat,
                    lng = request.lng,
                    onSaved = {
                        scope.launch {
                            snackbarHostState.showSnackbar("Đã lưu địa điểm yêu thích.")
                        }
                    }
                )
            }
        )
    }

    // Hiển thị hộp thoại xác nhận chuyển nhãn dành riêng khi lưu từ Bản đồ hoặc Chi tiết trạm
    val onFavoritesScreen = navController.currentBackStackEntryAsState().value?.destination?.route == "favorites"
    if (showHomePlaceSearch && pendingSave == null) {
        PlaceSearchSheet(
            state = placeSearchState,
            onQueryChange = placeSearchModel::updateQuery,
            onSearch = { placeSearchModel.submitSearch() },
            onCancel = placeSearchModel::cancelSearch,
            onSelect = { point ->
                showHomePlaceSearch = false
                navController.navigate(
                    "routeSearch?destName=${Uri.encode(point.name)}&destLat=${point.lat}&destLng=${point.lng}"
                )
            },
            onDismiss = { showHomePlaceSearch = false }
        )
    } else if (!onFavoritesScreen) {
        favoritesState.pendingConflict?.let { conflict ->
            ReservedLabelConflictDialog(
                conflict = conflict,
                onConfirm = favoritesModel::confirmPendingConflict,
                onDismiss = favoritesModel::dismissPendingConflict
            )
        }
    }
}

private fun NavHostController.openTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private class TopLevelDestinationProvider : PreviewParameterProvider<TopLevelDestination> {
    override val values: Sequence<TopLevelDestination> = TopLevelDestination.entries.asSequence()
}

@Preview(name = "Home-Shell", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun HomeShellPreview(
    @PreviewParameter(TopLevelDestinationProvider::class) destination: TopLevelDestination
) {
    TravelGoTheme {
        MainScaffold(initialDestination = destination)
    }
}
