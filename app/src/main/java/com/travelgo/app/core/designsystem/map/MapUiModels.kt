package com.travelgo.app.core.designsystem.map

import androidx.compose.runtime.compositionLocalOf
import com.travelgo.app.core.model.LatLng

enum class MapMode { Preview, Full }

enum class MapLineRole { Primary, Secondary, Walking }

data class MapPolyline(
    val points: List<LatLng>,
    val role: MapLineRole = MapLineRole.Primary,
    val dashed: Boolean = false
)

enum class MapMarkerRole { Primary, Secondary, Tertiary, Error, Neutral }

data class MapMarker(
    val point: LatLng,
    val role: MapMarkerRole = MapMarkerRole.Primary,
    val label: String? = null
)

/**
 * Cho biết màn hình chứa bản đồ có đang hiển thị ở tab hiện tại hay không.
 * Khi tab chuyển sang nền, `MapView` tạm dừng và ẩn (`View.GONE`) thay vì bị huỷ và tạo lại,
 * loại bỏ khựng UI thread mỗi lần đổi tab.
 */
val LocalTabActive = compositionLocalOf { true }
