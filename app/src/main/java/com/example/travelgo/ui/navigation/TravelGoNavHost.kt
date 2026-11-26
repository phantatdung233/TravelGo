package com.example.travelgo.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.travelgo.ui.feature.home.HomeScreen
import com.example.travelgo.ui.feature.map.MapScreen
import com.example.travelgo.ui.feature.routes.RouteScreen
import com.example.travelgo.ui.feature.more.MoreScreen

@Composable
fun TravelGoNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Home.route,
        modifier = modifier
    ) {
        composable(Screen.Home.route) {
            HomeScreen()
        }

        composable(Screen.Map.route) {
            MapScreen()
        }

        composable(Screen.Routes.route) {
            RouteScreen()
        }

        composable(Screen.More.route) {
            MoreScreen()
        }
    }
}