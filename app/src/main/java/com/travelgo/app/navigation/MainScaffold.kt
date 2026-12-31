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
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.travelgo.app.core.designsystem.components.KeyboardDismissContainer
import com.travelgo.app.core.designsystem.components.rememberKeyboardDismissController
import com.travelgo.app.core.model.ThemeMode

/**
 * Khung chính 5 tab theo `DESIGN.md`.
 * Giữ lại 5 tab chính đã khởi tạo lười (lazy-retained) trong cùng một điểm đến `main-tabs`
 * để việc chuyển đổi giữa Trang chủ · Yêu thích · Bản đồ · Tuyến · Cài đặt không huỷ/dựng lại `MapView`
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

    fun returnToMainTabs() {
        if (navController.currentDestination?.route != NavRoutes.MAIN_TABS) {
            val popped = navController.popBackStack(NavRoutes.MAIN_TABS, inclusive = false)
            if (!popped && navController.currentDestination?.route != NavRoutes.MAIN_TABS) {
                navController.navigate(NavRoutes.MAIN_TABS) {
                    launchSingleTop = true
                }
            }
        }
    }

    KeyboardDismissContainer(
        modifier = modifier.fillMaxSize(),
        dismissOnTapOutside = false,
        dismissOnUserScroll = false
    ) {
        val keyboardDismiss = rememberKeyboardDismissController()

        LaunchedEffect(activeTab, currentRoute) {
            keyboardDismiss.dismiss(force = true)
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0),
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                TravelGoBottomBar(
                    selectedDestination = selectedTab,
                    onSelectDestination = { destination ->
                        keyboardDismiss.dismiss(force = true)
                        activeTab = destination
                        tabSwitchSignal++
                        returnToMainTabs()
                    }
                )
            }
        ) { innerPadding ->
            val contentBottomPadding =
                (innerPadding.calculateBottomPadding() - TravelGoBottomBarOverhang).coerceAtLeast(0.dp)
            TravelGoNavHost(
                navController = navController,
                currentRoute = currentRoute,
                activeTab = activeTab,
                tabSwitchSignal = tabSwitchSignal,
                onSelectTab = { destination ->
                    keyboardDismiss.dismiss(force = true)
                    activeTab = destination
                    returnToMainTabs()
                },
                snackbarHostState = snackbarHostState,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                modifier = Modifier.padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = contentBottomPadding
                )
            )
        }
    }
}
