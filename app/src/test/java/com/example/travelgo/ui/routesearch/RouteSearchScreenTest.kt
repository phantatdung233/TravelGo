package com.example.travelgo.ui.routesearch

import android.os.Looper
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import com.example.travelgo.domain.CurrentLocationProvider
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.FavoritesRepository
import com.example.travelgo.domain.GeocodePlace
import com.example.travelgo.domain.HOME_LABEL
import com.example.travelgo.domain.Leg
import com.example.travelgo.domain.LocationFix
import com.example.travelgo.domain.LocationPermissionState
import com.example.travelgo.domain.LocationResult
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.Plan
import com.example.travelgo.domain.PlanFare
import com.example.travelgo.domain.PlanOverlay
import com.example.travelgo.domain.PlanResult
import com.example.travelgo.domain.PlanTimelineMapper
import com.example.travelgo.domain.RankingMode
import com.example.travelgo.domain.RoutePlanner
import com.example.travelgo.domain.WORK_LABEL
import com.example.travelgo.domain.model.BaselineData
import com.example.travelgo.domain.model.DatasetCounts
import com.example.travelgo.domain.model.DatasetManifest
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.OperatingHours
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteGroup
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.ui.home.HomeScreen
import com.example.travelgo.ui.home.HomeUiState
import com.example.travelgo.ui.navigation.MainScaffold
import com.example.travelgo.ui.placesearch.PlaceSearchStatus
import com.example.travelgo.ui.placesearch.PlaceSearchUiState
import com.example.travelgo.ui.theme.TravelGoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f)
class RouteSearchScreenTest : RouteSearchScreenChecks()

@Config(sdk = [34], fontScale = 1.3f)
class RouteSearchScreenLargeFontTest : RouteSearchScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class RouteSearchScreenChecks {

    @get:Rule
    val compose = createComposeRule()

    private fun idleMain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun sampleFavorites() = listOf(
        FavoritePlace(1L, "Nhà tôi", HOME_LABEL, null, 10.772, 106.698, 1),
        FavoritePlace(2L, "Công ty", WORK_LABEL, null, 10.785, 106.705, 2)
    )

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
            Route(1, "08", "Bến Thành - Thủ Đức", "Phổ thông", RouteGroup.REGULAR, "Test", FareStatus.Normal(7000), null, OperatingHours.Minutes(300, 1200), "", "", "", "", emptyList()),
            Route(2, "19", "Bến Thành - ĐHQG", "Phổ thông", RouteGroup.REGULAR, "Test", FareStatus.Normal(7000), null, OperatingHours.Minutes(300, 1200), "", "", "", "", emptyList())
        )
    )

    private fun samplePlans(): List<Plan> = listOf(
        Plan(
            legs = listOf(
                Leg.Ride(1, "1-0", 10, 11, 5, emptyList(), estimated = true, fare = FareStatus.Normal(7000))
            ),
            totalSeconds = 2400,
            transferCount = 0,
            walkMeters = 250.0,
            fare = PlanFare(7000, hasConflict = false, hasMissing = false, legFares = listOf(FareStatus.Normal(7000))),
            estimated = true
        ),
        Plan(
            legs = listOf(
                Leg.Ride(1, "1-0", 10, 11, 2, emptyList(), estimated = false, fare = FareStatus.FareMissing),
                Leg.Ride(2, "2-0", 11, 10, 2, emptyList(), estimated = false, fare = FareStatus.FareMissing)
            ),
            totalSeconds = 900,
            transferCount = 1,
            walkMeters = 120.0,
            fare = PlanFare(null, hasConflict = false, hasMissing = true, legFares = listOf(FareStatus.FareMissing, FareStatus.FareMissing)),
            estimated = true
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
                    estimated = false,
                    fare = FareStatus.FareConflict(330000, "330000 VND")
                )
            ),
            totalSeconds = 1800,
            transferCount = 0,
            walkMeters = 310.0,
            fare = PlanFare(null, hasConflict = true, hasMissing = false, legFares = listOf(FareStatus.FareConflict(330000, "330000 VND"))),
            estimated = false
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
        initialFromId: Long? = null,
        initialToId: Long? = null,
        savedStateHandle: SavedStateHandle = SavedStateHandle()
    ) = RouteSearchViewModel(
        dataRepository = object : DataRepository {
            override suspend fun loadBaseline() = sampleBaseline()
        },
        favoritesRepository = object : FavoritesRepository {
            private val flow = MutableStateFlow(sampleFavorites())
            override fun observeAll(): Flow<List<FavoritePlace>> = flow
            override suspend fun getAll() = flow.value
            override suspend fun getById(id: Long) = flow.value.firstOrNull { it.id == id }
            override suspend fun save(name: String, defaultName: String, label: String?, group: String?, lat: Double, lng: Double) = 0L
            override suspend fun update(place: FavoritePlace) = Unit
            override suspend fun assignReservedLabel(placeId: Long, label: String?) = Unit
            override suspend fun delete(id: Long) = Unit
        },
        locationProvider = location,
        plannerFactory = { planner },
        initialFromId = initialFromId,
        initialToId = initialToId,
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
                    onRankingModeSelected = {},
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
    fun picksPointsFromAllFourSourcesIncludingMapPinConfirm() {
        var state by mutableStateOf(
            RouteSearchUiState(
                favorites = sampleFavorites(),
                stations = sampleStations(),
                currentLocation = LatLng(10.7769, 106.7009)
            )
        )
        var pickedCurrentLocationSlot: PointSlot? = null
        val draggedTarget = LatLng(10.78123, 106.69456)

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
                    onRankingModeSelected = {},
                    onSelectPlan = {},
                    onSearch = {},
                    onCancelSearch = {},
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = {},
                    mapPinContent = { _, onChanged, modifier ->
                        Box(modifier = modifier) {
                            Button(onClick = { onChanged(draggedTarget) }) {
                                Text("Dịch bản đồ")
                            }
                        }
                    }
                )
            }
        }

        // Source 1: CurrentLocation
        compose.onNodeWithTag("route-search-origin-field").performClick()
        compose.onNodeWithText("Vị trí hiện tại").performClick()
        assertEquals(PointSlot.ORIGIN, pickedCurrentLocationSlot)
        assertEquals(PlaceSource.CurrentLocation, state.origin?.source)

        // Source 2: Favorite
        compose.onNodeWithTag("route-search-destination-field").performClick()
        compose.onNodeWithText("Công ty").performClick()
        assertEquals(PlaceSource.Favorite, state.destination?.source)

        // Source 3: Station
        compose.onNodeWithTag("route-search-origin-field").performClick()
        compose.onNodeWithText("Trạm").performClick()
        compose.onNodeWithTag("place-picker-station-query").performTextInput("suoi")
        compose.onNodeWithText("Suối Tiên").performClick()
        assertEquals(PlaceSource.Station, state.origin?.source)
        assertEquals("Suối Tiên", state.origin?.name)

        // Source 4: MapPin
        compose.onNodeWithTag("route-search-destination-field").performClick()
        compose.onNodeWithText("Chọn trên bản đồ").performClick()
        compose.onNodeWithTag("map-pin-center").assertIsDisplayed()
        compose.onNodeWithText("Dịch bản đồ").performClick()
        compose.onNodeWithTag("map-pin-coords").assertIsDisplayed()
        compose.onNodeWithTag("map-pin-confirm").performClick()
        assertEquals(PlaceSource.MapPin, state.destination?.source)
        assertEquals(draggedTarget.latitude, state.destination!!.lat, 1e-6)
        assertEquals(draggedTarget.longitude, state.destination!!.lng, 1e-6)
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
                    onRankingModeSelected = {},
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

        compose.onNodeWithTag("route-search-loading").assertIsDisplayed()
        compose.onNodeWithTag("route-search-submit").assertIsNotEnabled()
        compose.onNodeWithTag("route-search-cancel").assertIsDisplayed().performClick()
        assertTrue(cancelled)

        compose.onNodeWithTag("route-search-swap").performClick()
        assertEquals("Công ty", state.origin?.name)
        assertEquals("Bến Thành", state.destination?.name)
    }

    @Test
    fun readyShowsThreeCardsAllFareBranchesSelectionAndReranksWithoutReplanning() {
        var plannerCalls = 0
        val plans = samplePlans()
        val planner = RoutePlanner { _, _ ->
            plannerCalls++
            PlanResult.Ready(plans)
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
                    onRankingModeSelected = vm::setRankingMode,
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
        assertEquals(1, plannerCalls)

        list.performScrollToNode(hasTestTag("plan-card-0"))
        compose.onNodeWithTag("plan-card-0").assertIsSelected()
        list.performScrollToNode(hasTestTag("plan-card-1"))
        compose.onNodeWithTag("plan-card-1").assertIsNotSelected()

        list.performScrollToNode(hasTestTag("plan-card-0"))
        compose.onNodeWithText("Tuyến 19").assertIsDisplayed()
        compose.onNodeWithText("≈ 30 phút (ước tính)").assertIsDisplayed()
        compose.onNodeWithText("330000 VND · Dữ liệu giá vé chưa thống nhất").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("plan-card-1"))
        compose.onNodeWithText("Tuyến 08").assertIsDisplayed()
        compose.onNodeWithText("≈ 40 phút (ước tính)").assertIsDisplayed()
        compose.onNodeWithText("Giá vé · 7.000đ").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("plan-card-2"))
        compose.onNodeWithText("Tuyến 08 → 19").assertIsDisplayed()
        compose.onNodeWithText("≈ 15 phút (ước tính)").assertIsDisplayed()
        compose.onNodeWithText("Chưa có dữ liệu giá vé").assertIsDisplayed()
        val listBounds = list.fetchSemanticsNode().boundsInRoot
        val routeBounds = compose.onNodeWithText("Tuyến 08 → 19").fetchSemanticsNode().boundsInRoot
        val durationBounds = compose.onNodeWithText("≈ 15 phút (ước tính)").fetchSemanticsNode().boundsInRoot
        assertTrue(routeBounds.right <= listBounds.right)
        assertTrue(durationBounds.right <= listBounds.right)

        compose.onNodeWithTag("plan-card-2").performClick()
        compose.onNodeWithTag("plan-card-2").assertIsSelected()

        list.performScrollToNode(hasTestTag("route-search-ranking"))
        compose.onNodeWithTag("ranking-fastest").performClick()
        idleMain()

        assertEquals(1, plannerCalls)
        assertEquals(RankingMode.FASTEST, vm.state.value.rankingMode)
        list.performScrollToNode(hasTestTag("plan-card-0"))
        compose.onNodeWithText("≈ 15 phút (ước tính)").assertIsDisplayed()
        compose.onNodeWithTag("plan-card-0").assertIsSelected()
    }

    @Test
    fun allFiveEmptyAndErrorBranchesShowExactMessagesAndRecoveryActions() {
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
                        stations = sampleStations(),
                        favorites = sampleFavorites()
                    ),
                    onOriginSelected = {},
                    onDestinationSelected = {},
                    onPickCurrentLocation = {},
                    onSwapPoints = {},
                    onRankingModeSelected = {},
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

        // 1a. LocationPermissionDenied (Denied): shows both "Cấp quyền" and "Mở cài đặt"
        list.performScrollToNode(hasTestTag("route-search-error-location"))
        compose.onNodeWithText(
            "Chưa có quyền vị trí. Chọn điểm đi bằng cách chạm bản đồ, chọn trạm, hoặc chọn địa điểm yêu thích."
        ).assertIsDisplayed()
        compose.onNodeWithText("Cấp quyền").assertIsDisplayed().performClick()
        assertTrue(requestedPermission)
        compose.onNodeWithText("Mở cài đặt").performClick()
        assertTrue(openedSettings)

        // 1b. LocationPermissionDenied (PermanentlyDenied): hides "Cấp quyền", keeps "Mở cài đặt"
        compose.runOnIdle {
            status = RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.PermanentlyDenied)
        }
        list.performScrollToNode(hasTestTag("route-search-error-location"))
        compose.onNodeWithText("Cấp quyền").assertDoesNotExist()
        compose.onNodeWithText("Mở cài đặt").assertIsDisplayed()

        // 2. NoRoute
        compose.runOnIdle { status = RouteSearchStatus.NoRoute }
        list.performScrollToNode(hasTestTag("route-search-empty-no-route"))
        compose.onNodeWithText(
            "Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến."
        ).assertIsDisplayed()

        // 3. OriginTooFar
        compose.runOnIdle { status = RouteSearchStatus.OriginTooFar }
        list.performScrollToNode(hasTestTag("route-search-error-origin-too-far"))
        compose.onNodeWithText("Điểm đi cách trạm gần nhất hơn 800 m trên mạng tuyến nền.")
            .assertIsDisplayed()
        compose.onNodeWithText("Chọn lại").performClick()
        compose.onNodeWithText("Chọn điểm đi").assertIsDisplayed()
        compose.onNodeWithText("Nhà tôi").performClick()

        // 4. DestinationTooFar
        compose.runOnIdle { status = RouteSearchStatus.DestinationTooFar }
        list.performScrollToNode(hasTestTag("route-search-error-destination-too-far"))
        compose.onNodeWithText("Điểm đến cách trạm gần nhất hơn 800 m trên mạng tuyến nền.")
            .assertIsDisplayed()
        compose.onNodeWithText("Chọn lại").performClick()
        compose.onNodeWithText("Chọn điểm đến").assertIsDisplayed()
        compose.onNodeWithText("Công ty").performClick()

        // 5. WalkUnavailable
        compose.runOnIdle { status = RouteSearchStatus.WalkUnavailable }
        list.performScrollToNode(hasTestTag("route-search-error-walk-unavailable"))
        compose.onNodeWithText("Chưa tính được đường đi bộ. Kiểm tra kết nối rồi thử lại.")
            .assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        assertTrue(retried)

        // 6. DataUnavailable (separate from WalkUnavailable)
        retried = false
        compose.runOnIdle { status = RouteSearchStatus.DataUnavailable }
        list.performScrollToNode(hasTestTag("route-search-error-data-unavailable"))
        compose.onNodeWithText("Không tải được dữ liệu tuyến và trạm.")
            .assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        assertTrue(retried)
    }

    @Test
    fun stateRestorationPreservesSelectedPointsAndResults() {
        val restorationTester = StateRestorationTester(compose)
        val savedState = SavedStateHandle()
        val planner = RoutePlanner { _, _ -> PlanResult.Ready(samplePlans().take(1)) }
        var vm = createVm(planner, savedStateHandle = savedState)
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
                    onRankingModeSelected = vm::setRankingMode,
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
        compose.onNodeWithText("≈ 40 phút (ước tính)").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("route-search-list").performScrollToNode(hasText("Bến Thành"))
        compose.onNodeWithText("Bến Thành").assertIsDisplayed()
        compose.onNodeWithText("Suối Tiên").assertIsDisplayed()
        compose.onNodeWithTag("route-search-list").performScrollToNode(hasTestTag("plan-card-0"))
        compose.onNodeWithText("≈ 40 phút (ước tính)").assertIsDisplayed()
    }

    @Test
    fun homeCommuteChipNavigatesToRouteSearchAndAutoRunsPlanner() {
        val favorites = sampleFavorites()
        var plannerCalls = 0
        val planner = RoutePlanner { _, _ ->
            plannerCalls++
            PlanResult.Ready(samplePlans().take(1))
        }

        compose.setContent {
            val navController = rememberNavController()
            TravelGoTheme {
                NavHost(navController = navController, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            state = HomeUiState(
                                initializing = false,
                                commutePair = favorites[0] to favorites[1]
                            ),
                            onOpenMapTab = {},
                            onOpenRouteSearch = { navController.navigate("routeSearch") },
                            onOpenFavorites = {},
                            onTileError = {},
                            onOpenCommute = { fromId, toId ->
                                navController.navigate("routeSearch?from=$fromId&to=$toId")
                            }
                        )
                    }
                    composable(
                        route = "routeSearch?from={from}&to={to}",
                        arguments = listOf(
                            navArgument("from") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("to") { type = NavType.StringType; nullable = true; defaultValue = null }
                        )
                    ) { entry ->
                        val fromId = entry.arguments?.getString("from")?.toLongOrNull()
                        val toId = entry.arguments?.getString("to")?.toLongOrNull()
                        val vm = remember(fromId, toId) {
                            createVm(planner, initialFromId = fromId, initialToId = toId)
                        }
                        val state by vm.state.collectAsState()
                        RouteSearchScreen(
                            state = state,
                            onOriginSelected = vm::setOrigin,
                            onDestinationSelected = vm::setDestination,
                            onPickCurrentLocation = vm::pickCurrentLocation,
                            onSwapPoints = vm::swapPoints,
                            onRankingModeSelected = vm::setRankingMode,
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

        compose.onNodeWithTag("commute-home-to-work").performClick()
        compose.waitUntil(10_000) {
            idleMain()
            plannerCalls == 1 && compose.onAllNodesWithText("Nhà tôi").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, plannerCalls)
        compose.onNodeWithText("Nhà tôi").assertIsDisplayed()
        compose.onNodeWithText("Công ty").assertIsDisplayed()
        compose.onNodeWithTag("route-search-list").performScrollToNode(hasTestTag("plan-card-0"))
        compose.onNodeWithText("≈ 40 phút (ước tính)").assertIsDisplayed()
    }

    @Test
    fun mainScaffoldHomeCtaOpensRouteSearchScreen() {
        compose.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        compose.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasTestTag("home-route-search-cta"))
        compose.onNodeWithTag("home-route-search-cta").assertIsDisplayed().performClick()
        compose.onNodeWithText("Tìm đường").assertIsDisplayed()
        compose.onNodeWithTag("route-search-origin-field").assertIsDisplayed()
        compose.onNodeWithTag("route-search-destination-field").assertIsDisplayed()
    }

    @Test
    fun retryAfterWalkUnavailableTransitionsToReady() {
        var failNext = true
        val planner = RoutePlanner { _, _ ->
            if (failNext) PlanResult.WalkUnavailable else PlanResult.Ready(samplePlans().take(1))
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
                    onRankingModeSelected = vm::setRankingMode,
                    onSelectPlan = vm::selectPlan,
                    onSearch = vm::search,
                    onCancelSearch = vm::cancelSearch,
                    onOpenSettings = {},
                    onClearLocationNotice = vm::clearLocationNotice,
                    onBack = {}
                )
            }
        }

        compose.onNodeWithTag("route-search-list")
            .performScrollToNode(hasTestTag("route-search-error-walk-unavailable"))
        compose.onNodeWithText("Chưa tính được đường đi bộ. Kiểm tra kết nối rồi thử lại.")
            .assertIsDisplayed()
        failNext = false
        compose.onNodeWithText("Thử lại").performClick()
        idleMain()

        compose.onNodeWithTag("route-search-list").performScrollToNode(hasTestTag("plan-card-0"))
        compose.onNodeWithText("≈ 40 phút (ước tính)").assertIsDisplayed()
    }

    @Test
    fun systemBackInMapPinPickerReturnsToRouteSearchWithoutPoppingRoute() {
        var screenBackCalled = false
        var backDispatcher: androidx.activity.OnBackPressedDispatcher? = null

        compose.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            TravelGoTheme {
                RouteSearchScreen(
                    state = RouteSearchUiState(
                        stations = sampleStations(),
                        favorites = sampleFavorites()
                    ),
                    onOriginSelected = {},
                    onDestinationSelected = {},
                    onPickCurrentLocation = {},
                    onSwapPoints = {},
                    onRankingModeSelected = {},
                    onSelectPlan = {},
                    onSearch = {},
                    onCancelSearch = {},
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = { screenBackCalled = true },
                    mapPinContent = { _, _, modifier -> Box(modifier = modifier) }
                )
            }
        }

        compose.onNodeWithTag("route-search-origin-field").performClick()
        compose.onNodeWithText("Chọn trên bản đồ").performClick()
        compose.onNodeWithTag("map-pin-center").assertIsDisplayed()

        compose.runOnIdle { backDispatcher!!.onBackPressed() }

        assertTrue(!screenBackCalled)
        compose.onNodeWithTag("route-search-origin-field").assertIsDisplayed()
    }

    @Test
    fun switchingPlanCardUpdatesMapOverlayAndOpensSinglePlanDetailSheet() {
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
                    onRankingModeSelected = vm::setRankingMode,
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
        list.performScrollToNode(hasTestTag("route-search-plan-map"))
        compose.onNodeWithTag("route-search-plan-map").assertIsDisplayed()
        assertEquals(false, observedOverlays.last().hasIllustrativeSegments)

        list.performScrollToNode(hasTestTag("plan-card-1"))
        compose.onNodeWithTag("plan-card-1").performClick()
        idleMain()
        assertEquals(true, vm.state.value.selectedPlanOverlay.hasIllustrativeSegments)
        list.performScrollToNode(hasTestTag("route-search-map-illustrative-caption"))
        assertEquals(true, observedOverlays.last().hasIllustrativeSegments)
        compose.onNodeWithText(PlanTimelineMapper.ILLUSTRATIVE_CAPTION).assertIsDisplayed()

        list.performScrollToNode(hasTestTag("plan-card-detail-1"))
        compose.onNodeWithTag("plan-card-detail-1").performClick()
        compose.onNodeWithTag("plan-detail-list").assertIsDisplayed()
        compose.onNodeWithTag("plan-detail-show-map").performClick()
        compose.onNodeWithTag("plan-detail-list").assertDoesNotExist()

        list.performScrollToNode(hasTestTag("plan-card-detail-0"))
        compose.onNodeWithTag("plan-card-detail-0").performClick()
        compose.onNodeWithTag("plan-detail-list").assertIsDisplayed()
        compose.onNodeWithTag("plan-detail-close").performClick()
        compose.onNodeWithTag("plan-detail-list").assertDoesNotExist()
    }

    @Test
    fun pickingAddressFromPlacePickerOpensPlaceSearchSheetAndAssignsAddressPoint() {
        val addressPlace = GeocodePlace(
            shortName = "Đại học Bách Khoa",
            fullAddress = "268 Lý Thường Kiệt, Quận 10, TP.HCM",
            secondaryAddress = "Quận 10, TP.HCM",
            location = LatLng(10.7721, 106.6579),
            type = "university",
            outOfServiceArea = false
        )
        var state by mutableStateOf(
            RouteSearchUiState(
                favorites = sampleFavorites(),
                stations = sampleStations()
            )
        )
        var searchState by mutableStateOf(
            PlaceSearchUiState(
                query = "bach khoa",
                status = PlaceSearchStatus.Success(listOf(addressPlace))
            )
        )

        compose.setContent {
            TravelGoTheme {
                RouteSearchScreen(
                    state = state,
                    onOriginSelected = { state = state.copy(origin = it) },
                    onDestinationSelected = { state = state.copy(destination = it) },
                    onPickCurrentLocation = {},
                    onSwapPoints = {},
                    onRankingModeSelected = {},
                    onSelectPlan = {},
                    onSearch = {},
                    onCancelSearch = {},
                    onOpenSettings = {},
                    onClearLocationNotice = {},
                    onBack = {},
                    placeSearchState = searchState,
                    onPlaceSearchQueryChange = { searchState = searchState.copy(query = it) },
                    onPlaceSearchSubmit = {},
                    onPlaceSearchReset = {}
                )
            }
        }

        compose.onNodeWithTag("route-search-destination-field").performClick()
        compose.onNodeWithText("Địa chỉ").performClick()
        compose.onNodeWithTag("place-search-results").assertIsDisplayed()
        compose.onNodeWithTag("place-picker-favorites").assertDoesNotExist()
        compose.onNodeWithTag("place-search-result-0").performClick()

        assertEquals(PlaceSource.Address, state.destination?.source)
        assertEquals("Đại học Bách Khoa", state.destination?.name)
    }
}
