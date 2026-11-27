package com.example.travelgo.ui.navigation

sealed class Screen(
    val route: String,
    val label: String
) {
    data object Home : Screen("home", "Home")

    data object Map : Screen("map", "Map")

    data object Routes : Screen("routes", "Routes")

    data object More : Screen("more", "More")

    companion object {
        val items = listOf(Home, Map, Routes, More)
    }
}