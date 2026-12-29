package com.example.travelgo.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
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
import com.example.travelgo.domain.ThemeMode
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.ui.components.PlacePickerSheet
import com.example.travelgo.ui.favorites.FavoritesScreen
import com.example.travelgo.ui.favorites.FavoritesViewModel
import com.example.travelgo.ui.favorites.ReservedLabelConflictDialog
import com.example.travelgo.ui.favorites.SaveFavoriteRequest
import com.example.travelgo.ui.favorites.SaveFavoriteSheet
import com.example.travelgo.ui.home.HomeRoute
import com.example.travelgo.ui.map.MapRoute
import com.example.travelgo.ui.more.DataVersionScreen
import com.example.travelgo.ui.more.DataVersionUiState
import com.example.travelgo.ui.more.DataVersionViewModel
import java.text.NumberFormat
import java.util.Locale
import com.example.travelgo.ui.more.FareGuideScreen
import com.example.travelgo.ui.more.FareGuideViewModel
import com.example.travelgo.ui.more.MoreScreen
import com.example.travelgo.ui.more.SearchHistoryScreen
import com.example.travelgo.ui.more.SearchHistoryViewModel
import com.example.travelgo.ui.placesearch.PlaceSearchSheet
import com.example.travelgo.ui.placesearch.PlaceSearchViewModel
import com.example.travelgo.ui.routes.RouteDetailScreen
import com.example.travelgo.ui.routes.RouteDetailViewModel
import com.example.travelgo.ui.routes.RoutesScreen
import com.example.travelgo.ui.routes.RoutesViewModel
import com.example.travelgo.ui.routesearch.MapPinPickerScreen
import com.example.travelgo.ui.routesearch.RouteSearchRoute
import com.example.travelgo.ui.stations.StationDetailScreen
import com.example.travelgo.ui.stations.StationsViewModel
import com.example.travelgo.ui.theme.TravelGoTheme
import kotlinx.coroutines.launch

private val DEFAULT_PIN_CENTER = LatLng(10.7769, 106.7009)

/**
 * Khung chính 4 tab theo Stitch & `DESIGN.md`.
 * Thanh điều hướng dưới đáy hiển thị ở 4 tab chính và `Chi tiết tuyến`,
 * tự ẩn ở các màn con chuyên sâu để tối đa không gian nội dung.
 */
@Composable
fun MainScaffold(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    initialDestination: TopLevelDestination = TopLevelDestination.HOME,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {}
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route
    val snackbarHostState = remember { SnackbarHostState() }

    val showBottomBar = currentRoute == null ||
        TopLevelDestination.entries.any { it.route == currentRoute } ||
        currentRoute == "route/{routeId}"

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        TopLevelDestination.entries.forEach { destination ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == destination.route ||
                                    (destination == TopLevelDestination.ROUTES && it.route == "route/{routeId}")
                            } == true

                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.openTab(destination)
                                    } else if (currentRoute != destination.route) {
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
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        TravelGoNavHost(
            navController = navController,
            startDestination = initialDestination,
            snackbarHostState = snackbarHostState,
            themeMode = themeMode,
            onThemeModeChange = onThemeModeChange,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
fun TravelGoNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    startDestination: TopLevelDestination = TopLevelDestination.HOME,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {}
) {
    val context = LocalContext.current.applicationContext
    val app = context as TravelGoApplication
    val scope = rememberCoroutineScope()
    val sharedOwner = checkNotNull(LocalViewModelStoreOwner.current)

    val stationsModel: StationsViewModel = viewModel(sharedOwner)
    val stationsState by stationsModel.state.collectAsState()

    val dataVersionModel: DataVersionViewModel = viewModel(
        viewModelStoreOwner = sharedOwner,
        factory = viewModelFactory {
            initializer {
                DataVersionViewModel(
                    repository = app.dataRepository,
                    updater = app.dataUpdater,
                    stateStore = app.dataUpdateStateStore
                )
            }
        }
    )
    val dataVersionState by dataVersionModel.state.collectAsState()

    val favoritesModel: FavoritesViewModel = viewModel(
        viewModelStoreOwner = sharedOwner,
        factory = viewModelFactory {
            initializer {
                FavoritesViewModel(
                    repository = app.favoritesRepository,
                    favoriteRoutesRepository = app.favoriteRoutesRepository,
                    dataRepository = app.dataRepository
                )
            }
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

    // Luồng thêm địa điểm trực tiếp từ màn Địa điểm yêu thích
    var showAddFavoritePicker by rememberSaveable { mutableStateOf(false) }
    var showAddFavoriteAddressSearch by rememberSaveable { mutableStateOf(false) }
    var showAddFavoriteMapPin by rememberSaveable { mutableStateOf(false) }
    var addFavoritePresetLabel by rememberSaveable { mutableStateOf<String?>(null) }

    fun navigateToRouteSearch(
        dest: Stop? = null,
        origin: PlacePoint? = null,
        destination: PlacePoint? = null
    ) {
        val params = buildList {
            if (origin != null) {
                add("origName=${Uri.encode(origin.name)}")
                add("origLat=${origin.lat}")
                add("origLng=${origin.lng}")
            }
            if (destination != null) {
                add("destName=${Uri.encode(destination.name)}")
                add("destLat=${destination.lat}")
                add("destLng=${destination.lng}")
            } else if (dest != null) {
                add("destName=${Uri.encode(dest.name)}")
                add("destLat=${dest.location.latitude}")
                add("destLng=${dest.location.longitude}")
            }
        }
        val route = if (params.isEmpty()) "routeSearch" else "routeSearch?${params.joinToString("&")}"
        navController.navigate(route)
    }

    Box(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = startDestination.route,
            modifier = Modifier.fillMaxSize()
        ) {
            TopLevelDestination.entries.forEach { destination ->
                composable(destination.route) {
                    when (destination) {
                        TopLevelDestination.HOME -> HomeRoute(
                            onOpenMapTab = { navController.openTab(TopLevelDestination.MAP) },
                            onOpenRouteSearch = { navController.navigate("routeSearch") },
                            onOpenFavorites = { navController.navigate("favorites") },
                            onOpenRoutesTab = { navController.openTab(TopLevelDestination.ROUTES) },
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

                        TopLevelDestination.MORE -> {
                            val successManifest = (dataVersionState as? DataVersionUiState.Success)?.manifest
                            val numbers = remember {
                                NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))
                            }
                            val datasetSummary = if (successManifest != null) {
                                "${numbers.format(successManifest.counts.routes)} tuyến, ${numbers.format(successManifest.counts.stops)} trạm"
                            } else {
                                "Đang tải dữ liệu nền..."
                            }
                            val datasetVersion = successManifest?.let { "v${it.version}" } ?: "—"
                            MoreScreen(
                                onDataVersion = { navController.navigate("data-version") },
                                onFavorites = { navController.navigate("favorites") },
                                onSearchHistory = { navController.navigate("search-history") },
                                onFareGuide = { navController.navigate("fare-guide") },
                                themeMode = themeMode,
                                onThemeModeChange = onThemeModeChange,
                                datasetSummary = datasetSummary,
                                datasetVersion = datasetVersion
                            )
                        }

                        TopLevelDestination.MAP -> MapRoute(
                            stations = stationsModel,
                            onStation = { navController.navigate("station/$it") },
                            onRoute = { navController.navigate("route/$it") },
                            onOpenRouteSearch = { stop -> navigateToRouteSearch(dest = stop) },
                            onFindAddress = { query ->
                                placeSearchModel.reset(initialQuery = query)
                                showHomePlaceSearch = true
                            },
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
                                initializer {
                                    RoutesViewModel(
                                        repository = app.dataRepository,
                                        favoriteRoutesRepository = app.favoriteRoutesRepository
                                    )
                                }
                            })
                            val state by model.state.collectAsState()
                            RoutesScreen(
                                state = state,
                                onQuery = model::setQuery,
                                onRetry = model::retry,
                                onFilter = model::setFilter,
                                onClearFilters = model::clearFilters,
                                onToggleSaved = model::toggleSaved,
                                onOpenMap = { navController.openTab(TopLevelDestination.MAP) },
                                onRoute = { route -> navController.navigate("route/${route.id}") }
                            )
                        }
                    }
                }
            }

            composable("route/{routeId}") { entry ->
                val model: RouteDetailViewModel = viewModel(factory = viewModelFactory {
                    initializer {
                        RouteDetailViewModel(
                            repository = app.dataRepository,
                            routeId = entry.arguments?.getString("routeId")?.toIntOrNull(),
                            favoriteRoutesRepository = app.favoriteRoutesRepository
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
                    onRetry = model::load,
                    onToggleSaved = model::toggleSaved,
                    onFindRouteToStop = { stop -> navigateToRouteSearch(dest = stop) }
                )
            }

            composable("station/{stationId}") { entry ->
                StationDetailScreen(
                    model = stationsModel,
                    id = entry.arguments?.getString("stationId")?.toIntOrNull(),
                    onBack = { navController.popBackStack() },
                    onRoute = { navController.navigate("route/$it") },
                    onSaveStop = { stop ->
                        pendingSave = SaveFavoriteRequest(
                            defaultName = stop.name,
                            lat = stop.location.latitude,
                            lng = stop.location.longitude
                        )
                    },
                    onFindRouteToStop = { stop -> navigateToRouteSearch(dest = stop) }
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
                    onClearActionError = favoritesModel::clearActionError,
                    onAddPlace = { presetLabel ->
                        addFavoritePresetLabel = presetLabel
                        showAddFavoritePicker = true
                    },
                    onOpenRoute = { routeId -> navController.navigate("route/$routeId") },
                    onToggleSavedRoute = favoritesModel::toggleSavedRoute
                )
            }

            composable(
                route = "routeSearch?from={from}&to={to}&origName={origName}&origLat={origLat}&origLng={origLng}&destName={destName}&destLat={destLat}&destLng={destLng}",
                arguments = listOf(
                    navArgument("from") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("to") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("origName") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("origLat") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("origLng") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("destName") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("destLat") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("destLng") { type = NavType.StringType; nullable = true; defaultValue = null }
                )
            ) { entry ->
                val fromId = entry.arguments?.getString("from")?.toLongOrNull()
                val toId = entry.arguments?.getString("to")?.toLongOrNull()
                val origName = entry.arguments?.getString("origName")
                val origLat = entry.arguments?.getString("origLat")?.toDoubleOrNull()
                val origLng = entry.arguments?.getString("origLng")?.toDoubleOrNull()
                val initialOriginPoint = if (!origName.isNullOrBlank() && origLat != null && origLng != null) {
                    PlacePoint(
                        name = origName,
                        lat = origLat,
                        lng = origLng,
                        source = PlaceSource.Address
                    )
                } else {
                    null
                }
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
                    initialOriginPoint = initialOriginPoint,
                    initialDestinationPoint = initialDestinationPoint,
                    onBack = { navController.popBackStack() }
                )
            }

            composable("data-version") {
                DataVersionScreen(
                    state = dataVersionState,
                    onRetry = dataVersionModel::retry,
                    onBack = { navController.popBackStack() },
                    onCheckForUpdates = dataVersionModel::checkForUpdates,
                    onCancelUpdateCheck = dataVersionModel::cancelUpdateCheck,
                    onDismissUpdateFeedback = dataVersionModel::dismissUpdateFeedback
                )
            }

            composable("search-history") {
                val model: SearchHistoryViewModel = viewModel(factory = viewModelFactory {
                    initializer { SearchHistoryViewModel(app.searchHistoryRepository) }
                })
                val state by model.state.collectAsState()
                SearchHistoryScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSelectEntry = { entry ->
                        navigateToRouteSearch(
                            origin = entry.toOriginPoint(),
                            destination = entry.toDestinationPoint()
                        )
                    },
                    onDeleteEntry = model::delete,
                    onClearAll = model::clearAll,
                    onRetry = model::retry
                )
            }

            composable("fare-guide") {
                val model: FareGuideViewModel = viewModel(factory = viewModelFactory {
                    initializer { FareGuideViewModel(app.dataRepository) }
                })
                val state by model.state.collectAsState()
                FareGuideScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onRetry = model::retry
                )
            }
        }

        if (showAddFavoriteMapPin) {
            MapPinPickerScreen(
                title = "Chọn địa điểm cần lưu",
                initialCenter = DEFAULT_PIN_CENTER,
                myLocation = null,
                onConfirm = { picked ->
                    showAddFavoriteMapPin = false
                    pendingSave = SaveFavoriteRequest(
                        defaultName = picked.name,
                        initialLabel = addFavoritePresetLabel,
                        lat = picked.lat,
                        lng = picked.lng
                    )
                },
                onBack = {
                    showAddFavoriteMapPin = false
                    addFavoritePresetLabel = null
                }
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
                addFavoritePresetLabel = null
                favoritesModel.clearActionError()
            },
            onSave = { name, label, group ->
                pendingSave = null
                addFavoritePresetLabel = null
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

    val onFavoritesScreen = navController.currentBackStackEntryAsState().value?.destination?.route == "favorites"
    if (showAddFavoritePicker && pendingSave == null) {
        PlacePickerSheet(
            title = if (addFavoritePresetLabel != null) {
                "Chọn địa điểm cho $addFavoritePresetLabel"
            } else {
                "Thêm địa điểm yêu thích"
            },
            favorites = favoritesState.places,
            stations = stationsState.index?.stops?.values?.toList().orEmpty(),
            currentLocation = null,
            onPick = { picked ->
                showAddFavoritePicker = false
                pendingSave = SaveFavoriteRequest(
                    defaultName = picked.name,
                    initialLabel = addFavoritePresetLabel,
                    lat = picked.lat,
                    lng = picked.lng
                )
            },
            onDismiss = {
                showAddFavoritePicker = false
                addFavoritePresetLabel = null
            },
            onPickOnMap = {
                showAddFavoritePicker = false
                showAddFavoriteMapPin = true
            },
            onSearchAddress = {
                showAddFavoritePicker = false
                placeSearchModel.reset()
                showAddFavoriteAddressSearch = true
            }
        )
    } else if (showAddFavoriteAddressSearch && pendingSave == null) {
        PlaceSearchSheet(
            state = placeSearchState,
            onQueryChange = placeSearchModel::updateQuery,
            onSearch = { placeSearchModel.submitSearch() },
            onCancel = placeSearchModel::cancelSearch,
            onSelect = { picked ->
                showAddFavoriteAddressSearch = false
                pendingSave = SaveFavoriteRequest(
                    defaultName = picked.name,
                    initialLabel = addFavoritePresetLabel,
                    lat = picked.lat,
                    lng = picked.lng
                )
            },
            onDismiss = {
                showAddFavoriteAddressSearch = false
                addFavoritePresetLabel = null
            }
        )
    } else if (showHomePlaceSearch && pendingSave == null) {
        PlaceSearchSheet(
            state = placeSearchState,
            onQueryChange = placeSearchModel::updateQuery,
            onSearch = { placeSearchModel.submitSearch() },
            onCancel = placeSearchModel::cancelSearch,
            onSelect = { point ->
                showHomePlaceSearch = false
                navigateToRouteSearch(destination = point)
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
