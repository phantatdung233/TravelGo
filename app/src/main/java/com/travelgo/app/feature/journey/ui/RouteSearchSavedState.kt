package com.travelgo.app.feature.journey.ui

import androidx.lifecycle.SavedStateHandle
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.feature.journey.domain.PlanningConfig

internal class RouteSearchSavedState(
    private val handle: SavedStateHandle
) {
    fun restoreOrigin(): PlacePoint? = restorePoint(KEY_ORIGIN_PREFIX)

    fun restoreDestination(): PlacePoint? = restorePoint(KEY_DEST_PREFIX)

    fun saveOrigin(point: PlacePoint?) = savePoint(KEY_ORIGIN_PREFIX, point)

    fun saveDestination(point: PlacePoint?) = savePoint(KEY_DEST_PREFIX, point)

    fun savePointForSlot(slot: PointSlot, point: PlacePoint?) {
        when (slot) {
            PointSlot.ORIGIN -> saveOrigin(point)
            PointSlot.DESTINATION -> saveDestination(point)
        }
    }

    fun restoreMaxRoutes(): Int {
        val stored = handle.get<Int>(KEY_MAX_ROUTES) ?: return PlanningConfig.DEFAULT_MAX_ROUTES
        return stored.coerceIn(PlanningConfig.MIN_MAX_ROUTES, PlanningConfig.MAX_MAX_ROUTES)
    }

    fun saveMaxRoutes(maxRoutes: Int) {
        handle[KEY_MAX_ROUTES] = maxRoutes
    }

    fun consumeInitialArgsApplied(): Boolean {
        val alreadyApplied = handle.get<Boolean>(KEY_INITIAL_ARGS_APPLIED) == true
        if (!alreadyApplied) {
            handle[KEY_INITIAL_ARGS_APPLIED] = true
        }
        return !alreadyApplied
    }

    private fun savePoint(prefix: String, point: PlacePoint?) {
        if (point == null) {
            handle.remove<String>("${prefix}_name")
            handle.remove<Double>("${prefix}_lat")
            handle.remove<Double>("${prefix}_lng")
            handle.remove<String>("${prefix}_source")
        } else {
            handle["${prefix}_name"] = point.name
            handle["${prefix}_lat"] = point.lat
            handle["${prefix}_lng"] = point.lng
            handle["${prefix}_source"] = point.source.name
        }
    }

    private fun restorePoint(prefix: String): PlacePoint? {
        val name = handle.get<String>("${prefix}_name") ?: return null
        val lat = handle.get<Double>("${prefix}_lat") ?: return null
        val lng = handle.get<Double>("${prefix}_lng") ?: return null
        val sourceName = handle.get<String>("${prefix}_source") ?: return null
        val source = PlaceSource.entries.firstOrNull { it.name == sourceName } ?: return null
        return PlacePoint(name = name, lat = lat, lng = lng, source = source)
    }

    companion object {
        private const val KEY_ORIGIN_PREFIX = "route_search_origin"
        private const val KEY_DEST_PREFIX = "route_search_dest"
        private const val KEY_MAX_ROUTES = "route_search_max_routes"
        private const val KEY_INITIAL_ARGS_APPLIED = "route_search_initial_args_applied"

        fun readInitialOrigin(handle: SavedStateHandle): PlacePoint? =
            handle.readPlacePoint(
                RouteSearchViewModel.ARG_ORIG_NAME,
                RouteSearchViewModel.ARG_ORIG_LAT,
                RouteSearchViewModel.ARG_ORIG_LNG
            )

        fun readInitialDestination(handle: SavedStateHandle): PlacePoint? =
            handle.readPlacePoint(
                RouteSearchViewModel.ARG_DEST_NAME,
                RouteSearchViewModel.ARG_DEST_LAT,
                RouteSearchViewModel.ARG_DEST_LNG
            )

        private fun SavedStateHandle.readDoubleArg(key: String): Double? = when (val raw = get<Any?>(key)) {
            is Double -> raw
            is Float -> raw.toDouble()
            is Number -> raw.toDouble()
            is String -> raw.toDoubleOrNull()
            else -> null
        }

        private fun SavedStateHandle.readPlacePoint(
            nameKey: String,
            latKey: String,
            lngKey: String
        ): PlacePoint? {
            val name = (get<Any?>(nameKey) as? String)?.takeIf { it.isNotBlank() } ?: return null
            val lat = readDoubleArg(latKey) ?: return null
            val lng = readDoubleArg(lngKey) ?: return null
            return PlacePoint(
                name = name,
                lat = lat,
                lng = lng,
                source = PlaceSource.Address
            )
        }
    }
}
