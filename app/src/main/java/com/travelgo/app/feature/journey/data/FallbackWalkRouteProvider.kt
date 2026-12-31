package com.travelgo.app.feature.journey.data

import com.travelgo.app.core.model.LatLng
import com.travelgo.app.feature.journey.domain.WalkErrorKind
import com.travelgo.app.feature.journey.domain.WalkResult
import com.travelgo.app.feature.journey.domain.WalkRouteProvider

/**
 * Thử nhà cung cấp đường đi bộ chính trước; nếu gặp lỗi dịch vụ/mạng/timeout
 * thì tự động chuyển sang nhà cung cấp dự phòng. Không giấu lỗi khi cả hai cùng lỗi.
 */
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
