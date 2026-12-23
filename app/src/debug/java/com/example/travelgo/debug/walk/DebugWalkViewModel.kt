package com.example.travelgo.debug.walk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.WALK_WARM_DEFAULT_LIMIT
import com.example.travelgo.domain.WalkErrorKind
import com.example.travelgo.domain.WalkResult
import com.example.travelgo.domain.WalkRouteProvider
import com.example.travelgo.domain.WarmReport
import com.example.travelgo.domain.model.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max

sealed interface DebugWalkUiState {
    data object Empty : DebugWalkUiState
    data class Loading(val label: String) : DebugWalkUiState
    data class Error(
        val kind: WalkErrorKind,
        val message: String,
        val latencyMs: Long
    ) : DebugWalkUiState

    data class Success(
        val result: WalkResult.Ok,
        val latencyMs: Long
    ) : DebugWalkUiState
}

data class DebugWalkScreenState(
    val fromLat: String = "",
    val fromLng: String = "",
    val toLat: String = "",
    val toLng: String = "",
    val routeState: DebugWalkUiState = DebugWalkUiState.Empty,
    val warmReport: WarmReport? = null,
    val warmLatencyMs: Long? = null
) {
    val parsedFrom: LatLng? get() = parseLatLng(fromLat, fromLng)
    val parsedTo: LatLng? get() = parseLatLng(toLat, toLng)
    val isLoading: Boolean get() = routeState is DebugWalkUiState.Loading
    val canMeasure: Boolean get() = !isLoading && parsedFrom != null && parsedTo != null
}

class DebugWalkViewModel(
    private val provider: WalkRouteProvider,
    private val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000L }
) : ViewModel() {

    private val _state = MutableStateFlow(DebugWalkScreenState())
    val state: StateFlow<DebugWalkScreenState> = _state.asStateFlow()

    fun updateFromLat(value: String) = _state.update { it.copy(fromLat = value) }
    fun updateFromLng(value: String) = _state.update { it.copy(fromLng = value) }
    fun updateToLat(value: String) = _state.update { it.copy(toLat = value) }
    fun updateToLng(value: String) = _state.update { it.copy(toLng = value) }

    fun applyPreset(from: LatLng, to: LatLng) {
        _state.update {
            it.copy(
                fromLat = from.latitude.toString(),
                fromLng = from.longitude.toString(),
                toLat = to.latitude.toString(),
                toLng = to.longitude.toString()
            )
        }
    }

    fun measure() {
        val current = _state.value
        val from = current.parsedFrom
        val to = current.parsedTo
        if (current.isLoading || from == null || to == null) {
            _state.update { it.copy(routeState = DebugWalkUiState.Empty) }
            return
        }

        _state.update { it.copy(routeState = DebugWalkUiState.Loading("Đang đo đường đi bộ...")) }
        viewModelScope.launch {
            val start = monotonicMillis()
            val result = provider.route(from, to)
            val elapsedMs = max(0L, monotonicMillis() - start)
            val nextState = when (result) {
                is WalkResult.Ok -> DebugWalkUiState.Success(result = result, latencyMs = elapsedMs)
                is WalkResult.Error -> DebugWalkUiState.Error(
                    kind = result.kind,
                    message = result.kind.toVietnameseMessage(),
                    latencyMs = elapsedMs
                )
            }
            _state.update { it.copy(routeState = nextState) }
        }
    }

    fun warmTenPairs() {
        val current = _state.value
        if (current.isLoading) return
        val origin = current.parsedFrom ?: DEFAULT_ORIGIN
        val previousState = current.routeState

        _state.update { it.copy(routeState = DebugWalkUiState.Loading("Đang làm ấm 10 cặp...")) }
        viewModelScope.launch {
            val start = monotonicMillis()
            val report = provider.warm(
                origin = origin,
                stops = DEFAULT_WARM_STOPS,
                limit = WALK_WARM_DEFAULT_LIMIT
            )
            val elapsedMs = max(0L, monotonicMillis() - start)
            _state.update {
                it.copy(
                    routeState = previousState,
                    warmReport = report,
                    warmLatencyMs = elapsedMs
                )
            }
        }
    }

    companion object {
        val DEFAULT_ORIGIN = LatLng(10.7721, 106.6983) // Chợ Bến Thành

        val PRESET_BEN_THANH_PARK = LatLng(10.7721, 106.6983) to LatLng(10.7695, 106.6929)
        val PRESET_BEN_THANH_MUSEUM = LatLng(10.7712, 106.6981) to LatLng(10.7699, 106.6991)

        val DEFAULT_WARM_STOPS: List<LatLng> = listOf(
            LatLng(10.7695, 106.6929), // Công viên 23/9
            LatLng(10.7766, 106.7032), // Nhà hát TP
            LatLng(10.7770, 106.6953), // Dinh Độc Lập
            LatLng(10.7798, 106.6990), // Nhà thờ Đức Bà
            LatLng(10.7799, 106.7000), // Bưu điện Trung tâm
            LatLng(10.7736, 106.7034), // Nguyễn Huệ
            LatLng(10.7699, 106.6991), // Bảo tàng Mỹ thuật
            LatLng(10.7716, 106.7044), // Bitexco
            LatLng(10.7745, 106.6980), // Lê Thánh Tôn
            LatLng(10.7689, 106.6952)  // Phạm Ngũ Lão
        )
    }
}

internal fun parseLatLng(latText: String, lngText: String): LatLng? {
    val lat = latText.trim().toDoubleOrNull() ?: return null
    val lng = lngText.trim().toDoubleOrNull() ?: return null
    if (!lat.isFinite() || !lng.isFinite()) return null
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
    return LatLng(lat, lng)
}

internal fun WalkErrorKind.toVietnameseMessage(): String = when (this) {
    WalkErrorKind.Network -> "Lỗi mạng — không kết nối được dịch vụ đường đi bộ."
    WalkErrorKind.Server -> "Lỗi máy chủ — dịch vụ từ chối hoặc vượt giới hạn (có thể HTTP 429)."
    WalkErrorKind.NoRoute -> "Không tìm thấy đường đi bộ phù hợp cho cặp toạ độ này."
    WalkErrorKind.Timeout -> "Hết thời gian chờ phản hồi từ dịch vụ đường đi bộ."
}
