package com.travelgo.app.feature.journey.data

import com.travelgo.app.core.model.LatLng
import com.travelgo.app.feature.journey.domain.WalkErrorKind
import com.travelgo.app.feature.journey.domain.WalkResult
import com.travelgo.app.feature.journey.domain.WalkRouteProvider

class FallbackWalkRouteProvider(
    private val primary: WalkRouteProvider,
    private val secondary: WalkRouteProvider
) : WalkRouteProvider {
    override suspend fun route(from: LatLng, to: LatLng): WalkResult {
        return when (val first = primary.route(from, to)) {
            is WalkResult.Ok -> first
            is WalkResult.Error -> {
                if (first.kind == WalkErrorKind.NoRoute) {
                    first
                } else {
                    when (val second = secondary.route(from, to)) {
                        is WalkResult.Ok -> second
                        is WalkResult.Error -> first
                    }
                }
            }
        }
    }
}
