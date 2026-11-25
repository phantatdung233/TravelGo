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
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.travelgo.ui.home.HomeRoutePlaceholder
import com.example.travelgo.ui.map.MapRoutePlaceholder
import com.example.travelgo.ui.more.MoreRoutePlaceholder
import com.example.travelgo.ui.routes.RoutesRoutePlaceholder
import com.example.travelgo.ui.theme.TravelGoTheme

/**
 * Khung chính 4 tab (`Home-Shell`, node 12:10219 trên Figma).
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any {
                        it.route == destination.route
                    } == true

                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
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
                            Text(
                                text = destination.label,
                                style = MaterialTheme.typography.labelMedium
                            )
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
            startDestination = initialDestination.route,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
fun TravelGoNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    startDestination: String = TopLevelDestination.HOME.route
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier.fillMaxSize()
    ) {
        composable(TopLevelDestination.HOME.route) {
            HomeRoutePlaceholder()
        }
        composable(TopLevelDestination.MAP.route) {
            MapRoutePlaceholder()
        }
        composable(TopLevelDestination.ROUTES.route) {
            RoutesRoutePlaceholder()
        }
        composable(TopLevelDestination.MORE.route) {
            MoreRoutePlaceholder()
        }
    }
}

@Preview(name = "Home-Shell/Home", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun HomeShellHomePreview() {
    TravelGoTheme {
        MainScaffold(initialDestination = TopLevelDestination.HOME)
    }
}

@Preview(name = "Home-Shell/Map", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun HomeShellMapPreview() {
    TravelGoTheme {
        MainScaffold(initialDestination = TopLevelDestination.MAP)
    }
}

@Preview(name = "Home-Shell/Routes", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun HomeShellRoutesPreview() {
    TravelGoTheme {
        MainScaffold(initialDestination = TopLevelDestination.ROUTES)
    }
}

@Preview(name = "Home-Shell/More", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun HomeShellMorePreview() {
    TravelGoTheme {
        MainScaffold(initialDestination = TopLevelDestination.MORE)
    }
}
