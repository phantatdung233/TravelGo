package com.example.travelgo.ui.map

import com.example.travelgo.domain.LocationPermissionState
import com.example.travelgo.domain.model.LatLng
import org.junit.Assert.*
import org.junit.Test

class MapViewModelTest {
    @Test fun permissionRevocationClearsLocationAndStopsLoading() {
        val model = MapViewModel()
        model.updatePermission(LocationPermissionState.Granted)
        assertEquals(MapStatus.Loading, model.state.value.status)
        model.updateLocation(LatLng(10.7, 106.7))
        assertEquals(MapStatus.Success, model.state.value.status)
        model.updatePermission(LocationPermissionState.PermanentlyDenied)
        assertNull(model.state.value.myLocation)
        assertFalse(model.state.value.locating)
        assertEquals(MapStatus.Error, model.state.value.status)
        model.updateLocation(LatLng(10.8, 106.8))
        assertNull(model.state.value.myLocation)
    }

    @Test fun offlineKeepsLocation() {
        val model = MapViewModel()
        val point = LatLng(10.7, 106.7)
        model.updatePermission(LocationPermissionState.Granted)
        model.updateLocation(point)
        model.updateConnectivity(false)
        assertEquals(point, model.state.value.myLocation)
        assertEquals(MapStatus.Error, model.state.value.status)
    }

    @Test fun missingGpsDoesNotLeaveLoadingForever() {
        val model = MapViewModel()
        model.updatePermission(LocationPermissionState.Granted)
        model.locationUnavailable()
        assertFalse(model.state.value.locating)
        assertEquals(MapStatus.Error, model.state.value.status)
        model.updateLocation(LatLng(10.7, 106.7))
        assertEquals(MapStatus.Success, model.state.value.status)
    }

    @Test fun emptyStateAndTileRecovery() {
        val model = MapViewModel()
        model.updatePermission(LocationPermissionState.Granted)
        model.updateLocation(LatLng(10.7, 106.7))
        model.updateTileError(true)
        assertEquals(MapStatus.Error, model.state.value.status)
        model.updateConnectivity(true)
        assertEquals(MapStatus.Success, model.state.value.status)
        assertEquals(MapStatus.Empty, MapUiState(permission = LocationPermissionState.Granted).status)
    }
}
