package com.travelgo.app.feature.map.ui

import android.app.Application
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.travelgo.app.core.designsystem.map.MapFocusLayer
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapMarker
import com.travelgo.app.core.designsystem.map.MapMarkerRole
import com.travelgo.app.core.designsystem.map.MapPolyline
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.GeocodeResult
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
        assertNull(model.state.value.busTracker)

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
        val busTracker = model.state.value.busTracker
        assertNotNull(busTracker)
        val probeMillis = 1_750_000_000_000L
        assertTrue(busTracker!!.busesForRoute(routeId = 1, directionIndex = 0, nowMillis = probeMillis).size in 2..6)
        assertNotNull(busTracker.nextEtaForStop(stopId = 1, routeId = 1, nowMillis = probeMillis))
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

    @Test fun typingSearchQueryAutoSearchesAddressesAfterDebounce() {
        val queries = mutableListOf<String>()
        val samplePlace = GeocodePlace(
            shortName = "Chợ Bến Thành",
            fullAddress = "Chợ Bến Thành, Quận 1, TP.HCM",
            secondaryAddress = "Quận 1, TP.HCM",
            location = LatLng(10.7725, 106.6980),
            type = "market",
            outOfServiceArea = false
        )
        val fakeGeocode = object : GeocodingProvider {
            override suspend fun search(query: String, near: LatLng?): GeocodeResult {
                queries += query
                return GeocodeResult.Ok(listOf(samplePlace))
            }
        }
        val model = MapViewModel(
            dataRepository = fakeDataRepo(),
            stationPreferencesStore = FakeStationPreferencesStore(),
            computeDispatcher = Dispatchers.Unconfined,
            geocodingProvider = fakeGeocode,
            addressDebounceMillis = 300L,
            geocodeDispatcher = Dispatchers.Unconfined
        )
        shadowOf(Looper.getMainLooper()).idle()

        model.updateSearchQuery("Ch")
        shadowOf(Looper.getMainLooper()).idleFor(400L, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertEquals(emptyList<String>(), queries)
        assertEquals(AddressSearchState.Idle, model.state.value.addressSearchState)

        model.updateSearchQuery("Chợ Bến")
        assertEquals(AddressSearchState.Loading, model.state.value.addressSearchState)
        shadowOf(Looper.getMainLooper()).idleFor(150L, java.util.concurrent.TimeUnit.MILLISECONDS)
        model.updateSearchQuery("Chợ Bến Thành")
        shadowOf(Looper.getMainLooper()).idleFor(350L, java.util.concurrent.TimeUnit.MILLISECONDS)

        assertEquals(listOf("Chợ Bến Thành"), queries)
        assertEquals(
            AddressSearchState.Success(listOf(samplePlace)),
            model.state.value.addressSearchState
        )

        model.updateSearchQuery("")
        assertEquals(AddressSearchState.Idle, model.state.value.addressSearchState)
    }

    @Test fun showAndClearFocusOverlayUpdatesStateAndSelectingStopClearsOverlay() {
        val model = createViewModel()
        shadowOf(Looper.getMainLooper()).idle()

        val overlay = MapFocusOverlay(
            title = "Tuyến 01 · Chiều đi",
            subtitle = "Bến Thành - Chợ Lớn",
            polylines = listOf(
                MapPolyline(
                    points = listOf(LatLng(10.772, 106.698), LatLng(10.776, 106.703)),
                    role = MapLineRole.Primary
                )
            ),
            markers = listOf(
                MapMarker(LatLng(10.772, 106.698), MapMarkerRole.Secondary, "Bến Thành"),
                MapMarker(LatLng(10.776, 106.703), MapMarkerRole.Neutral, "Nhà hát Thành phố")
            ),
            cameraPoints = listOf(LatLng(10.772, 106.698), LatLng(10.776, 106.703))
        )

        model.showFocusOverlay(overlay)
        assertEquals(overlay, model.state.value.focusOverlay)

        // Chọn một trạm khác trên bản đồ sẽ tự thoát chế độ xem overlay tuyến/lộ trình
        model.selectStop(1)
        assertNull(model.state.value.focusOverlay)
        assertEquals(1, model.state.value.selectedStopId)

        model.showFocusOverlay(overlay)
        assertEquals(overlay, model.state.value.focusOverlay)

        // Chuyển giữa Chiều đi / Chiều về / Cả 2 trên focus overlay
        val layeredOverlay = overlay.copy(
            layers = listOf(
                MapFocusLayer("d0", "Chiều đi", listOf(MapPolyline(listOf(LatLng(10.77, 106.69), LatLng(10.78, 106.70)), MapLineRole.Outbound))),
                MapFocusLayer("d1", "Chiều về", listOf(MapPolyline(listOf(LatLng(10.78, 106.70), LatLng(10.77, 106.69)), MapLineRole.Return))),
                MapFocusLayer(
                    "both",
                    "Cả 2",
                    listOf(
                        MapPolyline(listOf(LatLng(10.77, 106.69), LatLng(10.78, 106.70)), MapLineRole.Outbound),
                        MapPolyline(listOf(LatLng(10.78, 106.70), LatLng(10.77, 106.69)), MapLineRole.Return)
                    )
                )
            ),
            activeLayerIndex = 0
        )
        model.showFocusOverlay(layeredOverlay)
        model.selectFocusOverlayLayer(1)
        assertEquals(1, model.state.value.focusOverlay?.activeLayerIndex)
        assertEquals(listOf(MapLineRole.Return), model.state.value.focusOverlay?.activePolylines?.map { it.role })

        model.selectFocusOverlayLayer(2)
        assertEquals(2, model.state.value.focusOverlay?.activeLayerIndex)
        assertEquals(
            listOf(MapLineRole.Outbound, MapLineRole.Return),
            model.state.value.focusOverlay?.activePolylines?.map { it.role }
        )

        model.clearFocusOverlay()
        assertNull(model.state.value.focusOverlay)
    }
}
