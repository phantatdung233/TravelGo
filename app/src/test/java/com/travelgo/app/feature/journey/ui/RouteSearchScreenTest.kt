package com.travelgo.app.feature.journey.ui

import android.app.Application
import android.os.Looper
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.CurrentLocationProvider
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.LocationFix
import com.travelgo.app.core.domain.LocationResult
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.Stop
import com.travelgo.app.feature.journey.domain.Leg
import com.travelgo.app.feature.journey.domain.Plan
import com.travelgo.app.feature.journey.domain.PlanFare
import com.travelgo.app.feature.journey.domain.PlanOverlay
import com.travelgo.app.feature.journey.domain.PlanResult
import com.travelgo.app.feature.journey.domain.RoutePlanner
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class RouteSearchScreenTest : RouteSearchScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class RouteSearchScreenLargeFontTest : RouteSearchScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class RouteSearchScreenChecks {

    @get:Rule
    val compose = createComposeRule()

    private fun idleMain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun sampleStations() = listOf(
        Stop(10, "Bến Thành", "Quận 1", LatLng(10.772, 106.698), "ben thanh"),
        Stop(11, "Suối Tiên", "Thủ Đức", LatLng(10.866, 106.803), "suoi tien")
    )

    private fun sampleBaseline() = BaselineData(
        manifest = DatasetManifest(
            version = "1.0.0",
            releasedAt = "2026-12-01",
            sizeBytes = 100L,
            files = emptyMap(),
            counts = DatasetCounts(routes = 2, directions = 0, stops = 2, stopVisits = 0)
        ),
        stops = sampleStations(),
        directions = emptyList(),
        routes = listOf(
            Route(1, "01", "Bến Thành - Chợ Lớn", "Phổ thông - Có trợ giá", "Test", 7000, Headway(10, 15), OperatingHours(300, 1200), "", emptyList()),
            Route(2, "19", "Bến Thành - ĐHQG", "Phổ thông - Có trợ giá", "Test", 7000, Headway(10, 15), OperatingHours(300, 1200), "", emptyList())
        )
    )

    private fun samplePlans(): List<Plan> = listOf(
        Plan(
            legs = listOf(
                Leg.Ride(1, "1-0", 10, 11, 5, listOf(LatLng(10.772, 106.698), LatLng(10.866, 106.803)), fareVnd = 7000, distanceMeters = 14_200.0)
            ),
            totalSeconds = 2400,
            transferCount = 0,
            walkMeters = 250.0,
            fare = PlanFare(7000, listOf(7000))
        ),
        Plan(
            legs = listOf(
                Leg.Ride(1, "1-0", 10, 11, 2, listOf(LatLng(10.772, 106.698), LatLng(10.866, 106.803)), fareVnd = 7000, distanceMeters = 8_000.0),
                Leg.Ride(2, "2-0", 11, 10, 2, listOf(LatLng(10.866, 106.803), LatLng(10.772, 106.698)), fareVnd = 7000, distanceMeters = 7_100.0)
            ),
            totalSeconds = 900,
            transferCount = 1,
            walkMeters = 120.0,
            fare = PlanFare(14000, listOf(7000, 7000))
        ),
        Plan(
            legs = listOf(
                Leg.Ride(
                    2,
                    "2-0",
                    10,
                    11,
                    4,
                    listOf(LatLng(10.772, 106.698), LatLng(10.866, 106.803)),
                    fareVnd = 15000,
                    distanceMeters = 12_500.0
                )
            ),
            totalSeconds = 1800,
            transferCount = 0,
            walkMeters = 310.0,
            fare = PlanFare(15000, listOf(15000))
        )
    )

    private fun createVm(
        planner: RoutePlanner,
        location: CurrentLocationProvider = object : CurrentLocationProvider {
            override fun hasPermission() = true
            override fun lastKnownLocation() = LocationFix(LatLng(10.7769, 106.7009), 1_000_000L)
            override suspend fun requestFreshLocation() = LocationResult.Success(
                LocationFix(LatLng(10.7769, 106.7009), 1_000_000L)
            )
        },
        initialOriginPoint: PlacePoint? = null,
        initialDestinationPoint: PlacePoint? = null,
        savedStateHandle: SavedStateHandle = SavedStateHandle()
    ) = RouteSearchViewModel(
        dataRepository = object : DataRepository {
            override suspend fun loadBaseline() = sampleBaseline()
        },
        locationProvider = location,
        plannerFactory = { planner },
        initialOriginPoint = initialOriginPoint,
        initialDestinationPoint = initialDestinationPoint,
        savedStateHandle = savedStateHandle,
        clockMillis = { 1_000_000L },
        computeDispatcher = Dispatchers.Unconfined
    )

    @Test
    fun idleDisablesSearchUntilBothPointsSelected() {
        compose.setContent {
            TravelGoTheme {
                RouteSearchScreen(
                    state = RouteSearchUiState(
                        origin = PlacePoint("Bến Thành", 10.772, 106.698, PlaceSource.Station),
                        destination = null,
                        status = RouteSearchStatus.Idle
                    ),
                    onOriginSelected = {},
                    onDestinationSelected = {},
                    onPickCurrentLocation = {},
                    onSwapPoints = {},
                    onMaxRoutesSelected = {},
                    onSelectPlan = {},
                    onSearch = {},
                    onCancelSearch = {},
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = {}
                )
            }
        }

        compose.onNodeWithTag("route-search-submit").assertIsNotEnabled()
    }

    @Test
    fun topRightHeaderActionOpensHistoryInsteadOfReloading() {
        var openedHistory = false
        var searched = false

        compose.setContent {
            TravelGoTheme {
                RouteSearchScreen(
                    state = RouteSearchUiState(
                        origin = null,
                        destination = null,
                        status = RouteSearchStatus.Idle
                    ),
                    onOriginSelected = {},
                    onDestinationSelected = {},
                    onPickCurrentLocation = {},
                    onSwapPoints = {},
                    onMaxRoutesSelected = {},
                    onSelectPlan = {},
                    onSearch = { searched = true },
                    onCancelSearch = {},
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = {},
                    onOpenHistory = { openedHistory = true }
                )
            }
        }

        compose.onNodeWithTag("route-search-refresh").assertDoesNotExist()
        compose.onNodeWithTag("route-search-history").assertIsDisplayed().performClick()
        assertTrue(openedHistory)
        assertEquals(false, searched)
    }

    @Test
    fun picksPointsFromCurrentLocationSavedStopsAndAddressSearchWithoutMapPin() {
        var state by mutableStateOf(
            RouteSearchUiState(
                savedStops = sampleStations(),
                currentLocation = LatLng(10.7769, 106.7009)
            )
        )
        var pickedCurrentLocationSlot: PointSlot? = null
        val pickedAddress = PlacePoint("Chợ Bến Thành", 10.7725, 106.6980, PlaceSource.Address)

        compose.setContent {
            TravelGoTheme {
                RouteSearchScreen(
                    state = state,
                    onOriginSelected = { state = state.copy(origin = it) },
                    onDestinationSelected = { state = state.copy(destination = it) },
                    onPickCurrentLocation = { slot ->
                        pickedCurrentLocationSlot = slot
                        state = state.copy(
                            origin = PlacePoint("Vị trí hiện tại", 10.7769, 106.7009, PlaceSource.CurrentLocation)
                        )
                    },
                    onSwapPoints = {},
                    onMaxRoutesSelected = {},
                    onSelectPlan = {},
                    onSearch = {},
                    onCancelSearch = {},
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = {},
                    addressSearchContent = { _, _, onSelect, _ ->
                        Button(
                            onClick = { onSelect(pickedAddress) },
                            modifier = Modifier.testTag("address-search-pick")
                        ) {
                            Text("Chợ Bến Thành")
                        }
                    }
                )
            }
        }

        // 1. Vị trí hiện tại & không còn tuỳ chọn Chọn trên bản đồ
        compose.onNodeWithTag("route-search-origin-field").performClick()
        compose.onNodeWithText("Chọn trên bản đồ").assertDoesNotExist()
        compose.onNodeWithText("Vị trí hiện tại").performClick()
        assertEquals(PointSlot.ORIGIN, pickedCurrentLocationSlot)
        assertEquals(PlaceSource.CurrentLocation, state.origin?.source)

        // 2. Chọn từ danh sách trạm đã lưu
        compose.onNodeWithTag("route-search-destination-field").performClick()
        compose.onNodeWithText("Trạm đã lưu").assertIsDisplayed()
        compose.onNodeWithText("Suối Tiên").performClick()
        assertEquals(PlaceSource.Station, state.destination?.source)
        assertEquals("Suối Tiên", state.destination?.name)

        // 3. Chọn bằng tìm kiếm địa chỉ
        compose.onNodeWithTag("route-search-destination-field").performClick()
        compose.onNodeWithText("Tìm địa chỉ").performClick()
        compose.onNodeWithTag("address-search-pick").performClick()
        assertEquals(PlaceSource.Address, state.destination?.source)
        assertEquals("Chợ Bến Thành", state.destination?.name)
    }

    @Test
    fun swapButtonSwapsDisplayedPointsAndResolvingShowsCancelAndDisablesSubmit() {
        var state by mutableStateOf(
            RouteSearchUiState(
                origin = PlacePoint("Bến Thành", 10.772, 106.698, PlaceSource.Station),
                destination = PlacePoint("Công ty", 10.785, 106.705, PlaceSource.Favorite),
                status = RouteSearchStatus.Resolving
            )
        )
        var cancelled = false

        compose.setContent {
            TravelGoTheme {
                RouteSearchScreen(
                    state = state,
                    onOriginSelected = {},
                    onDestinationSelected = {},
                    onPickCurrentLocation = {},
                    onSwapPoints = {
                        state = state.copy(origin = state.destination, destination = state.origin)
                    },
                    onMaxRoutesSelected = {},
                    onSelectPlan = {},
                    onSearch = {},
                    onCancelSearch = {
                        cancelled = true
                        state = state.copy(status = RouteSearchStatus.Idle)
                    },
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = {}
                )
            }
        }

        compose.onNodeWithTag("route-search-list").performScrollToNode(hasTestTag("route-search-loading"))
        compose.onNodeWithTag("route-search-loading").assertIsDisplayed()
        compose.onNodeWithTag("route-search-list").performScrollToNode(hasTestTag("route-search-submit"))
        compose.onNodeWithTag("route-search-submit").assertIsNotEnabled()
        compose.onNodeWithTag("route-search-cancel").assertIsDisplayed().performClick()
        assertTrue(cancelled)

        compose.onNodeWithTag("route-search-swap").performClick()
        assertEquals("Công ty", state.origin?.name)
        assertEquals("Bến Thành", state.destination?.name)
    }

    @Test
    fun readyShowsThreeCardsAndAllowsChangingMaxRoutesFromOneToThree() {
        val observedMaxTransfers = mutableListOf<Int>()
        val plans = samplePlans()
        val planner = object : RoutePlanner {
            override suspend fun plan(origin: PlacePoint, destination: PlacePoint): PlanResult =
                plan(origin, destination, 1)

            override suspend fun plan(
                origin: PlacePoint,
                destination: PlacePoint,
                maxTransfers: Int
            ): PlanResult {
                observedMaxTransfers += maxTransfers
                return PlanResult.Ready(plans.filter { it.transferCount <= maxTransfers })
            }
        }
        val vm = createVm(planner)
        idleMain()
        vm.setOrigin(PlacePoint("Bến Thành", 10.772, 106.698, PlaceSource.Station))
        vm.setDestination(PlacePoint("Suối Tiên", 10.866, 106.803, PlaceSource.Station))
        vm.search()
        idleMain()

        compose.setContent {
            val state by vm.state.collectAsState()
            TravelGoTheme {
                RouteSearchScreen(
                    state = state,
                    onOriginSelected = vm::setOrigin,
                    onDestinationSelected = vm::setDestination,
                    onPickCurrentLocation = vm::pickCurrentLocation,
                    onSwapPoints = vm::swapPoints,
                    onMaxRoutesSelected = vm::setMaxRoutes,
                    onSelectPlan = vm::selectPlan,
                    onSearch = vm::search,
                    onCancelSearch = vm::cancelSearch,
                    onOpenSettings = {},
                    onClearLocationNotice = vm::clearLocationNotice,
                    onBack = {}
                )
            }
        }

        val list = compose.onNodeWithTag("route-search-list")
        assertEquals(listOf(1), observedMaxTransfers)

        list.performScrollToNode(hasTestTag("plan-card-0"))
        compose.onNodeWithTag("plan-card-0").assertIsSelected()
        compose.onNodeWithText("30 phút").assertIsDisplayed()
        compose.onNodeWithText("15.000đ").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("plan-card-1"))
        compose.onNodeWithTag("plan-card-1").assertIsNotSelected()
        compose.onNodeWithText("40 phút").assertIsDisplayed()
        compose.onNodeWithText("7.000đ").assertIsDisplayed()
        compose.onNodeWithText("14,2 km").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("plan-card-2"))
        compose.onNodeWithText("15 phút").assertIsDisplayed()
        compose.onNodeWithText("14.000đ").assertIsDisplayed()

        // Chọn tối đa 1 tuyến từ dropdown: chỉ còn các tuyến đi thẳng (maxTransfers = 0)
        list.performScrollToNode(hasTestTag("route-search-max-routes"))
        compose.onNodeWithTag("route-search-max-routes-trigger").performClick()
        compose.onNodeWithTag("max-routes-3").assertDoesNotExist()
        compose.onNodeWithTag("max-routes-1").performClick()
        idleMain()
        assertEquals(1, vm.state.value.maxRoutes)
        assertEquals(listOf(1, 0), observedMaxTransfers)
        assertEquals(2, (vm.state.value.status as RouteSearchStatus.Ready).plans.size)

        // Chọn lại tối đa 2 tuyến từ dropdown: cho phép maxTransfers = 1
        list.performScrollToNode(hasTestTag("route-search-max-routes"))
        compose.onNodeWithTag("route-search-max-routes-trigger").performClick()
        compose.onNodeWithTag("max-routes-2").performClick()
        idleMain()
        assertEquals(2, vm.state.value.maxRoutes)
        assertEquals(listOf(1, 0, 1), observedMaxTransfers)
    }

    @Test
    fun allEmptyAndErrorBranchesShowMessagesAndRecoveryActions() {
        var status by mutableStateOf<RouteSearchStatus>(
            RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.Denied)
        )
        var openedSettings = false
        var requestedPermission = false
        var retried = false

        compose.setContent {
            TravelGoTheme {
                RouteSearchScreen(
                    state = RouteSearchUiState(
                        origin = PlacePoint("Bến Thành", 10.772, 106.698, PlaceSource.Station),
                        destination = PlacePoint("Suối Tiên", 10.866, 106.803, PlaceSource.Station),
                        status = status,
                        savedStops = sampleStations()
                    ),
                    onOriginSelected = {},
                    onDestinationSelected = {},
                    onPickCurrentLocation = {},
                    onSwapPoints = {},
                    onMaxRoutesSelected = {},
                    onSelectPlan = {},
                    onSearch = { retried = true },
                    onCancelSearch = {},
                    onOpenSettings = { openedSettings = true },
                    onClearLocationNotice = {},
                    onBack = {},
                    onRequestLocationPermission = { requestedPermission = true }
                )
            }
        }

        val list = compose.onNodeWithTag("route-search-list")

        list.performScrollToNode(hasTestTag("route-search-error-location"))
        compose.onNodeWithText("Chưa có quyền vị trí").assertIsDisplayed()
        compose.onNodeWithText("Cấp quyền").assertIsDisplayed().performClick()
        assertTrue(requestedPermission)
        compose.onNodeWithText("Mở cài đặt").performClick()
        assertTrue(openedSettings)

        compose.runOnIdle {
            status = RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.PermanentlyDenied)
        }
        list.performScrollToNode(hasTestTag("route-search-error-location"))
        compose.onNodeWithText("Cấp quyền").assertDoesNotExist()
        compose.onNodeWithText("Mở cài đặt").assertIsDisplayed()

        compose.runOnIdle { status = RouteSearchStatus.NoRoute }
        list.performScrollToNode(hasTestTag("route-search-empty-no-route"))
        compose.onNodeWithText("Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến.")
            .assertIsDisplayed()

        compose.runOnIdle { status = RouteSearchStatus.OriginTooFar }
        list.performScrollToNode(hasTestTag("route-search-error-origin-too-far"))
        compose.onNodeWithText("Điểm đi cách trạm gần nhất hơn 800 m trên mạng tuyến nền.")
            .assertIsDisplayed()
        compose.onNodeWithText("Chọn điểm khác").performClick()
        compose.onNodeWithText("Chọn điểm đi").assertIsDisplayed()
        compose.onNodeWithTag("place-picker-saved-stop-10").performClick()

        compose.runOnIdle { status = RouteSearchStatus.DestinationTooFar }
        list.performScrollToNode(hasTestTag("route-search-error-destination-too-far"))
        compose.onNodeWithText("Điểm đến cách trạm gần nhất hơn 800 m trên mạng tuyến nền.")
            .assertIsDisplayed()
        compose.onNodeWithText("Chọn điểm khác").performClick()
        compose.onNodeWithText("Chọn điểm đến").assertIsDisplayed()
        compose.onNodeWithTag("place-picker-saved-stop-11").performClick()

        compose.runOnIdle { status = RouteSearchStatus.WalkUnavailable }
        list.performScrollToNode(hasTestTag("route-search-error-walk-unavailable"))
        compose.onNodeWithText("Chưa tính được đường đi bộ").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        assertTrue(retried)

        retried = false
        compose.runOnIdle { status = RouteSearchStatus.DataUnavailable }
        list.performScrollToNode(hasTestTag("route-search-error-data-unavailable"))
        compose.onNodeWithText("Không tải được dữ liệu tuyến và trạm.").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        assertTrue(retried)
    }

    @Test
    fun stateRestorationPreservesSelectedPointsAndResults() {
        val restorationTester = StateRestorationTester(compose)
        val savedState = SavedStateHandle()
        val planner = RoutePlanner { _, _ -> PlanResult.Ready(samplePlans().take(1)) }
        val vm = createVm(planner, savedStateHandle = savedState)
        idleMain()
        vm.setOrigin(PlacePoint("Bến Thành", 10.772, 106.698, PlaceSource.Station))
        vm.setDestination(PlacePoint("Suối Tiên", 10.866, 106.803, PlaceSource.Station))
        vm.search()
        idleMain()

        restorationTester.setContent {
            val state by vm.state.collectAsState()
            TravelGoTheme {
                RouteSearchScreen(
                    state = state,
                    onOriginSelected = vm::setOrigin,
                    onDestinationSelected = vm::setDestination,
                    onPickCurrentLocation = vm::pickCurrentLocation,
                    onSwapPoints = vm::swapPoints,
                    onMaxRoutesSelected = vm::setMaxRoutes,
                    onSelectPlan = vm::selectPlan,
                    onSearch = vm::search,
                    onCancelSearch = vm::cancelSearch,
                    onOpenSettings = {},
                    onClearLocationNotice = vm::clearLocationNotice,
                    onBack = {}
                )
            }
        }

        compose.onNodeWithTag("route-search-list").performScrollToNode(hasTestTag("plan-card-0"))
        compose.onNodeWithText("40 phút").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Bến Thành").assertIsDisplayed()
        compose.onNodeWithText("Suối Tiên").assertIsDisplayed()
        compose.onNodeWithTag("route-search-list").performScrollToNode(hasTestTag("plan-card-0"))
        compose.onNodeWithText("40 phút").assertIsDisplayed()
    }

    @Test
    fun navigationPairArgsAutoRunPlannerOnRouteSearch() {
        var plannerCalls = 0
        val planner = RoutePlanner { _, _ ->
            plannerCalls++
            PlanResult.Ready(samplePlans().take(1))
        }

        compose.setContent {
            val navController = rememberNavController()
            TravelGoTheme {
                NavHost(navController = navController, startDestination = "entry") {
                    composable("entry") {
                        Button(
                            onClick = {
                                navController.navigate(
                                    "routeSearch?origName=BenThanh&origLat=10.772&origLng=106.698" +
                                        "&destName=SuoiTien&destLat=10.866&destLng=106.803"
                                )
                            },
                            modifier = Modifier.testTag("pair-nav-trigger")
                        ) {
                            Text("Tìm lại")
                        }
                    }
                    composable(
                        route = "routeSearch?origName={origName}&origLat={origLat}&origLng={origLng}" +
                            "&destName={destName}&destLat={destLat}&destLng={destLng}",
                        arguments = listOf(
                            navArgument("origName") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("origLat") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("origLng") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("destName") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("destLat") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("destLng") { type = NavType.StringType; nullable = true; defaultValue = null }
                        )
                    ) { entry ->
                        val args = entry.arguments
                        val origin = args?.getString("origName")?.let { name ->
                            val lat = args.getString("origLat")?.toDoubleOrNull()
                            val lng = args.getString("origLng")?.toDoubleOrNull()
                            if (lat != null && lng != null) PlacePoint(name, lat, lng, PlaceSource.Address) else null
                        }
                        val dest = args?.getString("destName")?.let { name ->
                            val lat = args.getString("destLat")?.toDoubleOrNull()
                            val lng = args.getString("destLng")?.toDoubleOrNull()
                            if (lat != null && lng != null) PlacePoint(name, lat, lng, PlaceSource.Address) else null
                        }
                        val vm = remember(origin, dest) {
                            createVm(planner, initialOriginPoint = origin, initialDestinationPoint = dest)
                        }
                        val state by vm.state.collectAsState()
                        RouteSearchScreen(
                            state = state,
                            onOriginSelected = vm::setOrigin,
                            onDestinationSelected = vm::setDestination,
                            onPickCurrentLocation = vm::pickCurrentLocation,
                            onSwapPoints = vm::swapPoints,
                            onMaxRoutesSelected = vm::setMaxRoutes,
                            onSelectPlan = vm::selectPlan,
                            onSearch = vm::search,
                            onCancelSearch = vm::cancelSearch,
                            onOpenSettings = {},
                            onClearLocationNotice = vm::clearLocationNotice,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }

        compose.onNodeWithTag("pair-nav-trigger").performClick()
        compose.waitUntil(10_000) {
            idleMain()
            plannerCalls == 1 && compose.onAllNodesWithText("BenThanh").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, plannerCalls)
        compose.onNodeWithText("BenThanh").assertIsDisplayed()
        compose.onNodeWithText("SuoiTien").assertIsDisplayed()
        compose.onNodeWithTag("route-search-list").performScrollToNode(hasTestTag("plan-card-0"))
        compose.onNodeWithText("40 phút").assertIsDisplayed()
    }

    @Test
    fun tappingPlanCardOpensPlanMapDetailScreenWithOverlayAndReturnsOnBack() {
        val observedOverlays = mutableListOf<PlanOverlay>()
        val planner = RoutePlanner { _, _ -> PlanResult.Ready(samplePlans()) }
        val vm = createVm(planner)
        idleMain()
        vm.setOrigin(PlacePoint("Bến Thành", 10.772, 106.698, PlaceSource.Station))
        vm.setDestination(PlacePoint("Suối Tiên", 10.866, 106.803, PlaceSource.Station))
        vm.search()
        idleMain()

        compose.setContent {
            val state by vm.state.collectAsState()
            TravelGoTheme {
                RouteSearchScreen(
                    state = state,
                    onOriginSelected = vm::setOrigin,
                    onDestinationSelected = vm::setDestination,
                    onPickCurrentLocation = vm::pickCurrentLocation,
                    onSwapPoints = vm::swapPoints,
                    onMaxRoutesSelected = vm::setMaxRoutes,
                    onSelectPlan = vm::selectPlan,
                    onSearch = vm::search,
                    onCancelSearch = vm::cancelSearch,
                    onOpenSettings = {},
                    onClearLocationNotice = vm::clearLocationNotice,
                    onBack = {},
                    onOpenPlanDetail = vm::openPlanDetail,
                    onClosePlanDetail = vm::closePlanDetail,
                    planMapContent = { overlay, modifier ->
                        observedOverlays += overlay
                        Box(modifier = modifier) {
                            Text("Map overlay lines: ${overlay.polylines.size}")
                        }
                    }
                )
            }
        }

        val list = compose.onNodeWithTag("route-search-list")
        list.performScrollToNode(hasTestTag("plan-card-1"))
        compose.onNodeWithTag("plan-card-1").performClick()
        idleMain()

        compose.onNodeWithTag("plan-map-detail-screen").assertIsDisplayed()
        compose.onNodeWithTag("route-search-plan-map").assertIsDisplayed()
        assertTrue(observedOverlays.last().polylines.isNotEmpty())
        compose.onNodeWithText("Bắt đầu theo dõi").assertDoesNotExist()

        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithTag("plan-map-detail-screen").assertDoesNotExist()
        compose.onNodeWithTag("route-search-list").assertIsDisplayed()
    }

    @Test
    fun maxRoutesDropdownAppearsAboveSearchButtonAndAllowsSelectionBeforeSearching() {
        var maxRoutes by mutableStateOf(2)
        var searchedWithMaxRoutes: Int? = null

        compose.setContent {
            TravelGoTheme {
                RouteSearchScreen(
                    state = RouteSearchUiState(
                        origin = PlacePoint("Bến Thành", 10.772, 106.698, PlaceSource.Station),
                        destination = PlacePoint("Suối Tiên", 10.866, 106.803, PlaceSource.Station),
                        maxRoutes = maxRoutes,
                        status = RouteSearchStatus.Idle
                    ),
                    onOriginSelected = {},
                    onDestinationSelected = {},
                    onPickCurrentLocation = {},
                    onSwapPoints = {},
                    onMaxRoutesSelected = { maxRoutes = it },
                    onSelectPlan = {},
                    onSearch = { searchedWithMaxRoutes = maxRoutes },
                    onCancelSearch = {},
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = {}
                )
            }
        }

        val dropdownBounds = compose.onNodeWithTag("route-search-max-routes")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val submitBounds = compose.onNodeWithTag("route-search-submit")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        assertTrue(
            "Expected max-routes dropdown (bottom=${dropdownBounds.bottom}) above Tìm button (top=${submitBounds.top})",
            dropdownBounds.bottom <= submitBounds.top + 2f
        )

        // Mở dropdown chỉ có 1 hoặc 2 tuyến (không có 3 tuyến), chọn 1 tuyến trước khi bấm Tìm
        compose.onNodeWithTag("route-search-max-routes-trigger").performClick()
        compose.onNodeWithTag("route-search-max-routes-menu").assertIsDisplayed()
        compose.onNodeWithTag("max-routes-2").assertIsDisplayed()
        compose.onNodeWithTag("max-routes-3").assertDoesNotExist()
        compose.onNodeWithTag("max-routes-1").assertIsDisplayed().performClick()
        assertEquals(1, maxRoutes)

        compose.onNodeWithTag("route-search-submit").performClick()
        assertEquals(1, searchedWithMaxRoutes)
    }

    @Test
    fun addressSearchSlotPicksAddressForDestinationWithoutCrossFeatureImport() {
        var destination: PlacePoint? = null
        var openedSlot: PointSlot? = null
        val pickedPlace = PlacePoint("Chợ Bến Thành", 10.7725, 106.6980, PlaceSource.Address)

        compose.setContent {
            TravelGoTheme {
                RouteSearchScreen(
                    state = RouteSearchUiState(
                        savedStops = sampleStations()
                    ),
                    onOriginSelected = {},
                    onDestinationSelected = { destination = it },
                    onPickCurrentLocation = {},
                    onSwapPoints = {},
                    onMaxRoutesSelected = {},
                    onSelectPlan = {},
                    onSearch = {},
                    onCancelSearch = {},
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = {},
                    onOpenAddressSearch = { openedSlot = it },
                    addressSearchContent = { _, _, onSelect, _ ->
                        Button(
                            onClick = { onSelect(pickedPlace) },
                            modifier = Modifier.testTag("address-search-result-0")
                        ) {
                            Text("Chợ Bến Thành")
                        }
                    }
                )
            }
        }

        compose.onNodeWithTag("route-search-destination-field").performClick()
        compose.onNodeWithText("Tìm địa chỉ").performClick()
        assertEquals(PointSlot.DESTINATION, openedSlot)
        compose.onNodeWithTag("address-search-result-0").performClick()
        assertEquals("Chợ Bến Thành", destination?.name)
        assertEquals(PlaceSource.Address, destination?.source)
    }

    @Test
    fun idleStateOmitsHelperDescriptionTextBelowRankingFilter() {
        compose.setContent {
            TravelGoTheme {
                RouteSearchScreen(
                    state = RouteSearchUiState(
                        status = RouteSearchStatus.Idle,
                        savedStops = sampleStations()
                    ),
                    onOriginSelected = {},
                    onDestinationSelected = {},
                    onPickCurrentLocation = {},
                    onSwapPoints = {},
                    onMaxRoutesSelected = {},
                    onSelectPlan = {},
                    onSearch = {},
                    onCancelSearch = {},
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = {}
                )
            }
        }

        compose.onNodeWithTag("route-search-max-routes").assertIsDisplayed()
        compose.onNodeWithTag("route-search-ranking").assertDoesNotExist()
        compose.onNodeWithText("Chọn điểm đi và điểm đến để xem các lộ trình xe buýt phù hợp.")
            .assertDoesNotExist()
        compose.onNodeWithText("Chạm \"Tìm\" để tính phương án trên mạng tuyến nền.")
            .assertDoesNotExist()
    }

    @Test
    fun replacesOldRankingFilterWithMaxRoutesSelectorAndRemovesPlanCardBorders() {
        compose.setContent {
            TravelGoTheme(darkTheme = false) {
                RouteSearchScreen(
                    state = RouteSearchUiState(
                        origin = PlacePoint("Bến Thành", 10.772, 106.698, PlaceSource.Station),
                        destination = PlacePoint("Suối Tiên", 10.866, 106.803, PlaceSource.Station),
                        status = RouteSearchStatus.Ready(
                            plans = samplePlans(),
                            selectedIndex = 0
                        ),
                        routeNumbersById = mapOf(1 to "01", 19 to "19", 150 to "150")
                    ),
                    onOriginSelected = {},
                    onDestinationSelected = {},
                    onPickCurrentLocation = {},
                    onSwapPoints = {},
                    onMaxRoutesSelected = {},
                    onSelectPlan = {},
                    onSearch = {},
                    onCancelSearch = {},
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = {}
                )
            }
        }

        // Bỏ bộ lọc xếp hạng cũ
        compose.onNodeWithTag("route-search-ranking").assertDoesNotExist()
        compose.onNodeWithTag("ranking-fewest-transfers").assertDoesNotExist()
        compose.onNodeWithTag("ranking-fastest").assertDoesNotExist()
        compose.onNodeWithTag("ranking-least-walking").assertDoesNotExist()

        // Có dropdown số tuyến tối đa (chỉ 1 -> 2) phía trên nút Tìm
        compose.onNodeWithTag("route-search-max-routes").assertIsDisplayed()
        compose.onNodeWithTag("route-search-max-routes-trigger").assertIsDisplayed().performClick()
        compose.onNodeWithTag("max-routes-1").assertIsDisplayed()
        compose.onNodeWithTag("max-routes-3").assertDoesNotExist()
        compose.onNodeWithTag("max-routes-2").assertIsDisplayed().performClick()

        // Không còn viền xung quanh thẻ lộ trình gợi ý
        val list = compose.onNodeWithTag("route-search-list")
        for (tag in listOf("plan-card-0", "plan-card-1")) {
            list.performScrollToNode(hasTestTag(tag))
            val node = compose.onNodeWithTag(tag).fetchSemanticsNode()
            val borders = node.layoutInfo.getModifierInfo().filter {
                it.modifier.javaClass.simpleName.contains("Border", ignoreCase = true)
            }
            assertTrue("Expected $tag to have no border modifier, got $borders", borders.isEmpty())
        }
    }
}
