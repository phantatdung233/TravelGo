package com.example.travelgo.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.travelgo.TravelGoApplication
import com.example.travelgo.ui.more.DataVersionViewModel
import com.example.travelgo.ui.more.DataVersionScreen
import com.example.travelgo.ui.more.MoreScreen
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.example.travelgo.ui.stations.StationDetailScreen
import com.example.travelgo.ui.routes.RouteDetailScreen
import com.example.travelgo.ui.routes.RouteDetailViewModel
import com.example.travelgo.ui.routes.RoutesScreen
import com.example.travelgo.ui.routes.RoutesViewModel
import com.example.travelgo.ui.map.MapRoute
import com.example.travelgo.ui.home.HomeRoute
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.travelgo.ui.theme.TravelGoTheme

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

    val stationTab = if (navController.previousBackStackEntry?.destination?.route == TopLevelDestination.MAP.route)
        TopLevelDestination.MAP else TopLevelDestination.ROUTES

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any {
                        it.route == destination.route ||
                            (destination == TopLevelDestination.MORE && it.route == "data-version") ||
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
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
fun TravelGoNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    startDestination: TopLevelDestination = TopLevelDestination.HOME
) {
    val context = LocalContext.current.applicationContext
    // Share the station index across map and details, loading it only on first use.
    val stationOwner = checkNotNull(LocalViewModelStoreOwner.current)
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
                        onOpenRouteSearch = { navController.openTab(TopLevelDestination.ROUTES) },
                        onOpenFavorites = { navController.openTab(TopLevelDestination.MORE) }
                    )
                    TopLevelDestination.MORE ->
                        MoreScreen(onDataVersion = { navController.navigate("data-version") })
                    TopLevelDestination.MAP -> MapRoute(
                        stations = viewModel(stationOwner),
                        onStation = { navController.navigate("station/$it") }
                    )
                    TopLevelDestination.ROUTES -> {
                        val model: RoutesViewModel = viewModel(factory = viewModelFactory {
                            initializer { RoutesViewModel((context as TravelGoApplication).dataRepository) }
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
                        (context as TravelGoApplication).dataRepository,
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
                model = viewModel(stationOwner),
                id = entry.arguments?.getString("stationId")?.toIntOrNull(),
                onBack = { navController.popBackStack() },
                onRoute = { navController.navigate("route/$it") }
            )
        }
        composable("data-version") {
            val model: DataVersionViewModel = viewModel(factory = viewModelFactory {
                initializer {
                    DataVersionViewModel((context as TravelGoApplication).dataRepository)
                }
            })
            val state by model.state.collectAsState()
            DataVersionScreen(state, model::retry, onBack = { navController.popBackStack() })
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
