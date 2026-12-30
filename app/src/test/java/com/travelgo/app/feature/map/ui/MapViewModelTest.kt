package com.travelgo.app.feature.map.ui

import android.app.Application
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import com.travelgo.app.feature.map.data.PreferencesStationPreferencesStore
import com.travelgo.app.feature.map.domain.DEFAULT_STATION_SEARCH_RADIUS_METERS
import com.travelgo.app.feature.map.domain.StationPreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

internal class FakeStationPreferencesStore(
    var radius: Int = DEFAULT_STATION_SEARCH_RADIUS_METERS,
    var failSave: Boolean = false
) : StationPreferencesStore {
    override suspend fun readRadius(): Int = radius

    override suspend fun saveRadius(radius: Int) {
        if (failSave) throw IOException("Disk full")
        this.radius = radius
    }
}

internal fun fakeMapBaseline(): BaselineData {
    val stopA = Stop(1, "Bến Thành", "Quận 1", LatLng(10.772, 106.698), "ben thanh quan 1")
    val stopB = Stop(2, "Nhà hát Thành phố", "Quận 1", LatLng(10.776, 106.703), "nha hat thanh pho quan 1")
    val dir = RouteDirection(
        id = "R1:0",
        routeId = 1,
        direction = 0,
        name = "Bến Thành → Nhà hát",
        visits = listOf(
            StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
            StopVisit(2, 2, ShapeSegment(listOf(stopA.location, stopB.location), 600.0))
        )
    )
    val route = Route(
        id = 1,
        routeNo = "01",
        name = "Bến Thành - Chợ Lớn",
        type = "Phổ thông - Có trợ giá",
        operator = "Test",
        fareVnd = 5000,
        headway = Headway(10, 15),
        operatingHours = OperatingHours(300, 1200),
        timeOfTrip = "45",
        totalTrip = "100",
        timetableIn = "",
        timetableOut = "",
        directionIds = listOf("R1:0")
    )
    return BaselineData(
        manifest = DatasetManifest("1.0.0", "2026-11-29", 0, emptyMap(), DatasetCounts(1, 1, 2, 2)),
        stops = listOf(stopA, stopB),
        directions = listOf(dir),
        routes = listOf(route)
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MapViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun fakeDataRepo(
        data: BaselineData = fakeMapBaseline(),
        shouldFail: () -> Boolean = { false }
    ) = object : DataRepository {
        override suspend fun loadBaseline(): BaselineData {
            if (shouldFail()) error("Baseline IO failure")
            return data
        }
    }

    private fun createViewModel(
        dataRepository: DataRepository = fakeDataRepo(),
        store: StationPreferencesStore = FakeStationPreferencesStore()
    ): MapViewModel = MapViewModel(
        dataRepository = dataRepository,
        stationPreferencesStore = store,
        computeDispatcher = Dispatchers.Unconfined
    )

    @Test fun permissionRevocationClearsLocationAndStopsLoading() {
        val model = createViewModel()
        shadowOf(Looper.getMainLooper()).idle()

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
        val model = createViewModel()
        shadowOf(Looper.getMainLooper()).idle()

        val point = LatLng(10.7, 106.7)
        model.updatePermission(LocationPermissionState.Granted)
        model.updateLocation(point)
        model.updateConnectivity(false)
        assertEquals(point, model.state.value.myLocation)
        assertEquals(MapStatus.Error, model.state.value.status)
    }

    @Test fun missingGpsDoesNotLeaveLoadingForever() {
        val model = createViewModel()
        shadowOf(Looper.getMainLooper()).idle()

        model.updatePermission(LocationPermissionState.Granted)
        model.locationUnavailable()
        assertFalse(model.state.value.locating)
        assertEquals(MapStatus.Error, model.state.value.status)
        model.updateLocation(LatLng(10.7, 106.7))
        assertEquals(MapStatus.Success, model.state.value.status)
    }

    @Test fun emptyStateAndTileRecovery() {
        val model = createViewModel()
        shadowOf(Looper.getMainLooper()).idle()

        model.updatePermission(LocationPermissionState.Granted)
        model.updateLocation(LatLng(10.7, 106.7))
        model.updateTileError(true)
        assertEquals(MapStatus.Error, model.state.value.status)
        model.updateConnectivity(true)
        assertEquals(MapStatus.Success, model.state.value.status)
        assertEquals(MapStatus.Empty, MapUiState(permission = LocationPermissionState.Granted).status)
    }

    @Test fun loadsBaselineStationsRadiusSelectionAndRetryPreservesMapLocation() {
        var shouldFail = true
        val store = FakeStationPreferencesStore(radius = 300)
        val model = createViewModel(
            dataRepository = fakeDataRepo(shouldFail = { shouldFail }),
            store = store
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(model.state.value.stationsFailed)
        assertNull(model.state.value.index)

        // Grant permission & location before retrying stations load
        val myLoc = LatLng(10.772, 106.698)
        model.updatePermission(LocationPermissionState.Granted)
        model.updateLocation(myLoc)

        shouldFail = false
        model.load()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(model.state.value.stationsFailed)
        assertEquals(300, model.state.value.radius)
        assertNotNull(model.state.value.index)
        assertNotNull(model.state.value.searchIndex)
        assertEquals(myLoc, model.state.value.myLocation)

        // Automatically resolves nearest stop when no explicit stop selected
        assertEquals(1, model.state.value.resolveFocusedStop(myLoc)?.stop?.id)

        // Explicit selection overrides nearest stop
        model.selectStop(2)
        assertEquals(2, model.state.value.selectedStopId)
        assertEquals(2, model.state.value.resolveFocusedStop(myLoc)?.stop?.id)
    }

    @Test fun setRadiusPersistsValidValuesIgnoresInvalidAndReportsIoFailure() {
        val store = FakeStationPreferencesStore(radius = 500)
        val model = createViewModel(store = store)
        shadowOf(Looper.getMainLooper()).idle()

        model.setRadius(42)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(500, model.state.value.radius)
        assertEquals(500, store.radius)

        model.setRadius(1000)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1000, model.state.value.radius)
        assertEquals(1000, store.radius)
        assertFalse(model.state.value.saveFailed)

        store.failSave = true
        model.setRadius(300)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(model.state.value.saveFailed)
        assertEquals(1000, model.state.value.radius)
    }

    @Test fun preferencesStorePersistsAndReadsRadius() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "stations.preferences_pb") }
        )
        val store = PreferencesStationPreferencesStore(dataStore)
        assertEquals(500, store.readRadius())

        store.saveRadius(300)
        assertEquals(300, store.readRadius())

        // Invalid radius is ignored
        store.saveRadius(777)
        assertEquals(300, store.readRadius())
    }
}
