package com.travelgo.app.navigation

import android.net.Uri
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.Stop
import com.travelgo.app.feature.journey.ui.RouteSearchViewModel

internal object NavRoutes {
    const val MAIN_TABS = "main-tabs"
    const val FAVORITES = "favorites"
    const val DATA_VERSION = "data-version"
    const val SEARCH_HISTORY = "search-history"
    const val FARE_GUIDE = "fare-guide"

    const val ARG_ROUTE_ID = "routeId"
    const val ARG_STATION_ID = "stationId"

    const val ROUTE_DETAIL_PATTERN = "route/{$ARG_ROUTE_ID}"
    const val STATION_DETAIL_PATTERN = "station/{$ARG_STATION_ID}"

    const val ROUTE_SEARCH_BASE = "routeSearch"
    const val ROUTE_SEARCH_PATTERN =
        "$ROUTE_SEARCH_BASE?${RouteSearchViewModel.ARG_FROM}={${RouteSearchViewModel.ARG_FROM}}" +
            "&${RouteSearchViewModel.ARG_TO}={${RouteSearchViewModel.ARG_TO}}" +
            "&${RouteSearchViewModel.ARG_ORIG_NAME}={${RouteSearchViewModel.ARG_ORIG_NAME}}" +
            "&${RouteSearchViewModel.ARG_ORIG_LAT}={${RouteSearchViewModel.ARG_ORIG_LAT}}" +
            "&${RouteSearchViewModel.ARG_ORIG_LNG}={${RouteSearchViewModel.ARG_ORIG_LNG}}" +
            "&${RouteSearchViewModel.ARG_DEST_NAME}={${RouteSearchViewModel.ARG_DEST_NAME}}" +
            "&${RouteSearchViewModel.ARG_DEST_LAT}={${RouteSearchViewModel.ARG_DEST_LAT}}" +
            "&${RouteSearchViewModel.ARG_DEST_LNG}={${RouteSearchViewModel.ARG_DEST_LNG}}"

    val routeSearchArguments: List<NamedNavArgument> = listOf(
        navArgument(RouteSearchViewModel.ARG_FROM) { type = NavType.StringType; nullable = true; defaultValue = null },
        navArgument(RouteSearchViewModel.ARG_TO) { type = NavType.StringType; nullable = true; defaultValue = null },
        navArgument(RouteSearchViewModel.ARG_ORIG_NAME) { type = NavType.StringType; nullable = true; defaultValue = null },
        navArgument(RouteSearchViewModel.ARG_ORIG_LAT) { type = NavType.StringType; nullable = true; defaultValue = null },
        navArgument(RouteSearchViewModel.ARG_ORIG_LNG) { type = NavType.StringType; nullable = true; defaultValue = null },
        navArgument(RouteSearchViewModel.ARG_DEST_NAME) { type = NavType.StringType; nullable = true; defaultValue = null },
        navArgument(RouteSearchViewModel.ARG_DEST_LAT) { type = NavType.StringType; nullable = true; defaultValue = null },
        navArgument(RouteSearchViewModel.ARG_DEST_LNG) { type = NavType.StringType; nullable = true; defaultValue = null }
    )

    fun routeDetail(routeId: Int): String = "route/$routeId"

    fun stationDetail(stationId: Int): String = "station/$stationId"

    fun routeSearch(
        fromId: Long? = null,
        toId: Long? = null,
        origin: PlacePoint? = null,
        destination: PlacePoint? = null,
        destStop: Stop? = null
    ): String {
        val params = buildList {
            if (fromId != null) {
                add("${RouteSearchViewModel.ARG_FROM}=$fromId")
            }
            if (toId != null) {
                add("${RouteSearchViewModel.ARG_TO}=$toId")
            }
            if (origin != null) {
                add("${RouteSearchViewModel.ARG_ORIG_NAME}=${Uri.encode(origin.name)}")
                add("${RouteSearchViewModel.ARG_ORIG_LAT}=${origin.lat}")
                add("${RouteSearchViewModel.ARG_ORIG_LNG}=${origin.lng}")
            }
            if (destination != null) {
                add("${RouteSearchViewModel.ARG_DEST_NAME}=${Uri.encode(destination.name)}")
                add("${RouteSearchViewModel.ARG_DEST_LAT}=${destination.lat}")
                add("${RouteSearchViewModel.ARG_DEST_LNG}=${destination.lng}")
            } else if (destStop != null) {
                add("${RouteSearchViewModel.ARG_DEST_NAME}=${Uri.encode(destStop.name)}")
                add("${RouteSearchViewModel.ARG_DEST_LAT}=${destStop.location.latitude}")
                add("${RouteSearchViewModel.ARG_DEST_LNG}=${destStop.location.longitude}")
            }
        }
        return if (params.isEmpty()) ROUTE_SEARCH_BASE else "$ROUTE_SEARCH_BASE?${params.joinToString("&")}"
    }
}
