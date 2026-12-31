package com.travelgo.app.core.model

/**
 * Chuẩn phân loại tuyến dùng chung cho màn hình Tuyến và Hướng dẫn giá vé.
 */
fun Route.isSubsidized(): Boolean =
    normalizeQuery(type).contains("co tro gia")

fun Route.isVinBus(): Boolean =
    normalizeQuery(operator).contains("vinbus")

/**
 * Các hằng số mặc định của bộ tìm đường (`ADR-0001`), dùng chung giữa
 * bộ máy tìm đường (`feature/journey`) và bảng quy tắc (`feature/fareguide`).
 */
object RoutingDefaults {
    const val DEFAULT_SPEED_KMH: Double = 18.0
    const val DEFAULT_MAX_TRANSFER_WALK_METERS: Int = 200
    const val DEFAULT_MAX_END_WALK_METERS: Int = 800
    const val DEFAULT_MAX_TRANSFERS: Int = 1
}
