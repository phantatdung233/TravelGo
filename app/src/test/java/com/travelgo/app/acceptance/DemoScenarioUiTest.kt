package com.travelgo.app.acceptance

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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.travelgo.app.HiltTestActivity
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.FavoritesRepository
import com.travelgo.app.core.model.HOME_LABEL
import com.travelgo.app.core.model.WORK_LABEL
import com.travelgo.app.feature.journey.ui.RouteSearchScreen
import com.travelgo.app.feature.journey.ui.RouteSearchStatus
import com.travelgo.app.feature.journey.ui.RouteSearchViewModel
import com.travelgo.app.navigation.MainScaffold
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import javax.inject.Inject
import kotlin.system.measureTimeMillis

@HiltAndroidTest
@Config(sdk = [34], application = HiltTestApplication::class, fontScale = 1.0f)
class DemoScenarioUiTest : DemoScenarioUiChecks("1.0f")

@HiltAndroidTest
@Config(sdk = [34], application = HiltTestApplication::class, fontScale = 1.3f)
class DemoScenarioLargeFontUiTest : DemoScenarioUiChecks("1.3f")

/**
 * Chạy thử kịch bản demo 6 bước (`TASK-13B`, #46) hai lượt liên tiếp có bấm giờ
 * ở cả `fontScale = 1.0f` và `1.3f`.
 */
@RunWith(RobolectricTestRunner::class)
abstract class DemoScenarioUiChecks(private val fontScaleLabel: String) {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<HiltTestActivity>()

    @Inject
    lateinit var favoritesRepository: FavoritesRepository

    @Before
    fun injectHilt() {
        hiltRule.inject()
    }

    private fun navTab(label: String): SemanticsMatcher =
        hasText(label) and hasClickAction() and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun runsSixStepDemoScenarioTwiceWithTiming() {
        val baseline = runBlocking { loadRealBaseline() }
        val fixture = loadAcceptanceFixture()
        val acc01 = fixture.cases.single { it.id == "ACC-01" }
        val acc13 = fixture.cases.single { it.id == "ACC-13" }

        // Chuẩn bị trước địa điểm Nhà / Nơi làm việc cho bước 6 (giống luồng lưu thật qua Room),
        // rồi dọn sạch sau khi test xong để không làm bẩn DB dùng chung giữa các Robolectric test.
        val createdIds = mutableListOf<Long>()
        runBlocking {
            val existing = favoritesRepository.getAll()
            if (existing.none { it.label == HOME_LABEL }) {
                createdIds += favoritesRepository.save(
                    name = "Nhà mẫu",
                    defaultName = "Nhà mẫu",
                    label = HOME_LABEL,
                    group = null,
                    lat = acc01.origin.lat,
                    lng = acc01.origin.lng
                )
            }
            if (existing.none { it.label == WORK_LABEL }) {
                createdIds += favoritesRepository.save(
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
            val navPassMs = LongArray(2)
            repeat(2) { pass ->
                navPassMs[pass] = measureTimeMillis {
                    runSteps1To3And6(pass)
                }
            }

            val directVm = buildAcceptanceRouteSearchViewModel(baseline, fixture.walkModel.distanceFactor)
            val transferVm = buildAcceptanceRouteSearchViewModel(baseline, fixture.walkModel.distanceFactor)
            shadowOf(Looper.getMainLooper()).idle()
            val routePassMs = LongArray(2)
            repeat(2) { pass ->
                routePassMs[pass] = measureTimeMillis {
                    runSteps4And5OnVm(directVm, acc01, transferVm, acc13)
                }
            }

            println(
                "DEMO_RUN fontScale=$fontScaleLabel " +
                    "navPass1=${navPassMs[0]}ms navPass2=${navPassMs[1]}ms " +
                    "routingPass1=${routePassMs[0]}ms routingPass2=${routePassMs[1]}ms"
            )
            assertTrue(navPassMs.all { it >= 0L })
            assertTrue(routePassMs.all { it >= 0L })
        } finally {
            runBlocking {
                createdIds.forEach { favoritesRepository.delete(it) }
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
            compose.onAllNodesWithTag("home-overview-list").fetchSemanticsNodes().isNotEmpty()
        }

        // Bước 2: Tra tuyến "60" và mở chi tiết tuyến 60-1.
        compose.onNode(navTab("Tuyến")).performClick()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("routes-search-input").performTextInput("60")
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Tuyến 60-1").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Tuyến 60-1").performClick()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithTag("route-detail").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithTag("routes-search-clear").performClick()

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

        // Bước 6: Bấm thẻ một chạm Nhà → Nơi làm rồi quay lại Trang chính.
        compose.onNodeWithTag("home-overview-list")
            .performScrollToNode(hasTestTag("commute-home-to-work"))
        compose.onNodeWithTag("commute-home-to-work").performClick()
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
        directVm.setOrigin(acc01.origin.toPlacePoint())
        directVm.setDestination(acc01.destination.toPlacePoint())
        directVm.search()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(directVm.state.value.status is RouteSearchStatus.Ready)

        // Bước 5: Tìm đường 1 lần chuyển tuyến (ACC-13).
        transferVm.setOrigin(acc13.origin.toPlacePoint())
        transferVm.setDestination(acc13.destination.toPlacePoint())
        transferVm.search()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(transferVm.state.value.status is RouteSearchStatus.Ready)
    }

    @Test
    fun rendersDirectAndTransferPlanCardsAndDetailSheet() {
        val baseline = runBlocking { loadRealBaseline() }
        val fixture = loadAcceptanceFixture()
        val acc01 = fixture.cases.single { it.id == "ACC-01" }
        val acc13 = fixture.cases.single { it.id == "ACC-13" }
        val vm = buildAcceptanceRouteSearchViewModel(baseline, fixture.walkModel.distanceFactor)
        shadowOf(Looper.getMainLooper()).idle()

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

        assertPlanCardAndDetailSheet(vm, acc01, "Đi thẳng")
        compose.runOnIdle { vm.closePlanDetail() }
        assertPlanCardAndDetailSheet(vm, acc13, "1 lần chuyển")
    }

    private fun assertPlanCardAndDetailSheet(
        vm: RouteSearchViewModel,
        testCase: AcceptanceCase,
        expectedTextSubstring: String
    ) {
        compose.runOnIdle {
            vm.setOrigin(testCase.origin.toPlacePoint())
            vm.setDestination(testCase.destination.toPlacePoint())
            vm.search()
        }
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithTag("plan-card-0").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("route-search-list")
            .performScrollToNode(hasText(expectedTextSubstring, substring = true))
        compose.onNodeWithTag("plan-card-0").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithTag("plan-map-detail-screen").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("plan-detail-list").assertIsDisplayed()
    }
}
