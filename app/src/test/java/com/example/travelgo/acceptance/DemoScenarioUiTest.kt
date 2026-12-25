package com.example.travelgo.acceptance

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.travelgo.TravelGoApplication
import com.example.travelgo.domain.CurrentLocationProvider
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.FavoritesRepository
import com.example.travelgo.domain.HOME_LABEL
import com.example.travelgo.domain.JourneyPlanner
import com.example.travelgo.domain.LocationFix
import com.example.travelgo.domain.LocationResult
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.WORK_LABEL
import com.example.travelgo.ui.navigation.MainScaffold
import com.example.travelgo.ui.routesearch.RouteSearchScreen
import com.example.travelgo.ui.routesearch.RouteSearchViewModel
import com.example.travelgo.ui.theme.TravelGoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.system.measureTimeMillis

@Config(sdk = [34], fontScale = 1.0f)
class DemoScenarioUiTest : DemoScenarioUiChecks("1.0f")

@Config(sdk = [34], fontScale = 1.3f)
class DemoScenarioLargeFontUiTest : DemoScenarioUiChecks("1.3f")

/**
 * Chạy thử kịch bản demo 6 bước (`TASK-13B`, #46) hai lượt liên tiếp có bấm giờ
 * ở cả `fontScale = 1.0f` và `1.3f`.
 */
@RunWith(RobolectricTestRunner::class)
abstract class DemoScenarioUiChecks(private val fontScaleLabel: String) {
    @get:Rule
    val compose = createComposeRule()

    private fun navTab(label: String): SemanticsMatcher =
        hasText(label) and hasClickAction() and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun runsSixStepDemoScenarioTwiceWithTiming() {
        val app = ApplicationProvider.getApplicationContext<Context>() as TravelGoApplication
        val baseline = runBlocking { loadRealBaseline() }
        val fixture = loadAcceptanceFixture()
        val acc01 = fixture.cases.single { it.id == "ACC-01" }
        val acc13 = fixture.cases.single { it.id == "ACC-13" }

        // Chuẩn bị trước địa điểm Nhà / Nơi làm việc cho bước 6 (giống luồng lưu thật qua Room),
        // rồi dọn sạch sau khi test xong để không làm bẩn DB dùng chung giữa các Robolectric test.
        val createdIds = mutableListOf<Long>()
        runBlocking {
            val existing = app.favoritesRepository.getAll()
            if (existing.none { it.label == HOME_LABEL }) {
                createdIds += app.favoritesRepository.save(
                    name = "Nhà mẫu",
                    defaultName = "Nhà mẫu",
                    label = HOME_LABEL,
                    group = null,
                    lat = acc01.origin.lat,
                    lng = acc01.origin.lng
                )
            }
            if (existing.none { it.label == WORK_LABEL }) {
                createdIds += app.favoritesRepository.save(
                    name = "Nơi làm việc mẫu",
                    defaultName = "Nơi làm việc mẫu",
                    label = WORK_LABEL,
                    group = null,
                    lat = acc01.destination.lat,
                    lng = acc01.destination.lng
                )
            }
        }

        try {
            val durations = LongArray(2)
            repeat(2) { pass ->
                durations[pass] = measureTimeMillis {
                    runSteps1To3And6(pass)
                }
            }

            val directVm = buildRouteSearchVm(baseline, fixture.walkModel.distanceFactor)
            val transferVm = buildRouteSearchVm(baseline, fixture.walkModel.distanceFactor)
            val routePassMs = LongArray(2)
            repeat(2) { pass ->
                routePassMs[pass] = measureTimeMillis {
                    runSteps4And5OnVm(directVm, acc01, transferVm, acc13)
                }
            }

            println(
                "DEMO_RUN fontScale=$fontScaleLabel " +
                    "navPass1=${durations[0]}ms navPass2=${durations[1]}ms " +
                    "routingPass1=${routePassMs[0]}ms routingPass2=${routePassMs[1]}ms"
            )
            assertTrue(durations.all { it >= 0L })
            assertTrue(routePassMs.all { it >= 0L })
        } finally {
            runBlocking {
                createdIds.forEach { app.favoritesRepository.delete(it) }
            }
        }
    }

    private fun runSteps1To3And6(pass: Int) {
        if (pass == 0) {
            compose.setContent {
                TravelGoTheme { MainScaffold() }
            }
        }

        // Bước 1: Mở ứng dụng tại tab Trang chính.
        compose.onNode(navTab("Trang chính")).assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithTag("commute-home-to-work").fetchSemanticsNodes().isNotEmpty()
        }

        // Bước 2: Tra tuyến "60" và mở chi tiết tuyến 60-1.
        compose.onNode(navTab("Tuyến")).performClick()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Tìm số hiệu hoặc tên tuyến").performTextInput("60")
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("60-1").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("60-1").performClick()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Tuyến 60-1").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithContentDescription("Xóa từ khóa").performClick()

        // Bước 3: Xem trạm trung tâm khu vực Bến Thành (Bến xe buýt Sài Gòn — Trạm 35).
        compose.onNode(navTab("Trang chính")).performClick()
        compose.onNodeWithTag("home-search-input").performTextInput("Bến xe buýt Sài Gòn")
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithTag("home-search-loading").fetchSemanticsNodes().isEmpty() &&
                (compose.onAllNodesWithTag("search-group-Tuyến").fetchSemanticsNodes().isNotEmpty() ||
                    compose.onAllNodesWithTag("search-group-Trạm").fetchSemanticsNodes().isNotEmpty())
        }
        compose.onNodeWithTag("home-search-results")
            .performScrollToNode(hasTestTag("search-stop-35"))
        compose.onNodeWithTag("search-stop-35").performClick()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Chi tiết trạm").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("Bến xe buýt Sài Gòn").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("Tuyến ", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithTag("home-search-clear").performClick()

        // Bước 6: Bấm chip một chạm Nhà → Nơi làm việc rồi quay lại Trang chính.
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithTag("commute-home-to-work").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("commute-home-to-work").performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithContentDescription("Quay lại").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("Nhà mẫu").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("Nơi làm việc mẫu").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Quay lại").performClick()
    }

    private fun runSteps4And5OnVm(
        directVm: RouteSearchViewModel,
        acc01: AcceptanceCase,
        transferVm: RouteSearchViewModel,
        acc13: AcceptanceCase
    ) {
        // Bước 4: Tìm đường đi thẳng (ACC-01).
        directVm.setOrigin(PlacePoint(acc01.origin.name, acc01.origin.lat, acc01.origin.lng, PlaceSource.MapPin))
        directVm.setDestination(PlacePoint(acc01.destination.name, acc01.destination.lat, acc01.destination.lng, PlaceSource.MapPin))
        directVm.search()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(directVm.state.value.status is com.example.travelgo.ui.routesearch.RouteSearchStatus.Ready)

        // Bước 5: Tìm đường 1 lần chuyển tuyến (ACC-13).
        transferVm.setOrigin(PlacePoint(acc13.origin.name, acc13.origin.lat, acc13.origin.lng, PlaceSource.MapPin))
        transferVm.setDestination(PlacePoint(acc13.destination.name, acc13.destination.lat, acc13.destination.lng, PlaceSource.MapPin))
        transferVm.search()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(transferVm.state.value.status is com.example.travelgo.ui.routesearch.RouteSearchStatus.Ready)
    }

    @Test
    fun rendersDirectAndTransferPlanCardsAndDetailSheet() {
        val baseline = runBlocking { loadRealBaseline() }
        val fixture = loadAcceptanceFixture()
        val acc01 = fixture.cases.single { it.id == "ACC-01" }
        val acc13 = fixture.cases.single { it.id == "ACC-13" }
        val vm = buildRouteSearchVm(baseline, fixture.walkModel.distanceFactor)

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
                    planMapContent = { _, _ -> }
                )
            }
        }

        // Bước 4 UI: đi thẳng ACC-01 -> PlanCard + PlanDetailSheet
        compose.runOnIdle {
            vm.setOrigin(PlacePoint(acc01.origin.name, acc01.origin.lat, acc01.origin.lng, PlaceSource.MapPin))
            vm.setDestination(PlacePoint(acc01.destination.name, acc01.destination.lat, acc01.destination.lng, PlaceSource.MapPin))
            vm.search()
        }
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithTag("plan-card-0").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("route-search-list").performScrollToNode(hasText("Xem chi tiết", substring = true))
        compose.onNodeWithTag("plan-card-detail-0").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Chi tiết phương án").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Chi tiết phương án").assertIsDisplayed()
        compose.runOnIdle { vm.closePlanDetail() }

        // Bước 5 UI: 1 lần chuyển tuyến ACC-13 -> PlanCard + PlanDetailSheet
        compose.runOnIdle {
            vm.setOrigin(PlacePoint(acc13.origin.name, acc13.origin.lat, acc13.origin.lng, PlaceSource.MapPin))
            vm.setDestination(PlacePoint(acc13.destination.name, acc13.destination.lat, acc13.destination.lng, PlaceSource.MapPin))
            vm.search()
        }
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithTag("plan-card-0").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("route-search-list").performScrollToNode(hasText("1 lần chuyển tuyến", substring = true))
        compose.onNodeWithTag("plan-card-detail-0").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Chi tiết phương án").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Chi tiết phương án").assertIsDisplayed()
    }

    private fun buildRouteSearchVm(
        baseline: com.example.travelgo.domain.model.BaselineData,
        distanceFactor: Double
    ): RouteSearchViewModel {
        val vm = RouteSearchViewModel(
            dataRepository = object : DataRepository {
                override suspend fun loadBaseline() = baseline
            },
            favoritesRepository = object : FavoritesRepository {
                private val flow = MutableStateFlow<List<FavoritePlace>>(emptyList())
                override fun observeAll(): Flow<List<FavoritePlace>> = flow
                override suspend fun getAll(): List<FavoritePlace> = emptyList()
                override suspend fun getById(id: Long): FavoritePlace? = null
                override suspend fun save(name: String, defaultName: String, label: String?, group: String?, lat: Double, lng: Double) = 0L
                override suspend fun update(place: FavoritePlace) = Unit
                override suspend fun assignReservedLabel(placeId: Long, label: String?) = Unit
                override suspend fun delete(id: Long) = Unit
            },
            locationProvider = object : CurrentLocationProvider {
                override fun hasPermission() = false
                override fun lastKnownLocation(): LocationFix? = null
                override suspend fun requestFreshLocation() = LocationResult.PermissionDenied
            },
            plannerFactory = { data ->
                JourneyPlanner(data, deterministicAcceptanceWalkProvider(distanceFactor))
            },
            computeDispatcher = Dispatchers.Unconfined
        )
        shadowOf(Looper.getMainLooper()).idle()
        return vm
    }
}
