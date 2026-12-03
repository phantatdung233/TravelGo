package com.example.travelgo.ui.map

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.example.travelgo.domain.LocationPermissionState
import com.example.travelgo.domain.model.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface MapStatus {
    data object Loading : MapStatus
    data object Empty : MapStatus
    data object Error : MapStatus
    data object Success : MapStatus
}

data class MapUiState(
    val permission: LocationPermissionState = LocationPermissionState.Denied,
    val myLocation: LatLng? = null,
    val selectedPoint: LatLng? = null,
    val locating: Boolean = false,
    val online: Boolean = true,
    val tileError: Boolean = false,
    val locationUnavailable: Boolean = false
) {
    val status: MapStatus get() = when {
        locating -> MapStatus.Loading
        permission != LocationPermissionState.Granted || !online || tileError || locationUnavailable -> MapStatus.Error
        myLocation == null && selectedPoint == null -> MapStatus.Empty
        else -> MapStatus.Success
    }
}

class MapViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private val mutableState = MutableStateFlow(MapUiState(selectedPoint = restoredPoint()))
    val state = mutableState.asStateFlow()

    private fun restoredPoint(): LatLng? {
        val latitude = savedState.get<Double>("selectedLatitude") ?: return null
        val longitude = savedState.get<Double>("selectedLongitude") ?: return null
        return LatLng(latitude, longitude)
    }

    fun updatePermission(permission: LocationPermissionState) {
        mutableState.update {
            if (permission == LocationPermissionState.Granted) {
                it.copy(permission = permission, locating = it.myLocation == null, locationUnavailable = false)
            } else {
                it.copy(permission = permission, myLocation = null, locating = false, locationUnavailable = false)
            }
        }
    }

    fun updateLocation(point: LatLng) {
        mutableState.update {
            if (it.permission == LocationPermissionState.Granted) {
                it.copy(myLocation = point, locating = false, locationUnavailable = false)
            } else it
        }
    }

    fun locationUnavailable() {
        mutableState.update { it.copy(locating = false, locationUnavailable = it.myLocation == null) }
    }

    fun selectPoint(point: LatLng) {
        savedState["selectedLatitude"] = point.latitude
        savedState["selectedLongitude"] = point.longitude
        mutableState.update { it.copy(selectedPoint = point) }
    }

    fun updateConnectivity(online: Boolean) {
        mutableState.update { it.copy(online = online, tileError = if (online) false else it.tileError) }
    }

    fun updateTileError(failed: Boolean) {
        mutableState.update { it.copy(tileError = failed) }
    }
}
