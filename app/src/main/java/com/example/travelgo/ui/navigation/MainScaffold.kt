package com.example.travelgo.ui.navigation

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import com.example.travelgo.ui.components.LocalTabActive
import com.example.travelgo.ui.components.PlacePickerSheet
import com.example.travelgo.ui.favorites.FavoritesScreen
import com.example.travelgo.ui.favorites.FavoritesViewModel
import com.example.travelgo.ui.favorites.ReservedLabelConflictDialog
import com.example.travelgo.ui.favorites.SaveFavoriteRequest
import com.example.travelgo.ui.favorites.SaveFavoriteSheet
import com.example.travelgo.ui.home.HomeRoute
import com.example.travelgo.ui.home.HomeViewModel
import com.example.travelgo.ui.map.MapRoute
import com.example.travelgo.ui.map.MapViewModel
import com.example.travelgo.ui.more.DataVersionScreen
import com.example.travelgo.ui.more.DataVersionUiState
import com.example.travelgo.ui.more.DataVersionViewModel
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
import com.example.travelgo.ui.theme.Spacing
import com.example.travelgo.ui.theme.TravelGoTheme
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private val DEFAULT_PIN_CENTER = LatLng(10.7769, 106.7009)
private val StitchBottomBarShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
private const val MAIN_TABS_ROUTE = "main-tabs"

/**
 * Khung chính 4 tab theo Stitch & `DESIGN.md`.
 * Giữ lại 4 tab chính đã khởi tạo lười (lazy-retained) trong cùng một điểm đến `main-tabs`
 * để việc chuyển đổi giữa Trang chính · Bản đồ · Tuyến · Cài đặt không huỷ/dựng lại `MapView`
 * hay danh sách, loại bỏ giật khung hình trên UI thread.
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
    val currentRoute = navBackStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by rememberSaveable { mutableStateOf(initialDestination) }
    var tabSwitchSignal by rememberSaveable { mutableIntStateOf(0) }

    val isOnMainTabs = currentRoute == null || currentRoute == MAIN_TABS_ROUTE
    val selectedTab = when (currentRoute) {
        "route/{routeId}" -> TopLevelDestination.ROUTES
        "station/{stationId}" -> TopLevelDestination.MAP
        "data-version", "search-history", "fare-guide" -> TopLevelDestination.MORE
        else -> activeTab
    }

    val isDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    val headerUsesBrandColor = !(isOnMainTabs && activeTab == TopLevelDestination.MAP)
    val lightStatusBars = (headerUsesBrandColor == isDarkTheme)
    val lightNavBars = !isDarkTheme
    LaunchedEffect(view, lightStatusBars, lightNavBars) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowInsetsControllerCompat(window, view)
        // Sáng: nền header xanh đậm → icon trắng (false); Bản đồ nền sáng → icon tối (true).
        // Tối: nền header xanh mint sáng → icon tối (true); Bản đồ nền tối → icon trắng (false).
        controller.isAppearanceLightStatusBars = lightStatusBars
        controller.isAppearanceLightNavigationBars = lightNavBars
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            StitchBottomBar(
                selectedDestination = selectedTab,
                onSelectDestination = { destination ->
                    activeTab = destination
                    tabSwitchSignal++
                    if (!isOnMainTabs) {
                        navController.popBackStack(MAIN_TABS_ROUTE, inclusive = false)
                    }
                }
            )
        }
    ) { innerPadding ->
        TravelGoNavHost(
            navController = navController,
            currentRoute = currentRoute,
            activeTab = activeTab,
            tabSwitchSignal = tabSwitchSignal,
            onSelectTab = { destination ->
                activeTab = destination
                if (navController.currentDestination?.route != MAIN_TABS_ROUTE) {
                    navController.popBackStack(MAIN_TABS_ROUTE, inclusive = false)
                }
            },
            snackbarHostState = snackbarHostState,
            themeMode = themeMode,
            onThemeModeChange = onThemeModeChange,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
private fun StitchBottomBar(
    selectedDestination: TopLevelDestination,
    onSelectDestination: (TopLevelDestination) -> Unit
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                val radius = 16.dp.toPx()
                val strokePx = 1.dp.toPx()
                val halfStroke = strokePx / 2f
                val path = Path().apply {
                    moveTo(0f, radius)
                    arcTo(
                        rect = Rect(0f, halfStroke, radius * 2f, radius * 2f + halfStroke),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                    lineTo(size.width - radius, halfStroke)
                    arcTo(
                        rect = Rect(
                            size.width - radius * 2f,
                            halfStroke,
                            size.width,
                            radius * 2f + halfStroke
                        ),
                        startAngleDegrees = 270f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                }
                drawPath(path = path, color = borderColor, style = Stroke(width = strokePx))
            },
        shape = StitchBottomBarShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = destination == selectedDestination
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(MaterialTheme.shapes.large)
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelectDestination(destination) }
                        )
                        .padding(vertical = Spacing.xxs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerLowest
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = destination.label,
                            tint = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(if (selected) 20.dp else 22.dp)
                        )
                    }
                    Text(
                        text = destination.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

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
    val context = LocalContext.current.applicationContext
    val app = context as TravelGoApplication
    val scope = rememberCoroutineScope()
    val sharedOwner = checkNotNull(LocalViewModelStoreOwner.current)

    val homeModel: HomeViewModel = viewModel(
        viewModelStoreOwner = sharedOwner,
        factory = viewModelFactory {
            initializer {
                HomeViewModel(
                    favoritesRepository = app.favoritesRepository,
                    dataRepository = app.dataRepository
                )
            }
        }
    )
    val mapModel: MapViewModel = viewModel(sharedOwner)
    val stationsModel: StationsViewModel = viewModel(sharedOwner)
    val stationsState by stationsModel.state.collectAsState()
    val routesModel: RoutesViewModel = viewModel(
        viewModelStoreOwner = sharedOwner,
        factory = viewModelFactory {
            initializer {
                RoutesViewModel(
                    repository = app.dataRepository,
                    favoriteRoutesRepository = app.favoriteRoutesRepository
                )
            }
        }
    )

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

    val mountedTabs = remember { mutableStateListOf(activeTab) }
    if (activeTab !in mountedTabs) {
        mountedTabs.add(activeTab)
    }

    var showHomePlaceSearch by rememberSaveable { mutableStateOf(false) }
    var pendingSave by remember { mutableStateOf<SaveFavoriteRequest?>(null) }

    // Luồng thêm địa điểm trực tiếp từ màn Địa điểm yêu thích
    var showAddFavoritePicker by rememberSaveable { mutableStateOf(false) }
    var showAddFavoriteAddressSearch by rememberSaveable { mutableStateOf(false) }
    var showAddFavoriteMapPin by rememberSaveable { mutableStateOf(false) }
    var addFavoritePresetLabel by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(tabSwitchSignal) {
        if (tabSwitchSignal > 0) {
            showAddFavoriteMapPin = false
            showAddFavoritePicker = false
            showAddFavoriteAddressSearch = false
            showHomePlaceSearch = false
            addFavoritePresetLabel = null
        }
    }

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
            startDestination = MAIN_TABS_ROUTE,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
            modifier = Modifier.fillMaxSize()
        ) {
            composable(MAIN_TABS_ROUTE) {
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
                                        onOpenRouteSearch = { navController.navigate("routeSearch") },
                                        onOpenFavorites = { navController.navigate("favorites") },
                                        onOpenRoutesTab = { onSelectTab(TopLevelDestination.ROUTES) },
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
                                        model = mapModel,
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
                                        }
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
                                            onRoute = { route -> navController.navigate("route/${route.id}") }
                                        )
                                    }
                                }
                            }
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

    val onFavoritesScreen = currentRoute == "favorites"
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
