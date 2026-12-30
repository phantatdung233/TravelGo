package com.travelgo.app.navigation

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.travelgo.app.core.model.ThemeMode

/**
 * Khung chính 4 tab theo `DESIGN.md`.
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

    val isOnMainTabs = currentRoute == null || currentRoute == NavRoutes.MAIN_TABS
    val selectedTab = when (currentRoute) {
        NavRoutes.ROUTE_DETAIL_PATTERN -> TopLevelDestination.ROUTES
        NavRoutes.STATION_DETAIL_PATTERN -> TopLevelDestination.MAP
        NavRoutes.DATA_VERSION, NavRoutes.SEARCH_HISTORY, NavRoutes.FARE_GUIDE -> TopLevelDestination.SETTINGS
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
            TravelGoBottomBar(
                selectedDestination = selectedTab,
                onSelectDestination = { destination ->
                    activeTab = destination
                    tabSwitchSignal++
                    if (!isOnMainTabs) {
                        navController.popBackStack(NavRoutes.MAIN_TABS, inclusive = false)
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
                if (navController.currentDestination?.route != NavRoutes.MAIN_TABS) {
                    navController.popBackStack(NavRoutes.MAIN_TABS, inclusive = false)
                }
            },
            snackbarHostState = snackbarHostState,
            themeMode = themeMode,
            onThemeModeChange = onThemeModeChange,
            modifier = Modifier.padding(innerPadding)
        )
    }
}
