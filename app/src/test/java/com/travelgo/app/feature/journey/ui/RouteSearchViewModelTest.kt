package com.travelgo.app.feature.journey.ui

import android.app.Application
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import com.travelgo.app.core.domain.CURRENT_LOCATION_MAX_AGE_MS
import com.travelgo.app.core.domain.CurrentLocationProvider
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteStopsRepository
import com.travelgo.app.core.domain.FavoritesRepository
import com.travelgo.app.core.domain.LocationFix
import com.travelgo.app.core.domain.LocationResult
import com.travelgo.app.core.domain.SearchHistoryRepository
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.HOME_LABEL
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.SearchHistoryEntry
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.WORK_LABEL
import com.travelgo.app.feature.journey.domain.Leg
import com.travelgo.app.feature.journey.domain.Plan
import com.travelgo.app.feature.journey.domain.PlanFare
import com.travelgo.app.feature.journey.domain.PlanResult
import com.travelgo.app.feature.journey.domain.RoutePlanner
import com.travelgo.app.feature.journey.domain.WalkErrorKind
import com.travelgo.app.feature.journey.domain.WalkResult
import com.travelgo.app.feature.journey.domain.WalkRouteProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RouteSearchViewModelTest {

    private fun idleMain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun sampleBaseline(): BaselineData = BaselineData(
        manifest = DatasetManifest(
            version = "1.0.0",
            releasedAt = "2026-12-01",
            sizeBytes = 100L,
            files = emptyMap(),
            counts = DatasetCounts(routes = 2, directions = 0, stops = 2, stopVisits = 0)
        ),
        stops = listOf(
            Stop(1, "Bến Thành", "Quận 1", LatLng(10.772, 106.698), "ben thanh"),
            Stop(2, "Suối Tiên", "Thủ Đức", LatLng(10.866, 106.803), "suoi tien")
        ),
        directions = emptyList(),
        routes = listOf(
            Route(
                id = 1,
                routeNo = "01",
                name = "Bến Thành - Chợ Lớn",
                type = "Phổ thông - Có trợ giá",
                operator = "Test",
                fareVnd = 7000,
                headway = Headway(10, 15),
                operatingHours = OperatingHours(300, 1200),
                timeOfTrip = "",
                totalTrip = "",
                timetableIn = "",
                timetableOut = "",
                directionIds = emptyList()
            ),
            Route(
                id = 2,
                routeNo = "19",
                name = "Bến Thành - ĐHQG",
                type = "Phổ thông - Có trợ giá",
                operator = "Test",
                fareVnd = 7000,
                headway = Headway(10, 15),
                operatingHours = OperatingHours(300, 1200),
                timeOfTrip = "",
                totalTrip = "",
                timetableIn = "",
                timetableOut = "",
                directionIds = emptyList()
            )
        )
    )

    private fun samplePlan(totalSeconds: Int, transferCount: Int, walkMeters: Double): Plan = Plan(
        legs = emptyList(),
        totalSeconds = totalSeconds,
        transferCount = transferCount,
        walkMeters = walkMeters,
        fare = PlanFare(7000, listOf(7000))
    )

    private class FakeDataRepository(private val data: BaselineData) : DataRepository {
        override suspend fun loadBaseline(): BaselineData = data
    }

    private class FakeFavoritesRepository(initial: List<FavoritePlace> = emptyList()) : FavoritesRepository {
        private val flow = MutableStateFlow(initial)
        override fun observeAll(): Flow<List<FavoritePlace>> = flow
        override suspend fun getAll(): List<FavoritePlace> = flow.value
        override suspend fun getById(id: Long): FavoritePlace? = flow.value.firstOrNull { it.id == id }
        override suspend fun save(name: String, defaultName: String, label: String?, group: String?, lat: Double, lng: Double): Long = 0L
        override suspend fun update(place: FavoritePlace) = Unit
        override suspend fun assignReservedLabel(placeId: Long, label: String?) = Unit
        override suspend fun delete(id: Long) = Unit
    }

    private class FakeLocationProvider(
        var permission: Boolean = true,
        var lastKnown: LocationFix? = null,
        var freshHandler: suspend () -> LocationResult = { LocationResult.Unavailable }
    ) : CurrentLocationProvider {
        var freshCalls: Int = 0
        override fun hasPermission(): Boolean = permission
        override fun lastKnownLocation(): LocationFix? = lastKnown
        override suspend fun requestFreshLocation(): LocationResult {
            freshCalls++
            return freshHandler()
        }
    }

    private class FakePlanner(
        private val handler: suspend (PlacePoint, PlacePoint) -> PlanResult
    ) : RoutePlanner {
        var calls: Int = 0
        val requests = mutableListOf<Pair<PlacePoint, PlacePoint>>()
        override suspend fun plan(origin: PlacePoint, destination: PlacePoint): PlanResult {
            calls++
            requests += origin to destination
            return handler(origin, destination)
        }
    }

    private fun createVm(
        planner: RoutePlanner,
        location: CurrentLocationProvider = FakeLocationProvider(permission = false),
        favorites: List<FavoritePlace> = emptyList(),
        initialFromId: Long? = null,
        initialToId: Long? = null,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        clockMillis: () -> Long = { 1_000_000L }
    ): RouteSearchViewModel = RouteSearchViewModel(
        dataRepository = FakeDataRepository(sampleBaseline()),
        favoritesRepository = FakeFavoritesRepository(favorites),
        locationProvider = location,
        plannerFactory = { planner },
        initialFromId = initialFromId,
        initialToId = initialToId,
        savedStateHandle = savedStateHandle,
        clockMillis = clockMillis,
        computeDispatcher = Dispatchers.Unconfined
    )

    private val pointA = PlacePoint("Bến Thành", 10.772, 106.698, PlaceSource.Station)
    private val pointB = PlacePoint("Suối Tiên", 10.866, 106.803, PlaceSource.Favorite)

    @Test
    fun idleDisablesSearchUntilBothPointsSelected() {
        val planner = FakePlanner { _, _ -> PlanResult.NoRoute }
        val vm = createVm(planner)
        idleMain()

        assertEquals(RouteSearchStatus.Idle, vm.state.value.status)
        assertFalse(vm.state.value.canSearch)

        vm.setOrigin(pointA)
        assertFalse(vm.state.value.canSearch)
        vm.search()
        idleMain()
        assertEquals(0, planner.calls)

        vm.setDestination(pointB)
        assertTrue(vm.state.value.canSearch)
    }

    @Test
    fun happyPathTransitionsToReadyCapsAtThreePlansAndSelectsIndex() {
        val p1 = samplePlan(totalSeconds = 2400, transferCount = 0, walkMeters = 100.0)
        val p2 = samplePlan(totalSeconds = 1200, transferCount = 1, walkMeters = 120.0)
        val p3 = samplePlan(totalSeconds = 1800, transferCount = 0, walkMeters = 200.0)
        val p4 = samplePlan(totalSeconds = 3000, transferCount = 1, walkMeters = 400.0)
        val planner = FakePlanner { _, _ -> PlanResult.Ready(listOf(p1, p2, p3, p4)) }

        val vm = createVm(planner)
        idleMain()
        vm.setOrigin(pointA)
        vm.setDestination(pointB)
        vm.search()
        idleMain()

        val ready = vm.state.value.status as RouteSearchStatus.Ready
        assertEquals(2, vm.state.value.maxRoutes)
        assertEquals(0, ready.selectedIndex)
        assertEquals(3, ready.plans.size)
        assertEquals(listOf(p3, p1, p2), ready.plans)

        vm.selectPlan(2)
        assertEquals(2, (vm.state.value.status as RouteSearchStatus.Ready).selectedIndex)
    }

    @Test
    fun changingMaxRoutesPassesMaxTransfersAndReplansWhenResultsExist() {
        val direct = samplePlan(totalSeconds = 2400, transferCount = 0, walkMeters = 100.0)
        val twoRoute = samplePlan(totalSeconds = 1200, transferCount = 1, walkMeters = 150.0)
        val threeRoute = samplePlan(totalSeconds = 900, transferCount = 2, walkMeters = 200.0)
        val receivedMaxTransfers = mutableListOf<Int>()
        val planner = object : RoutePlanner {
            override suspend fun plan(origin: PlacePoint, destination: PlacePoint): PlanResult =
                plan(origin, destination, 1)

            override suspend fun plan(
                origin: PlacePoint,
                destination: PlacePoint,
                maxTransfers: Int
            ): PlanResult {
                receivedMaxTransfers += maxTransfers
                return PlanResult.Ready(
                    listOf(direct, twoRoute, threeRoute).filter { it.transferCount <= maxTransfers }
                )
            }
        }

        val vm = createVm(planner)
        idleMain()
        vm.setOrigin(pointA)
        vm.setDestination(pointB)
        // Khi đang ở Idle, đổi số tuyến tối đa không tự gọi planner; giá trị vượt 2 bị kẹp về 2
        vm.setMaxRoutes(3)
        idleMain()
        assertEquals(2, vm.state.value.maxRoutes)
        assertEquals(emptyList<Int>(), receivedMaxTransfers)

        vm.setMaxRoutes(1)
        idleMain()
        assertEquals(1, vm.state.value.maxRoutes)
        assertEquals(emptyList<Int>(), receivedMaxTransfers)

        vm.search()
        idleMain()
        assertEquals(listOf(0), receivedMaxTransfers)
        assertEquals(listOf(direct), (vm.state.value.status as RouteSearchStatus.Ready).plans)

        // Khi đã có kết quả, đổi sang tối đa 2 tuyến sẽ tự tìm lại với maxTransfers = 1
        vm.setMaxRoutes(2)
        idleMain()
        assertEquals(listOf(0, 1), receivedMaxTransfers)
        assertEquals(listOf(direct, twoRoute), (vm.state.value.status as RouteSearchStatus.Ready).plans)
    }

    @Test
    fun duplicateSearchWhileResolvingIsIgnored() {
        val deferred = CompletableDeferred<PlanResult>()
        val planner = FakePlanner { _, _ -> deferred.await() }

        val vm = createVm(planner)
        idleMain()
        vm.setOrigin(pointA)
        vm.setDestination(pointB)

        vm.search()
        idleMain()
        assertEquals(RouteSearchStatus.Resolving, vm.state.value.status)
        assertFalse(vm.state.value.canSearch)

        vm.search()
        idleMain()
        assertEquals(1, planner.calls)

        deferred.complete(PlanResult.NoRoute)
        idleMain()
        assertEquals(RouteSearchStatus.NoRoute, vm.state.value.status)
    }

    @Test
    fun editingSwappingOrCancellingDuringResolvingIgnoresStaleResult() {
        val firstDeferred = CompletableDeferred<PlanResult>()
        val secondDeferred = CompletableDeferred<PlanResult>()
        var callCount = 0
        val planner = FakePlanner { _, _ ->
            callCount++
            if (callCount == 1) firstDeferred.await() else secondDeferred.await()
        }

        val vm = createVm(planner)
        idleMain()
        vm.setOrigin(pointA)
        vm.setDestination(pointB)
        vm.search()
        idleMain()
        assertEquals(RouteSearchStatus.Resolving, vm.state.value.status)

        vm.setDestination(PlacePoint("Đầm Sen", 10.765, 106.636, PlaceSource.MapPin))
        assertEquals(RouteSearchStatus.Idle, vm.state.value.status)

        firstDeferred.complete(PlanResult.Ready(listOf(samplePlan(600, 0, 50.0))))
        idleMain()
        assertEquals(RouteSearchStatus.Idle, vm.state.value.status)

        vm.search()
        idleMain()
        vm.cancelSearch()
        assertEquals(RouteSearchStatus.Idle, vm.state.value.status)
        secondDeferred.complete(PlanResult.OriginTooFar)
        idleMain()
        assertEquals(RouteSearchStatus.Idle, vm.state.value.status)
    }

    @Test
    fun swapPointsExchangesNameCoordinatesAndSource() {
        val deferred = CompletableDeferred<PlanResult>()
        val planner = FakePlanner { _, _ -> deferred.await() }
        val vm = createVm(planner)
        idleMain()
        vm.setOrigin(pointA)
        vm.setDestination(pointB)
        vm.search()
        idleMain()

        vm.swapPoints()
        assertEquals(pointB, vm.state.value.origin)
        assertEquals(pointA, vm.state.value.destination)
        assertEquals(RouteSearchStatus.Idle, vm.state.value.status)
        deferred.complete(PlanResult.NoRoute)
        idleMain()
        assertEquals(RouteSearchStatus.Idle, vm.state.value.status)
    }

    @Test
    fun mapsAllFiveEmptyAndErrorBranchesAndAllowsRetryAfterWalkUnavailable() {
        var nextResult: PlanResult = PlanResult.NoRoute
        val planner = FakePlanner { _, _ -> nextResult }
        val location = FakeLocationProvider(permission = false)
        val vm = createVm(planner, location = location)
        idleMain()

        vm.setOrigin(PlacePoint("Vị trí hiện tại", 10.77, 106.69, PlaceSource.CurrentLocation))
        vm.setDestination(pointB)
        vm.search()
        idleMain()
        assertEquals(
            RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.Denied),
            vm.state.value.status
        )
        assertEquals(0, planner.calls)

        vm.setOrigin(pointA)
        vm.search()
        idleMain()
        assertEquals(RouteSearchStatus.NoRoute, vm.state.value.status)

        nextResult = PlanResult.OriginTooFar
        vm.search()
        idleMain()
        assertEquals(RouteSearchStatus.OriginTooFar, vm.state.value.status)

        nextResult = PlanResult.DestinationTooFar
        vm.search()
        idleMain()
        assertEquals(RouteSearchStatus.DestinationTooFar, vm.state.value.status)

        nextResult = PlanResult.WalkUnavailable
        vm.search()
        idleMain()
        assertEquals(RouteSearchStatus.WalkUnavailable, vm.state.value.status)

        val expectedPlan = samplePlan(900, 0, 100.0)
        nextResult = PlanResult.Ready(listOf(expectedPlan))
        vm.search()
        idleMain()
        assertEquals(listOf(expectedPlan), (vm.state.value.status as RouteSearchStatus.Ready).plans)
    }

    @Test
    fun currentLocationUsesLastKnownWithinFiveMinutesAndRefreshesWhenStale() {
        var now = 1_000_000L
        val freshPoint = LatLng(10.771, 106.691)
        val refreshedPoint = LatLng(10.775, 106.695)
        val location = FakeLocationProvider(
            permission = true,
            lastKnown = LocationFix(freshPoint, now - CURRENT_LOCATION_MAX_AGE_MS + 1_000L),
            freshHandler = { LocationResult.Success(LocationFix(refreshedPoint, now)) }
        )
        val planner = FakePlanner { _, _ -> PlanResult.Ready(listOf(samplePlan(600, 0, 50.0))) }
        val vm = createVm(planner, location = location, clockMillis = { now })
        idleMain()

        assertEquals(freshPoint, LatLng(vm.state.value.origin!!.lat, vm.state.value.origin!!.lng))
        assertEquals(0, location.freshCalls)

        vm.setDestination(pointB)
        vm.search()
        idleMain()
        assertEquals(0, location.freshCalls)
        assertEquals(freshPoint.latitude, planner.requests.last().first.lat, 1e-6)

        now += 2_000L
        vm.pickCurrentLocation(PointSlot.ORIGIN)
        idleMain()
        assertEquals(1, location.freshCalls)
        assertEquals(refreshedPoint.latitude, vm.state.value.origin!!.lat, 1e-6)
        assertEquals(PlaceSource.CurrentLocation, vm.state.value.origin!!.source)
    }

    @Test
    fun staleCurrentLocationWhenRefreshUnavailableShowsNoticeInsteadOfPlanningStaleCoords() {
        val now = 1_000_000L
        val stalePoint = LatLng(10.771, 106.691)
        val location = FakeLocationProvider(
            permission = true,
            lastKnown = LocationFix(stalePoint, now - CURRENT_LOCATION_MAX_AGE_MS - 10_000L),
            freshHandler = { LocationResult.Unavailable }
        )
        val planner = FakePlanner { _, _ -> PlanResult.Ready(listOf(samplePlan(600, 0, 50.0))) }
        val vm = createVm(planner, location = location, clockMillis = { now })
        idleMain()

        vm.setOrigin(PlacePoint("Vị trí hiện tại", stalePoint.latitude, stalePoint.longitude, PlaceSource.CurrentLocation))
        vm.setDestination(pointB)
        vm.search()
        idleMain()

        assertEquals(1, location.freshCalls)
        assertEquals(0, planner.calls)
        assertEquals(RouteSearchStatus.Idle, vm.state.value.status)
        assertEquals(RouteSearchViewModel.LOCATION_UNAVAILABLE_NOTICE, vm.state.value.locationNotice)
    }

    @Test
    fun navigationParamsAutoRunWhenBothProvidedAndPrefillWhenSingleProvided() {
        val home = FavoritePlace(10L, "Nhà", HOME_LABEL, null, 10.77, 106.69, 1)
        val work = FavoritePlace(20L, "Công ty", WORK_LABEL, null, 10.78, 106.70, 2)
        val planner = FakePlanner { _, _ -> PlanResult.Ready(listOf(samplePlan(1000, 0, 90.0))) }

        val commuteVm = createVm(planner, favorites = listOf(home, work), initialFromId = 10L, initialToId = 20L)
        idleMain()
        assertEquals("Nhà", commuteVm.state.value.origin?.name)
        assertEquals("Công ty", commuteVm.state.value.destination?.name)
        assertEquals(1, planner.calls)
        assertTrue(commuteVm.state.value.status is RouteSearchStatus.Ready)

        val singlePlanner = FakePlanner { _, _ -> PlanResult.NoRoute }
        val singleVm = createVm(singlePlanner, favorites = listOf(home, work), initialFromId = 10L, initialToId = null)
        idleMain()
        assertEquals("Nhà", singleVm.state.value.origin?.name)
        assertNull(singleVm.state.value.destination)
        assertEquals(0, singlePlanner.calls)
        assertEquals(RouteSearchStatus.Idle, singleVm.state.value.status)
    }

    @Test
    fun savedStateHandleRestoresPointsAndRankingWithoutReapplyingInitialArgs() {
        val home = FavoritePlace(10L, "Nhà", HOME_LABEL, null, 10.77, 106.69, 1)
        val work = FavoritePlace(20L, "Công ty", WORK_LABEL, null, 10.78, 106.70, 2)
        val savedState = SavedStateHandle()
        val planner1 = FakePlanner { _, _ -> PlanResult.Ready(listOf(samplePlan(1000, 0, 90.0))) }

        val vm1 = createVm(
            planner = planner1,
            favorites = listOf(home, work),
            initialFromId = 10L,
            initialToId = 20L,
            savedStateHandle = savedState
        )
        idleMain()
        vm1.setOrigin(pointA)
        vm1.setMaxRoutes(1)

        val planner2 = FakePlanner { _, _ -> PlanResult.NoRoute }
        val vm2 = createVm(
            planner = planner2,
            favorites = listOf(home, work),
            initialFromId = 10L,
            initialToId = 20L,
            savedStateHandle = savedState
        )
        idleMain()

        assertEquals(pointA, vm2.state.value.origin)
        assertEquals("Công ty", vm2.state.value.destination?.name)
        assertEquals(1, vm2.state.value.maxRoutes)
        assertEquals(0, planner2.calls)
    }

    @Test
    fun baselineLoadFailureAndUnexpectedPlannerErrorMapToDataUnavailable() {
        val failingDataVm = RouteSearchViewModel(
            dataRepository = object : DataRepository {
                override suspend fun loadBaseline(): BaselineData = error("Corrupt JSON")
            },
            favoritesRepository = FakeFavoritesRepository(),
            locationProvider = FakeLocationProvider(permission = false),
            plannerFactory = { FakePlanner { _, _ -> PlanResult.NoRoute } },
            computeDispatcher = Dispatchers.Unconfined
        )
        idleMain()
        failingDataVm.setOrigin(pointA)
        failingDataVm.setDestination(pointB)
        failingDataVm.search()
        idleMain()
        assertEquals(RouteSearchStatus.DataUnavailable, failingDataVm.state.value.status)

        val crashingPlannerVm = createVm(FakePlanner { _, _ -> error("Boom") })
        idleMain()
        crashingPlannerVm.setOrigin(pointA)
        crashingPlannerVm.setDestination(pointB)
        crashingPlannerVm.search()
        idleMain()
        assertEquals(RouteSearchStatus.DataUnavailable, crashingPlannerVm.state.value.status)
    }

    @Test
    fun permissionResultPreservesDeniedVsPermanentlyDenied() {
        val vm = createVm(FakePlanner { _, _ -> PlanResult.NoRoute })
        idleMain()

        vm.onLocationPermissionResult(LocationPermissionState.PermanentlyDenied, pendingSlot = PointSlot.ORIGIN)
        assertEquals(
            RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.PermanentlyDenied),
            vm.state.value.status
        )

        vm.onLocationPermissionResult(LocationPermissionState.Denied, pendingSlot = PointSlot.DESTINATION)
        assertEquals(
            RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.Denied),
            vm.state.value.status
        )
    }

    @Test
    fun readyStatePopulatesOverlayAndTimelineAndUpdatesOnPlanSelectDetailAndReset() {
        val plan0 = Plan(
            legs = listOf(
                Leg.Ride(1, "1-0", 1, 2, 1, listOf(LatLng(10.772, 106.698), LatLng(10.866, 106.803)), fareVnd = 7000, seconds = 900, waitSeconds = 120)
            ),
            totalSeconds = 1020,
            transferCount = 0,
            walkMeters = 0.0,
            fare = PlanFare(7000, listOf(7000))
        )
        val plan1 = Plan(
            legs = listOf(
                Leg.Ride(2, "2-0", 1, 2, 1, listOf(LatLng(10.772, 106.698), LatLng(10.866, 106.803)), fareVnd = 7000, seconds = 600, waitSeconds = 120)
            ),
            totalSeconds = 720,
            transferCount = 1,
            walkMeters = 100.0,
            fare = PlanFare(7000, listOf(7000))
        )
        val vm = createVm(FakePlanner { _, _ -> PlanResult.Ready(listOf(plan0, plan1)) })
        idleMain()

        vm.setOrigin(pointA)
        vm.setDestination(pointB)
        assertEquals(2, vm.state.value.selectedPlanOverlay.markers.size)
        assertTrue(vm.state.value.selectedPlanOverlay.polylines.isEmpty())
        assertNull(vm.state.value.selectedPlanTimeline)
        assertFalse(vm.state.value.isPlanDetailOpen)

        vm.search()
        idleMain()
        assertEquals("Tuyến 01", vm.state.value.selectedPlanTimeline?.routeSummary)
        assertTrue(vm.state.value.selectedPlanOverlay.polylines.isNotEmpty())

        vm.selectPlan(1)
        assertEquals("Tuyến 19", vm.state.value.selectedPlanTimeline?.routeSummary)

        vm.openPlanDetail(0)
        assertTrue(vm.state.value.isPlanDetailOpen)
        assertEquals("Tuyến 01", vm.state.value.selectedPlanTimeline?.routeSummary)

        vm.closePlanDetail()
        assertFalse(vm.state.value.isPlanDetailOpen)

        vm.openPlanDetail(0)
        vm.setMaxRoutes(1)
        idleMain()
        assertFalse(vm.state.value.isPlanDetailOpen)
        assertEquals("Tuyến 01", vm.state.value.selectedPlanTimeline?.routeSummary)

        vm.openPlanDetail(0)
        vm.setOrigin(pointB)
        assertFalse(vm.state.value.isPlanDetailOpen)
        assertNull(vm.state.value.selectedPlanTimeline)
        assertTrue(vm.state.value.selectedPlanOverlay.polylines.isEmpty())
    }

    @Test
    fun transitioningFromReadyToPermissionDeniedClearsPresentationAndClosesDetail() {
        val plan0 = Plan(
            legs = listOf(
                Leg.Ride(1, "1-0", 1, 2, 1, listOf(LatLng(10.772, 106.698), LatLng(10.866, 106.803)), fareVnd = 7000, seconds = 900, waitSeconds = 120)
            ),
            totalSeconds = 1020,
            transferCount = 0,
            walkMeters = 0.0,
            fare = PlanFare(7000, listOf(7000))
        )
        val location = FakeLocationProvider(permission = true)
        val vm = createVm(FakePlanner { _, _ -> PlanResult.Ready(listOf(plan0)) }, location = location)
        idleMain()
        vm.setOrigin(pointA)
        vm.setDestination(pointB)
        vm.search()
        idleMain()
        vm.openPlanDetail(0)
        assertTrue(vm.state.value.isPlanDetailOpen)

        vm.onLocationPermissionResult(LocationPermissionState.Denied, pendingSlot = null)
        assertEquals(
            RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.Denied),
            vm.state.value.status
        )
        assertFalse(vm.state.value.isPlanDetailOpen)
        assertNull(vm.state.value.selectedPlanTimeline)
        assertTrue(vm.state.value.selectedPlanOverlay.polylines.isEmpty())
        assertEquals(2, vm.state.value.selectedPlanOverlay.markers.size)
    }

    @Test
    fun initialDestinationPointPrefillsAddressDestination() {
        val addressDest = PlacePoint("Chợ Bến Thành", 10.7725, 106.6980, PlaceSource.Address)
        val planner = FakePlanner { _, _ -> PlanResult.NoRoute }
        val vm = RouteSearchViewModel(
            dataRepository = FakeDataRepository(sampleBaseline()),
            favoritesRepository = FakeFavoritesRepository(),
            locationProvider = FakeLocationProvider(permission = false),
            plannerFactory = { planner },
            initialDestinationPoint = addressDest,
            computeDispatcher = Dispatchers.Unconfined
        )
        idleMain()

        assertEquals(addressDest, vm.state.value.destination)
        assertEquals(PlaceSource.Address, vm.state.value.destination?.source)
        assertEquals(RouteSearchStatus.Idle, vm.state.value.status)
        assertEquals(0, planner.calls)
    }

    @Test
    fun savedStateHandleReadsBothStringAndTypedLongDoubleArgumentsWithoutCastError() {
        val home = FavoritePlace(10L, "Nhà", HOME_LABEL, null, 10.77, 106.69, 1)
        val noOpWalkProvider = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult =
                WalkResult.Error(WalkErrorKind.Network)
        }
        val noOpHistory = object : SearchHistoryRepository {
            override fun observeRecent(): Flow<List<SearchHistoryEntry>> = emptyFlow()
            override suspend fun record(origin: PlacePoint, destination: PlacePoint) = Unit
            override suspend fun delete(id: Long) = Unit
            override suspend fun clearAll() = Unit
        }
        val noOpStops = object : FavoriteStopsRepository {
            override fun observeSavedStopIds(): Flow<Set<Int>> = emptyFlow()
            override suspend fun toggle(stationId: Int): Boolean = false
            override suspend fun isSaved(stationId: Int): Boolean = false
        }
        fun vmFrom(handle: SavedStateHandle) = RouteSearchViewModel(
            dataRepository = FakeDataRepository(sampleBaseline()),
            favoritesRepository = FakeFavoritesRepository(listOf(home)),
            favoriteStopsRepository = noOpStops,
            walkRouteProvider = noOpWalkProvider,
            currentLocationProvider = FakeLocationProvider(permission = false),
            searchHistoryRepository = noOpHistory,
            savedStateHandle = handle
        )

        val stringIdVm = vmFrom(SavedStateHandle(mapOf(RouteSearchViewModel.ARG_FROM to "10")))
        idleMain()
        assertEquals("Nhà", stringIdVm.state.value.origin?.name)
        assertNull(stringIdVm.state.value.destination)

        val typedIdVm = vmFrom(SavedStateHandle(mapOf(RouteSearchViewModel.ARG_TO to 10L)))
        idleMain()
        assertNull(typedIdVm.state.value.origin)
        assertEquals("Nhà", typedIdVm.state.value.destination?.name)

        val stringCoordsVm = vmFrom(
            SavedStateHandle(
                mapOf(
                    RouteSearchViewModel.ARG_DEST_NAME to "Chợ Bến Thành",
                    RouteSearchViewModel.ARG_DEST_LAT to "10.7725",
                    RouteSearchViewModel.ARG_DEST_LNG to "106.6980"
                )
            )
        )
        idleMain()
        assertEquals("Chợ Bến Thành", stringCoordsVm.state.value.destination?.name)
        assertEquals(10.7725, stringCoordsVm.state.value.destination!!.lat, 1e-6)
        assertEquals(106.6980, stringCoordsVm.state.value.destination!!.lng, 1e-6)

        val typedCoordsVm = vmFrom(
            SavedStateHandle(
                mapOf(
                    RouteSearchViewModel.ARG_ORIG_NAME to "Bến xe Miền Đông",
                    RouteSearchViewModel.ARG_ORIG_LAT to 10.8142,
                    RouteSearchViewModel.ARG_ORIG_LNG to 106.7118
                )
            )
        )
        idleMain()
        assertEquals("Bến xe Miền Đông", typedCoordsVm.state.value.origin?.name)
        assertEquals(10.8142, typedCoordsVm.state.value.origin!!.lat, 1e-6)
        assertEquals(106.7118, typedCoordsVm.state.value.origin!!.lng, 1e-6)
    }

    @Test
    fun observesSavedStopsWithFullAddressForRouteSearchPicker() {
        val savedIdsFlow = MutableStateFlow(linkedSetOf(2, 1))
        val favoriteStopsRepo = object : FavoriteStopsRepository {
            override fun observeSavedStopIds(): Flow<Set<Int>> = savedIdsFlow
            override suspend fun toggle(stationId: Int): Boolean = false
            override suspend fun isSaved(stationId: Int): Boolean = stationId in savedIdsFlow.value
        }

        val vm = RouteSearchViewModel(
            dataRepository = FakeDataRepository(sampleBaseline()),
            favoritesRepository = FakeFavoritesRepository(),
            locationProvider = FakeLocationProvider(permission = false),
            plannerFactory = { FakePlanner { _, _ -> PlanResult.NoRoute } },
            favoriteStopsRepository = favoriteStopsRepo,
            computeDispatcher = Dispatchers.Unconfined
        )
        idleMain()

        assertEquals(listOf(2, 1), vm.state.value.savedStops.map { it.id })
        assertEquals(listOf("Suối Tiên", "Bến Thành"), vm.state.value.savedStops.map { it.name })
        assertEquals(listOf("Thủ Đức", "Quận 1"), vm.state.value.savedStops.map { it.address })

        savedIdsFlow.value = linkedSetOf(1)
        idleMain()

        assertEquals(listOf(1), vm.state.value.savedStops.map { it.id })
    }
}
